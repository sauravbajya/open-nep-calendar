package np.bajra.patro.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import java.util.Random
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import np.bajra.patro.R

/** The drawn decorations of the looks. */
object Art {
    abstract class Simple : Drawable() {
        protected val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(f: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    /** A box whose corners miss one "pixel". */
    class PixelBox(private val fill: Int, private val edge: Int, private val e: Int) : Simple() {
        override fun draw(c: Canvas) {
            val b = bounds
            val l = b.left.toFloat(); val t = b.top.toFloat(); val r = b.right.toFloat(); val o = b.bottom.toFloat()
            p.color = edge
            c.drawRect(l + e, t, r - e, o, p); c.drawRect(l, t + e, r, o - e, p)
            p.color = fill
            c.drawRect(l + e, t + e, r - e, o - e, p)
        }
    }

    /** A terminal pane: a frame with a label sitting in its top edge. The view needs 12dp of space above the line. */
    class Pane(ctx: Context, private val left: String, private val right: String?, private val lineColor: Int, private val leftColor: Int) : Simple() {
        private val dp = ctx.resources.displayMetrics.density
        private val rightColor = Ui.color(R.attr.ring)
        init { p.textSize = Ui.skin.size(14f); p.typeface = Ui.skin.bold }
        override fun draw(c: Canvas) {
            val y = 12 * dp
            val l = bounds.left + dp; val r = bounds.right - dp; val b = bounds.bottom - dp
            val x0 = l + 14 * dp; val w0 = p.measureText(left)
            val w1 = if (right == null) 0f else p.measureText(right); val x1 = r - 14 * dp - w1
            p.color = lineColor; p.strokeWidth = 2 * dp
            if (left.isEmpty()) c.drawLine(l, y, r, y, p) else {
            c.drawLine(l, y, x0 - 7 * dp, y, p)
            if (right == null) c.drawLine(x0 + w0 + 7 * dp, y, r, y, p)
            else { c.drawLine(x0 + w0 + 7 * dp, y, x1 - 7 * dp, y, p); c.drawLine(x1 + w1 + 7 * dp, y, r, y, p) }
            }
            c.drawLine(l, y - dp, l, b + dp, p); c.drawLine(r, y - dp, r, b + dp, p); c.drawLine(l, b, r, b, p)
            val base = y - (p.ascent() + p.descent()) / 2
            p.color = leftColor; c.drawText(left, x0, base, p)
            if (right != null) { p.color = rightColor; c.drawText(right, x1, base, p) }
        }
    }

    /** A cat looking over the edge of the card below it. */
    class Cat(ctx: Context) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val body = Path().apply {
            moveTo(6f, 36f); lineTo(6f, 9f); quadTo(6f, 1f, 13f, 6f); lineTo(28f, 18f); quadTo(46f, 12f, 64f, 18f)
            lineTo(79f, 6f); quadTo(86f, 1f, 86f, 9f); lineTo(86f, 36f); close()
        }
        private val ears = Path().apply {
            moveTo(13f, 21f); lineTo(13f, 13f); lineTo(21f, 19f); close(); moveTo(79f, 21f); lineTo(79f, 13f); lineTo(71f, 19f); close()
        }
        override fun onDraw(c: Canvas) {
            val s = width / 92f
            c.scale(s, s)
            p.color = Ui.color(R.attr.accent); c.drawPath(body, p)
            p.color = if (Ui.skin.dark) 0xFFF5C2E7.toInt() else -1; c.drawPath(ears, p)
            p.color = Ui.color(R.attr.onAccent)
            c.drawOval(28.6f, 24.4f, 35.4f, 33.6f, p); c.drawOval(56.6f, 24.4f, 63.4f, 33.6f, p)
        }
    }

