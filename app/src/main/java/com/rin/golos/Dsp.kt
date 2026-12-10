package com.rin.golos

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/** Параметры одного шаблона модуляции голоса. */
class Preset(
    val name: String,
    val cat: Int,
    val semis: Float = 0f,
    val ringHz: Float = 0f,
    val ringMix: Float = 0f,
    val vibMs: Float = 0f,
    val vibHz: Float = 5f,
    val drive: Float = 0f,
    val bits: Int = 0,
    val down: Int = 1,
    val chorus: Float = 0f,
    val flange: Float = 0f,
    val echoMs: Int = 0,
    val echoFb: Float = 0f,
    val echoMix: Float = 0f,
    val reverb: Float = 0f,
    val lp: Float = 0f,
    val hp: Float = 0f,
    val noise: Float = 0f,
    val trem: Float = 0f,
    val tremHz: Float = 5f
)

object Dsp {
    const val SR = 44100
    private val TWO_PI = (2.0 * PI).toFloat()

    val SCALE_NAMES = listOf("Хроматика", "Мажор", "Минор", "Пентатоника мажор", "Пентатоника минор")
    private val SCALES = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11),
        intArrayOf(0, 2, 4, 5, 7, 9, 11),
        intArrayOf(0, 2, 3, 5, 7, 8, 10),
        intArrayOf(0, 2, 4, 7, 9),
        intArrayOf(0, 3, 5, 7, 10)
    )

    fun toFloat(s: ShortArray): FloatArray = FloatArray(s.size) { s[it] / 32768f }

    fun toShort(f: FloatArray): ShortArray {
        var peak = 0f
        for (v in f) {
            val a = abs(v)
            if (a > peak) peak = a
        }
        val g = if (peak > 0.0001f) 0.92f / peak else 1f
        return ShortArray(f.size) { (f[it] * g * 32767f).coerceIn(-32768f, 32767f).toInt().toShort() }
    }

    private fun tap(x: FloatArray, pos: Float): Float {
        if (pos < 0f) return 0f
        val i = pos.toInt()
        if (i >= x.size - 1) return if (i < x.size) x[i] else 0f
        val f = pos - i
        return x[i] * (1f - f) + x[i + 1] * f
    }

    // ---------- Определение высоты тона (YIN) ----------

    private const val HOP = 512
    private const val W = 512
    private const val MIN_LAG = 24
    private const val MAX_LAG = 330

    /** Частота основного тона в каждом кадре (0 — тишина/шум). Центр кадра f: f*HOP + W. */
    private fun detectPitch(x: FloatArray): FloatArray {
        val n2 = x.size / 2
        val d = FloatArray(n2) { (x[2 * it] + x[2 * it + 1]) * 0.5f }
        val hopD = HOP / 2
        val frames = if (n2 - W - MAX_LAG > 0) (n2 - W - MAX_LAG) / hopD + 1 else 0
        val out = FloatArray(frames)
        val diff = FloatArray(MAX_LAG + 1)
        val cmnd = FloatArray(MAX_LAG + 1)
        for (f in 0 until frames) {
            val s = f * hopD
            var e = 0f
            for (j in 0 until W) e += d[s + j] * d[s + j]
            if (sqrtF(e / W) < 0.012f) continue
            for (tau in 1..MAX_LAG) {
                var sum = 0f
                for (j in 0 until W) {
                    val dl = d[s + j] - d[s + j + tau]
                    sum += dl * dl
                }
                diff[tau] = sum
            }
            cmnd[0] = 1f
            var run = 0f
            for (tau in 1..MAX_LAG) {
                run += diff[tau]
                cmnd[tau] = if (run > 0f) diff[tau] * tau / run else 1f
            }
            var est = -1
            var t = MIN_LAG
            while (t < MAX_LAG) {
                if (cmnd[t] < 0.15f) {
                    while (t + 1 < MAX_LAG && cmnd[t + 1] < cmnd[t]) t++
                    est = t
                    break
                }
                t++
            }
            if (est < 0) {
                var best = MIN_LAG
                for (k in MIN_LAG until MAX_LAG) if (cmnd[k] < cmnd[best]) best = k
                if (cmnd[best] < 0.3f) est = best
            }
            if (est < 0) continue
            val x0 = cmnd[est - 1]
            val x1 = cmnd[est]
            val x2 = cmnd[est + 1]
            val den = x0 - 2f * x1 + x2
            val shift = if (den != 0f) 0.5f * (x0 - x2) / den else 0f
            val tauF = est + shift.coerceIn(-1f, 1f)
            out[f] = (SR / 2f) / tauF
        }
        return out
    }

    private fun sqrtF(v: Float): Float = kotlin.math.sqrt(v)

    private fun nearestNote(m: Float, root: Int, set: IntArray): Float {
        val base = m.roundToInt()
        var best = base.toFloat()
        var bd = Float.MAX_VALUE
        for (n in base - 6..base + 6) {
            val pc = ((n - root) % 12 + 12) % 12
            if (set.contains(pc)) {
                val dd = abs(n - m)
                if (dd < bd) {
                    bd = dd
                    best = n.toFloat()
                }
            }
        }
        return best
    }

    // ---------- Сдвиг высоты (две линии задержки с кроссфейдом) ----------

    private fun pitchShift(x: FloatArray, ratio: FloatArray?, constRatio: Float): FloatArray {
        val win = 1764
        val winF = win.toFloat()
        val half = winF / 2f
        val out = FloatArray(x.size)
        var d = 0f
        for (n in x.indices) {
            val r = ratio?.get(n) ?: constRatio
            d += 1f - r
            while (d >= winF) d -= winF
            while (d < 0f) d += winF
            var d2 = d + half
            if (d2 >= winF) d2 -= winF
            val g1 = 0.5f * (1f - cos(TWO_PI * d / winF))
            val g2 = 1f - g1
            out[n] = g1 * tap(x, n - d) + g2 * tap(x, n - d2)
        }
        return out
    }

    /** Автотюн: подтягивает каждую ноту к ближайшей ноте выбранного лада. */
    internal fun autotune(x: FloatArray, root: Int, scaleIdx: Int, strength: Float, speed: Float): FloatArray {
        val f0 = detectPitch(x)
        if (f0.isEmpty()) return x
        val set = SCALES[scaleIdx.coerceIn(0, SCALES.size - 1)]
        val alpha = 0.04f + 0.96f * speed * speed
        val sm = FloatArray(f0.size)
        var cur = 0f
        for (f in f0.indices) {
            val desired = if (f0[f] > 0f) {
                val midi = 69f + 12f * log2(f0[f] / 440f)
                strength * (nearestNote(midi, root, set) - midi)
            } else 0f
            cur += alpha * (desired - cur)
            sm[f] = cur
        }
        val k = ln(2f) / 12f
        val ratio = FloatArray(x.size)
        val last = (sm.size - 1).toFloat()
        for (n in x.indices) {
            val p = ((n - W) / HOP.toFloat()).coerceIn(0f, last)
            val i = p.toInt()
            val fr = p - i
            val s = if (i >= sm.size - 1) sm[sm.size - 1] else sm[i] * (1f - fr) + sm[i + 1] * fr
            ratio[n] = exp(s * k)
        }
        return pitchShift(x, ratio, 1f)
    }

    // ---------- Эффекты ----------

    internal fun biquad(x: FloatArray, hp: Boolean, freq: Float): FloatArray {
        val w0 = 2.0 * PI * freq / SR
        val c = kotlin.math.cos(w0)
        val alpha = kotlin.math.sin(w0) / (2.0 * 0.707)
        val b0: Double
        val b1: Double
        val b2: Double
        if (hp) {
            b0 = (1 + c) / 2; b1 = -(1 + c); b2 = (1 + c) / 2
        } else {
            b0 = (1 - c) / 2; b1 = 1 - c; b2 = (1 - c) / 2
        }
        val a0 = 1 + alpha
        val a1 = -2 * c
        val a2 = 1 - alpha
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

    internal fun compress(x: FloatArray, thr: Float, ratio: Float): FloatArray {
        val att = exp(-1f / (0.005f * SR))
        val rel = exp(-1f / (0.12f * SR))
        var env = 0f
        val out = FloatArray(x.size)
        for (i in x.indices) {
            val a = abs(x[i])
            env = if (a > env) att * env + (1f - att) * a else rel * env + (1f - rel) * a
            val g = if (env > thr) (thr + (env - thr) / ratio) / env else 1f
            out[i] = x[i] * g
        }
        return out
    }

    private fun vibrato(x: FloatArray, ms: Float, hz: Float): FloatArray {
        val base = ms * SR / 1000f
        val out = FloatArray(x.size)
        for (n in x.indices) out[n] = tap(x, n - base * (1f + sin(TWO_PI * hz * n / SR)))
        return out
    }

    internal fun chorusFx(x: FloatArray, amt: Float): FloatArray {
        val out = FloatArray(x.size)
        for (n in x.indices) {
            val d1 = SR * 0.018f + SR * 0.004f * sin(TWO_PI * 0.6f * n / SR)
            val d2 = SR * 0.026f + SR * 0.005f * sin(TWO_PI * 0.45f * n / SR + 1.7f)
            out[n] = x[n] + amt * 0.6f * (tap(x, n - d1) + tap(x, n - d2))
        }
        return out
    }

    private fun flangeFx(x: FloatArray, amt: Float): FloatArray {
        val out = FloatArray(x.size)
        for (n in x.indices) {
            val d = SR * 0.001f + SR * 0.0035f * (0.5f + 0.5f * sin(TWO_PI * 0.25f * n / SR))
            out[n] = x[n] + amt * tap(x, n - d)
        }
        return out
    }

    private fun echoFx(x: FloatArray, ms: Int, fb: Float, mix: Float): FloatArray {
        val d = ms * SR / 1000
        val wet = FloatArray(x.size)
        val out = FloatArray(x.size)
        for (i in x.indices) {
            wet[i] = x[i] + (if (i >= d) fb * wet[i - d] else 0f)
            out[i] = x[i] + mix * (wet[i] - x[i])
        }
        return out
    }

    internal fun reverbFx(x: FloatArray, mix: Float): FloatArray {
        val combD = intArrayOf(1557, 1617, 1491, 1422)
        val bufs = Array(4) { FloatArray(combD[it]) }
        val idx = IntArray(4)
        val lpS = FloatArray(4)
        val apD = intArrayOf(556, 441)
        val apB = Array(2) { FloatArray(apD[it]) }
        val apI = IntArray(2)
        val out = FloatArray(x.size)
        for (i in x.indices) {
            val inp = x[i] * 0.1f
            var s = 0f
            for (k in 0 until 4) {
                val b = bufs[k]
                val j = idx[k]
                val o = b[j]
                lpS[k] = o * 0.7f + lpS[k] * 0.3f
                b[j] = inp + lpS[k] * 0.82f
                idx[k] = if (j + 1 >= b.size) 0 else j + 1
                s += o
            }
            var a = s
            for (k in 0 until 2) {
                val b = apB[k]
                val j = apI[k]
                val bo = b[j]
                val y = -a + bo
                b[j] = a + bo * 0.5f
                apI[k] = if (j + 1 >= b.size) 0 else j + 1
                a = y
            }
            out[i] = x[i] * (1f - 0.4f * mix) + a * mix
        }
        return out
    }

    /** Применить шаблон модуляции к записи. */
    fun applyPreset(src: ShortArray, p: Preset): ShortArray {
        var y = toFloat(src)
        val tail = if (p.echoMs > 0 || p.reverb > 0f) SR * 2 else 0
        if (tail > 0) y = y.copyOf(y.size + tail)

        if (p.semis != 0f) y = pitchShift(y, null, exp(p.semis * ln(2f) / 12f))
        if (p.vibMs > 0f) y = vibrato(y, p.vibMs, p.vibHz)
        if (p.ringMix > 0f && p.ringHz > 0f) {
            for (n in y.indices) {
                val m = sin(TWO_PI * p.ringHz * n / SR)
                y[n] = y[n] * (1f - p.ringMix) + y[n] * m * p.ringMix
            }
        }
        if (p.noise > 0f) {
            val rnd = Random(1)
            var env = 0f
            for (n in y.indices) {
                env = max(abs(y[n]), env * 0.9992f)
                y[n] += p.noise * env * (rnd.nextFloat() * 2f - 1f)
            }
        }
        if (p.drive > 0f) {
            val g = 1f + p.drive * 4f
            val nrm = tanh(g)
            for (n in y.indices) y[n] = tanh(y[n] * g) / nrm
        }
        if (p.bits > 0 || p.down > 1) {
            val levels = if (p.bits > 0) (1 shl (p.bits - 1)).toFloat() else 0f
            var hold = 0f
            for (n in y.indices) {
                if (p.down > 1) {
                    if (n % p.down == 0) hold = y[n]
                    y[n] = hold
                }
                if (levels > 0f) y[n] = (y[n] * levels).roundToInt() / levels
            }
        }
        if (p.hp > 0f) y = biquad(y, true, p.hp)
        if (p.lp > 0f) y = biquad(y, false, p.lp)
        if (p.trem > 0f) {
            for (n in y.indices) y[n] *= 1f - p.trem + p.trem * (0.5f + 0.5f * sin(TWO_PI * p.tremHz * n / SR))
        }
        if (p.chorus > 0f) y = chorusFx(y, p.chorus)
        if (p.flange > 0f) y = flangeFx(y, p.flange)
        if (p.echoMs > 0) y = echoFx(y, p.echoMs, p.echoFb, p.echoMix)
        if (p.reverb > 0f) y = reverbFx(y, p.reverb)
        return toShort(y)
    }

    /** Автотюн + «студийная» обработка: компрессор, хор-двойник, реверберация. */
    fun beautify(
        src: ShortArray, root: Int, scaleIdx: Int,
        strength: Float, speed: Float, reverb: Float, chorus: Float
    ): ShortArray {
        var y = toFloat(src)
        if (reverb > 0f) y = y.copyOf(y.size + SR * 2)
        y = autotune(y, root, scaleIdx, strength, speed)
        y = biquad(y, true, 80f)
        y = compress(y, 0.25f, 3f)
        if (chorus > 0f) y = chorusFx(y, chorus)
        if (reverb > 0f) y = reverbFx(y, reverb)
        return toShort(y)
    }
}
