package np.bajra.patro.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import java.util.Random
import kotlin.math.max
import kotlin.math.sin

/**
 * The landscape behind the glass: a Himalayan lake with prayer flags, by day or by night. It is painted
 * once per size, together with two blurred copies, so the glass never has to blur anything while drawing.
 */
class GlassScene private constructor(val dark: Boolean, val w: Int, val h: Int) {
    lateinit var sharp: Bitmap private set
    lateinit var soft: Bitmap private set
    lateinit var softer: Bitmap private set

    private fun paint(density: Float) {
        val scale = 0.75f
        val b = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(scale * density, scale * density)
        draw(c, w / density, h / density)
        soft = blurred(b, 4, density * scale * 3f)
        softer = blurred(b, 8, density * scale * 10f)
        sharp = b
    }

    private fun blurred(src: Bitmap, div: Int, radius: Float): Bitmap {
        val sw = max(1, src.width / div); val sh = max(1, src.height / div)
        val o = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        // Averages all pixels of each block: halving steps are what a filtered draw does correctly.
        var step = src
        var q = 2
        while (q < div) {
            val half = Bitmap.createScaledBitmap(step, max(1, src.width / q), max(1, src.height / q), true)
            step = half; q *= 2
        }
        Canvas(o).drawBitmap(step, null, Rect(0, 0, sw, sh), Paint(Paint.FILTER_BITMAP_FLAG))
        val px = IntArray(sw * sh); val tmp = IntArray(sw * sh)
        o.getPixels(px, 0, sw, 0, 0, sw, sh)
        val r = max(1, (radius / div / 1.6f + 0.5f).toInt())
        repeat(3) { boxBlur(px, tmp, sw, sh, r, true); boxBlur(tmp, px, sw, sh, r, false) }
        o.setPixels(px, 0, sw, 0, 0, sw, sh)
        return o
    }

    private fun boxBlur(a: IntArray, o: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val stride = if (horizontal) 1 else w
        val n = 2 * r + 1
        for (line in 0 until lines) {
            val base = if (horizontal) line * w else line
            var sr = 0; var sg = 0; var sb = 0
            for (k in -r..r) { val p = a[base + k.coerceIn(0, len - 1) * stride]; sr += p shr 16 and 255; sg += p shr 8 and 255; sb += p and 255 }
            for (i in 0 until len) {
                o[base + i * stride] = -0x1000000 or (sr / n shl 16) or (sg / n shl 8) or (sb / n)
                val p = a[base + (i + r + 1).coerceAtMost(len - 1) * stride]
                val q = a[base + (i - r).coerceAtLeast(0) * stride]
                sr += (p shr 16 and 255) - (q shr 16 and 255); sg += (p shr 8 and 255) - (q shr 8 and 255); sb += (p and 255) - (q and 255)
            }
        }
    }

    private val rnd = Random(77)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun ridge(pts: FloatArray, rough0: Float): ArrayList<FloatArray> {
        val out = ArrayList<FloatArray>()
        for (k in 0 until pts.size / 2 - 1) {
            var a = arrayListOf(floatArrayOf(pts[2 * k], pts[2 * k + 1]), floatArrayOf(pts[2 * k + 2], pts[2 * k + 3]))
            var rough = rough0
            while (rough > 0.7f) {
                val b = ArrayList<FloatArray>()
                for (i in 0 until a.size - 1) {
                    b += a[i]
                    b += floatArrayOf((a[i][0] + a[i + 1][0]) / 2, (a[i][1] + a[i + 1][1]) / 2 + (rnd.nextFloat() - .5f) * rough)
                }
                b += a.last(); a = b; rough *= .52f
            }
            out += a
        }
        return out
    }

    private fun vertical(y0: Float, y1: Float, colors: LongArray, stops: FloatArray) =
        LinearGradient(0f, y0, 0f, y1, IntArray(colors.size) { colors[it].toInt() }, stops, Shader.TileMode.CLAMP)

