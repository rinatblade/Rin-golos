package com.rin.golos

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Кодирование в MP3 кодеком LAME (lamejs), который работает внутри WebView.
 *
 * Важно: WebView прикреплён к окну и видим (2x2 пикселя, почти прозрачный), а экран не гаснет.
 * Скрытый WebView система переводит в фоновый режим и замораживает его процесс, из-за чего
 * кодирование вставало на нескольких процентах.
 */
object Mp3Enc {

    private const val BLOCK = 1152 * 40
    private const val STALL_MS = 45_000L

    private class Bridge(
        val pcm: ShortArray,
        val frames: Int,
        val os: FileOutputStream,
        val prog: (Int) -> Unit,
        val fin: (Throwable?) -> Unit
    ) {
        var pos = 0
        @Volatile var alive = System.currentTimeMillis()

        @JavascriptInterface
        fun next(): String {
            alive = System.currentTimeMillis()
            try {
                if (pos >= frames) return ""
                val n = min(BLOCK, frames - pos)
                val bb = ByteBuffer.allocate(n * 4).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until n) bb.putShort(pcm[2 * (pos + i)])
                for (i in 0 until n) bb.putShort(pcm[2 * (pos + i) + 1])
                pos += n
                return Base64.encodeToString(bb.array(), Base64.NO_WRAP)
            } catch (e: Throwable) {
                fin(e)
                return ""
            }
        }

        @JavascriptInterface
        fun chunk(b64: String) {
            alive = System.currentTimeMillis()
            try {
                os.write(Base64.decode(b64, Base64.DEFAULT))
            } catch (e: Throwable) {
                fin(e)
            }
        }

        @JavascriptInterface
        fun progress(p: Int) {
            alive = System.currentTimeMillis()
            prog(p)
        }

        @JavascriptInterface
        fun done() = fin(null)

        @JavascriptInterface
        fun fail(m: String) = fin(Exception(m))
    }

    /** pcm — стерео, интерливинг. Колбэки вызываются в основном потоке. */
    fun encode(
        act: Activity, pcm: ShortArray, rate: Int, kbps: Int, out: File,
        onProgress: (Int) -> Unit, onDone: (Throwable?) -> Unit
    ) {
        act.runOnUiThread {
            var wv: WebView? = null
            var os: FileOutputStream? = null
            var finished = false
            val handler = Handler(Looper.getMainLooper())
            var watchdog: Runnable? = null

            fun finish(err: Throwable?) {
                if (finished) return
                finished = true
                watchdog?.let { handler.removeCallbacks(it) }
                try { os?.close() } catch (e: Exception) { }
                try {
                    wv?.let {
                        (it.parent as? ViewGroup)?.removeView(it)
                        it.destroy()
                    }
                } catch (e: Exception) { }
                act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (err != null) out.delete()
                onDone(err)
            }

            try {
                os = FileOutputStream(out)
                val frames = pcm.size / 2
                val bridge = Bridge(
                    pcm, frames, os!!,
                    { p -> act.runOnUiThread { onProgress(p) } },
                    { e -> act.runOnUiThread { finish(e) } }
                )

                val w = WebView(act)
                wv = w
                w.settings.javaScriptEnabled = true
                w.alpha = 0.02f
                w.addJavascriptInterface(bridge, "Android")
                if (Build.VERSION.SDK_INT >= 26) {
                    w.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                }
                w.webViewClient = object : WebViewClient() {
                    private var started = false
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (started) return
                        started = true
                        bridge.alive = System.currentTimeMillis()
                        view?.evaluateJavascript("startEncode(2,$rate,$kbps,$frames)", null)
                    }
                }

                act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val host = act.window.decorView as ViewGroup
                host.addView(w, FrameLayout.LayoutParams(2, 2, Gravity.BOTTOM or Gravity.START))
                w.onResume()
                w.resumeTimers()

                val wd = object : Runnable {
                    override fun run() {
                        if (finished) return
                        if (System.currentTimeMillis() - bridge.alive > STALL_MS) {
                            finish(Exception("кодирование зависло, попробуйте ещё раз"))
                        } else {
                            handler.postDelayed(this, 3000)
                        }
                    }
                }
                watchdog = wd
                handler.postDelayed(wd, 3000)

                w.loadUrl("file:///android_asset/mp3enc.html")
            } catch (e: Throwable) {
                finish(e)
            }
        }
    }
}
