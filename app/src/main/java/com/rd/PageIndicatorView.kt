package com.rd

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import dev.shoreninth.rine.R

/**
 * 页面指示器（重写版，替代原版内置的 PageIndicatorView 库）。
 * 支持：圆点数量/选中项/半径/间距/颜色/描边/横竖方向/自动显隐/淡出/点击滑动跳页。
 */
class PageIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), ViewPager.OnPageChangeListener, ViewPager.OnAdapterChangeListener {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var count = 0
    private var selection = 0
    private var radius = dp(6f)
    private var padding = dp(4f)
    private var strokeWidth = 0f
    private var selectedColor = Color.WHITE
    private var unselectedColor = Color.parseColor("#66FFFFFF")
    private var animationDuration = 250L
    private var orientation = ORIENTATION_HORIZONTAL
    private var autoVisibility = false
    private var fadeOnIdle = false
    private var idleDuration = 3000L
    private var interactiveAnimation = false
    private var dynamicCount = false
    private var scaleFactor = 0.7f

    private var viewPager: ViewPager? = null
    private var idleRunnable: Runnable? = null

    private var animProgress = 1f
    private var animFrom = 0
    private var animTo = 0

    init {
        if (attrs != null) readAttrs(attrs)
    }

    private fun readAttrs(attrs: AttributeSet) {
        val ta = context.obtainStyledAttributes(attrs, R.styleable.PageIndicatorView)
        radius = ta.getDimension(R.styleable.PageIndicatorView_piv_radius, radius)
        padding = ta.getDimension(R.styleable.PageIndicatorView_piv_padding, padding)
        strokeWidth = ta.getDimension(R.styleable.PageIndicatorView_piv_strokeWidth, 0f)
        selectedColor = ta.getColor(R.styleable.PageIndicatorView_piv_selectedColor, selectedColor)
        unselectedColor = ta.getColor(R.styleable.PageIndicatorView_piv_unselectedColor, unselectedColor)
        animationDuration = ta.getInt(R.styleable.PageIndicatorView_piv_animationDuration, animationDuration.toInt()).toLong()
        autoVisibility = ta.getBoolean(R.styleable.PageIndicatorView_piv_autoVisibility, false)
        fadeOnIdle = ta.getBoolean(R.styleable.PageIndicatorView_piv_fadeOnIdle, false)
        idleDuration = ta.getInt(R.styleable.PageIndicatorView_piv_idleDuration, 3000).toLong()
        interactiveAnimation = ta.getBoolean(R.styleable.PageIndicatorView_piv_interactiveAnimation, false)
        dynamicCount = ta.getBoolean(R.styleable.PageIndicatorView_piv_dynamicCount, false)
        scaleFactor = ta.getFloat(R.styleable.PageIndicatorView_piv_scaleFactor, 0.7f)
        orientation = ta.getInt(R.styleable.PageIndicatorView_piv_orientation, ORIENTATION_HORIZONTAL)
        count = ta.getInt(R.styleable.PageIndicatorView_piv_count, 0)
        selection = ta.getInt(R.styleable.PageIndicatorView_piv_select, 0)
        val vpId = ta.getResourceId(R.styleable.PageIndicatorView_piv_viewPager, 0)
        ta.recycle()
        if (vpId != 0) {
            // 延迟绑定：父布局完成 inflate 后通过 setViewPager 绑定更可靠
            post { (parent as? View)?.findViewById<ViewPager>(vpId)?.let { setViewPager(it) } }
        }
        updateVisibility()
    }

    // ---------------- 对外 API ----------------

    fun setViewPager(pager: ViewPager?) {
        releaseViewPager()
        viewPager = pager
        pager ?: return
        pager.addOnPageChangeListener(this)
        pager.addOnAdapterChangeListener(this)
        if (dynamicCount) setCount(pager.adapter?.count ?: 0)
        selection = pager.currentItem
        updateVisibility()
        invalidate()
    }

    fun releaseViewPager() {
        viewPager?.let {
            it.removeOnPageChangeListener(this)
            it.removeOnAdapterChangeListener(this)
        }
        viewPager = null
    }

    fun setCount(newCount: Int) {
        count = newCount.coerceAtLeast(0)
        if (selection >= count) selection = (count - 1).coerceAtLeast(0)
        updateVisibility()
        requestLayout()
        invalidate()
    }

    fun setSelection(index: Int) {
        selection = index.coerceIn(0, (count - 1).coerceAtLeast(0))
        invalidate()
    }

    fun getSelection(): Int = selection

    fun setSelectedColor(color: Int) {
        selectedColor = color
        invalidate()
    }

    fun setUnselectedColor(color: Int) {
        unselectedColor = color
        invalidate()
    }

    fun setRadius(radiusDp: Int) {
        radius = dp(radiusDp.toFloat())
        requestLayout()
        invalidate()
    }

    fun setPadding(paddingDp: Int) {
        padding = dp(paddingDp.toFloat())
        requestLayout()
        invalidate()
    }