    /** Draws in dp. Horizontal positions are laid out for 390 wide, vertical ones for the shore at [shore]. */
    private fun draw(c: Canvas, w: Float, h: Float) {
        val fx = w / 390f
        val shore = h * 0.60f
        // Sky
        p.shader = if (dark) vertical(0f, shore, longArrayOf(0xFF050918, 0xFF122052, 0xFF3A3B7C, 0xFF9A6390), floatArrayOf(0f, .45f, .78f, 1f))
            else vertical(0f, shore, longArrayOf(0xFF1C7FD0, 0xFF4BA9E4, 0xFF9ED8EE, 0xFFE8F3E6), floatArrayOf(0f, .4f, .78f, 1f))
        c.drawRect(0f, 0f, w, shore + 2, p)
        p.shader = null
        if (dark) repeat(190) {
            p.color = ((64 + rnd.nextInt(180)) shl 24) or 0xFFFFFF
            c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * shore * .8f, .3f + rnd.nextFloat() * rnd.nextFloat() * 1.3f, p)
        }
        // Sun or moon with its glow
        val sx = w * .62f; val sy = 78f
        p.shader = RadialGradient(sx, sy, if (dark) 130f else 210f, if (dark) 0x80C8D7FF.toInt() else 0xE6FFF6D6.toInt(), 0x00FFF0D2, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, 300f, p)
        p.shader = null
        p.color = if (dark) 0xFFF4EFDF.toInt() else 0xFFFFFDF2.toInt()
        c.drawCircle(sx, sy, 23f, p)
        if (dark) {
            p.color = 0x59787DA0
            c.drawCircle(sx - 8, sy - 6, 6f, p); c.drawCircle(sx + 6, sy + 4, 8f, p); c.drawCircle(sx - 4, sy + 11, 4f, p); c.drawCircle(sx + 10, sy - 10, 3f, p)
        } else for (k in CLOUDS) {
            c.save(); c.translate(k[0] * w, k[1] * shore); c.scale(1f, .34f)
            p.shader = RadialGradient(0f, 0f, k[2], 0xE6FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawCircle(0f, 0f, k[2], p); c.restore(); p.shader = null
        }
        mountains(c, w, fx, shore)
        water(c, w, h, fx, shore)
        flags(c, 262f * fx, -22f, 408f * fx, 176f, 16f, 9)
    }

    private fun mountains(c: Canvas, w: Float, fx: Float, shore: Float) {
        fun fill(pts: List<FloatArray>, shader: Shader?, color: Long) {
            val q = Path(); q.moveTo(-10f, shore)
            for (a in pts) q.lineTo(a[0], a[1])
            q.lineTo(w + 10, shore); q.close()
            p.shader = shader; p.color = color.toInt(); c.drawPath(q, p); p.shader = null
        }
        fun at(vararg v: Float) = FloatArray(v.size) { if (it % 2 == 0) v[it] * fx else shore - v[it] }
        val peaks = at(-10f, 70f, 42f, 142f, 74f, 112f, 128f, 212f, 156f, 176f, 186f, 226f, 232f, 146f, 262f, 176f, 318f, 100f, 352f, 146f, 402f, 82f)
        val top = ridge(peaks, 16f)
        fill(top, if (dark) vertical(shore - 226, shore, longArrayOf(0xFFC9D2F4, 0xFF7F88C4, 0xFF3D437E), floatArrayOf(0f, .45f, 1f))
            else vertical(shore - 226, shore, longArrayOf(0xFFFFFFFF, 0xFFDDEBF6, 0xFF7FA9CC), floatArrayOf(0f, .45f, 1f)), 0xFFFFFFFF)
        val clip = Path(); clip.moveTo(-10f, shore); for (a in top) clip.lineTo(a[0], a[1]); clip.lineTo(w + 10, shore); clip.close()
        c.save(); c.clipPath(clip)
        for (k in intArrayOf(1, 3, 5, 7, 9)) {
            val x0 = peaks[2 * k]; val y0 = peaks[2 * k + 1]
            val q = Path(); q.moveTo(x0, y0 - 4)
            var x = x0; var y = y0
            while (y < shore) { x += (rnd.nextFloat() - .36f) * 13; y += 9; q.lineTo(x, y) }
            q.lineTo(x + 120, y); q.lineTo(x0 + 72, y0 + 96); q.close()
            p.color = if (dark) 0x80161C4E.toInt() else 0x75356FA8
            c.drawPath(q, p)
        }
        c.restore()
        fill(ridge(at(-10f, 34f, 60f, 62f, 120f, 30f, 190f, 58f, 250f, 26f, 330f, 64f, 402f, 36f), 18f), null, if (dark) 0xFF252C62 else 0xFF4C86A8)
        fill(ridge(at(-10f, 16f, 80f, 30f, 160f, 10f, 236f, 24f, 310f, 9f, 402f, 28f), 9f), null, if (dark) 0xFF161D45 else 0xFF1F6B5C)
    }

