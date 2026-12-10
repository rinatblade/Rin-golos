package com.rin.golos

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.random.Random

class AppTheme(val name: String, val top: Int, val bottom: Int, val accent: Int, val pattern: Int)

object Themes {
    // Узоры: 0 карбон, 1 диагональ, 2 сетка, 3 точки, 4 шлифовка, 5 зерно, 6 плетение
    val LIST: List<AppTheme> = listOf(
        AppTheme("Графит", 0xFF1B1D21.toInt(), 0xFF0E0F11.toInt(), 0xFFE0A526.toInt(), 0),
        AppTheme("Чёрная сталь", 0xFF23272E.toInt(), 0xFF0B0C0E.toInt(), 0xFF4FC3F7.toInt(), 4),
        AppTheme("Уголь", 0xFF16171A.toInt(), 0xFF050505.toInt(), 0xFFFF5252.toInt(), 5),
        AppTheme("Ночной синий", 0xFF101A2B.toInt(), 0xFF05080F.toInt(), 0xFF5C9DFF.toInt(), 2),
        AppTheme("Тёмный изумруд", 0xFF0F2620.toInt(), 0xFF040C0A.toInt(), 0xFF2EE6A6.toInt(), 1),
        AppTheme("Бордо", 0xFF2A1117.toInt(), 0xFF0C0407.toInt(), 0xFFFF6B81.toInt(), 6),
        AppTheme("Тёмный фиолет", 0xFF1E1530.toInt(), 0xFF08050E.toInt(), 0xFFB388FF.toInt(), 3),
        AppTheme("Хаки", 0xFF23261A.toInt(), 0xFF0A0B06.toInt(), 0xFFC6D86B.toInt(), 0),
        AppTheme("Бронза", 0xFF2B2116.toInt(), 0xFF0D0A06.toInt(), 0xFFD9A066.toInt(), 4),
        AppTheme("Медь", 0xFF2D1B14.toInt(), 0xFF0E0705.toInt(), 0xFFFF8A50.toInt(), 5),
        AppTheme("Титан", 0xFF2A2D32.toInt(), 0xFF101114.toInt(), 0xFF9FB4C7.toInt(), 6),
        AppTheme("Антрацит", 0xFF1F2226.toInt(), 0xFF08090A.toInt(), 0xFF7CFC9A.toInt(), 2),
        AppTheme("Морская бездна", 0xFF0B2230.toInt(), 0xFF020A10.toInt(), 0xFF26C6DA.toInt(), 1),
        AppTheme("Тёмный рубин", 0xFF2E0F14.toInt(), 0xFF0A0305.toInt(), 0xFFFF3D5A.toInt(), 0),
        AppTheme("Космос", 0xFF14122B.toInt(), 0xFF05040D.toInt(), 0xFF7E8BFF.toInt(), 3),
        AppTheme("Мокко", 0xFF2A2018.toInt(), 0xFF0B0806.toInt(), 0xFFE6B88A.toInt(), 6),
        AppTheme("Хвоя", 0xFF14261A.toInt(), 0xFF040A06.toInt(), 0xFF66BB6A.toInt(), 5),
        AppTheme("Обсидиан", 0xFF101014.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 4),
        AppTheme("Ржавчина", 0xFF2E1A12.toInt(), 0xFF0D0604.toInt(), 0xFFFF7043.toInt(), 1),
        AppTheme("Индиго", 0xFF181B3A.toInt(), 0xFF06071A.toInt(), 0xFF8C9EFF.toInt(), 2)
    )

    val FONTS: List<String> = listOf(
        "Pacifico", "Lobster", "Comfortaa", "Марк Скрипт", "Caveat",
        "Russo One", "Oswald", "Playfair Display", "Bad Script", "Pangolin",
        "Philosopher", "Rubik Mono One", "Underdog", "Jura", "Press Start 2P",
        "Seymour One", "Yeseva One", "Marmelad", "Fira Sans Condensed", "Amatic SC"
    )
}

/** Фон: вертикальный градиент + фактурный узор (плитка 128x128). */
class PatternDrawable(private val top: Int, private val bottom: Int, pattern: Int) : Drawable() {
    private val gradPaint = Paint()
    private val tilePaint = Paint()

    init {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (pattern) {
            0 -> {
                var y = 0
                while (y < s) {
                    var x = 0
                    while (x < s) {
                        if (((x / 8) + (y / 8)) % 2 == 0) {
                            p.color = 0x16FFFFFF
                            c.drawRect(x.toFloat(), y.toFloat(), (x + 4).toFloat(), (y + 4).toFloat(), p)
                            p.color = 0x28000000
                            c.drawRect((x + 4).toFloat(), (y + 4).toFloat(), (x + 8).toFloat(), (y + 8).toFloat(), p)
                        }
                        x += 8
                    }
                    y += 8
                }
            }
            1 -> {
                p.strokeWidth = 2f
                p.color = 0x14FFFFFF
                var k = -s
                while (k <= s) {
                    c.drawLine(k.toFloat(), 0f, (k + s).toFloat(), s.toFloat(), p)
                    k += 16
                }
            }
            2 -> {
                p.strokeWidth = 1f
                p.color = 0x16FFFFFF
                var k = 0
                while (k < s) {
                    c.drawLine(k.toFloat(), 0f, k.toFloat(), s.toFloat(), p)
                    c.drawLine(0f, k.toFloat(), s.toFloat(), k.toFloat(), p)
                    k += 16
                }
            }
            3 -> {
                p.color = 0x1CFFFFFF
                var y = 8
                while (y < s) {
                    var x = 8
                    while (x < s) {
                        c.drawCircle(x.toFloat(), y.toFloat(), 1.6f, p)
                        x += 16
                    }
                    y += 16
                }
            }
            4 -> {
                val r = Random(7)
                p.strokeWidth = 1f
                repeat(220) {
                    val y = r.nextInt(s).toFloat()
                    val a = 6 + r.nextInt(26)
                    p.color = if (r.nextBoolean()) (a shl 24) or 0xFFFFFF else (a shl 24)
                    c.drawLine(0f, y, s.toFloat(), y, p)
                }
            }
            5 -> {
                val r = Random(11)
                for (y in 0 until s) for (x in 0 until s) {
                    val a = r.nextInt(26)
                    bmp.setPixel(x, y, if (r.nextBoolean()) (a shl 24) or 0xFFFFFF else (a shl 24))
                }
            }
            else -> {
                p.strokeWidth = 2f
                p.color = 0x12FFFFFF
                var k = -s
                while (k <= s) {
                    c.drawLine(k.toFloat(), 0f, (k + s).toFloat(), s.toFloat(), p)
                    c.drawLine((k + s).toFloat(), 0f, k.toFloat(), s.toFloat(), p)
                    k += 16
                }
            }
        }
        tilePaint.shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    override fun onBoundsChange(bounds: Rect) {
        gradPaint.shader = LinearGradient(0f, 0f, 0f, bounds.height().toFloat(), top, bottom, Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        canvas.drawRect(bounds, gradPaint)
        canvas.drawRect(bounds, tilePaint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
