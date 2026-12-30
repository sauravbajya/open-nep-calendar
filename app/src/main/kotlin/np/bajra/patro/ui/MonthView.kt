package np.bajra.patro.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import android.view.animation.DecelerateInterpolator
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
        /** The month before (-1) or after (+1) the current one, or null at the end of the range. */
        fun neighbour(delta: Int): MonthModel?
        /** The neighbouring month has slid fully into view and should become the current one. */
        fun onMonthSettled(delta: Int)
    }

    var listener: Listener? = null
    private var model: MonthModel? = null
    private var weekdayLabels: Array<String> = Array(7) { "" }
    private var weekendCols = BooleanArray(7)

    private val dp = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity

    private val skin = Skin.now
    private val art = CellArt(skin, resources.displayMetrics)
    private val ruled = skin.look == Look.CLASSIC

    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; textSize = skin.size(12f); typeface = skin.bold
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint().apply { color = skin.color(R.attr.line); strokeWidth = 1f }
    /** Weekday pills of the Catppuccin look. */
    private val pills = if (skin.look != Look.CATPPUCCIN) null
        else if (skin.dark) intArrayOf(0x33FAB387, 0x33F9E2AF, 0x33A6E3A1, 0x3394E2D5, 0x3389B4FA, 0x33CBA6F7, 0x33F38BA8)
        else intArrayOf(0x30FE640B, 0x30DF8E1D, 0x3040A02B, 0x30179299, 0x301E66F5, 0x308839EF, 0x30D20F39)

    /** Told where the selected day is (null: none in view), for looks that draw the selection behind the grid. */
    var onMark: ((RectF?, Boolean) -> Unit)? = null
    private val markRect = RectF()

    private val headerH = (if (skin.look == Look.CATPPUCCIN || skin.look == Look.EIGHT_BIT) 36 else 30) * dp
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
    })

    init {
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setModel(m: MonthModel, l: L10n, weekend: (Int) -> Boolean) {
        model = m
        settle?.cancel()
        dragging = false; dragX = 0f; neighbour = null; neighbourDelta = 0
        weekdayLabels = Array(7) { l.weekdayShort(it) }
        // The pixel font breaks up ङ्ग, so it gets the other common spelling.
        if (skin.look == Look.EIGHT_BIT && l.nepali) weekdayLabels[2] = "मंगल"
        weekendCols = BooleanArray(7) { weekend(it) }
        a11yFocused = -1
        requestLayout()
        invalidate()
        mark(true)
        sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
    }

    /** Outlines a day (index = day - 1); -1 for none. */
    fun select(index: Int) {
        if (selected == index) return
        selected = index
        invalidate()
        mark(false)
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
        ch = ch.coerceAtLeast(if (skin.look == Look.EIGHT_BIT) maxOf(68 * dp, 62 * sp) else maxOf(56 * dp, 52 * sp))
        setMeasuredDimension(w, (headerH + ch * rows).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cellW = w / 7f
        cellH = (h - headerH) / (model?.rows ?: 5)
        mark(true)
    }

    override fun onDraw(canvas: Canvas) {
        val m = model ?: return
        cellH = (height - headerH) / m.rows
        // Weekday header
        val hy = headerH / 2 - (headPaint.descent() + headPaint.ascent()) / 2
        for (c in 0 until 7) {
            if (pills != null) {
                rect.set(cellW * c + 3 * dp, headerH / 2 - 12 * dp, cellW * (c + 1) - 3 * dp, headerH / 2 + 12 * dp)
                fillPaint.color = pills[c]
                canvas.drawRoundRect(rect, 12 * dp, 12 * dp, fillPaint)
                headPaint.color = art.ink
            } else headPaint.color = if (weekendCols[c]) art.holiday else art.ink2
            headPaint.textScaleX = 1f
            val tw = headPaint.measureText(weekdayLabels[c])
            if (tw > cellW - 4 * dp) headPaint.textScaleX = (cellW - 4 * dp) / tw
            canvas.drawText(weekdayLabels[c], cellW * c + cellW / 2, hy, headPaint)
        }
        if (ruled) for (r in 0 until m.rows) {
            val y = headerH + r * cellH
            canvas.drawLine(0f, y, width.toFloat(), y, linePaint)
        }
        drawDays(canvas, m, dragX, current = true)
        val side = neighbour
        if (side != null && dragX != 0f) drawDays(canvas, side, dragX + if (dragX < 0) width else -width, current = false)
    }

    /** Draws one month's days shifted by [dx]; a neighbouring month is fitted to the current height. */
    private fun drawDays(canvas: Canvas, m: MonthModel, dx: Float, current: Boolean) {
        val cellH = (height - headerH) / m.rows
        for (i in 0 until m.days) {
            val pos = m.offset + i
            val left = dx + pos % 7 * cellW
            if (left > width || left < -cellW) continue
            art.draw(
                canvas, left, headerH + pos / 7 * cellH, cellW, cellH, m.bsText[i], m.adText[i]!!, m.tithiText[i]!!, m.tithiValue[i],
                isToday = i == m.todayIndex, isSelected = current && i == selected, isFocused = current && i == a11yFocused,
                isRed = m.holiday[i] || m.weekend[i], hasEvent = m.hasEvent[i], eventHoliday = m.holiday[i],
            )
        }
    }

    fun remark() = mark(true)

    /** Reports the selected cell to [onMark]. */
    private fun mark(jump: Boolean) {
        val f = onMark ?: return
        val m = model
        if (m == null || selected !in 0 until m.days || dragX != 0f || cellW <= 0f) { f(null, jump); return }
        val pos = m.offset + selected
        val cx = (pos % 7 + 0.5f) * cellW
        val ch = (height - headerH) / m.rows
        val cy = headerH + (pos / 7 + 0.5f) * ch
        val hh = minOf(ch - 2 * dp, 62 * dp) / 2
        markRect.set(cx - 25 * dp, cy - hh, cx + 25 * dp, cy + hh)
        f(markRect, jump)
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

    // ---------------------------------------------------------------- swiping between months

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var velocity: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var dragX = 0f
    private var neighbour: MonthModel? = null
    private var neighbourDelta = 0
    private var settle: ValueAnimator? = null

    /** Loads the month on the side being revealed (once per direction). */
    private fun reveal(delta: Int) {
        if (neighbourDelta == delta) return
        neighbourDelta = delta
        neighbour = listener?.neighbour(delta)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            settle?.end() // finish a running slide first, so quick swipes and taps are not lost
            downX = event.x; downY = event.y
            velocity?.recycle()
            velocity = VelocityTracker.obtain()
        }
        velocity?.addMovement(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                if (!dragging && abs(dx) > slop && abs(dx) > abs(event.y - downY)) {
                    dragging = true
                    parent.requestDisallowInterceptTouchEvent(true)
                    downX += if (dx > 0) slop else -slop // start from zero, without a jump
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    gestures.onTouchEvent(cancel) // no longer a tap
                    cancel.recycle()
                }
                if (dragging) {
                    val x = (event.x - downX).coerceIn(-width.toFloat(), width.toFloat())
                    if (x != 0f) reveal(if (x < 0) 1 else -1)
                    if (dragX == 0f && x != 0f) onMark?.invoke(null, false)
                    dragX = if (neighbour == null) x * 0.25f else x // resist at the end of the range
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val v = velocity
                velocity = null
                v?.computeCurrentVelocity(1000)
                val vx = v?.xVelocity ?: 0f
                v?.recycle()
                if (dragging) {
                    dragging = false
                    val flung = abs(vx) > 400 * dp
                    val go = event.actionMasked == MotionEvent.ACTION_UP && neighbour != null &&
                        (if (flung) (vx < 0) == (dragX < 0) else abs(dragX) > width / 3f)
                    slide(if (go) neighbourDelta else 0)
                    return true
                }
            }
        }
        return gestures.onTouchEvent(event) || super.onTouchEvent(event)
    }

    /** Slides to the next (+1) or previous (-1) month, e.g. from the arrow buttons. */
    fun slideTo(delta: Int) {
        settle?.end()
        reveal(delta)
        if (neighbour != null) slide(delta)
    }

    private fun slide(delta: Int) {
        val target = -delta * width.toFloat()
        onMark?.invoke(null, false)
        val left = abs(target - dragX) / width.coerceAtLeast(1)
        var cancelled = false
        settle = ValueAnimator.ofFloat(dragX, target).apply {
            duration = (90 + 160 * left).toLong()
            interpolator = DecelerateInterpolator()
            addUpdateListener { dragX = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    settle = null
                    if (cancelled) return
                    if (delta != 0) listener?.onMonthSettled(delta) // sets the new model, which resets the drag
                    else { dragX = 0f; neighbour = null; neighbourDelta = 0; invalidate(); mark(true) }
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        settle?.cancel()
        super.onDetachedFromWindow()
    }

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
