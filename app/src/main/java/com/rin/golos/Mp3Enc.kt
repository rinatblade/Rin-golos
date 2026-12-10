package com.rin.golos

import android.app.Activity
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Кодирование в MP3 кодеком LAME (lamejs), который работает внутри скрытого WebView.
 * Данные подаются блоками: JS сам запрашивает следующий блок через мост Android.next().
 */
object Mp3Enc {

    private const val BLOCK = 1152 * 40

    private class Bridge(
        val pcm: ShortArray,
        val frames: Int,
        val os: FileOutputStream,
        val prog: (Int) -> Unit,
        val fin: (Throwable?) -> Unit
    ) {
        var pos = 0

        @JavascriptInterface
        fun next(): String {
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
            try {
                os.write(Base64.decode(b64, Base64.DEFAULT))
            } catch (e: Throwable) {
                fin(e)
            }
        }

        @JavascriptInterface
        fun progress(p: Int) = prog(p)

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
            fun finish(err: Throwable?) {
                if (finished) return
                finished = true
                try { os?.close() } catch (e: Exception) { }
                try { wv?.destroy() } catch (e: Exception) { }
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
                w.addJavascriptInterface(bridge, "Android")
                w.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        view?.evaluateJavascript("startEncode(2,$rate,$kbps,$frames)", null)
                    }
                }
                w.loadUrl("file:///android_asset/mp3enc.html")
            } catch (e: Throwable) {
                finish(e)
            }
        }
    }
}
