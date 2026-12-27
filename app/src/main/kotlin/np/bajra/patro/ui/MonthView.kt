package np.bajra.patro.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import np.bajra.patro.R
import np.bajra.patro.text.L10n
import kotlin.math.abs

/**
 * The month grid, drawn in a single View. All paints, rects and strings are prepared
 * outside onDraw (strings live in [MonthModel]); onDraw allocates nothing.
 *
 * Each day cell is exposed to accessibility services as a virtual view with a full description.
 */
class MonthView(context: Context) : View(context) {

    interface Listener {
        fun onDayTapped(epochDay: Long)
        fun onSwipe(forward: Boolean)
    }

    var listener: Listener? = null
    private var model: MonthModel? = null
    private var weekdayLabels: Array<String> = Array(7) { "" }
    private var weekendCols = BooleanArray(7)

    private val dp = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity

    private val cText = context.getColor(R.color.text)
    private val cSecondary = context.getColor(R.color.text_secondary)
    private val cHoliday = context.getColor(R.color.holiday)
    private val cAccent = context.getColor(R.color.accent)
    private val cOnAccent = context.getColor(R.color.on_accent)
    private val cDivider = context.getColor(R.color.divider)
    private val cFocus = context.getColor(R.color.focus)

    private val bsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 22 * sp; typeface = Typeface.DEFAULT_BOLD }
    private val adPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT; textSize = 11 * sp; color = cSecondary }
    private val tithiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 10.5f * sp; color = cSecondary }
    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 12 * sp; typeface = Typeface.DEFAULT_BOLD }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint().apply { color = cDivider; strokeWidth = 1f }
    private val focusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2 * dp; color = cFocus }

    private val headerH = 30 * dp
    private var cellW = 0f
    private var cellH = 0f
    private val rect = RectF()
    private val tmpRect = Rect()
    private var a11yFocused = -1
    private var selected = -1

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val i = dayIndexAt(e.x, e.y)
            if (i >= 0) { playSoundEffect(android.view.SoundEffectConstants.CLICK); tap(i) }
            return i >= 0
        }
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (e1 == null) return false
            val dx = e2.x - e1.x
            if (abs(dx) > 48 * dp && abs(vx) > abs(vy) * 1.2f) { listener?.onSwipe(dx < 0); return true }
            return false
        }
    })

    init {
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setModel(m: MonthModel, l: L10n, weekend: (Int) -> Boolean) {
        model = m
        weekdayLabels = Array(7) { l.weekdayShort(it) }
        weekendCols = BooleanArray(7) { weekend(it) }
        a11yFocused = -1
        requestLayout()
        invalidate()
        sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
    }

    /** Outlines a day (index = day - 1); -1 for none. */
    fun select(index: Int) {
        if (selected == index) return
        selected = index
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val rows = model?.rows ?: 5
        val cw = w / 7f
        // Tall rows, but in portrait leave room for the day card. In landscape the grid is inside a
        // ScrollView, which passes its own height as an UNSPECIFIED size: fit that if possible.
        var ch = cw * 1.25f
        val share = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) 1f else 0.6f
        val available = MeasureSpec.getSize(heightMeasureSpec) * share
        if (available > 0) ch = ch.coerceAtMost((available - headerH) / rows)
        ch = ch.coerceAtLeast(maxOf(56 * dp, 52 * sp))
        setMeasuredDimension(w, (headerH + ch * rows).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cellW = w / 7f
        cellH = (h - headerH) / (model?.rows ?: 5)
    }

    override fun onDraw(canvas: Canvas) {
        val m = model ?: return
        cellH = (height - headerH) / m.rows
        // Weekday header
        val hy = headerH / 2 - (headPaint.descent() + headPaint.ascent()) / 2
        for (c in 0 until 7) {
            headPaint.color = if (weekendCols[c]) cHoliday else cSecondary
            canvas.drawText(weekdayLabels[c], cellW * c + cellW / 2, hy, headPaint)
        }
        canvas.drawLine(0f, headerH, width.toFloat(), headerH, linePaint)

        for (i in 0 until m.days) {
            val pos = m.offset + i
            val col = pos % 7
            val row = pos / 7
            val left = col * cellW
            val top = headerH + row * cellH
            val cx = left + cellW / 2

            val today = i == m.todayIndex
            if (today) {
                rect.set(left + 3 * dp, top + 3 * dp, left + cellW - 3 * dp, top + cellH - 3 * dp)
                fillPaint.color = cAccent
                canvas.drawRoundRect(rect, 10 * dp, 10 * dp, fillPaint)
            }
            if (i == a11yFocused || (i == selected && !today)) {
                rect.set(left + 2 * dp, top + 2 * dp, left + cellW - 2 * dp, top + cellH - 2 * dp)
                canvas.drawRoundRect(rect, 10 * dp, 10 * dp, focusPaint)
            }

            val red = m.holiday[i] || m.weekend[i]
            bsPaint.color = if (today) cOnAccent else if (red) cHoliday else cText
            val bsY = top + cellH * 0.55f
            canvas.drawText(m.bsText[i], cx, bsY, bsPaint)

            adPaint.color = if (today) cOnAccent else cSecondary
            canvas.drawText(m.adText[i]!!, left + cellW - 7 * dp, top + 3 * dp + 11 * sp, adPaint)

            // Tithi name, squeezed horizontally if it doesn't fit.
            val tt = m.tithiText[i]!!
            val maxW = cellW - 8 * dp
            tithiPaint.color = if (today) cOnAccent else cSecondary
            tithiPaint.textScaleX = 1f
            val tw = tithiPaint.measureText(tt)
            if (tw > maxW) tithiPaint.textScaleX = maxW / tw
            canvas.drawText(tt, cx, top + cellH - 8 * dp, tithiPaint)

            if (m.hasEvent[i]) {
                fillPaint.color = if (today) cOnAccent else if (m.holiday[i]) cHoliday else cAccent
                // Under the number, or in the top left corner when the row is too short for that.
                if (cellH >= 66 * dp) canvas.drawCircle(cx, bsY + 7 * dp, 2.5f * dp, fillPaint)
                else canvas.drawCircle(left + 11 * dp, top + 11 * dp, 2.5f * dp, fillPaint)
            }
        }
        for (r in 1 until m.rows) {
            val y = headerH + r * cellH
            canvas.drawLine(0f, y, width.toFloat(), y, linePaint)
        }
    }

    private fun dayIndexAt(x: Float, y: Float): Int {
        val m = model ?: return -1
        if (y < headerH || cellW <= 0f) return -1
        val col = (x / cellW).toInt().coerceIn(0, 6)
        val row = ((y - headerH) / cellH).toInt()
        val i = row * 7 + col - m.offset
        return if (i in 0 until m.days) i else -1
    }

    private fun tap(i: Int) {
        val m = model ?: return
        listener?.onDayTapped(m.epochDayOf(i))
        sendVirtualEvent(i, AccessibilityEvent.TYPE_VIEW_CLICKED)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = gestures.onTouchEvent(event) || super.onTouchEvent(event)

    // ---------------------------------------------------------------- accessibility

    private fun cellBounds(i: Int, out: Rect) {
        val m = model ?: return
        val pos = m.offset + i
        val left = (pos % 7) * cellW
        val top = headerH + (pos / 7) * cellH
        out.set(left.toInt(), top.toInt(), (left + cellW).toInt(), (top + cellH).toInt())
    }

    private val a11yManager = context.getSystemService(AccessibilityManager::class.java)

    override fun dispatchHoverEvent(event: MotionEvent): Boolean {
        if (a11yManager?.isTouchExplorationEnabled == true) {
            val i = dayIndexAt(event.x, event.y)
            when (event.action) {
                MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> if (i >= 0 && i != hovered) {
                    if (hovered >= 0) sendVirtualEvent(hovered, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
                    hovered = i
                    sendVirtualEvent(i, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER)
                }
                MotionEvent.ACTION_HOVER_EXIT -> if (hovered >= 0) {
                    sendVirtualEvent(hovered, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT); hovered = -1
                }
            }
            if (i >= 0) return true
        }
        return super.dispatchHoverEvent(event)
    }

    private var hovered = -1

    private fun sendVirtualEvent(i: Int, type: Int) {
        if (a11yManager?.isEnabled != true || parent == null) return
        val ev = AccessibilityEvent.obtain(type)
        ev.packageName = context.packageName
        ev.className = "android.widget.Button"
        ev.setSource(this, i)
        model?.let { ev.contentDescription = it.description[i] }
        parent.requestSendAccessibilityEvent(this, ev)
    }

    private val provider = object : AccessibilityNodeProvider() {
        @Suppress("DEPRECATION")
        override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? {
            val m = model
            if (virtualViewId == HOST_VIEW_ID) {
                val info = AccessibilityNodeInfo.obtain(this@MonthView)
                onInitializeAccessibilityNodeInfo(info)
                if (m != null) {
                    for (i in 0 until m.days) info.addChild(this@MonthView, i)
                    info.contentDescription = m.title
                }
                return info
            }
            if (m == null || virtualViewId !in 0 until m.days) return null
            val info = AccessibilityNodeInfo.obtain(this@MonthView, virtualViewId)
            info.packageName = context.packageName
            info.className = "android.widget.Button"
            info.contentDescription = m.description[virtualViewId]
            info.setParent(this@MonthView)
            cellBounds(virtualViewId, tmpRect)
            info.setBoundsInParent(tmpRect)
            val loc = IntArray(2)
            getLocationOnScreen(loc)
            tmpRect.offset(loc[0], loc[1])
            info.setBoundsInScreen(tmpRect)
            info.isEnabled = true
            info.isClickable = true
            info.isFocusable = true
            info.isVisibleToUser = true
            info.isAccessibilityFocused = a11yFocused == virtualViewId
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
            info.addAction(
                if (a11yFocused == virtualViewId) AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS
                else AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS,
            )
            return info
        }

        override fun performAction(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
            if (virtualViewId == HOST_VIEW_ID) return performAccessibilityAction(action, arguments)
            val m = model ?: return false
            if (virtualViewId !in 0 until m.days) return false
            return when (action) {
                AccessibilityNodeInfo.ACTION_CLICK -> { tap(virtualViewId); true }
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> {
                    if (a11yFocused == virtualViewId) return false
                    a11yFocused = virtualViewId; invalidate()
                    sendVirtualEvent(virtualViewId, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED); true
                }
                AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> {
                    if (a11yFocused != virtualViewId) return false
                    a11yFocused = -1; invalidate()
                    sendVirtualEvent(virtualViewId, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED); true
                }
                else -> false
            }
        }
    }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = provider
}
