package dev.shoreninth.rine.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetUtils

/**
 * 横向滚动指示条（原版 com.cxincx.xxjz.widget.HorizontalScrollBar）。
 *
 * 一条自绘的"总长 + 当前可视比例"小横条，绑到横向 RecyclerView 后随滚动刷新。
 * 宽度固定 80dp（`setScrollBarTotalLength` 可改），高度 = 上下 padding + 条高。
 *
 * 属性：
 * - app:scrollBarBackground  轨道颜色（默认 0x1A000000）
 * - app:scrollBarProgress    进度颜色（默认 0xFF6200EE）
 * - app:scrollBarHeight      条高（默认 4dp）
 * - app:scrollBarCornerRadius 圆角（默认 2dp）
 * - app:scrollBarPadding     上下内边距（默认 8dp）
 *
 * 用法：`scrollBar.a(recyclerView)`（原版方法名），或语义化的 `attachTo(...)`
 */
open class HorizontalScrollBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackRect = RectF()
    private val thumbRect = RectF()
    private val trackPath = Path()
    private val thumbPath = Path()

    private var backgroundColor: Int = DEFAULT_BACKGROUND_COLOR
    private var progressColor: Int = DEFAULT_PROGRESS_COLOR
    private var barHeight: Int = dp(4f)
    private var cornerRadius: Float = dp(2f).toFloat()
    private var barPadding: Int = dp(8f)

    /** 当前滚动进度 0..1（原版字段 l，对外是 getProgress()）。 */
    private var progressValue: Float = 0f

    private var scrollRange: Int = 0
    private var viewportWidth: Int = 0
    private var recyclerView: RecyclerView? = null

    private val scrollListener = object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            d()
        }
    }

    init {
        if (attrs != null) {
            // attrs.xml 只有 <attr>、没有 declare-styleable，按 attr id 读取
            val a = context.obtainStyledAttributes(
                attrs,
                intArrayOf(
                    R.attr.scrollBarBackground,
                    R.attr.scrollBarProgress,
                    R.attr.scrollBarHeight,
                    R.attr.scrollBarCornerRadius,
                    R.attr.scrollBarPadding
                )
            )
            backgroundColor = a.getColor(0, backgroundColor)
            progressColor = a.getColor(1, progressColor)
            barHeight = a.getDimensionPixelSize(2, barHeight)
            cornerRadius = a.getDimension(3, cornerRadius)
            barPadding = a.getDimensionPixelSize(4, barPadding)
            a.recycle()
        }
        backgroundPaint.color = backgroundColor
        backgroundPaint.style = Paint.Style.FILL
        progressPaint.color = progressColor
        progressPaint.style = Paint.Style.FILL
        minimumWidth = dp(80f)
    }

    private fun dp(value: Float): Int = WidgetUtils.dp(context, value)

    /** 绑定横向 RecyclerView，滚动 / 布局变化时自动刷新（原版 a(RecyclerView)）。 */
    fun a(recyclerView: RecyclerView) {
        this.recyclerView = recyclerView
        recyclerView.addOnScrollListener(scrollListener)
        recyclerView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> d() }
    }

    /** 同 [a]，语义化命名。 */
    fun attachTo(recyclerView: RecyclerView) = a(recyclerView)

    /** 重新计算进度并重绘（原版 d()）。 */
    fun d() {
        val recycler = recyclerView ?: return
        scrollRange = recycler.computeHorizontalScrollRange()
        viewportWidth = recycler.width
        progressValue = if (scrollRange > viewportWidth) {
            val maxOffset = scrollRange - viewportWidth
            if (maxOffset > 0) {
                (recycler.computeHorizontalScrollOffset().toFloat() / maxOffset).coerceIn(0f, 1f)
            } else {
                0f
            }
        } else {
            0f
        }
        invalidate()
    }

    /** 当前进度 0..1（原版 getProgress()）。 */
    fun getProgress(): Float = progressValue

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        trackPath.reset()
        trackPath.addRoundRect(trackRect, cornerRadius, cornerRadius, Path.Direction.CW)
        canvas.drawPath(trackPath, backgroundPaint)

        if (scrollRange <= viewportWidth || viewportWidth <= 0) {
            thumbRect.set(trackRect)
        } else {
            val thumbLength = Math.max(
                dp(10f).toFloat(),
                trackRect.width() * (viewportWidth.toFloat() / scrollRange)
            )
            val available = trackRect.width() - thumbLength
            val left = trackRect.left
            val thumbLeft = Math.max(left, Math.min(progressValue * available + left, available))
            thumbRect.set(thumbLeft, trackRect.top, thumbLength + thumbLeft, trackRect.bottom)
        }
        thumbPath.reset()
        thumbPath.addRoundRect(thumbRect, cornerRadius, cornerRadius, Path.Direction.CW)
        canvas.drawPath(thumbPath, progressPaint)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = dp(80f)
        setMeasuredDimension(width, barPadding * 2 + barHeight)
        trackRect.set(0f, barPadding.toFloat(), width.toFloat(), (barHeight + barPadding).toFloat())
    }

    override fun setBackgroundColor(color: Int) {
        backgroundColor = color
        backgroundPaint.color = color
        invalidate()
    }

    /** dp 单位设置圆角（原版 setCornerRadius(float)）。 */
    fun setCornerRadius(radiusDp: Float) {
        cornerRadius = dp(radiusDp).toFloat()
        invalidate()
    }

    fun setProgressColor(color: Int) {
        progressColor = color
        progressPaint.color = color
        invalidate()
    }

    fun setScrollBarHeight(heightDp: Int) {
        barHeight = dp(heightDp.toFloat())
        requestLayout()
    }

    fun setScrollBarPadding(paddingDp: Int) {
        barPadding = dp(paddingDp.toFloat())
        requestLayout()
    }

    fun setScrollBarTotalLength(lengthDp: Int) {
        minimumWidth = dp(lengthDp.toFloat())
        requestLayout()
    }

    private companion object {
        /** 原版默认值：10% 黑。 */
        const val DEFAULT_BACKGROUND_COLOR = 0x1A000000

        /** 原版默认值 0xFF6200EE。 */
        const val DEFAULT_PROGRESS_COLOR = -10354450
    }
}