    private fun water(c: Canvas, w: Float, h: Float, fx: Float, shore: Float) {
        val depth = h - shore
        p.shader = if (dark) vertical(shore, h, longArrayOf(0xFF6E5488, 0xFF2B3778, 0xFF10194A, 0xFF070C26), floatArrayOf(0f, .22f, .6f, 1f))
            else vertical(shore, h, longArrayOf(0xFFA9E6E4, 0xFF43C6CF, 0xFF0A9DB6, 0xFF04688F), floatArrayOf(0f, .24f, .62f, 1f))
        c.drawRect(0f, shore, w, h, p); p.shader = null
        // Reflected ridges, broken up into horizontal strips
        var y = 0f
        while (y < depth * .5f) {
            val shift = sin(y * .9f) * (1 + y * .06f)
            p.color = if (dark) 0x40141A44 else 0x3D1B6F78
            val a = 1 - y / (depth * .5f)
            p.alpha = (p.alpha * a).toInt()
            for (k in PEAKS) {
                val half = k[1] * fx * (1 - y / (k[2] * .75f))
                if (half > 0) c.drawRect(k[0] * w - half + shift, shore + y, k[0] * w + half + shift, shore + y + 2.2f, p)
            }
            y += 3.2f
        }
        // Glints and wave crests, larger towards the viewer
        repeat(230) {
            val t = rnd.nextFloat(); val yy = shore + 4 + t * t * (depth - 6)
            val near = (yy - shore) / depth
            val len = (5 + rnd.nextFloat() * 26) * (.35f + near * 1.5f)
            val x = rnd.nextFloat() * w
            val sun = 1 - (kotlin.math.abs(x - w * .62f) / (w * .5f)).coerceAtMost(1f)
            p.color = if (rnd.nextInt(3) == 0) (if (dark) 0x66060A22 else 0x4D03587A) else (if (dark) 0xFFD5DEFF.toInt() else -1)
            if (p.color ushr 24 == 255) p.alpha = (30 + 120 * sun * rnd.nextFloat() + (if (dark) 0 else 40)).toInt()
            val th = .5f + near * 1.7f
            c.drawPath(Path().apply { moveTo(x - len / 2, yy); quadTo(x, yy - th * 1.6f, x + len / 2, yy); quadTo(x, yy + th * .6f, x - len / 2, yy) }, p)
        }
    }

    private fun flags(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, sag: Float, n: Int) {
        val cols = if (dark) DARK_FLAGS else LIGHT_FLAGS
        fun x(t: Float) = x0 + (x1 - x0) * t
        fun y(t: Float) = y0 + (y1 - y0) * t + sag * 4 * t * (1 - t)
        p.style = Paint.Style.STROKE; p.strokeWidth = .8f; p.color = if (dark) 0xB3E6EBFF.toInt() else 0xBF32323C.toInt()
        val s = Path(); s.moveTo(x(0f), y(0f)); for (i in 1..40) s.lineTo(x(i / 40f), y(i / 40f)); c.drawPath(s, p)
        p.style = Paint.Style.FILL
        for (i in 0 until n) {
            val ta = (i + .12f) / n; val tb = (i + .88f) / n
            val f = (rnd.nextFloat() - .5f) * 5; val z = 20f
            val q = Path()
            q.moveTo(x(ta), y(ta)); q.lineTo(x(tb), y(tb))
            q.quadTo(x(tb) + f + 3, y(tb) + z / 2, x(tb) + f, y(tb) + z)
            q.quadTo((x(ta) + x(tb)) / 2 + f, y(tb) + z + 3, x(ta) + f, y(ta) + z)
            q.quadTo(x(ta) + f - 3, y(ta) + z / 2, x(ta), y(ta)); q.close()
            p.color = cols[i % 5]; c.drawPath(q, p)
            p.color = 0x29000000
            for (j in 1..3) c.drawRect(x(ta) + 3, (y(ta) + y(tb)) / 2 + z * j / 4, x(tb) - 2, (y(ta) + y(tb)) / 2 + z * j / 4 + .6f, p)
        }
    }

    companion object {
        private val CLOUDS = arrayOf(floatArrayOf(.12f, .5f, 90f), floatArrayOf(.32f, .53f, 70f), floatArrayOf(.85f, .38f, 100f), floatArrayOf(.7f, .4f, 60f), floatArrayOf(.05f, .3f, 70f))
        private val PEAKS = arrayOf(floatArrayOf(.33f, 70f, 212f), floatArrayOf(.48f, 74f, 226f), floatArrayOf(.68f, 60f, 176f), floatArrayOf(.1f, 60f, 142f), floatArrayOf(.9f, 60f, 146f))
        private val DARK_FLAGS = intArrayOf(0xFF3F6FE0.toInt(), 0xFFE8ECF8.toInt(), 0xFFE2483F.toInt(), 0xFF36A566.toInt(), 0xFFF2BF3C.toInt())
        private val LIGHT_FLAGS = intArrayOf(0xFF1F63D6.toInt(), -1, 0xFFE0322B.toInt(), 0xFF1E9A53.toInt(), 0xFFFFC21F.toInt())

        @Volatile private var last: GlassScene? = null

        fun cached(dark: Boolean, w: Int, h: Int) = last?.takeIf { it.dark == dark && it.w == w && it.h == h }

        /** Takes a moment: call off the main thread. */
        @Synchronized
        fun make(dark: Boolean, w: Int, h: Int, density: Float): GlassScene =
            cached(dark, w, h) ?: GlassScene(dark, w, h).also { it.paint(density); last = it }
    }
}
