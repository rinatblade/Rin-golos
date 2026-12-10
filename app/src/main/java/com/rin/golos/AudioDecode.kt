package com.rin.golos

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/** Стерео 44100 Гц, интерливинг L,R,L,R… */
class Decoded(val pcm: ShortArray, val frames: Int)

object AudioDecode {

    fun decode(ctx: Context, uri: Uri, maxSeconds: Int, progress: (Int) -> Unit): Decoded {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, uri, null)
        var track = -1
        var fmt: MediaFormat? = null
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            val m = f.getString(MediaFormat.KEY_MIME) ?: ""
            if (m.startsWith("audio/")) {
                track = i
                fmt = f
                break
            }
        }
        if (track < 0 || fmt == null) {
            ex.release()
            throw Exception("В файле нет звуковой дорожки")
        }
        ex.selectTrack(track)
        val mime = fmt.getString(MediaFormat.KEY_MIME)!!
        var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val durUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else 0L

        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(fmt, null, null, 0)
        codec.start()

        val estimate = if (durUs > 0) (durUs / 1_000_000.0 * rate * ch).toLong() + rate * ch else 1L shl 22
        val maxSamples = maxSeconds.toLong() * rate * ch
        var buf = ShortArray(min(max(estimate, 1L shl 20), maxSamples + 65536).toInt())
        var n = 0

        val info = MediaCodec.BufferInfo()
        var inDone = false
        var outDone = false
        var lastPct = -1
        try {
            while (!outDone) {
                if (!inDone) {
                    val ii = codec.dequeueInputBuffer(10000)
                    if (ii >= 0) {
                        val ib = codec.getInputBuffer(ii)!!
                        val sz = ex.readSampleData(ib, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            codec.queueInputBuffer(ii, 0, sz, ex.sampleTime, 0)
                            if (durUs > 0) {
                                val pct = (ex.sampleTime * 100 / durUs).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    progress(pct)
                                }
                            }
                            ex.advance()
                        }
                    }
                }
                val oi = codec.dequeueOutputBuffer(info, 10000)
                if (oi >= 0) {
                    if (info.size > 0) {
                        val ob = codec.getOutputBuffer(oi)!!
                        ob.position(info.offset)
                        ob.limit(info.offset + info.size)
                        val cnt = info.size / 2
                        if (n + cnt > buf.size) {
                            buf = buf.copyOf(max(buf.size * 2, n + cnt))
                        }
                        ob.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(buf, n, cnt)
                        n += cnt
                    }
                    codec.releaseOutputBuffer(oi, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true
                    if (n >= maxSamples) outDone = true
                } else if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = codec.outputFormat
                    rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                }
            }
        } finally {
            try { codec.stop() } catch (e: Exception) { }
            codec.release()
            ex.release()
        }
        if (ch < 1) ch = 1
        val frames = n / ch
        if (frames < rate / 2) throw Exception("Файл слишком короткий или не удалось его прочитать")

        val outFrames = if (rate == Dsp.SR) frames else (frames.toLong() * Dsp.SR / rate).toInt()
        val out = ShortArray(outFrames * 2)
        val rc = if (ch > 1) 1 else 0
        if (rate == Dsp.SR) {
            for (i in 0 until outFrames) {
                out[2 * i] = buf[i * ch]
                out[2 * i + 1] = buf[i * ch + rc]
            }
        } else {
            val step = rate.toDouble() / Dsp.SR
            for (i in 0 until outFrames) {
                val pos = i * step
                val i0 = pos.toInt()
                val i1 = min(i0 + 1, frames - 1)
                val fr = (pos - i0).toFloat()
                val l0 = buf[i0 * ch].toInt()
                val l1 = buf[i1 * ch].toInt()
                val r0 = buf[i0 * ch + rc].toInt()
                val r1 = buf[i1 * ch + rc].toInt()
                out[2 * i] = (l0 + (l1 - l0) * fr).toInt().toShort()
                out[2 * i + 1] = (r0 + (r1 - r0) * fr).toInt().toShort()
            }
        }
        return Decoded(out, outFrames)
    }
}
