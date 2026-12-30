package np.bajra.patro.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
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

    /** A card with a little shading, a light upper edge and either the view's elevation shadow or a solid one. */
    class Raised(ctx: Context, private val fill: Int, radiusDp: Float, private val stroke: Int?, strokeDp: Float, hardDp: Float) : Simple() {
        private val dp = ctx.resources.displayMetrics.density
        private val rad = radiusDp * dp
        private val hard = hardDp * dp
        private val sw = strokeDp * dp
        private val dark = Ui.skin.dark
        private val r = RectF()
        private var shade: Shader? = null
        private var light: Shader? = null
        override fun onBoundsChange(b: Rect) {
            r.set(b); r.right -= hard; r.bottom -= hard
            shade = if (!Ui.skin.depth) null else LinearGradient(0f, r.top, 0f, r.bottom, CellArt.mix(fill, -1, if (dark) .07f else .5f), CellArt.mix(fill, 0xFF000000.toInt(), if (dark) .10f else .025f), Shader.TileMode.CLAMP)
            light = LinearGradient(0f, r.top, 0f, r.top + 40 * dp, if (dark) 0x4DFFFFFF else -1, 0x00FFFFFF, Shader.TileMode.CLAMP)
        }
        override fun getOutline(o: Outline) {
            o.setRoundRect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt(), rad)
            o.alpha = if (hard > 0 || !Ui.skin.depth) 0f else 1f
        }
        override fun draw(c: Canvas) {
            if (hard > 0) { p.color = if (dark) 0xFF120905.toInt() else 0xFF3B2016.toInt(); c.drawRoundRect(r.left + hard, r.top + hard, r.right + hard, r.bottom + hard, rad, rad, p) }
            p.color = if (shade == null) fill else -1; p.shader = shade; c.drawRoundRect(r, rad, rad, p); p.shader = null
            if (!Ui.skin.depth && stroke == null && Ui.skin.look == Look.MATERIAL) return
            p.style = Paint.Style.STROKE
            val edge = stroke ?: if (hard > 0) Ui.color(R.attr.ink) else if (!Ui.skin.depth) Ui.color(R.attr.line) else null
            if (edge != null) { p.strokeWidth = if (hard > 0) 1.5f * dp else sw; p.color = edge } else { p.strokeWidth = dp; p.color = -1; p.shader = light }
            val i = p.strokeWidth / 2
            c.drawRoundRect(r.left + i, r.top + i, r.right - i, r.bottom - i, rad - i, rad - i, p)
            p.shader = null; p.style = Paint.Style.FILL
        }
    }

    /** A bevelled box whose corners miss one "pixel", with a solid shadow [drop] px down and right. */
    class PixelBox(private val fill: Int, private val edge: Int, private val e: Int, private val drop: Int = 0) : Simple() {
        private val lit = CellArt.mix(fill, -1, if (Ui.skin.dark) .28f else .5f)
        private val low = CellArt.mix(fill, 0xFF000000.toInt(), if (Ui.skin.dark) .4f else .22f)
        private fun Canvas.block(l: Float, t: Float, r: Float, o: Float) { drawRect(l + e, t, r - e, o, p); drawRect(l, t + e, r, o - e, p) }
        override fun draw(c: Canvas) {
            val b = bounds; val d = drop.toFloat()
            val l = b.left.toFloat(); val t = b.top.toFloat(); val r = b.right - d; val o = b.bottom - d
            if (drop > 0) { p.color = if (Ui.skin.dark) 0xFF000000.toInt() else 0xFF7F8F45.toInt(); c.block(l + d, t + d, r + d, o + d) }
            p.color = edge; c.block(l, t, r, o)
            if (!Ui.skin.depth) { p.color = fill; c.drawRect(l + e, t + e, r - e, o - e, p); return }
            p.color = low; c.drawRect(l + e, t + e, r - e, o - e, p)
            p.color = lit; c.drawRect(l + e, t + e, r - 2 * e, o - 2 * e, p)
            p.color = fill; c.drawRect(l + 2 * e, t + 2 * e, r - 2 * e, o - 2 * e, p)
        }
    }

    /** The coloured block of the season look: lit from above, with ridges fading into the distance. */
    class SeasonBlock(ctx: Context, private val rad: Float) : Simple() {
        private val dp = ctx.resources.displayMetrics.density
        private val path = Path()
        private val clip = Path()
        var color = 0
            set(v) { if (field != v) { field = v; shade() } }
        private var sky: Shader? = null
        private fun shade() {
            sky = LinearGradient(0f, 0f, 0f, bounds.height().toFloat(), if (Ui.skin.depth) CellArt.mix(color, -1, .13f) else color, if (Ui.skin.depth) CellArt.mix(color, 0xFF000000.toInt(), .22f) else color, Shader.TileMode.CLAMP)
            invalidateSelf()
        }
        override fun onBoundsChange(b: Rect) {
            clip.rewind(); clip.addRoundRect(0f, 0f, b.width().toFloat(), b.height().toFloat(), floatArrayOf(0f, 0f, 0f, 0f, rad, rad, rad, rad), Path.Direction.CW)
            shade()
        }
        override fun getOutline(o: Outline) {
            // Reaches above the screen, so that only the lower corners are round.
            o.setRoundRect(bounds.left, bounds.top - (rad * 2).toInt(), bounds.right, bounds.bottom, rad); o.alpha = 1f
        }
        override fun draw(c: Canvas) {
            c.save(); c.clipPath(clip)
            p.color = -1; p.shader = sky; c.drawRect(bounds, p); p.shader = null
            val w = bounds.width().toFloat()
            if (Ui.skin.depth) for (k in 0..2) {
                val base = 118 * dp + k * 46 * dp
                path.rewind(); path.moveTo(0f, bounds.height().toFloat())
                for (i in 0..14) {
                    val y = base + (if (i % 2 == 0) 26 else -12) * dp + 16 * dp * sin(i * 1.7f + k * 2.1f)
                    path.lineTo(w * i / 14f + if (i in 1..13) 9 * dp * sin(i * 2.3f + k) else 0f, y)
                }
                path.lineTo(w, bounds.height().toFloat()); path.close()
                p.color = if (k == 0) 0x12FFFFFF else 0x16000000
                c.drawPath(path, p)
            }
            c.restore()
        }
    }

    /** A terminal pane: a frame with a label sitting in its top edge. The view needs 12dp of space above the line. */
    class Pane(ctx: Context, private val left: String, private val right: String?, private val lineColor: Int, private val leftColor: Int) : Simple() {
        private val dp = ctx.resources.displayMetrics.density
        private val rightColor = Ui.color(R.attr.ring)
        private val fill = Ui.color(R.attr.surface)
        private var shade: Shader? = null
        override fun onBoundsChange(b: Rect) { shade = null }
        override fun getOutline(o: Outline) { o.setRect(bounds.left, bounds.top + (12 * dp).toInt(), bounds.right, bounds.bottom); o.alpha = 1f }
        init { p.textSize = Ui.skin.size(14f); p.typeface = Ui.skin.bold }
        override fun draw(c: Canvas) {
            val y = 12 * dp
            p.shader = shade ?: LinearGradient(0f, y, 0f, bounds.bottom.toFloat(), CellArt.mix(fill, -1, if (!Ui.skin.depth) 0f else if (Ui.skin.dark) .06f else .4f), fill, Shader.TileMode.CLAMP).also { shade = it }
            p.color = -1; c.drawRect(bounds.left.toFloat(), y, bounds.right.toFloat(), bounds.bottom.toFloat(), p); p.shader = null
            if (left.isNotEmpty()) { // the label's half above the line needs the page colour, not the shadow
                p.color = fill
                c.drawRect(bounds.left + 9 * dp, y - 10 * dp, bounds.left + 21 * dp + p.measureText(left), y + 2 * dp, p)
                if (right != null) c.drawRect(bounds.right - 21 * dp - p.measureText(right), y - 10 * dp, bounds.right - 9 * dp, y + 2 * dp, p)
            }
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
        private val dp = resources.displayMetrics.density
        private val up = CellArt.lifted(Ui.color(R.attr.today), Ui.skin, dp)
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
            val r = min(w, h) / 2f - 5 * dp
            shape = CellArt.scallop(9, r, 0.055f)
            up.shader = CellArt.sheen(Ui.color(R.attr.today), -r, r, Ui.skin.depth)
        }
        override fun onDraw(c: Canvas) {
            c.translate(width / 2f, height / 2f)
            c.drawPath(shape ?: return, up)
            p.color = Ui.color(R.attr.onToday); p.textSize = height * 0.46f
            c.drawText(text, 0f, p.textSize * 0.32f, p)
        }
    }

    /** The moon at a tithi. Without a disc colour the dark side is only outlined. */
    class Moon(ctx: Context, private val tithi: Int, private val lit: Int, private val disc: Int?) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val r = min(width, height) / 2f * if (disc != null) .88f else 1f
            c.translate(width / 2f, height / 2f)
            if (disc != null) {
                if (Ui.skin.depth) p.setShadowLayer(r * .14f, 0f, r * .05f, if (Ui.skin.dark) 0x66F3E9C9 else 0x66202C48)
                p.color = disc; c.drawCircle(0f, 0f, r, p); p.clearShadowLayer()
            }
            else { p.color = lit; p.style = Paint.Style.STROKE; p.strokeWidth = r * .1f; c.drawCircle(0f, 0f, r * .95f, p); p.style = Paint.Style.FILL }
            p.color = lit
            val path = CellArt.moonPath(tithi, r * if (disc != null) .97f else .95f)
            c.drawPath(path, p)
            if (disc == null || !Ui.skin.depth) return
            // Craters on the lit side, then light from the upper left that turns the disc into a ball
            c.save(); c.clipPath(path)
            for (k in CRATERS) {
                p.color = 0x1F3A3420; c.drawCircle(k[0] * r, k[1] * r, k[2] * r, p)
                p.color = 0x2EFFFFFF; c.drawCircle((k[0] + .018f) * r, (k[1] + .022f) * r, k[2] * r * .86f, p)
            }
            c.restore()
            p.shader = RadialGradient(-.35f * r, -.4f * r, 1.55f * r, intArrayOf(0x40FFFFFF, 0x00FFFFFF, 0x66000818), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
            p.color = -1; c.drawCircle(0f, 0f, r, p); p.shader = null
        }
    }

    private val CRATERS = arrayOf(floatArrayOf(-.45f, -.3f, .2f), floatArrayOf(-.62f, .22f, .13f), floatArrayOf(-.2f, .38f, .22f), floatArrayOf(-.12f, -.62f, .12f),
        floatArrayOf(.3f, -.18f, .24f), floatArrayOf(.5f, .4f, .15f), floatArrayOf(.18f, .72f, .1f), floatArrayOf(.62f, -.4f, .1f))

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
            if (!Ui.skin.depth) { p.color = flap; c.drawRoundRect(0f, 0f, w, h, 12 * dp, 12 * dp, p) }
            else {
            p.color = if (Ui.skin.dark) 0xFF120905.toInt() else 0x553B2016; c.drawRoundRect(2 * dp, 6 * dp, w - 2 * dp, h, 12 * dp, 12 * dp, p)
            c.save(); c.clipRect(0f, 0f, w, h / 2)
            p.color = CellArt.mix(flap, -1, .14f); c.drawRoundRect(0f, 0f, w, h, 12 * dp, 12 * dp, p)
            c.restore(); c.save(); c.clipRect(0f, h / 2, w, h)
            p.color = flap; c.drawRoundRect(0f, 0f, w, h - 4 * dp, 12 * dp, 12 * dp, p); c.restore()
            // The upper flap throws a shadow on the lower one
            p.color = -1; p.shader = LinearGradient(0f, h / 2, 0f, h / 2 + 14 * dp, 0x66000000, 0, Shader.TileMode.CLAMP); c.drawRect(0f, h / 2, w, h / 2 + 14 * dp, p); p.shader = null
            }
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
            if (Ui.skin.depth) p.setShadowLayer(6 * dp, 0f, 2 * dp, 0x73200A00)
            for ((i, r) in intArrayOf(112, 92, 72, 52, 32).withIndex()) { p.color = bands[i]; c.drawCircle(bounds.right - 90 * dp, y, r * dp, p) }
            p.clearShadowLayer(); c.restore()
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
        override fun onDraw(c: Canvas) {
            r.set(0f, 0f, width.toFloat(), height.toFloat())
            clip.rewind(); clip.addRoundRect(r, 14 * dp, 14 * dp, Path.Direction.CW)
            c.save(); c.clipPath(clip)
            p.color = if (s.look == Look.SEASON) (if (s.dark) 0xFF0F3540.toInt() else 0xFF0E4A5A.toInt()) else s.color(R.attr.surface)
            c.drawRect(r, p)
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
