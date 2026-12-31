package dev.shoreninth.rine.auto

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.LinearLayout
import dev.shoreninth.rine.core.util.InsetsUtils
import kotlin.math.abs

/**
 * 确认面板的底部卡片容器：接管「下滑临时收起 / 上滑恢复」手势。
 *
 * 原版 AutoWidget 是 BaseBottomSheetDialog，拖动由 BottomSheetBehavior 负责
 * （setFitToContents / setPeekHeight(44dp) / setHideable(false) / setSkipCollapsed(true)）；
 * 本工程的悬浮窗只是 WindowManager 里的一层 View，没有 CoordinatorLayout，
 * 所以在卡片这一层自己判手势：手指纵向位移超过 touchSlop 且方向允许时开始拖动，
 * 交给 [ConfirmSheetCollapse] 决定拖到哪、松手后吸附到展开还是收起。
 *
 * 只拦纵向手势：内容里的 NestedScrollView 还能往下滚时不拦（见 Listener.canDragStart），
 * 横向手势（chips 横向滑动、Tab 点击、按钮）一律放行。
 */
class CollapseSheetLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    interface Listener {
        /** 返回 false 表示这次手势不归面板拖动（例如内容还能滚动）。dy > 0 表示手指往下。 */
        fun canDragStart(dy: Float): Boolean

        fun onDragStart()

        /** 相对按下点的累计位移（向下为正）。 */
        fun onDrag(dy: Float)

        fun onDragEnd(dy: Float, velocityY: Float)

        fun onDragCancel()
    }

    var listener: Listener? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var tracker: VelocityTracker? = null
    private var downY = 0f
    private var downX = 0f
    private var dragging = false

    init {
        InsetsUtils.setNavigationBarPadding(this)
    }

    /**
     * 速度采样统一放在 dispatch 阶段：手势可能被子 View 消费一部分 MOVE，
     * 只在 intercept/onTouch 里喂 VelocityTracker 会丢样本，导致 fling 速度恒为 0。
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            downY = ev.rawY
            downX = ev.rawX
            dragging = false
            tracker?.recycle()
            tracker = VelocityTracker.obtain()
        }
        // 面板本身跟随手指平移，位移和速度都应按屏幕坐标计算。
        val sample = MotionEvent.obtain(ev)
        sample.setLocation(ev.rawX, ev.rawY)
        tracker?.addMovement(sample)
        sample.recycle()
        val handled = super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            dragging = false
            tracker?.recycle()
            tracker = null
        }
        return handled
    }

    /** 松手时的纵向速度（px/s，向下为正）。 */
    private fun currentVelocityY(): Float {
        val t = tracker ?: return 0f
        t.computeCurrentVelocity(1000, ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat())
        return t.yVelocity
    }

    private fun startDragIfNeeded(ev: MotionEvent): Boolean {
        if (dragging) return true
        val l = listener ?: return false
        val dy = ev.rawY - downY
        if (abs(dy) <= touchSlop || abs(dy) <= abs(ev.rawX - downX) || !l.canDragStart(dy)) return false
        dragging = true
        l.onDragStart()
        return true
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean =
        ev.actionMasked == MotionEvent.ACTION_MOVE && startDragIfNeeded(ev)

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val l = listener ?: return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            // 从顶部把手开始时没有子控件接收按下事件，后续移动会直接到这里。
            MotionEvent.ACTION_MOVE -> if (startDragIfNeeded(ev)) l.onDrag(ev.rawY - downY)
            MotionEvent.ACTION_UP -> if (dragging) l.onDragEnd(ev.rawY - downY, currentVelocityY())
            MotionEvent.ACTION_CANCEL -> if (dragging) l.onDragCancel()
        }
        return true
    }

    /** 是否正在拖动（供测试与状态机判断）。 */
    val isDragging: Boolean get() = dragging
}
