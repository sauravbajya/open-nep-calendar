package np.bajra.patro.ui

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.DisplayMetrics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import np.bajra.patro.R

/** Draws one day cell in the style of a [Skin]. Everything is prepared up front: [draw] allocates nothing. */
class CellArt(private val s: Skin, m: DisplayMetrics) {
    private val dp = m.density
    private val look = s.look
    private val season = look == Look.SEASON

    // The season grid sits on a dark block of colour in both modes.
    val ink = if (season) WHITE else s.color(R.attr.ink)
    val ink2 = if (season) 0xFFC6DAE0.toInt() else s.color(R.attr.ink2)
    val holiday = if (season) 0xFFFFC24B.toInt() else s.color(R.attr.holiday)
    private val onToday = s.color(R.attr.onToday)
    private val today = s.color(R.attr.today)
    private val sel = s.color(R.attr.sel)
    private val ring = s.color(R.attr.ring)
    private val accent = s.color(R.attr.accent)
    private val holidayBg = s.color(R.attr.holidayBg)
    private val line = s.color(R.attr.line)

    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = s.bold
        textSize = s.size(if (look == Look.CLASSIC || look == Look.BIG_DAY) 22f else 20f)
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; textSize = s.size(11f); typeface = s.face ?: Typeface.DEFAULT
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2 * dp }
    private val r = RectF()
    private val path = Path()
    private val at = Matrix()
    private val glow = if (look == Look.JADE && s.dark) Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (today and 0xFFFFFF) or 0x73000000; maskFilter = BlurMaskFilter(10 * dp, BlurMaskFilter.Blur.NORMAL)
    } else null
    /** Shapes around the two numbers grow a little with large system text. */
    private val grow = (small.textSize / (11 * dp)).coerceIn(1f, 1.18f)
    private val cookie = if (look == Look.MATERIAL) scallop(9, 27 * dp, 0.055f) else null
    private val cat = if (look == Look.CATPPUCCIN) Path().apply {
        for (d in intArrayOf(-1, 1)) {
            moveTo(d * 20 * dp, 6 * dp); lineTo(d * 20 * dp, -4 * dp)
            quadTo(d * 20 * dp, -7 * dp, d * 17 * dp, -5.5f * dp); lineTo(d * 4 * dp, 5 * dp); close()
        }
        op(Path().apply { addRoundRect(-22 * dp, 0f, 22 * dp, 48 * dp, 13 * dp, 13 * dp, Path.Direction.CW) }, Path.Op.UNION)
    } else null
    private val moons = if (look == Look.MOON) arrayOfNulls<Path>(31) else null
    private val discColor = if (s.dark) 0xFF2B3350.toInt() else 0xFF34405F.toInt()
    private val litColor = if (s.dark) 0xFFF3E9C9.toInt() else WHITE
    private val up = lifted(today, s, dp)
    private val sheen = sheen(today, 0f, 1f, s.depth)
    private val shine = LinearGradient(0f, 0f, 0f, .6f, 0x80FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp; shader = shine }
    init { up.shader = sheen }

    /** True if today's cell needs no selection mark of its own (it is always filled). */
    fun draw(
        c: Canvas, l: Float, t: Float, w: Float, h: Float, n: String, ad: String, tithi: String, tithiValue: Int,
        isToday: Boolean, isSelected: Boolean, isFocused: Boolean, isRed: Boolean, hasEvent: Boolean, eventHoliday: Boolean,
    ) {
        val cx = l + w / 2
        val cy = t + h / 2
        val mark = isSelected && !isToday
        val a11y = isFocused
        var color = if (isToday) onToday else if (isRed) holiday else ink
        var color2 = if (isToday) onToday else ink2
        when (look) {
            Look.CLASSIC -> {
                if (isToday) raised(c, l + 3 * dp, t + 3 * dp, l + w - 3 * dp, t + h - 4 * dp, 10 * dp)
                if (mark) outline(c, l + 2 * dp, t + 2 * dp, l + w - 2 * dp, t + h - 2 * dp, 10 * dp, ring)
                full(c, l, t, w, h, n, ad, tithi, color, color2)
                if (hasEvent) {
                    fill.color = if (isToday) onToday else if (eventHoliday) holiday else accent
                    if (h >= 66 * dp) c.drawCircle(cx, t + h * 0.55f + 7 * dp, 2.5f * dp, fill)
                    else c.drawCircle(l + 11 * dp, t + 11 * dp, 2.5f * dp, fill)
                }
            }
            Look.GRUVBOX -> {
                if (isToday) raised(c, l + 2 * dp, t + 2 * dp, l + w - 2 * dp, t + h - 3 * dp, 4 * dp)
                if (mark) outline(c, l + 2 * dp, t + 2 * dp, l + w - 2 * dp, t + h - 2 * dp, 4 * dp, ring)
                full(c, l, t, w, h, n, ad, tithi, color, color2)
                if (hasEvent) box(c, l + 5 * dp, t + 6 * dp, l + 10 * dp, t + 11 * dp, 0f, if (isToday) onToday else if (eventHoliday) holiday else accent)
            }
            Look.MOON -> {
                val hh = min(h - 4 * dp, 76 * dp) / 2
                if (isToday) raised(c, l + 2 * dp, cy - hh, l + w - 2 * dp, cy + hh, 14 * dp)
                if (mark) outline(c, l + 3 * dp, cy - hh + dp, l + w - 3 * dp, cy + hh - dp, 14 * dp, ring)
                num.color = color
                c.drawText(n, cx, cy - 2 * dp, num)
                val my = cy + 15 * dp
                fill.color = discColor; c.drawCircle(cx, my, 7.5f * dp, fill)
                fill.color = litColor
                val p = moons!![tithiValue] ?: moonPath(tithiValue, 7 * dp).also { moons[tithiValue] = it }
                c.save(); c.translate(cx, my); c.drawPath(p, fill); c.restore()
                if (hasEvent) dot(c, cx + 15 * dp, my, if (isToday) onToday else if (eventHoliday) holiday else ink2)
            }
            Look.BIG_DAY -> {
                val hh = min(h - 4 * dp, 56 * dp) / 2
                if (isToday) raised(c, cx - 23 * dp, cy - hh, cx + 23 * dp, cy + hh, 23 * dp)
                if (mark) outline(c, cx - 22 * dp, cy - hh + dp, cx + 22 * dp, cy + hh - dp, 22 * dp, ring)
                pair(c, cx, cy, w, n, ad, color, color2)
                if (hasEvent && !isRed) dot(c, cx + 16 * dp, cy - hh + 7 * dp, if (isToday) onToday else ink)
            }
            Look.SEASON -> {
                val hh = min(h - 2 * dp, 58 * dp) / 2
                if (isToday) { raised(c, l + 2 * dp, cy - hh, l + w - 2 * dp, cy + hh, 10 * dp); color2 = 0xFF33505A.toInt() }
                else if (eventHoliday) box(c, l + 2 * dp, cy - hh, l + w - 2 * dp, cy + hh, 10 * dp, sel)
                if (mark) outline(c, l + 3 * dp, cy - hh + dp, l + w - 3 * dp, cy + hh - dp, 9 * dp, ring)
                pair(c, cx, cy, w, n, ad, color, color2)
                if (hasEvent && !eventHoliday) dot(c, l + w - 9 * dp, cy - hh + 9 * dp, if (isToday) onToday else ink2)
            }
            Look.CATPPUCCIN -> {
                val top = cy - 24 * dp
                if (isToday || isSelected) {
                    c.save(); c.scale(grow, grow, cx, cy); c.translate(cx, top)
                    at.setScale(1f, 55 * dp); at.postTranslate(0f, -7 * dp); sheen.setLocalMatrix(at)
                    fill.color = sel
                    c.drawPath(cat!!, if (isToday) up else fill); c.restore()
                }
                pair(c, cx, cy + dp, w, n, ad, color, color2)
                if (hasEvent && !isToday) {
                    val y = min(top + 50 * dp * grow, t + h - 4 * dp)
                    box(c, cx - 8 * dp, y, cx + 8 * dp, y + 4 * dp, 2 * dp, if (eventHoliday) holiday else TEAL)
                }
            }
            Look.MATERIAL -> {
                fill.color = if (isToday) today else sel
                if (isToday) {
                    c.save(); c.translate(cx, cy); c.scale(grow, grow)
                    at.setScale(1f, 54 * dp); at.postTranslate(0f, -27 * dp); sheen.setLocalMatrix(at)
                    c.drawPath(cookie!!, up); c.restore()
                }
                else if (isSelected) c.drawCircle(cx, cy, 26 * dp * grow, fill)
                pair(c, cx, cy, w, n, ad, color, color2)
                if (hasEvent && !isToday) dot(c, cx + 19 * dp, cy - 20 * dp, if (eventHoliday) holiday else accent)
            }
            Look.JADE -> {
                val hh = min(h - 6 * dp, 58 * dp) / 2
                if (isToday) {
                    if (glow != null) c.drawRect(cx - 23 * dp, cy - hh, cx + 23 * dp, cy + hh, glow)
                    raised(c, cx - 23 * dp, cy - hh, cx + 23 * dp, cy + hh, 0f)
                } else if (hasEvent) box(c, cx - 23 * dp, cy - hh, cx + 23 * dp, cy + hh, 0f, sel)
                if (mark) outline(c, cx - 22 * dp, cy - hh + dp, cx + 22 * dp, cy + hh - dp, 0f, ring)
                pair(c, cx, cy, w, n, ad, color, color2)
            }
            Look.RETRO -> {
                val rr = min(25 * dp, h / 2 - 1.5f * dp)
                if (isToday) {
                    if (s.depth) { fill.color = if (s.dark) 0xFF120905.toInt() else 0xFF3B2016.toInt(); c.drawCircle(cx + 2.5f * dp, cy + 2.5f * dp, rr - dp, fill) }
                    fill.color = today; c.drawCircle(cx, cy, rr - dp, fill)
                }
                else if (mark || hasEvent) {
                    stroke.color = if (mark) ring else line; stroke.strokeWidth = 3 * dp
                    c.drawCircle(cx, cy, rr - 1.5f * dp, stroke); stroke.strokeWidth = 2 * dp
                }
                pair(c, cx, cy, w, n, ad, color, color2)
            }
            Look.EIGHT_BIT -> {
                val hh = min(h - 6 * dp, 62 * dp) / 2
                val hw = (max(num.measureText(n), 38 * dp) / 2 + 3 * dp).coerceAtMost(w / 2 - 1 * dp)
                if (isRed && !isToday) color2 = ink
                if (isToday || isRed) box(c, cx - hw, cy - hh, cx + hw, cy + hh, 0f, if (isToday) today else holidayBg)
                if (s.depth && (isToday || isRed)) { // bevel
                    val e = 2 * dp; val base = if (isToday) today else holidayBg
                    val lit = mix(base or 0xFF000000.toInt(), WHITE, .45f); val low = mix(base or 0xFF000000.toInt(), 0xFF000000.toInt(), .4f)
                    fill.color = low; c.drawRect(cx - hw, cy + hh - e, cx + hw, cy + hh, fill); c.drawRect(cx + hw - e, cy - hh, cx + hw, cy + hh, fill)
                    if (!isToday) fill.color = lit else fill.color = today // digits reach the edge there
                    c.drawRect(cx - hw, cy - hh, cx + hw - e, cy - hh + e, fill); c.drawRect(cx - hw, cy - hh, cx - hw + e, cy + hh - e, fill)
                }
                if (mark) {
                    val e = 3 * dp
                    fill.color = ring
                    c.drawRect(cx - hw, cy - hh - e, cx + hw, cy - hh, fill)
                    c.drawRect(cx - hw, cy + hh, cx + hw, cy + hh + e, fill)
                    c.drawRect(cx - hw - e, cy - hh, cx - hw, cy + hh, fill)
                    c.drawRect(cx + hw, cy - hh, cx + hw + e, cy + hh, fill)
                }
                num.color = color; small.color = color2
                c.drawText(n, cx, cy - hh + num.textSize * 0.90f, num)
                fit(ad, w - 4 * dp)
                c.drawText(ad, cx, cy + hh - small.textSize * 0.20f, small)
                if (hasEvent && !isRed) box(c, cx + 16 * dp, cy + hh - 7 * dp, cx + 20 * dp, cy + hh - 3 * dp, 0f, if (isToday) onToday else ring)
            }
        }
        if (a11y) outline(c, l + 2 * dp, t + 2 * dp, l + w - 2 * dp, t + h - 2 * dp, look.radius.coerceAtMost(10f) * dp, if (season) WHITE else ring)
    }

    /** Today's shape: shaded, with a shadow below it and a light upper edge. */
    private fun raised(c: Canvas, l: Float, t: Float, r2: Float, b: Float, rad: Float) {
        r.set(l, t, r2, b)
        at.setScale(1f, b - t); at.postTranslate(0f, t)
        sheen.setLocalMatrix(at); shine.setLocalMatrix(at)
        c.drawRoundRect(r, rad, rad, up)
        if (!s.depth) return
        r.inset(dp / 2, dp / 2)
        c.drawRoundRect(r, rad, rad, edge)
    }

    /** Number with the English day right below it. */
    private fun pair(c: Canvas, cx: Float, cy: Float, w: Float, n: String, ad: String, color: Int, color2: Int) {
        num.color = color; small.color = color2
        c.drawText(n, cx, cy + num.textSize * 0.12f, num)
        fit(ad, w - 6 * dp)
        c.drawText(ad, cx, cy + num.textSize * 0.12f + small.textSize * 1.45f, small)
    }

    /** English day in the corner, number in the middle, tithi below. */
    private fun full(c: Canvas, l: Float, t: Float, w: Float, h: Float, n: String, ad: String, tithi: String, color: Int, color2: Int) {
        num.color = color; small.color = color2
        c.drawText(n, l + w / 2, t + h * 0.55f, num)
        small.textScaleX = 1f
        small.textAlign = Paint.Align.RIGHT
        c.drawText(ad, l + w - 7 * dp, t + 3 * dp + small.textSize, small)
        small.textAlign = Paint.Align.CENTER
        fit(tithi, w - 8 * dp)
        c.drawText(tithi, l + w / 2, t + h - 8 * dp, small)
    }

    /** Squeezes [text] horizontally if it is wider than [max]. */
    private fun fit(text: String, max: Float) {
        small.textScaleX = 1f
        val tw = small.measureText(text)
        if (tw > max) small.textScaleX = max / tw
    }

    private fun dot(c: Canvas, x: Float, y: Float, color: Int) { fill.color = color; c.drawCircle(x, y, 2.5f * dp, fill) }

    private fun box(c: Canvas, l: Float, t: Float, r2: Float, b: Float, rad: Float, color: Int) {
        r.set(l, t, r2, b); fill.color = color
        if (rad == 0f) c.drawRect(r, fill) else c.drawRoundRect(r, rad, rad, fill)
    }

    private fun outline(c: Canvas, l: Float, t: Float, r2: Float, b: Float, rad: Float, color: Int) {
        r.set(l, t, r2, b); stroke.color = color
        if (rad == 0f) c.drawRect(r, stroke) else c.drawRoundRect(r, rad, rad, stroke)
    }

    companion object {
        private const val WHITE = -1
        /** Paint for a shape that floats above the page (shadows need Android 9; older versions leave them out). */
        fun lifted(color: Int, s: Skin, dp: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = WHITE
            if (s.depth) setShadowLayer(5 * dp, 0f, 2.5f * dp, if (s.dark) 0xB3000000.toInt() else (mix(color, 0xFF000000.toInt(), .45f) and 0xFFFFFF) or 0x80000000.toInt())
        }

        /** [color] with light falling on it from above, or plain without [depth]. */
        fun sheen(color: Int, y0: Float, y1: Float, depth: Boolean) =
            LinearGradient(0f, y0, 0f, y1, if (depth) mix(color, WHITE, .2f) else color, if (depth) mix(color, 0xFF000000.toInt(), .1f) else color, Shader.TileMode.CLAMP)

        private const val TEAL = 0xFF179299.toInt()

        fun mix(a: Int, b: Int, t: Float): Int {
            var o = 0xFF shl 24
            for (sh in intArrayOf(16, 8, 0)) {
                val x = a shr sh and 0xFF; val y = b shr sh and 0xFF
                o = o or ((x + (y - x) * t).toInt() shl sh)
            }
            return o
        }

        /** The lit part of the moon at a tithi (1..30), centred on 0,0. */
        fun moonPath(tithi: Int, r: Float) = Path().apply {
            if (tithi == 30) return@apply
            if (tithi == 15) { addCircle(0f, 0f, r, Path.Direction.CW); return@apply }
            val c = cos(tithi * 12 * PI / 180).toFloat()
            val waxing = tithi < 15
            // Outer half circle on the lit side, then back along the terminator (half an ellipse).
            arcTo(-r, -r, r, r, -90f, if (waxing) 180f else -180f, true)
            val x = abs(c) * r
            val inwards = if (c > 0) waxing else !waxing // crescent: the terminator bulges to the lit side
            arcTo(-x, -r, x, r, 90f, if (inwards) -180f else 180f, false)
            close()
        }

        fun scallop(n: Int, r: Float, depth: Float) = Path().apply {
            for (i in 0 until 180) {
                val a = 2 * PI * i / 180
                val q = r * (1 - depth + depth * cos(n * a))
                val x = (q * sin(a)).toFloat(); val y = (-q * cos(a)).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }
}
