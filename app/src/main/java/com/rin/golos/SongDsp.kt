package com.rin.golos

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Обработка пения под минусовку: тональность, чистый вокал, сведение. */
object SongDsp {

    // ---------- Определение тональности минусовки ----------

    private val MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

    private fun corr(a: DoubleArray, b: DoubleArray): Double {
        var ma = 0.0
        var mb = 0.0
        for (i in 0 until 12) {
            ma += a[i]
            mb += b[i]
        }
        ma /= 12
        mb /= 12
        var num = 0.0
        var da = 0.0
        var db = 0.0
        for (i in 0 until 12) {
            num += (a[i] - ma) * (b[i] - mb)
            da += (a[i] - ma) * (a[i] - ma)
            db += (b[i] - mb) * (b[i] - mb)
        }
        return if (da > 0 && db > 0) num / sqrt(da * db) else 0.0
    }

    /** Возвращает [тоника 0..11 (0 = До), 1 если минор иначе 0]. */
    fun detectKey(st: ShortArray): IntArray {
        val ds = 4
        val rate = Dsp.SR / ds
        val frames = st.size / 2
        val total = frames / ds
        val maxN = 120 * rate
        val startDs = if (total > maxN) (total - maxN) / 2 else 0
        val n = min(total, maxN)
        if (n < 8192) return intArrayOf(0, 0)
        val mono = FloatArray(n)
        for (i in 0 until n) {
            var s = 0f
            val base = (startDs + i) * ds
            for (k in 0 until ds) s += st[2 * (base + k)] + st[2 * (base + k) + 1]
            mono[i] = s / (ds * 2 * 32768f)
        }
        val blk = 8192
        val win = FloatArray(blk) { (0.5 - 0.5 * cos(2.0 * PI * it / blk)).toFloat() }
        val lo = 45
        val hi = 83
        val coef = FloatArray(hi - lo + 1) {
            val f = 440.0 * 2.0.pow((lo + it - 69) / 12.0)
            (2.0 * cos(2.0 * PI * f / rate)).toFloat()
        }
        val chroma = DoubleArray(12)
        val tmp = DoubleArray(12)
        val x = FloatArray(blk)
        var b = 0
        while (b + blk <= n) {
            for (i in 0 until blk) x[i] = mono[b + i] * win[i]
            java.util.Arrays.fill(tmp, 0.0)
            var sum = 0.0
            for (k in coef.indices) {
                val c = coef[k]
                var s1 = 0f
                var s2 = 0f
                for (i in 0 until blk) {
                    val s0 = x[i] + c * s1 - s2
                    s2 = s1
                    s1 = s0
                }
                val p = s1 * s1 + s2 * s2 - c * s1 * s2
                val mag = sqrt(max(0f, p).toDouble())
                tmp[(lo + k) % 12] += mag
                sum += mag
            }
            if (sum > 1e-6) for (i in 0 until 12) chroma[i] += tmp[i] / sum
            b += blk
        }
        var best = -1.0
        var bRoot = 0
        var bMinor = 0
        val rot = DoubleArray(12)
        for (r in 0 until 12) {
            for (i in 0 until 12) rot[i] = chroma[(r + i) % 12]
            val cM = corr(rot, MAJOR)
            val cm = corr(rot, MINOR)
            if (cM > best) {
                best = cM; bRoot = r; bMinor = 0
            }
            if (cm > best) {
                best = cm; bRoot = r; bMinor = 1
            }
        }
        return intArrayOf(bRoot, bMinor)
    }

    // ---------- Вокал ----------