    /** The day number on a scalloped badge. */
    class Cookie(ctx: Context, private val text: String) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Ui.skin.bold }
        private var shape: Path? = null
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { shape = CellArt.scallop(9, min(w, h) / 2f, 0.055f) }
        override fun onDraw(c: Canvas) {
            c.translate(width / 2f, height / 2f)
            p.color = Ui.color(R.attr.today); c.drawPath(shape ?: return, p)
            p.color = Ui.color(R.attr.onToday); p.textSize = height * 0.46f
            c.drawText(text, 0f, p.textSize * 0.32f, p)
        }
    }

    /** The moon at a tithi. Without a disc colour the dark side is only outlined. */
    class Moon(ctx: Context, private val tithi: Int, private val lit: Int, private val disc: Int?) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val r = min(width, height) / 2f
            c.translate(width / 2f, height / 2f)
            if (disc != null) { p.color = disc; c.drawCircle(0f, 0f, r, p) }
            else { p.color = lit; p.style = Paint.Style.STROKE; p.strokeWidth = r * .1f; c.drawCircle(0f, 0f, r * .95f, p); p.style = Paint.Style.FILL }
            p.color = lit
            c.drawPath(CellArt.moonPath(tithi, r * if (disc != null) .97f else .95f), p)
        }
    }

    /** A flap of a flip calendar: one big text across the split, or one text on each half. */
    class Flap(ctx: Context, private val top: String, private val bottom: String?) : View(ctx) {
        private val dp = resources.displayMetrics.density
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Ui.skin.bold }
        private val flap = if (Ui.skin.dark) 0xFFF3DFB6.toInt() else 0xFF3B2016.toInt()
        private val on = if (Ui.skin.dark) 0xFF2C1911.toInt() else 0xFFF9EBCB.toInt()
        private fun line(c: Canvas, s: String, y: Float, size: Float) {
            p.color = on; p.textSize = size; p.textScaleX = 1f
            val w = p.measureText(s); val max = width - 20 * dp
            if (w > max) p.textScaleX = max / w
            c.drawText(s, width / 2f, y - (p.ascent() + p.descent()) / 2, p)
        }
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            p.color = flap; c.drawRoundRect(0f, 0f, w, h, 12 * dp, 12 * dp, p)
            if (bottom == null) line(c, top, h * .53f, h * .74f)
            else { line(c, top, h * .27f, 24 * dp); line(c, bottom, h * .76f, 16 * dp) }
            p.color = Ui.color(R.attr.bg)
            c.drawRect(0f, h / 2 - dp, w, h / 2 + dp, p)
            c.drawRect(0f, h / 2 - 7 * dp, 5 * dp, h / 2 + 7 * dp, p); c.drawRect(w - 5 * dp, h / 2 - 7 * dp, w, h / 2 + 7 * dp, p)
        }
    }

    /** Days gone since the last holiday, out of the days between it and the next one. */
    class Blocks(ctx: Context, private val part: Float, private val on: Int, private val off: Int) : View(ctx) {
        private val p = Paint()
        override fun onDraw(c: Canvas) {
            val gap = 3 * resources.displayMetrics.density
            val l = paddingLeft.toFloat(); val w = (width - paddingLeft - paddingRight + gap) / N
            for (i in 0 until N) {
                p.color = if (i < part * N) on else off
                c.drawRect(l + i * w, paddingTop.toFloat(), l + (i + 1) * w - gap, (height - paddingBottom).toFloat(), p)
            }
        }
        private companion object { const val N = 16 }
    }

    /** Striped sun of the retro look, standing on five lines along the bottom edge. */
    class RetroSun(ctx: Context) : Simple() {
        private val dp = ctx.resources.displayMetrics.density
        private val bands = if (Ui.skin.dark) intArrayOf(0xFF6B2A1C.toInt(), 0xFFC4451C.toInt(), 0xFFE8822A.toInt(), 0xFFF2B33D.toInt(), 0xFF3E9A92.toInt())
            else intArrayOf(0xFF7A2E1D.toInt(), 0xFFC4451C.toInt(), 0xFFE8822A.toInt(), 0xFFF2B33D.toInt(), 0xFF2F7F79.toInt())
        override fun draw(c: Canvas) {
            val y = bounds.bottom - 25 * dp
            c.save(); c.clipRect(bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), y)
            for ((i, r) in intArrayOf(112, 92, 72, 52, 32).withIndex()) { p.color = bands[i]; c.drawCircle(bounds.right - 90 * dp, y, r * dp, p) }
            c.restore()
            for (i in 0..4) { p.color = bands[i]; c.drawRect(bounds.left.toFloat(), y + i * 5 * dp, bounds.right.toFloat(), y + (i + 1) * 5 * dp, p) }
        }
    }

    /** Mountains and a pagoda in big pixels, along the bottom edge. */
    class PixelScene(ctx: Context) : Simple() {
        private val u = maxOf(1, Math.round(5 * ctx.resources.displayMetrics.density)).toFloat()
        private val dark = Ui.skin.dark
        private val pal = (if (dark) longArrayOf(0xFF0E0B24, 0xFF3B3F8F, 0xFFFFFFFF, 0xFF1E6B4F, 0xFF134A38, 0xFF8A3B2A, 0xFFE0533D, 0xFFFFD23F, 0xFFA9B4FF)
            else longArrayOf(0xFFD9E3A3, 0xFFA3B75C, 0xFFC9D68A, 0xFF4F7034, 0xFF2C4720, 0xFF2C4720, 0xFF14260F, 0xFFD9E3A3, 0xFFC9D68A)).map { it.toInt() }
        init { p.isAntiAlias = false }
        override fun draw(c: Canvas) {
            p.color = pal[0]; c.drawRect(bounds, p)
            c.save(); c.translate(bounds.left.toFloat(), bounds.bottom - 22 * u)
            val n = (bounds.width() / u).toInt() + 1
            fun px(x: Int, y: Int, w: Int, h: Int, k: Int) { p.color = pal[k]; c.drawRect(x * u, y * u, (x + w) * u, (y + h) * u, p) }
            val rnd = Random(5)
            if (dark) repeat(n / 2) { px(rnd.nextInt(n), rnd.nextInt(12) - 3, 1, 1, 8) }
            for (x in 0 until n) {
                var top = 99
                for (k in PEAKS) top = min(top, k[1] + (abs(x - k[0] * n / 78) * .8f).toInt())
                top = min(top, 20)
                px(x, top, 1, 22 - top, 1)
                if (top < 13) px(x, top, 1, min(SNOW[x % 6], 14 - top), 2)
            }
            for (x in 0 until n) { val t = 17 + (1.6 * sin(x * .31) + 1.2 * sin(x * .13 + 1)).toInt(); px(x, t, 1, 22 - t, 3) }
            px(0, 20, n, 2, 4)
            for (x in intArrayOf(6, 13, 46)) { px(x, 17, 3, 3, 3); px(x + 1, 15, 1, 2, 3); px(x + 1, 20, 1, 1, 5) }
            val b = n - 18
            for ((i, k) in ROOFS.withIndex()) px(b - k[0] / 2, k[1], k[0], 2, if (i % 2 == 1) 6 else 5)
            px(b, 3, 1, 2, 7); px(b - 1, 17, 3, 3, 7); px(b - 4, 17, 1, 1, 7); px(b + 4, 17, 1, 1, 7)
            c.restore()
        }
        private companion object {
            val PEAKS = arrayOf(intArrayOf(8, 10), intArrayOf(24, 6), intArrayOf(38, 12), intArrayOf(55, 5), intArrayOf(72, 10))
            val SNOW = intArrayOf(4, 3, 5, 3, 4, 2)
            val ROOFS = arrayOf(intArrayOf(3, 5), intArrayOf(9, 7), intArrayOf(7, 9), intArrayOf(13, 11), intArrayOf(9, 13), intArrayOf(17, 15), intArrayOf(11, 17))
        }
    }

    /** One look in miniature for the theme picker: a few day cells in its own style. */
    class Preview(ctx: Context, private val s: Skin, private val digits: Array<String>) : View(ctx) {
        private val dp = resources.displayMetrics.density
        private val art = CellArt(s, resources.displayMetrics)
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val r = RectF()
        private val clip = Path()
        private val scene = if (s.look == Look.GLASS) intArrayOf(if (s.dark) 0xFF122052.toInt() else 0xFF3FA3DE.toInt(), if (s.dark) 0xFF5A4A80.toInt() else 0xFF17A7BB.toInt()) else null
        override fun onDraw(c: Canvas) {
            r.set(0f, 0f, width.toFloat(), height.toFloat())
            clip.rewind(); clip.addRoundRect(r, 14 * dp, 14 * dp, Path.Direction.CW)
            c.save(); c.clipPath(clip)
            p.shader = scene?.let { android.graphics.LinearGradient(0f, 0f, 0f, r.bottom, it[0], it[1], android.graphics.Shader.TileMode.CLAMP) }
            p.color = if (s.look == Look.SEASON) (if (s.dark) 0xFF0F3540.toInt() else 0xFF0E4A5A.toInt()) else s.color(R.attr.bg)
            c.drawRect(r, p); p.shader = null
            if (scene != null) {
                r.inset(5 * dp, 5 * dp)
                p.color = if (s.dark) 0x660C1230 else 0x73FFFFFF; c.drawRoundRect(r, 12 * dp, 12 * dp, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f * dp; p.color = 0xD9FFFFFF.toInt(); c.drawRoundRect(r, 12 * dp, 12 * dp, p); p.style = Paint.Style.FILL
            }
            val k = .82f
            c.scale(k, k)
            val w = width / k / 2; val h = height / k / 2
            for (i in 0..3) art.draw(
                c, i % 2 * w, i / 2 * h, w, h, digits[i], digits[i + 4], "", 4 + i * 5, isToday = i == 1, isSelected = false, isFocused = false,
                isRed = i == 2, hasEvent = i == 2, eventHoliday = i == 2,
            )
            c.restore()
        }
    }
}