    fun setAnimationDuration(duration: Int) {
        animationDuration = duration.toLong()
    }

    fun setAutoVisibility(auto: Boolean) {
        autoVisibility = auto
        updateVisibility()
    }

    fun setDynamicCount(dynamic: Boolean) {
        dynamicCount = dynamic
        if (dynamic) setCount(viewPager?.adapter?.count ?: 0)
    }

    fun setFadeOnIdle(fade: Boolean) {
        fadeOnIdle = fade
        if (fade) scheduleIdleHide() else animate().alpha(1f).setDuration(250).start()
    }

    fun setIdleDuration(duration: Int) {
        idleDuration = duration.toLong()
    }

    fun setInteractiveAnimation(interactive: Boolean) {
        interactiveAnimation = interactive
    }

    /** 原版兼容：动画更新状态。 */
    fun updateState() {
        invalidate()
    }

    /** 原版兼容：淡出隐藏（如查看图片时）。 */
    fun hideWithAnimation() {
        animate().alpha(0f).setDuration(250).start()
    }

    // ---------------- ViewPager 回调 ----------------

    override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
        if (!interactiveAnimation) return
        invalidate()
    }

    override fun onPageSelected(position: Int) {
        selection = position
        scheduleIdleHide()
        invalidate()
    }

    override fun onPageScrollStateChanged(state: Int) {}

    override fun onAdapterChanged(pager: ViewPager, oldAdapter: PagerAdapter?, newAdapter: PagerAdapter?) {
        if (dynamicCount) setCount(newAdapter?.count ?: 0)
    }

    // ---------------- 绘制 ----------------

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (count <= 0) {
            setMeasuredDimension(measuredSize(widthMeasureSpec), measuredSize(heightMeasureSpec))
            return
        }
        val item = (radius * 2 + padding * 2).toInt()
        val content = if (orientation == ORIENTATION_HORIZONTAL) {
            count * item
        } else {
            count * item
        }
        val desired = content + padding.toInt() * 2
        val w = resolveSize(desired, widthMeasureSpec)
        val h = resolveSize(if (orientation == ORIENTATION_HORIZONTAL) desired else desired, heightMeasureSpec)
        setMeasuredDimension(
            if (orientation == ORIENTATION_HORIZONTAL) w else desired,
            if (orientation == ORIENTATION_HORIZONTAL) desired else h
        )
    }

    private fun measuredSize(spec: Int): Int = if (MeasureSpec.getMode(spec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(spec) else dp(16f).toInt()

    override fun onDraw(canvas: Canvas) {
        if (count <= 0) return
        val item = radius * 2 + padding * 2
        val total = item * count
        var cx = (width - total) / 2f + radius + padding
        var cy = height / 2f
        if (orientation != ORIENTATION_HORIZONTAL) {
            cx = width / 2f
            cy = (height - total) / 2f + radius + padding
        }
        for (i in 0 until count) {
            val selected = i == selection
            paint.style = if (strokeWidth > 0f && !selected) Paint.Style.STROKE else Paint.Style.FILL
            paint.strokeWidth = strokeWidth
            paint.color = if (selected) selectedColor else unselectedColor
            val r = if (selected) radius else radius * scaleFactor
            canvas.drawCircle(cx, cy, r, paint)
            if (orientation == ORIENTATION_HORIZONTAL) cx += item else cy += item
        }
    }

    // ---------------- 交互与可见性 ----------------

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val pager = viewPager ?: return super.onTouchEvent(event)
        if (!interactiveAnimation && !isClickable) return super.onTouchEvent(event)
        if (event.action == MotionEvent.ACTION_UP && count > 0) {
            val item = radius * 2 + padding * 2
            val total = item * count
            val x = if (orientation == ORIENTATION_HORIZONTAL) {
                event.x - (width - total) / 2f
            } else {
                event.y - (height - total) / 2f
            }
            val index = (x / item).toInt().coerceIn(0, count - 1)
            pager.setCurrentItem(index, true)
            performClick()
            return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun updateVisibility() {
        if (autoVisibility) {
            visibility = if (count > 1) View.VISIBLE else View.GONE
        }
        if (fadeOnIdle) scheduleIdleHide()
    }

    private fun scheduleIdleHide() {
        if (!fadeOnIdle) return
        idleRunnable?.let { HANDLER.removeCallbacks(it) }
        animate().alpha(1f).setDuration(200).start()
        val r = Runnable {
            animate().alpha(0f).setDuration(300).start()
        }
        idleRunnable = r
        HANDLER.postDelayed(r, idleDuration)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        releaseViewPager()
        idleRunnable?.let { HANDLER.removeCallbacks(it) }
    }

    override fun onSaveInstanceState(): Parcelable? = super.onSaveInstanceState()

    override fun onRestoreInstanceState(state: Parcelable?) {
        super.onRestoreInstanceState(state)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    companion object {
        private const val ORIENTATION_HORIZONTAL = 0
        private const val ORIENTATION_VERTICAL = 1
        private val HANDLER = Handler(Looper.getMainLooper())
    }
}