    private fun peaking(x: FloatArray, f: Double, gainDb: Double, q: Double): FloatArray {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f / Dsp.SR
        val cs = cos(w0)
        val al = sin(w0) / (2.0 * q)
        val b0 = 1 + al * a
        val b1 = -2 * cs
        val b2 = 1 - al * a
        val a0 = 1 + al / a
        val a1 = -2 * cs
        val a2 = 1 - al / a
        val y = FloatArray(x.size)
        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        for (i in x.indices) {
            val xi = x[i].toDouble()
            val yi = (b0 * xi + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0
            x2 = x1; x1 = xi; y2 = y1; y1 = yi
            y[i] = yi.toFloat()
        }
        return y
    }

    /** Мягкий шумоподавитель: убирает тихий фон и «просачивание» минусовки между фразами. */
    private fun gate(x: FloatArray): FloatArray {
        val blk = 1024
        val nb = x.size / blk
        if (nb < 8) return x
        val rms = FloatArray(nb)
        for (b in 0 until nb) {
            var s = 0f
            for (i in b * blk until (b + 1) * blk) s += x[i] * x[i]
            rms[b] = sqrt(s / blk)
        }
        val sorted = rms.sortedArray()
        val floor = sorted[(nb * 0.2f).toInt()]
        val thr = max(floor * 2.5f, 0.004f)
        val att = exp(-1f / (0.004f * Dsp.SR))
        val rel = exp(-1f / (0.15f * Dsp.SR))
        var env = 0f
        var g = 1f
        val out = FloatArray(x.size)
        for (i in x.indices) {
            val a = abs(x[i])
            env = if (a > env) att * env + (1f - att) * a else rel * env + (1f - rel) * a
            val target = if (env >= thr) 1f else max(0.12f, (env / thr) * (env / thr))
            g += (target - g) * (if (target > g) 0.01f else 0.0006f)
            out[i] = x[i] * g
        }
        return out
    }

    private fun normalize(x: FloatArray, peak: Float): FloatArray {
        var p = 0f
        for (v in x) {
            val a = abs(v)
            if (a > p) p = a
        }
        if (p < 1e-5f) return x
        val g = peak / p
        for (i in x.indices) x[i] *= g
        return x
    }

    /**
     * Обработка записанного пения: чистка, подтяжка по нотам, чёткая дикция
     * (подъём «присутствия» и разборчивости согласных), компрессия, хор и реверберация.
     */
    fun vocal(
        src: ShortArray, root: Int, scaleIdx: Int,
        strength: Float, speed: Float, reverb: Float, chorus: Float, diction: Float
    ): FloatArray {
        var y = Dsp.toFloat(src)
        if (reverb > 0f) y = y.copyOf(y.size + Dsp.SR * 2)
        y = Dsp.biquad(y, true, 90f)
        y = gate(y)
        y = normalize(y, 0.7f)
        y = Dsp.autotune(y, root, scaleIdx, strength, speed)
        val d = diction.toDouble()
        if (d > 0.0) {
            y = peaking(y, 220.0, -2.5 * d, 1.0)
            y = peaking(y, 3200.0, 5.5 * d, 0.9)
            y = peaking(y, 7500.0, 3.0 * d, 0.8)
        }
        y = Dsp.compress(y, 0.22f, 3.5f)
        y = normalize(y, 0.9f)
        if (chorus > 0f) y = Dsp.chorusFx(y, chorus)
        if (reverb > 0f) y = Dsp.reverbFx(y, reverb)
        return y
    }

    // ---------- Сведение ----------

    /**
     * Накладывает вокал на минусовку. Отсчёт вокала v попадает в позицию песни v - offset
     * (offset — задержка записи в отсчётах: чем он больше, тем раньше ложится голос).
     */
    fun mix(back: ShortArray, voc: FloatArray, offset: Int, gv: Float, gb: Float): ShortArray {
        val bf = back.size / 2
        val frames = max(max(bf, voc.size - offset), 1)
        var peak = 0f
        for (p in 0 until frames) {
            val vi = p + offset
            val v = if (vi >= 0 && vi < voc.size) voc[vi] * gv else 0f
            val l = (if (p < bf) back[2 * p] / 32768f * gb else 0f) + v
            val r = (if (p < bf) back[2 * p + 1] / 32768f * gb else 0f) + v
            val a = max(abs(l), abs(r))
            if (a > peak) peak = a
        }
        val k = if (peak > 0.97f) 0.97f / peak else 1f
        val out = ShortArray(frames * 2)
        for (p in 0 until frames) {
            val vi = p + offset
            val v = if (vi >= 0 && vi < voc.size) voc[vi] * gv else 0f
            val l = (if (p < bf) back[2 * p] / 32768f * gb else 0f) + v
            val r = (if (p < bf) back[2 * p + 1] / 32768f * gb else 0f) + v
            out[2 * p] = (l * k * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            out[2 * p + 1] = (r * k * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }
}
