package np.bajra.patro.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import np.bajra.patro.R
import np.bajra.patro.data.SourceRef
import np.bajra.patro.text.L10n

/** Tiny helpers for building views in code (no XML layouts, no inflation cost). Colours are attributes of the look. */
object Ui {
    val skin get() = Skin.now

    fun dp(ctx: Context, v: Float) = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun color(attr: Int) = skin.color(attr)

    fun text(ctx: Context, s: CharSequence = "", sizeSp: Float = 15f, color: Int = R.attr.ink, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_PX, skin.size(sizeSp))
            setTextColor(color(color))
            if (skin.look == Look.EIGHT_BIT) setLineSpacing(0f, if (sizeSp >= 19f) 0.95f else 1.05f)
            if (skin.face != null) typeface = skin.face else if (bold) typeface = skin.bold
        }

    fun button(ctx: Context, label: CharSequence, borderless: Boolean = true, color: Int = R.attr.accent, onClick: (View) -> Unit): TextView =
        text(ctx, label, 15f, color, bold = true).apply {
            gravity = Gravity.CENTER
            minWidth = dp(ctx, 48f)
            minHeight = dp(ctx, 48f)
            val p = dp(ctx, 12f)
            setPadding(p, 0, p, 0)
            touchable(borderless, onClick)
        }

    /** An icon button; the caller sets its contentDescription. */
    fun icon(ctx: Context, res: Int, tint: Int, onClick: (View) -> Unit) = ImageView(ctx).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tint)
        scaleType = ImageView.ScaleType.CENTER
        minimumWidth = dp(ctx, 44f); minimumHeight = dp(ctx, 48f)
        touchable(true, onClick)
    }

    private fun View.touchable(borderless: Boolean, onClick: (View) -> Unit) {
        val tv = TypedValue()
        context.theme.resolveAttribute(
            if (borderless) android.R.attr.selectableItemBackgroundBorderless else android.R.attr.selectableItemBackground, tv, true,
        )
        setBackgroundResource(tv.resourceId)
        isClickable = true
        isFocusable = true
        setOnClickListener(onClick)
    }

    /** Fills a button with a shape and keeps its touch feedback. */
    fun <T : View> T.filled(shape: GradientDrawable): T = apply {
        background = RippleDrawable(ColorStateList.valueOf(0x33808080), shape, null)
    }

    fun vertical(ctx: Context, padDp: Float = 0f) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        val p = dp(ctx, padDp); setPadding(p, p, p, p)
    }

    /** A panel that groups related content, in the shape of the look. */
    fun card(ctx: Context) = vertical(ctx, 16f).also { raise(it) }

    /**
     * Lifts [v] off the background: a soft shadow with a light upper edge, or a solid shadow in the looks that
     * imitate print and pixels. Without depth it is a flat card with a thin line. Call it after setting the padding.
     */
    fun raise(v: View, fill: Int = color(R.attr.surface), radiusDp: Float = skin.look.radius, stroke: Int? = null, strokeDp: Float = 1f) {
        val ctx = v.context
        val hard = when (skin.look) { Look.RETRO -> 5f; Look.EIGHT_BIT -> 4f; else -> 0f }.let { if (skin.depth) it else 0f }
        if (skin.look == Look.EIGHT_BIT) v.background = Art.PixelBox(fill, color(R.attr.line), dp(ctx, 3f), dp(ctx, hard))
        else v.background = Art.Raised(ctx, fill, radiusDp, stroke, strokeDp, hard)
        if (hard > 0) v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight + dp(ctx, hard), v.paddingBottom + dp(ctx, hard))
        else v.elevation = lift(ctx, if (skin.dark) 8f else 6f)
    }

    /** Elevation in px: none when the calendar is flat. */
    fun lift(ctx: Context, v: Float) = if (skin.depth) dp(ctx, v).toFloat() else 0f

    fun rounded(ctx: Context, radiusDp: Float, fill: Int, stroke: Int? = null) = solid(ctx, radiusDp, color(fill)).apply {
        if (stroke != null) setStroke(dp(ctx, if (skin.look == Look.JADE) 2f else 1f), color(stroke))
    }

    fun solid(ctx: Context, radiusDp: Float, argb: Int) = GradientDrawable().apply {
        setColor(argb)
        cornerRadius = dp(ctx, radiusDp).toFloat()
    }

    fun horizontal(ctx: Context) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun lp(w: Int = LinearLayout.LayoutParams.MATCH_PARENT, h: Int = LinearLayout.LayoutParams.WRAP_CONTENT, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight)

    fun LinearLayout.LayoutParams.margins(ctx: Context, l: Float = 0f, t: Float = 0f, r: Float = 0f, b: Float = 0f) = apply {
        setMargins(dp(ctx, l), dp(ctx, t), dp(ctx, r), dp(ctx, b))
    }

    /** Left, top, right and bottom of the system bars and display cutout. */
    fun bars(insets: WindowInsets): IntArray = if (android.os.Build.VERSION.SDK_INT >= 30) {
        insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { intArrayOf(it.left, it.top, it.right, it.bottom) }
    } else {
        @Suppress("DEPRECATION") intArrayOf(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
    }

    fun sourceLabel(l: L10n, ref: SourceRef) = when (ref.kind) {
        SourceRef.Kind.BUILT_IN -> l.builtIn
        SourceRef.Kind.USER -> l.userEdit
        SourceRef.Kind.SOURCE -> ref.label
    }
}
