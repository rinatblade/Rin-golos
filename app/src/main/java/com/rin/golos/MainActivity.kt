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
import android.content.ContentValues
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.WindowManager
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

    // песня под минусовку
    private var back: ShortArray? = null
    private var backName = ""
    private var backFrames = 0
    private var keyInfo = ""
    private var voiceSong: ShortArray? = null
    private var vocalProc: FloatArray? = null
    private var vocalProcKey = ""
    private var songMix: ShortArray? = null
    private var songVer = 0
    private var mp3Ver = -1
    private var mp3File: File? = null
    @Volatile private var singing = false
    @Volatile private var songPosFrames = 0
    @Volatile private var playId = 0
    private var busy = false
    private var atDiction = 60
    private var syncMs = 130
    private var volVoice = 100
    private var volBack = 65
    private var songTimeTv: TextView? = null
    private var songLevel: ProgressBar? = null
    private var singBtn: TextView? = null
    private var songInfoTv: TextView? = null
    private var voiceInfoTv: TextView? = null

    private val tickSong = object : Runnable {
        override fun run() {
            songTimeTv?.text = "${fmt(songPosFrames)} / ${fmt(backFrames)}"
            if (singing) ui.postDelayed(this, 200)
        }
    }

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
        singing = false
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
        val labels = listOf("🎙\nЗапись", "🎼\nАвтотюн", "🎭\nГолоса", "🎤\nПесня", "🎨\nВид")
        labels.forEachIndexed { i, s ->
            val t = tv(s, 12f, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(8))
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
        songTimeTv = null
        songLevel = null
        singBtn = null
        songInfoTv = null
        voiceInfoTv = null
        content?.removeAllViews()
        val sv = ScrollView(this).apply {
            isFillViewport = true
            addView(
                when (i) {
                    0 -> tabRecord()
                    1 -> tabTune()
                    2 -> tabVoices()
                    3 -> tabSong()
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
        val ok = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        when (requestCode) {
            1 -> if (ok) startRecording() else status("Нужен доступ к микрофону, чтобы записать голос")
            2 -> if (ok) startSinging() else status("Нужен доступ к микрофону, чтобы записать пение")
            3 -> if (ok) saveMp3() else status("Нужен доступ к памяти, чтобы сохранить файл")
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
        playId++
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

    // ------------------------------------------------------------ вкладка «Песня»

    private fun backInfoText(): String =
        if (back == null) "Минусовка не выбрана" else "Минусовка: $backName · ${fmt(backFrames)}\n$keyInfo"

    private fun voiceInfoText(): String {
        val v = voiceSong
        return if (v == null) "Голос ещё не записан" else "Голос записан: ${fmt(v.size)}"
    }

    private fun seekRange(label: String, lo: Int, hi: Int, init: Int, unit: String, onCh: (Int) -> Unit): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val t = tv("$label: $init$unit", 14f)
        val sb = SeekBar(this).apply {
            max = hi - lo
            progress = init - lo
            progressTintList = ColorStateList.valueOf(th.accent)
            thumbTintList = ColorStateList.valueOf(th.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    t.text = "$label: ${p + lo}$unit"
                    onCh(p + lo)
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        box.addView(t)
        box.addView(sb)
        return box
    }

    private fun tabSong(): View {
        val col = column()

        val c1 = card()
        c1.addView(tv("1. Минусовка", 20f, true))
        c1.addView(tv("Загрузите песню без слов (mp3, m4a, wav, ogg…). Тональность определится сама.", 14f, false, cDim), lpm(m = 4))
        c1.addView(btn("📂 Выбрать минусовку", true, 16f) { pickBacking() }, lpm(m = 6))
        songInfoTv = tv(backInfoText(), 14f, false, cDim)
        c1.addView(songInfoTv, lpm(m = 4))
        val r1 = LinearLayout(this)
        r1.addView(btn("▶ Слушать минусовку", false) {
            val b = back
            if (b == null) status("Сначала выберите минусовку") else playStream(b, true)
        }, lpm(0, m = 4, weight = 1f))
        r1.addView(btn("⏹ Стоп", false) { stopAll() }, lpm(0, m = 4, weight = 1f))
        c1.addView(r1)
        col.addView(c1, lpm())

        val c2 = card()
        c2.addView(tv("2. Пение под минусовку", 20f, true))
        c2.addView(
            tv("Наденьте наушники, иначе музыка попадёт в микрофон. Нажмите кнопку: заиграет минусовка, а ваш голос запишется.", 14f, false, cDim),
            lpm(m = 4)
        )
        songTimeTv = tv("${fmt(songPosFrames)} / ${fmt(backFrames)}", 34f, true, th.accent).apply { gravity = Gravity.CENTER }
        c2.addView(songTimeTv, lpm(m = 8))
        songLevel = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = ColorStateList.valueOf(th.accent)
        }
        c2.addView(songLevel, lpm(m = 4))
        singBtn = btn(if (singing) "⏹ Закончить пение" else "🎤 Петь под минусовку", true, 17f) { toggleSing() }
        c2.addView(singBtn, lpm(m = 6))
        voiceInfoTv = tv(voiceInfoText(), 14f, false, cDim)
        c2.addView(voiceInfoTv, lpm(m = 4))
        c2.addView(btn("▶ Послушать только свой голос", false) {
            val v = voiceSong
            if (v == null) status("Сначала спойте под минусовку") else playStream(v, false)
        }, lpm(m = 4))
        col.addView(c2, lpm())

        val c3 = card()
        c3.addView(tv("3. Настройка и сборка", 20f, true))
        c3.addView(tv("Тональность и лад (по минусовке выбраны автоматически, можно поменять)", 14f, true, th.accent), lpm(m = 4))
        c3.addView(chips(notes, atKey) { atKey = it })
        c3.addView(chips(Dsp.SCALE_NAMES, atScale) { atScale = it })
        c3.addView(seek("Сила коррекции нот", atStrength) { atStrength = it }, lpm(m = 4))
        c3.addView(seek("Скорость коррекции", atSpeed) { atSpeed = it }, lpm(m = 4))
        c3.addView(seek("Чёткость дикции", atDiction) { atDiction = it }, lpm(m = 4))
        c3.addView(seek("Реверберация (зал)", atReverb) { atReverb = it }, lpm(m = 4))
        c3.addView(seek("Хор / двойник голоса", atChorus) { atChorus = it }, lpm(m = 4))
        c3.addView(seek("Громкость голоса", volVoice) { volVoice = it }, lpm(m = 4))
        c3.addView(seek("Громкость минусовки", volBack) { volBack = it }, lpm(m = 4))
        c3.addView(seekRange("Тайминг голоса", -200, 600, syncMs, " мс") { syncMs = it }, lpm(m = 4))
        c3.addView(
            tv("Если голос в песне опережает музыку или отстаёт — сдвиньте тайминг и соберите песню заново: это быстро, голос повторно не обрабатывается.", 13f, false, cDim),
            lpm(m = 4)
        )
        c3.addView(btn("✨ Собрать песню", true, 17f) { buildSong() }, lpm(m = 6))
        val r3 = LinearLayout(this)
        r3.addView(btn("▶ Слушать песню", false) {
            val m = songMix
            if (m == null) status("Сначала нажмите «Собрать песню»") else playStream(m, true)
        }, lpm(0, m = 4, weight = 1f))
        r3.addView(btn("⏹ Стоп", false) { stopAll() }, lpm(0, m = 4, weight = 1f))
        c3.addView(r3)
        col.addView(c3, lpm())

        val c4 = card()
        c4.addView(tv("4. Готовая песня в MP3", 20f, true))
        c4.addView(btn("💾 Сохранить MP3 в «Музыку»", true, 15f) { saveMp3() }, lpm(m = 6))
        c4.addView(tv("Отправить:", 14f, true, th.accent), lpm(m = 4))
        val s1 = LinearLayout(this)
        s1.addView(btn("WhatsApp", true, 14f) { shareSong("com.whatsapp") }, lpm(0, m = 4, weight = 1f))
        s1.addView(btn("Telegram", true, 14f) { shareSong("org.telegram.messenger") }, lpm(0, m = 4, weight = 1f))
        val s2 = LinearLayout(this)
        s2.addView(btn("Instagram", true, 14f) { shareSong("com.instagram.android") }, lpm(0, m = 4, weight = 1f))
        s2.addView(btn("Другие…", false, 14f) { shareSong(null) }, lpm(0, m = 4, weight = 1f))
        c4.addView(s1)
        c4.addView(s2)
        col.addView(c4, lpm())
        return col
    }

    private fun updateSongUi() {
        singBtn?.text = if (singing) "⏹ Закончить пение" else "🎤 Петь под минусовку"
        songTimeTv?.text = "${fmt(songPosFrames)} / ${fmt(backFrames)}"
        voiceInfoTv?.text = voiceInfoText()
        songInfoTv?.text = backInfoText()
    }

    private fun stopAll() {
        singing = false
        stopPlay()
    }

    private fun <T> runBg(msg: String, work: () -> T, done: (T) -> Unit) {
        status(msg)
        busy = true
        Thread {
            try {
                val r = work()
                runOnUiThread {
                    busy = false
                    done(r)
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    busy = false
                    status("Ошибка: ${e.message ?: e.javaClass.simpleName}")
                }
            }
        }.start()
    }

    /** Воспроизведение потоком — подходит для длинных песен. */
    private fun playStream(d: ShortArray, stereo: Boolean) {
        if (d.isEmpty()) {
            status("Нет звука для воспроизведения")
            return
        }
        if (singing) {
            status("Сначала закончите пение")
            return
        }
        stopPlay()
        val my = playId
        try {
            val mask = if (stereo) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
            val min = AudioTrack.getMinBufferSize(sr, mask, AudioFormat.ENCODING_PCM_16BIT)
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
                        .setChannelMask(mask)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(min, 32768))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track = t
            t.play()
            status("▶ Воспроизведение…")
            Thread {
                var pos = 0
                try {
                    while (pos < d.size && playId == my) {
                        val n = minOf(8192, d.size - pos)
                        val w = t.write(d, pos, n)
                        if (w < 0) break
                        pos += w
                    }
                    if (playId == my) t.stop()
                } catch (e: Throwable) {
                }
            }.start()
        } catch (e: Exception) {
            status("Ошибка воспроизведения: ${e.message}")
        }
    }

    private fun pickBacking() {
        if (singing) {
            status("Сначала закончите пение")
            return
        }
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        try {
            startActivityForResult(i, 10)
        } catch (e: Exception) {
            status("Не найден менеджер файлов")
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 10 && resultCode == RESULT_OK) {
            val u = data?.data ?: return
            loadBacking(u)
        }
    }

    private fun queryName(uri: Uri): String {
        var n = ""
        try {
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) n = c.getString(i) ?: ""
            }
        } catch (e: Exception) {
        }
        if (n.isEmpty()) n = uri.lastPathSegment ?: "минусовка"
        return n.substringBeforeLast('.')
    }

    private fun loadBacking(uri: Uri) {
        if (busy) {
            status("Подождите, идёт обработка…")
            return
        }
        stopAll()
        busy = true
        val name = queryName(uri)
        status("Загружаю минусовку…")
        Thread {
            try {
                val d = AudioDecode.decode(this, uri, 8 * 60) { p -> runOnUiThread { status("Загружаю минусовку… $p%") } }
                runOnUiThread { status("Определяю тональность…") }
                val k = SongDsp.detectKey(d.pcm)
                runOnUiThread {
                    back = d.pcm
                    backFrames = d.frames
                    backName = name
                    atKey = k[0]
                    atScale = if (k[1] == 1) 2 else 1
                    keyInfo = "Тональность: ${notes[k[0]]} ${if (k[1] == 1) "минор" else "мажор"} (определена автоматически)"
                    voiceSong = null
                    vocalProc = null
                    vocalProcKey = ""
                    songMix = null
                    mp3File = null
                    mp3Ver = -1
                    songPosFrames = 0
                    busy = false
                    status("Минусовка загружена. Теперь можно петь!")
                    if (tab == 3) showTab(3)
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    busy = false
                    status("Не удалось загрузить файл: ${e.message ?: e.javaClass.simpleName}")
                }
            }
        }.start()
    }

    private fun toggleSing() {
        if (singing) {
            singing = false
            return
        }
        if (back == null) {
            status("Сначала выберите минусовку")
            return
        }
        if (busy) {
            status("Подождите, идёт обработка…")
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2)
            return
        }
        startSinging()
    }

    private fun startSinging() {
        val b = back ?: return
        val minRec = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minRec, 16384)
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
        val minTrk = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val trk = try {
            val tb = AudioTrack.Builder()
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
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minTrk, 8192))
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= 26) tb.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            tb.build()
        } catch (e: Exception) {
            rec.release()
            status("Не удалось запустить воспроизведение")
            return
        }
        stopPlay()
        singing = true
        songPosFrames = 0
        voiceSong = null
        updateSongUi()
        status("Поём! Музыка играет, голос записывается…")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ui.post(tickSong)
        val total = b.size
        val backF = b.size / 2
        val voice = ShortArray(backF + sr * 2)
        Thread {
            var rn = 0
            val writer = Thread {
                var pos = 0
                try {
                    while (singing && pos < total) {
                        val n = minOf(4096, total - pos)
                        val w = trk.write(b, pos, n)
                        if (w < 0) break
                        pos += w
                        songPosFrames = pos / 2
                    }
                } catch (e: Throwable) {
                }
            }
            try {
                rec.startRecording()
                trk.play()
                writer.start()
                val buf = ShortArray(2048)
                while (singing) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n < 0) break
                    if (n == 0) continue
                    val c = minOf(n, voice.size - rn)
                    System.arraycopy(buf, 0, voice, rn, c)
                    rn += c
                    var pk = 0
                    for (k in 0 until n) {
                        val a = kotlin.math.abs(buf[k].toInt())
                        if (a > pk) pk = a
                    }
                    val lvl = minOf(100, pk * 140 / 32768)
                    runOnUiThread { songLevel?.progress = lvl }
                    if (rn >= backF + sr || rn >= voice.size) singing = false
                }
            } catch (e: Throwable) {
            }
            singing = false
            try { rec.stop() } catch (e: Exception) { }
            rec.release()
            try { trk.pause() } catch (e: Exception) { }
            try { trk.flush() } catch (e: Exception) { }
            try { writer.join(1500) } catch (e: Exception) { }
            trk.release()
            val got = voice.copyOf(rn)
            runOnUiThread { onSingEnd(got) }
        }.start()
    }

    private fun onSingEnd(v: ShortArray) {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        voiceSong = if (v.size > sr) v else null
        vocalProc = null
        vocalProcKey = ""
        songMix = null
        mp3File = null
        mp3Ver = -1
        songLevel?.progress = 0
        updateSongUi()
        status(if (voiceSong != null) "Пение записано: ${fmt(v.size)}. Нажмите «Собрать песню»" else "Запись слишком короткая, попробуйте ещё раз")
    }

    private fun buildSong() {
        val b = back
        val v = voiceSong
        if (b == null) {
            status("Сначала выберите минусовку")
            return
        }
        if (v == null) {
            status("Сначала спойте под минусовку")
            return
        }
        if (singing) {
            status("Сначала закончите пение")
            return
        }
        if (busy) {
            status("Подождите, идёт обработка…")
            return
        }
        stopPlay()
        val key = atKey
        val scale = atScale
        val st = atStrength / 100f
        val sp = atSpeed / 100f
        val rv = atReverb / 100f
        val ch = atChorus / 100f
        val dic = atDiction / 100f
        val gv = volVoice / 100f
        val gb = volBack / 100f
        val off = (syncMs.toLong() * sr / 1000).toInt()
        val pk = "$key|$scale|$st|$sp|$rv|$ch|$dic"
        val cached = if (pk == vocalProcKey) vocalProc else null
        runBg("Обрабатываю голос и собираю песню…", {
            val vp = cached ?: SongDsp.vocal(v, key, scale, st, sp, rv, ch, dic)
            Pair(vp, SongDsp.mix(b, vp, off, gv, gb))
        }) { r ->
            vocalProc = r.first
            vocalProcKey = pk
            songMix = r.second
            songVer++
            status("Песня собрана! Слушайте, сохраняйте и отправляйте")
            playStream(r.second, true)
        }
    }

    private fun songFileName(): String {
        val base = backName.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().take(40)
        return if (base.isEmpty()) "Rin-golos-song" else "Rin-golos - $base"
    }

    /** Готовит MP3 (кодирует, если песня изменилась) и отдаёт файл. */
    private fun ensureMp3(done: (File) -> Unit) {
        val mix = songMix
        if (mix == null) {
            status("Сначала нажмите «Собрать песню»")
            return
        }
        val old = mp3File
        if (old != null && mp3Ver == songVer && old.exists()) {
            done(old)
            return
        }
        if (busy) {
            status("Подождите, идёт обработка…")
            return
        }
        busy = true
        stopPlay()
        val dir = File(cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, songFileName() + ".mp3")
        val ver = songVer
        status("Кодирую MP3… 0%")
        Mp3Enc.encode(this, mix, sr, 192, out, { p -> status("Кодирую MP3… $p%") }) { err ->
            busy = false
            if (err != null) {
                status("Не удалось создать MP3: ${err.message ?: err.javaClass.simpleName}")
            } else {
                mp3File = out
                mp3Ver = ver
                status("MP3 готов: ${out.name}")
                done(out)
            }
        }
    }

    private fun shareSong(pkg: String?) {
        ensureMp3 { f -> send(f, "audio/mpeg", pkg) }
    }

    private fun saveMp3() {
        if (Build.VERSION.SDK_INT < 29 &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 3)
            return
        }
        ensureMp3 { f ->
            Thread {
                try {
                    val where = saveToMusic(f)
                    runOnUiThread { status("Сохранено: $where") }
                } catch (e: Throwable) {
                    runOnUiThread { status("Не удалось сохранить: ${e.message ?: e.javaClass.simpleName}") }
                }
            }.start()
        }
    }

    private fun saveToMusic(f: File): String {
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
                put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Music/Rin-golos")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cv)
                ?: throw Exception("нет доступа к хранилищу")
            contentResolver.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, done, null, null)
            return "Музыка/Rin-golos/${f.name}"
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Rin-golos")
        dir.mkdirs()
        val o = File(dir, f.name)
        f.copyTo(o, true)
        MediaScannerConnection.scanFile(this, arrayOf(o.path), arrayOf("audio/mpeg"), null)
        return "Music/Rin-golos/${f.name}"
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
