package np.bajra.patro.ui

import android.animation.ValueAnimator
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.View
import android.widget.FrameLayout
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.min
import np.bajra.patro.R

/**
 * Everything behind the content of the Liquid glass look: the scene, the glass panels and the bead on the
 * selected day. The panels are drawn once into a hardware layer and only again when they change; while the
 * bead or a ripple moves, just the area around it is redrawn.
 *
 * From Android 13 a shader bends the scene through the glass. Older versions get frosted panels.
 */
class Glass(context: Context) : FrameLayout(context) {
    private val dp = resources.displayMetrics.density
    private val skin = Skin.now
    private var scene: GlassScene? = null
    private var optics: Optics? = null
    private val back = Layer(context, false)
    private val front = Layer(context, true)

    /** Two large panels, then up to three bar shapes that melt into each other. In px. */
    private val panels = Array(5) { RectF() }

    // Bead: position (centre) and speed, sprung towards the target
    private val target = RectF()
    private var beadX = 0f; private var beadY = 0f; private var vx = 0f; private var vy = 0f
    private var visible = false
    private var last = 0L
    private var ticking = false
    private var ripX = 0f; private var ripY = 0f; private var ripT = -1f

    init {
        back.setLayerType(LAYER_TYPE_HARDWARE, null)
        addView(back); addView(front)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w == 0 || h == 0) return
        val ready = GlassScene.cached(skin.dark, w, h)
        if (ready != null) { use(ready); return }
        thread {
            val s = GlassScene.make(skin.dark, w, h, dp)
            Handler(Looper.getMainLooper()).post { if (width == w && height == h) { alpha = 0f; use(s); animate().alpha(1f).setDuration(250) } }
        }
    }

    private fun use(s: GlassScene) {
        scene = s
        optics = if (Build.VERSION.SDK_INT >= 33) ShaderOptics(s, dp, skin.dark) else FrostOptics(s, dp, skin.dark)
        optics!!.panels(panels)
        redraw()
    }

    private fun redraw() { back.invalidate(); front.invalidate() }

    fun setPanels(rects: List<RectF>) {
        var changed = false
        for (i in panels.indices) {
            val r = rects.getOrNull(i) ?: EMPTY
            if (panels[i] != r) { panels[i].set(r); changed = true }
        }
        if (changed) { optics?.panels(panels); redraw() }
    }

    /** Moves the bead to a cell (in this view's pixels), or hides it. */
    fun setMark(r: RectF?, jump: Boolean) {
        val was = visible
        visible = r != null
        if (r != null) {
            if (was && target == r) return
            target.set(r)
            if (!was || jump || !ValueAnimator.areAnimatorsEnabled()) { beadX = r.centerX(); beadY = r.centerY(); vx = 0f; vy = 0f }
            else { ripX = r.centerX(); ripY = r.centerY(); ripT = 0f; tick() }
        } else ripT = -1f
        front.invalidate()
    }

    private val frame = Choreographer.FrameCallback { now -> step(now) }

    private fun tick() {
        if (ticking) return
        ticking = true; last = 0
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun step(now: Long) {
        ticking = false
        if (!isAttachedToWindow) return
        val dt = if (last == 0L) .016f else min((now - last) / 1e9f, .032f)
        last = now
        val tx = target.centerX(); val ty = target.centerY()
        repeat(4) {
            val h = dt / 4
            vx += ((tx - beadX) * 260 - vx * 21) * h; beadX += vx * h
            vy += ((ty - beadY) * 260 - vy * 21) * h; beadY += vy * h
        }
        if (ripT >= 0) { ripT += dt; if (ripT > 1.5f) ripT = -1f }
        front.invalidate()
        if (visible && (ripT >= 0 || abs(tx - beadX) + abs(ty - beadY) > .3f || abs(vx) + abs(vy) > 6)) {
            ticking = true
            Choreographer.getInstance().postFrameCallback(frame)
        } else { beadX = tx; beadY = ty; vx = 0f; vy = 0f }
    }

    private val bead = RectF()

    private inner class Layer(ctx: Context, private val moving: Boolean) : View(ctx) {
        override fun onDraw(canvas: Canvas) {
            val o = optics ?: return
            if (!moving) { o.drawPanels(canvas, width.toFloat(), height.toFloat()); return }
            if (!visible) return
            // Stretches along its path and gets thinner across it, like a drop
            val sx = min(abs(vx) * .024f, 30 * dp); val sy = min(abs(vy) * .024f, 30 * dp)
            val w = target.width() + sx - sy * .22f; val h = target.height() + sy - sx * .22f
            bead.set(beadX - w / 2, beadY - h / 2, beadX + w / 2, beadY + h / 2)
            o.drawBead(canvas, bead, ripX, ripY, ripT)
        }
    }

    companion object { private val EMPTY = RectF() }

    /** How the glass is drawn. */
    private interface Optics {
        fun panels(p: Array<RectF>)
        fun drawPanels(c: Canvas, w: Float, h: Float)
        fun drawBead(c: Canvas, b: RectF, rx: Float, ry: Float, rt: Float)
    }

    /** Frosted panels from the blurred copy of the scene, for Android 8 to 12. */
    private class FrostOptics(private val s: GlassScene, private val dp: Float, private val dark: Boolean) : Optics {
        private var ps = arrayOf<RectF>()
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val blur = fitted(s.softer, s)
        private val sharp = fitted(s.sharp, s)
        private val r = RectF()

        override fun panels(p: Array<RectF>) { ps = Array(p.size) { RectF(p[it]) } }

        private fun radius(b: RectF) = min(34 * dp, min(b.width(), b.height()) / 2)

        override fun drawPanels(c: Canvas, w: Float, h: Float) {
            p.shader = sharp; p.color = -1; c.drawRect(0f, 0f, w, h, p)
            for (b in ps) if (!b.isEmpty) {
                val q = radius(b)
                for (i in 1..6) { // a soft shadow without a blur filter
                    r.set(b); r.offset(0f, 5 * dp); r.inset(-i * 1.8f * dp, -i * 1.8f * dp)
                    p.shader = null; p.color = 0x08001020; c.drawRoundRect(r, q + i * 1.8f * dp, q + i * 1.8f * dp, p)
                }
                p.shader = blur; p.color = -1; c.drawRoundRect(b, q, q, p)
                p.shader = LinearGradient(0f, b.top, 0f, b.bottom, if (dark) 0x8F16204A.toInt() else 0x8CFFFFFF.toInt(), if (dark) 0xA30A1030.toInt() else 0x4DFFFFFF, Shader.TileMode.CLAMP)
                c.drawRoundRect(b, q, q, p)
                rim(c, b, q)
            }
        }

        private fun rim(c: Canvas, b: RectF, q: Float) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * dp
            p.shader = LinearGradient(b.left, b.top, b.right, b.bottom, intArrayOf(if (dark) 0xB3FFFFFF.toInt() else -1, 0x40FFFFFF, if (dark) 0x80FFFFFF.toInt() else 0xE6FFFFFF.toInt()), null, Shader.TileMode.CLAMP)
            r.set(b); r.inset(.8f * dp, .8f * dp); c.drawRoundRect(r, q, q, p)
            p.style = Paint.Style.FILL; p.shader = null
        }

        override fun drawBead(c: Canvas, b: RectF, rx: Float, ry: Float, rt: Float) {
            val q = min(20 * dp, min(b.width(), b.height()) / 2)
            p.shader = null; p.color = if (dark) 0x33FFFFFF else 0x66FFFFFF
            c.drawRoundRect(b, q, q, p); rim(c, b, q)
        }
    }

    @TargetApi(33)
    private class ShaderOptics(s: GlassScene, private val dp: Float, dark: Boolean) : Optics {
        // Two instances, because uniforms belong to the shader and both layers can be drawn in one frame.
        private val still = shader(s, dark, 0f)
        private val moving = shader(s, dark, 1f)
        private val a = Paint().apply { shader = still }
        private val b = Paint().apply { shader = moving }

        private fun shader(s: GlassScene, dark: Boolean, top: Float) = RuntimeShader(AGSL).apply {
            setInputShader("A", fitted(s.sharp, s)); setInputShader("B", fitted(s.soft, s)); setInputShader("C", fitted(s.softer, s))
            setFloatUniform("dn", dp); setFloatUniform("dark", if (dark) 1f else 0f); setFloatUniform("top", top)
            setFloatUniform("bead", 0f, 0f, 0f, 0f); setFloatUniform("rip", 0f, 0f, -1f)
        }

        override fun panels(p: Array<RectF>) {
            for (sh in arrayOf(still, moving)) for (i in p.indices) sh.setFloatUniform("R$i", p[i].left / dp, p[i].top / dp, p[i].width() / dp, p[i].height() / dp)
        }

        override fun drawPanels(c: Canvas, w: Float, h: Float) = c.drawRect(0f, 0f, w, h, a)

        override fun drawBead(c: Canvas, b: RectF, rx: Float, ry: Float, rt: Float) {
            moving.setFloatUniform("bead", b.left / dp, b.top / dp, b.width() / dp, b.height() / dp)
            moving.setFloatUniform("rip", rx / dp, ry / dp, rt)
            val m = 16 * dp
            var l = b.left - m; var t = b.top - m; var r = b.right + m; var o = b.bottom + m
            if (rt >= 0) { val q = 210 * dp; l = min(l, rx - q); t = min(t, ry - q); r = maxOf(r, rx + q); o = maxOf(o, ry + q) }
            c.drawRect(l, t, r, o, this.b)
        }
    }
}

