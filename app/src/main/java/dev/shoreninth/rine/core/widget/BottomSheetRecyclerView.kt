package dev.shoreninth.rine.core.widget

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewParent
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * BottomSheet 弹窗里使用的 RecyclerView（原版 com.cxincx.base.widget.BottomSheetRecyclerView）。
 *
 * 弹窗完全展开时把触摸事件交给列表自己处理（禁止 BottomSheetBehavior 抢占），
 * 避免列表滚动时把整个弹窗一起拖下去。
 *
 * 原版继承 `com.yanzhenjie.recyclerview.SwipeRecyclerView`；本工程未引入该依赖，
 * 改为继承 [RecyclerView]，保留 BottomSheet 内的触摸事件处理。
 */
open class BottomSheetRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RecyclerView(context, attrs, defStyleAttr) {

    private var currentCount: Int = 0

    /** 超过该 item 数才拦截 BottomSheet 的滑动，-1 表示不拦截。 */
    var interceptCount: Int = -1

    var isFromActivity: Boolean = false

    /** 单个 item 的高度（dp），用于计算可见 item 数。 */
    var itemHeightDp: Int = 0

    var needIntercept: Boolean = false

    private val sheetCallback = object : BottomSheetBehavior.BottomSheetCallback() {
        override fun onStateChanged(bottomSheet: View, newState: Int) {
            when (newState) {
                BottomSheetBehavior.STATE_EXPANDED -> needIntercept = true
                BottomSheetBehavior.STATE_COLLAPSED -> needIntercept = false
            }
        }

        override fun onSlide(bottomSheet: View, slideOffset: Float) = Unit
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        if (currentCount > interceptCount && needIntercept) {
            ((findSheetParent()?.parent) as? android.view.ViewGroup)?.requestDisallowInterceptTouchEvent(true)
        }
        return super.dispatchTouchEvent(event)
    }

    /** 原版连跳 5 层 parent 去找 BottomSheet 容器（getParent().getParent()...）。 */
    private fun findSheetParent(): View? {
        var target: ViewParent? = this
        repeat(5) {
            target = target?.parent ?: return null
        }
        return target as? View
    }

    fun setCurrentCount(count: Int) {
        currentCount = count
    }

    fun setLayoutManager(
        bottomSheetDialog: BottomSheetDialog,
        layoutManager: LayoutManager?,
        itemHeightDp: Int,
        isFromActivity: Boolean
    ) {
        setLayoutManager(layoutManager)
        this.isFromActivity = isFromActivity
        this.itemHeightDp = itemHeightDp
        bottomSheetDialog.behavior.addBottomSheetCallback(sheetCallback)
        updateInterceptCount()
    }

    fun updateInterceptCount() {
        post { computeInterceptCount() }
    }

    private fun computeInterceptCount() {
        var height = height
        if (isFromActivity) {
            height -= statusBarHeight(context)
        }
        val itemHeightPx = WidgetUtils.dp(context, itemHeightDp.toFloat())
        interceptCount = if (itemHeightPx > 0) height / itemHeightPx else -1
    }

    /** 状态栏高度（原版 u2.b.c）。 */
    private fun statusBarHeight(context: Context): Int {
        val resources = context.resources
        val identifier = resources.getIdentifier("status_bar_height", "dimen", "android")
        if (identifier > 0) {
            val size = resources.getDimensionPixelSize(identifier)
            if (size > 0) return size
        }
        val metrics = resources.displayMetrics
        val base = when {
            metrics.heightPixels >= 1440 -> 32f
            metrics.heightPixels >= 1080 -> 27f
            metrics.heightPixels <= 480 -> 19f
            else -> 24f
        }
        return Math.round(base * metrics.density)
    }
}