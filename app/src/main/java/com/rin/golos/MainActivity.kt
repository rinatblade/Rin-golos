package com.rin.golos

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : Activity() {

    private val sr = Dsp.SR
    private val maxSamples = sr * 90

    private lateinit var prefs: SharedPreferences
    private var themeIdx = 0
    private var fontIdx = 0
    private val th: AppTheme get() = Themes.LIST[themeIdx]

    private val cText = 0xFFECEFF1.toInt()
    private val cDim = 0xFF9AA3AB.toInt()
    private val cDark = 0xFF101010.toInt()

    private val ui = Handler(Looper.getMainLooper())
    private val tfCache = HashMap<Int, Typeface>()

    private var tab = 0
    private var content: FrameLayout? = null
    private var statusTv: TextView? = null
    private val navItems = ArrayList<TextView>()

    // данные
    private var original: ShortArray? = null
    private var result: ShortArray? = null
    private var resultName = ""
    @Volatile private var recording = false
    @Volatile private var recSamples = 0
    private var track: AudioTrack? = null

    // экраны
    private var recBtn: TextView? = null
    private var timerTv: TextView? = null
    private var levelBar: ProgressBar? = null
    private var infoTv: TextView? = null

    // параметры автотюна
    private var atKey = 0
    private var atScale = 1
    private var atStrength = 80
    private var atSpeed = 40
    private var atReverb = 25
    private var atChorus = 20

    // голоса
    private var voiceCat = -1
    private var selPreset = -1

    private val notes = listOf("До", "До#", "Ре", "Ре#", "Ми", "Фа", "Фа#", "Соль", "Соль#", "Ля", "Ля#", "Си")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("rin", MODE_PRIVATE)
        themeIdx = prefs.getInt("theme", 0).coerceIn(0, Themes.LIST.size - 1)
        fontIdx = prefs.getInt("font", 0).coerceIn(0, Themes.FONTS.size - 1)
        buildUi()
    }

    override fun onDestroy() {
        recording = false
        stopPlay()
        super.onDestroy()
    }

    // ------------------------------------------------------------ вспомогательные

    private fun fontAt(i: Int): Typeface = tfCache.getOrPut(i) {
        try {
            Typeface.createFromAsset(assets, "fonts/f%02d.ttf".format(i + 1))
        } catch (e: Exception) {
            Typeface.DEFAULT
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun withAlpha(c: Int, a: Int): Int = (c and 0xFFFFFF) or (a shl 24)

    private fun round(fill: Int, stroke: Int = 0, r: Int = 14): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(r).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun tv(t: String, sp: Float = 15f, bold: Boolean = false, color: Int = cText, font: Typeface = fontAt(fontIdx)): TextView =
        TextView(this).apply {
            text = t
            textSize = sp
            setTextColor(color)
            typeface = if (bold) Typeface.create(font, Typeface.BOLD) else font
        }

    private fun lpm(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, m: Int = 6, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight).apply { setMargins(dp(m), dp(m), dp(m), dp(m)) }

    private fun btn(t: String, filled: Boolean = true, sp: Float = 15f, onClick: () -> Unit): TextView =
        tv(t, sp, true, if (filled) cDark else th.accent).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = round(if (filled) th.accent else 0x33000000, th.accent)
            setOnClickListener { onClick() }
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = round(0x66000000, withAlpha(th.accent, 0x66), 16)
    }

    private fun chips(items: List<String>, sel: Int, onSel: (Int) -> Unit): HorizontalScrollView {
        val h = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this)
        h.addView(row)
        val views = ArrayList<TextView>()
        fun paint(s: Int) {
            views.forEachIndexed { i, c ->
                val on = i == s
                c.setTextColor(if (on) cDark else cText)
                c.background = round(if (on) th.accent else 0x44000000, th.accent, 20)
            }
        }
        items.forEachIndexed { i, s ->
            val c = tv(s, 14f, true).apply {
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener {
                    paint(i)
                    onSel(i)
                }
            }
            views.add(c)
            row.addView(c, lpm(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 3))
        }
        paint(sel)
        return h
    }

    private fun seek(label: String, init: Int, onCh: (Int) -> Unit): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val t = tv("$label: $init%", 14f)
        val sb = SeekBar(this).apply {
            max = 100
            progress = init
            progressTintList = ColorStateList.valueOf(th.accent)
            thumbTintList = ColorStateList.valueOf(th.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    t.text = "$label: $p%"
                    onCh(p)
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        box.addView(t)
        box.addView(sb)
        return box
    }

    private fun status(s: String) {
        statusTv?.text = s
    }

    private fun fmt(samples: Int): String {
        val sec = samples / sr
        return "%d:%02d".format(sec / 60, sec % 60)
    }

    // ------------------------------------------------------------ каркас

    private fun buildUi() {
        window.statusBarColor = th.top
        window.navigationBarColor = th.bottom
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = PatternDrawable(th.top, th.bottom, th.pattern)
            fitsSystemWindows = true
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(4))
        }
        header.addView(tv("Rin-golos", 28f, true, th.accent))
        statusTv = tv("Запишите голос и выберите обработку", 13f, false, cDim)
        header.addView(statusTv)

        content = FrameLayout(this)

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0x88000000.toInt())
        }
        navItems.clear()
        val labels = listOf("🎙 Запись", "🎼 Автотюн", "🎭 Голоса", "🎨 Вид")
        labels.forEachIndexed { i, s ->
            val t = tv(s, 13f, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(14), 0, dp(14))
                setOnClickListener { showTab(i) }
            }
            navItems.add(t)
            nav.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        root.addView(header)
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(nav)
        setContentView(root)
        showTab(tab)
    }

    private fun showTab(i: Int) {
        tab = i
        recBtn = null
        timerTv = null
        levelBar = null
        infoTv = null
        content?.removeAllViews()
        val sv = ScrollView(this).apply {
            isFillViewport = true
            addView(
                when (i) {
                    0 -> tabRecord()
                    1 -> tabTune()
                    2 -> tabVoices()
                    else -> tabLook()
                }
            )
        }
        content?.addView(sv)
        navItems.forEachIndexed { k, t -> t.setTextColor(if (k == i) th.accent else cDim) }
    }

    private fun column(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(8), dp(12), dp(16))
    }

    // ------------------------------------------------------------ вкладка «Запись»

    private fun tabRecord(): View {
        val col = column()
        val c = card()
        c.addView(tv("Запись голоса", 20f, true))
        c.addView(tv("Спойте песню или скажите фразу. Потом примените автотюн или превратите голос в один из 100 образов.", 14f, false, cDim), lpm(m = 4))
        timerTv = tv(fmt(recSamples), 40f, true, th.accent).apply { gravity = Gravity.CENTER }
        c.addView(timerTv, lpm(m = 8))
        levelBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = ColorStateList.valueOf(th.accent)
        }
        c.addView(levelBar, lpm(m = 4))
        recBtn = btn(if (recording) "⏹ Остановить запись" else "⏺ Начать запись", true, 17f) { toggleRecord() }
        c.addView(recBtn, lpm(m = 6))
        val row = LinearLayout(this)
        row.addView(btn("▶ Слушать запись", false) { play(original) }, lpm(0, m = 4, weight = 1f))
        row.addView(btn("⏹ Стоп", false) { stopPlay() }, lpm(0, m = 4, weight = 1f))
        c.addView(row)
        infoTv = tv(
            if (original != null) "Записано: ${fmt(original!!.size)}" else "Запись пока пуста (до 90 секунд)",
            14f, false, cDim
        )
        c.addView(infoTv, lpm(m = 6))
        col.addView(c, lpm())
        return col
    }

    private fun updateRecUi() {
        recBtn?.text = if (recording) "⏹ Остановить запись" else "⏺ Начать запись"
        timerTv?.text = fmt(if (recording) recSamples else (original?.size ?: 0))
        infoTv?.text = if (original != null && !recording) "Записано: ${fmt(original!!.size)}" else if (recording) "Идёт запись…" else "Запись пока пуста (до 90 секунд)"
    }

    private fun toggleRecord() {
        if (recording) {
            recording = false
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        startRecording()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startRecording()
        } else {
            status("Нужен доступ к микрофону, чтобы записать голос")
        }
    }

    private fun startRecording() {
        val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, 16384)
            )
        } catch (e: Exception) {
            status("Не удалось открыть микрофон")
            return
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            status("Микрофон недоступен")
            return
        }
        stopPlay()
        recording = true
        recSamples = 0
        updateRecUi()
        status("Идёт запись…")
        val chunks = ArrayList<ShortArray>()
        rec.startRecording()
        val tick = object : Runnable {
            override fun run() {
                if (recording) {
                    timerTv?.text = fmt(recSamples)
                    ui.postDelayed(this, 200)
                }
            }
        }
        ui.post(tick)
        Thread {
            val buf = ShortArray(2048)
            while (recording) {
                val n = rec.read(buf, 0, buf.size)
                if (n < 0) break
                if (n == 0) continue
                chunks.add(buf.copyOf(n))
                recSamples += n
                var pk = 0
                for (k in 0 until n) {
                    val a = kotlin.math.abs(buf[k].toInt())
                    if (a > pk) pk = a
                }
                val lvl = minOf(100, pk * 140 / 32768)
                runOnUiThread { levelBar?.progress = lvl }
                if (recSamples >= maxSamples) recording = false
            }
            try { rec.stop() } catch (e: Exception) { }
            rec.release()
            var total = 0
            for (c in chunks) total += c.size
            val all = ShortArray(total)
            var pos = 0
            for (c in chunks) {
                System.arraycopy(c, 0, all, pos, c.size)
                pos += c.size
            }
            runOnUiThread {
                recording = false
                original = all
                result = null
                resultName = ""
                updateRecUi()
                levelBar?.progress = 0
                status("Запись готова: ${fmt(all.size)}")
            }
        }.start()
    }

    // ------------------------------------------------------------ воспроизведение

    private fun play(d: ShortArray?) {
        if (d == null || d.isEmpty()) {
            status("Нет звука для воспроизведения")
            return
        }
        stopPlay()
        try {
            val min = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(d.size * 2, min))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            t.write(d, 0, d.size)
            t.play()
            track = t
            status("▶ Воспроизведение…")
        } catch (e: Exception) {
            status("Ошибка воспроизведения: ${e.message}")
        }
    }

    private fun stopPlay() {
        try {
            track?.stop()
        } catch (e: Exception) {
        }
        try {
            track?.release()
        } catch (e: Exception) {
        }
        track = null
    }

    private fun runAsync(msg: String, work: () -> ShortArray, done: (ShortArray) -> Unit) {
        status(msg)
        Thread {
            try {
                val r = work()
                runOnUiThread { done(r) }
            } catch (e: Throwable) {
                runOnUiThread { status("Ошибка обработки: ${e.message}") }
            }
        }.start()
    }

    // ------------------------------------------------------------ вкладка «Автотюн»

    private fun tabTune(): View {
        val col = column()
        val c = card()
        c.addView(tv("Автотюн — голос по нотам", 20f, true))
        c.addView(
            tv("Приложение слушает вашу запись и подтягивает каждую ноту к выбранному ладу. Затем добавляет студийный звук: компрессию, хор и реверберацию.", 14f, false, cDim),
            lpm(m = 4)
        )
        c.addView(tv("Тональность песни", 14f, true, th.accent), lpm(m = 4))
        c.addView(chips(notes, atKey) { atKey = it })
        c.addView(tv("Лад", 14f, true, th.accent), lpm(m = 4))
        c.addView(chips(Dsp.SCALE_NAMES, atScale) { atScale = it })
        c.addView(seek("Сила коррекции", atStrength) { atStrength = it }, lpm(m = 4))
        c.addView(seek("Скорость (100% — эффект робота)", atSpeed) { atSpeed = it }, lpm(m = 4))
        c.addView(seek("Реверберация (зал)", atReverb) { atReverb = it }, lpm(m = 4))
        c.addView(seek("Хор / двойник голоса", atChorus) { atChorus = it }, lpm(m = 4))
        c.addView(btn("✨ Выровнять голос и послушать", true, 16f) { processTune() }, lpm(m = 6))
        val row = LinearLayout(this)
        row.addView(btn("▶ Оригинал", false) { play(original) }, lpm(0, m = 4, weight = 1f))
        row.addView(btn("▶ Результат", false) { play(result) }, lpm(0, m = 4, weight = 1f))
        c.addView(row)
        col.addView(c, lpm())
        col.addView(shareCard(), lpm())
        return col
    }

    private fun processTune() {
        val src = original
        if (src == null || src.isEmpty()) {
            status("Сначала запишите голос на вкладке «Запись»")
            return
        }
        val key = atKey
        val scale = atScale
        val st = atStrength / 100f
        val sp = atSpeed / 100f
        val rv = atReverb / 100f
        val ch = atChorus / 100f
        runAsync("Выравниваю голос по нотам…", { Dsp.beautify(src, key, scale, st, sp, rv, ch) }) {
            result = it
            resultName = "Автотюн"
            status("Готово: голос выровнен по нотам")
            play(it)
        }
    }

    // ------------------------------------------------------------ вкладка «Голоса»

    private fun tabVoices(): View {
        val col = column()
        val c = card()
        c.addView(tv("${Presets.ALL.size} голосов", 20f, true))
        c.addView(tv("Выберите образ — запись сразу превратится в новый голос.", 14f, false, cDim), lpm(m = 4))
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(chips(listOf("Все") + Presets.CATS, voiceCat + 1) {
            voiceCat = it - 1
            fillList(listBox)
        }, lpm(m = 4))
        col.addView(c, lpm())
        fillList(listBox)
        col.addView(listBox, lpm(m = 0))
        col.addView(shareCard(), lpm())
        return col
    }

    private fun fillList(box: LinearLayout) {
        box.removeAllViews()
        Presets.ALL.forEachIndexed { i, p ->
            if (voiceCat != -1 && p.cat != voiceCat) return@forEachIndexed
            val sel = i == selPreset
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = round(if (sel) withAlpha(th.accent, 0x55) else 0x55000000, withAlpha(th.accent, if (sel) 0xFF else 0x44), 14)
                setOnClickListener {
                    selPreset = i
                    processVoice(i)
                    fillList(box)
                }
            }
            row.addView(tv("${i + 1}", 13f, true, th.accent), LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT))
            val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            names.addView(tv(p.name, 16f, true))
            names.addView(tv(Presets.CATS[p.cat], 12f, false, cDim))
            row.addView(names, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(tv(if (sel) "✓" else "▶", 18f, true, th.accent))
            box.addView(row, lpm(m = 4))
        }
    }

    private fun processVoice(i: Int) {
        val src = original
        if (src == null || src.isEmpty()) {
            status("Сначала запишите голос на вкладке «Запись»")
            return
        }
        val p = Presets.ALL[i]
        runAsync("Превращаю голос: ${p.name}…", { Dsp.applyPreset(src, p) }) {
            result = it
            resultName = p.name
            status("Готово: ${p.name}")
            play(it)
        }
    }

    // ------------------------------------------------------------ вкладка «Вид»

    private fun tabLook(): View {
        val col = column()
        val c1 = card()
        c1.addView(tv("Тема (${Themes.LIST.size})", 20f, true))
        Themes.LIST.forEachIndexed { i, t ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(8), dp(12), dp(8))
                background = round(if (i == themeIdx) withAlpha(th.accent, 0x44) else 0x33000000, withAlpha(th.accent, if (i == themeIdx) 0xFF else 0x33), 12)
                setOnClickListener {
                    themeIdx = i
                    prefs.edit().putInt("theme", i).apply()
                    buildUi()
                }
            }
            val sw = View(this).apply {
                background = PatternDrawable(t.top, t.bottom, t.pattern)
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, o: Outline) {
                        o.setRoundRect(0, 0, v.width, v.height, dp(8).toFloat())
                    }
                }
            }
            row.addView(sw, LinearLayout.LayoutParams(dp(56), dp(36)))
            row.addView(tv(t.name, 16f, i == themeIdx), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(12) })
            val dot = View(this).apply { background = round(t.accent, 0, 20) }
            row.addView(dot, LinearLayout.LayoutParams(dp(18), dp(18)))
            c1.addView(row, lpm(m = 3))
        }
        col.addView(c1, lpm())

        val c2 = card()
        c2.addView(tv("Шрифт (${Themes.FONTS.size})", 20f, true))
        Themes.FONTS.forEachIndexed { i, name ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = round(if (i == fontIdx) withAlpha(th.accent, 0x44) else 0x33000000, withAlpha(th.accent, if (i == fontIdx) 0xFF else 0x33), 12)
                setOnClickListener {
                    fontIdx = i
                    prefs.edit().putInt("font", i).apply()
                    buildUi()
                }
            }
            row.addView(tv("Привет, Rin-golos 123", 18f, i == fontIdx, cText, fontAt(i)))
            row.addView(tv(name + if (i == fontIdx) "  ✓" else "", 12f, false, cDim))
            c2.addView(row, lpm(m = 3))
        }
        col.addView(c2, lpm())
        return col
    }

    // ------------------------------------------------------------ шеринг

    private fun shareCard(): LinearLayout {
        val c = card()
        c.addView(tv("Поделиться готовым голосом", 17f, true))
        val r1 = LinearLayout(this)
        r1.addView(btn("WhatsApp", true, 14f) { share("com.whatsapp") }, lpm(0, m = 4, weight = 1f))
        r1.addView(btn("Telegram", true, 14f) { share("org.telegram.messenger") }, lpm(0, m = 4, weight = 1f))
        val r2 = LinearLayout(this)
        r2.addView(btn("Instagram", true, 14f) { share("com.instagram.android") }, lpm(0, m = 4, weight = 1f))
        r2.addView(btn("Другие…", false, 14f) { share(null) }, lpm(0, m = 4, weight = 1f))
        c.addView(r1)
        c.addView(r2)
        return c
    }

    private fun share(pkg: String?) {
        val data = result
        if (data == null || data.isEmpty()) {
            status("Сначала обработайте голос (автотюн или образ)")
            return
        }
        status("Готовлю файл для отправки…")
        Thread {
            try {
                val dir = File(cacheDir, "share").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val stamp = System.currentTimeMillis() / 1000
                var f = File(dir, "Rin-golos-$stamp.m4a")
                var mime = "audio/mp4"
                try {
                    Codec.encodeAac(data, f)
                } catch (e: Throwable) {
                    f = File(dir, "Rin-golos-$stamp.wav")
                    Codec.writeWav(data, f)
                    mime = "audio/wav"
                }
                val file = f
                val type = mime
                runOnUiThread { send(file, type, pkg) }
            } catch (e: Throwable) {
                runOnUiThread { status("Ошибка отправки: ${e.message}") }
            }
        }.start()
    }

    private fun send(f: File, mime: String, pkg: String?) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            if (pkg != null) {
                i.setPackage(pkg)
                startActivity(i)
            } else {
                startActivity(Intent.createChooser(i, "Отправить голос"))
            }
            status("Файл готов: $resultName")
        } catch (e: ActivityNotFoundException) {
            i.setPackage(null)
            startActivity(Intent.createChooser(i, "Отправить голос"))
            status("Выбранное приложение не найдено — выберите другое")
        }
    }
}