private fun fitted(b: Bitmap, s: GlassScene) = BitmapShader(b, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
    setLocalMatrix(Matrix().apply { setScale(s.w / b.width.toFloat(), s.h / b.height.toFloat()) })
    if (Build.VERSION.SDK_INT >= 33) filterMode = BitmapShader.FILTER_MODE_LINEAR
}

/** Works in dp. "top" = 1 draws only the bead and ripple area, transparent elsewhere. */
private const val AGSL = """
uniform shader A; uniform shader B; uniform shader C;
uniform float dn; uniform float dark; uniform float top;
uniform float4 R0; uniform float4 R1; uniform float4 R2; uniform float4 R3; uniform float4 R4;
uniform float4 bead; uniform float3 rip;
const float2 L = float2(-0.55, -0.835);

float box(float2 p, float4 r, float q) {
  if (r.z < 1.0) return 1e4;
  float2 h = r.zw * 0.5; q = min(q, min(h.x, h.y));
  float2 d = abs(p - r.xy - h) - h + q;
  return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - q;
}
float smin(float a, float b, float k) { float h = max(k - abs(a - b), 0.0) / k; return min(a, b) - h * h * k * 0.25; }
float panels(float2 p) {
  float d = min(box(p, R0, 34.0), box(p, R1, 34.0));
  if (R2.z < 1.0) return d;
  return min(d, smin(smin(box(p, R2, 28.0), box(p, R3, 28.0), 26.0), box(p, R4, 28.0), 26.0));
}
float beadAt(float2 p) { return box(p, bead, 20.0); }
float2 np(float2 p) { return normalize(float2(panels(p + float2(0.6, 0.0)) - panels(p - float2(0.6, 0.0)), panels(p + float2(0.0, 0.6)) - panels(p - float2(0.0, 0.6))) + 1e-5); }
float2 nb(float2 p) { return normalize(float2(beadAt(p + float2(0.6, 0.0)) - beadAt(p - float2(0.6, 0.0)), beadAt(p + float2(0.0, 0.6)) - beadAt(p - float2(0.0, 0.6))) + 1e-5); }

half3 look(float2 p, float r) {
  p *= dn;
  if (r < 3.0) return mix(A.eval(p).rgb, B.eval(p).rgb, half(r / 3.0));
  return mix(B.eval(p).rgb, C.eval(p).rgb, half(min((r - 3.0) / 7.0, 1.0)));
}
// Snell's law through a rounded edge: how far a ray lands from where it entered.
float bend(float d, float w, float th, float ior) {
  float u = 1.0 - clamp(-d / w, 0.0, 1.0);
  float u3 = u * u * u; float h = pow(max(1.0 - u3 * u, 1e-4), 0.25);
  float a = atan(min(u3 / (h * h * h) * th / w, 6.0));
  float b = asin(sin(a) / ior);
  return tan(a - b) * (h * th + th * 0.6);
}
float spec(float2 n, float d, float w) {
  float e = dot(n, L);
  float rim = smoothstep(-w, -w * 0.35, d) * smoothstep(0.6, -0.4, d);
  return rim * (pow(max(e, 0.0), 2.0) + 0.7 * pow(max(-e, 0.0), 3.0) + 0.16);
}
// Slow swell of the water's surface: its slope, and the light it focuses.
float2 swell(float2 p) {
  return float2(cos(p.x * 0.045 + 1.7 * sin(p.y * 0.021)) + 0.6 * cos(p.x * 0.083 - p.y * 0.05), cos(p.y * 0.052 + 1.4 * sin(p.x * 0.026)) + 0.6 * sin(p.y * 0.09 + p.x * 0.041));
}
float caustic(float2 p) {
  float2 q = p * 0.034; float2 i = q; float c = 1.0;
  for (int n = 0; n < 4; n++) {
    float t = 2.3 * (1.0 - 3.0 / float(n + 1));
    i = q + float2(cos(t - i.x) + sin(t + i.y), sin(t - i.y) + cos(t + i.x));
    c += 0.5 * (1.0 - abs(sin(i.x * 1.3 + i.y)));
  }
  return pow(clamp(c / 3.1, 0.0, 1.0), 5.0);
}
// A drop of water sitting on the glass.
half3 drop(half3 c, float2 p, float2 o, float r) {
  float2 v = p - o; v.y *= 0.9; float l = length(v);
  if (l > r + 5.0) return c;
  c *= half(1.0 - 0.30 * smoothstep(r + 4.0, r - 1.0, length(v - float2(1.2, 2.6))));
  float k = l / r; if (k > 1.06) return c;
  float2 m = v / max(l, 1e-3);
  half3 g = look(o - v * (1.5 + 2.6 * k * k), 1.2);
  g = g * half(1.12 - 0.42 * smoothstep(0.55, 1.0, k) * (0.6 + 0.4 * dot(m, L)));
  g += half(0.42 * smoothstep(0.35, 0.95, k) * pow(max(-dot(m, L), 0.0), 2.0));
  g += half(smoothstep(r * 0.24, r * 0.08, length(v - L * r * 0.52)));
  return mix(c, g, half(smoothstep(1.05, 0.95, k)));
}
half3 panel(float2 p) {
  float d = panels(p);
  if (d > 0.0) {
    float s = exp(-max(panels(p - float2(0.0, 10.0)), 0.0) / 12.0);
    return look(p, 0.0) * half(1.0 - s * mix(0.30, 0.42, dark));
  }
  float2 n = np(p);
  float w = 30.0, th = 46.0;
  float x = clamp(-d / w, 0.0, 1.0);
  float2 q = p + swell(p) * 3.2 * x;
  float ring = 0.0;
  if (rip.z >= 0.0) {
    float2 v = p - rip.xy; float r = length(v); float e = r - rip.z * 170.0;
    ring = sin(e * 0.24) * exp(-e * e / 700.0) * exp(-rip.z * 2.6) * smoothstep(205.0, 150.0, r);
    q += v / max(r, 1.0) * ring * 15.0;
  }
  float bl = mix(0.0, mix(3.6, 6.0, dark), smoothstep(0.2, 1.0, x));
  half3 g;
  g.r = look(q - n * bend(d, w, th, 1.40), bl).r;
  g.g = look(q - n * bend(d, w, th, 1.48), bl).g;
  g.b = look(q - n * bend(d, w, th, 1.58), bl).b;
  half y = dot(g, half3(0.3, 0.6, 0.1));
  g = mix(half3(y), g, 1.25);
  // Body of the glass: clear, just calm enough to read on
  half3 body = mix(half3(0.86, 0.985, 1.0), half3(0.045, 0.075, 0.19), half(dark));
  float t = mix(0.44, 0.52, dark) * mix(0.0, 1.0, smoothstep(0.05, 0.8, x));
  if (p.y > R2.y - 1.0 && R2.z > 1.0) t = mix(0.62, 0.60, dark) * smoothstep(0.0, 0.7, x);
  g = mix(g, body, half(t));
  g += half(caustic(q + ring * 10.0) * mix(0.28, 0.13, dark) * smoothstep(0.1, 0.9, x));
  g += half(ring * mix(0.16, 0.12, dark));
  // Thick edges take on the colour of water, and gather light on the side away from the sun
  g *= mix(mix(half3(0.42, 0.74, 0.82), half3(0.72, 0.80, 0.95), half(dark)), half3(1.0), half(smoothstep(-0.05, 0.62, x)));
  g += half(smoothstep(0.02, 0.3, x) * smoothstep(0.9, 0.3, x) * pow(max(-dot(n, L), 0.0), 1.6) * mix(0.42, 0.16, dark));
  float4 r = p.y < R0.y + R0.w ? R0 : R1;
  if (p.x > R1.x && R1.x > R0.x + R0.z - 2.0) r = R1;
  float ly = p.y - r.y;
  g += half(mix(0.20, 0.07, dark) * smoothstep(64.0, 4.0, ly + 10.0 * sin((p.x - r.x) / r.z * 3.14)) * smoothstep(0.1, 0.4, x) * step(p.y, R1.y + R1.w));
  g += half(spec(n, d, 2.8) * mix(1.1, 0.8, dark));
  if (R0.w > 200.0) {
    g = drop(g, p, R0.xy + float2(R0.z - 40.0, R0.w - 24.0), 9.0);
    g = drop(g, p, R0.xy + float2(R0.z - 62.0, R0.w - 17.0), 4.5);
    g = drop(g, p, R0.xy + float2(R0.z - 23.0, R0.w - 45.0), 5.5);
    g = drop(g, p, R0.xy + float2(30.0, 40.0 + 34.0), 6.5);
    g = drop(g, p, R0.xy + float2(17.0, 40.0 + 52.0), 3.5);
  }
  return clamp(g, 0.0, 1.0);
}
half4 main(float2 f) {
  float2 p = f / dn;
  if (top < 0.5) return half4(panel(p), 1.0);
  float d = beadAt(p);
  float o = panels(p);
  if (d > 0.0) {
    if (o > 0.0 || (rip.z < 0.0 && d > 14.0)) return half4(0.0);
    half3 c = panel(p);
    c *= half(1.0 - 0.24 * exp(-max(beadAt(p - float2(0.0, 5.0)), 0.0) / 5.0));
    return half4(c, 1.0);
  }
  float2 n = nb(p); float w = 15.0, th = 26.0;
  half3 c;
  c.r = panel(p - n * bend(d, w, th, 1.36)).r;
  c.g = panel(p - n * bend(d, w, th, 1.48)).g;
  c.b = panel(p - n * bend(d, w, th, 1.64)).b;
  float x = clamp(-d / w, 0.0, 1.0);
  c = mix(c, half3(1.0), half(mix(0.30, 0.10, dark) * smoothstep(0.1, 1.0, x)));
  c *= mix(mix(half3(0.40, 0.68, 0.78), half3(0.8), half(dark)), half3(1.0), half(smoothstep(0.0, 0.7, x)));
  c += half(smoothstep(0.05, 0.35, x) * smoothstep(1.0, 0.35, x) * pow(max(-dot(n, L), 0.0), 1.5) * mix(0.5, 0.2, dark));
  c += half(spec(n, d, 2.4) * 1.2);
  return half4(clamp(c, 0.0, 1.0), 1.0) * half(smoothstep(0.0, -0.8, d));
}
"""
