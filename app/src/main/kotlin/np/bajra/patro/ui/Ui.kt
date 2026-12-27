package np.bajra.patro.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import np.bajra.patro.R
import np.bajra.patro.data.SourceRef
import np.bajra.patro.text.L10n

/** Tiny helpers for building views in code (no XML layouts, no inflation cost). */
object Ui {
    fun dp(ctx: Context, v: Float) = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun text(ctx: Context, s: CharSequence = "", sizeSp: Float = 15f, color: Int = R.color.text, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setTextColor(ctx.getColor(color))
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    fun button(ctx: Context, label: CharSequence, borderless: Boolean = true, onClick: (View) -> Unit): TextView =
        text(ctx, label, 15f, R.color.accent, bold = true).apply {
            gravity = Gravity.CENTER
            minWidth = dp(ctx, 48f)
            minHeight = dp(ctx, 48f)
            val p = dp(ctx, 12f)
            setPadding(p, 0, p, 0)
            val tv = TypedValue()
            ctx.theme.resolveAttribute(
                if (borderless) android.R.attr.selectableItemBackgroundBorderless else android.R.attr.selectableItemBackground, tv, true,
            )
            setBackgroundResource(tv.resourceId)
            isClickable = true
            isFocusable = true
            setOnClickListener(onClick)
        }

    fun vertical(ctx: Context, padDp: Float = 0f) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        val p = dp(ctx, padDp); setPadding(p, p, p, p)
    }

    /** A rounded panel that groups related content. */
    fun card(ctx: Context) = vertical(ctx, 16f).apply { background = rounded(ctx, 16f, R.color.surface, R.color.divider) }

    fun rounded(ctx: Context, radiusDp: Float, fill: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(ctx.getColor(fill))
        cornerRadius = dp(ctx, radiusDp).toFloat()
        if (stroke != null) setStroke(dp(ctx, 1f), ctx.getColor(stroke))
    }

    fun horizontal(ctx: Context) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun lp(w: Int = LinearLayout.LayoutParams.MATCH_PARENT, h: Int = LinearLayout.LayoutParams.WRAP_CONTENT, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight)

    fun sourceLabel(l: L10n, ref: SourceRef) = when (ref.kind) {
        SourceRef.Kind.BUILT_IN -> l.builtIn
        SourceRef.Kind.USER -> l.userEdit
        SourceRef.Kind.SOURCE -> ref.label
    }
}
