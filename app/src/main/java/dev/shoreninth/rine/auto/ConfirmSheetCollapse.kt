package dev.shoreninth.rine.auto

import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.core.view.doOnLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import dev.shoreninth.rine.databinding.AutoConfirmPanelBinding

/**
 * 确认面板「下滑临时收起、上滑或轻触后重新展开」状态机（原版 AutoWidget 的复刻）。
 *
 * 原版证据（反编译参考源码）：
 * - setting/auto/AutoWidget.java:1084-1123 onCreate 里对 design_bottom_sheet 的 BottomSheetBehavior 设置
 *   setFitToContents(true) / setState(EXPANDED) / setSkipCollapsed(true) / setHideable(false)
 *   / setPeekHeight(44dp) / setDraggable(true)，并 addBottomSheetCallback(new y(0, this))。
 * - setting/auto/y.java 的 onStateChanged：newState != EXPANDED 时
 *   （收起）tvDragTip.hide() + toggleBgView(false) + 若 tvExpand 可见则 toggleExpand(false)；
 *   newState == EXPANDED 时 toggleBgView(true) + 若 tvExpand 隐藏则 toggleExpand(true)。
 * - setting/auto/AutoWidget.java:541-557 toggleExpand(boolean)：收起态显示 tvExpand（44dip
 *   「轻触屏幕重新展开」）、隐藏 layoutTitle、tab 置 INVISIBLE；展开态反过来。
 * - setting/auto/w.java case 19：点 tvExpand → 回到展开；setting/auto/z.java case 0：
 *   点 dim 区 → 展开/收起切换（不是关闭，关闭走 btn_cancel 与返回键）。
 *
 * 我们这里没有 CoordinatorLayout：用 [CollapseSheetLayout] 的纵向手势 + translationY 复刻
 * 「只露出底部 44dp」的效果，dim 透明度跟随收起进度，交互语义与原版一致。
 */
internal class ConfirmSheetCollapse(
    private val binding: AutoConfirmPanelBinding
) : CollapseSheetLayout.Listener {

    private val sheet get() = binding.autoConfirmSheet
    private val dim get() = binding.autoConfirmDim
    private val widget get() = binding.autoWidget
    private val density get() = binding.root.resources.displayMetrics.density

    var collapsed: Boolean = false
        private set

    private var dragBase = 0f
    private var scrollView: NestedScrollView? = null

    fun bind() {
        scrollView = findScrollView(sheet)
        sheet.listener = this
        widget.tvExpand.setOnClickListener { expand() }
        // 原版 AutoWidget.java:1087：tvDragTip.autoVisibility("auto_drag_expand_tip")
        widget.tvDragTip.autoVisibility(DRAG_TIP_KEY)
        setCollapsed(false, animate = false)
    }

    fun toggle() {
        setCollapsed(!collapsed, animate = true)
    }

    fun expand() {
        setCollapsed(false, animate = true)
    }

    fun collapse() {
        setCollapsed(true, animate = true)
    }

    /**
     * 切换收起/展开。收起后只露出底部 44dp（tv_expand），
     * dim 淡出交给用户点回展开（原版 z.java 的 touch_outside 语义）。
     */
    fun setCollapsed(target: Boolean, animate: Boolean) {
        collapsed = target
        if (target && widget.tvDragTip.isVisible) widget.tvDragTip.hide()
        widget.layoutTitle.isVisible = !target
        widget.tvExpand.isVisible = target
        scrollView?.isInvisible = target
        // 标题和展开提示高度不同，隐藏横幅也会改变面板高度。
        sheet.doOnLayout { settle(animate) }
    }

    // ------------------------------------------------------------ 拖动回调

    override fun canDragStart(dy: Float): Boolean {
        if (collapsed) return dy < 0f
        return dy > 0f && (scrollView?.scrollY ?: 0) == 0
    }

    override fun onDragStart() {
        sheet.animate().cancel()
        dragBase = sheet.translationY
    }

    override fun onDrag(dy: Float) {
        val max = collapseOffset()
        val target = (dragBase + dy).coerceIn(0f, max)
        sheet.translationY = target
        if (max > 0f) dim.alpha = (1f - target / max).coerceIn(0f, 1f)
    }

    override fun onDragEnd(dy: Float, velocityY: Float) {
        // 吸附方向：速度优先（真实手指），没有可用速度时按位移方向判定。
        // 收起态本来就是「临时露出 44dp」，只要用户往上拖就认为要恢复展开；
        // 展开态则要求拖过半屏或向下快滑才收起，避免误触。
        val toCollapse = if (collapsed) {
            !(velocityY < -minFling() || dy < -expandSlop())
        } else {
            velocityY > minFling() || sheet.translationY > collapseOffset() / 2f
        }
        setCollapsed(toCollapse, animate = true)
    }

    override fun onDragCancel() {
        setCollapsed(collapsed, animate = true)
    }

    // ------------------------------------------------------------ 内部

    /** 保留把手、完整的展开提示和底部系统手势区。 */
    private fun collapseOffset(): Float {
        val visible = widget.root.top + widget.tvExpand.layoutParams.height + sheet.paddingBottom
        return (sheet.height - visible).coerceAtLeast(0).toFloat()
    }

    private fun settle(animate: Boolean) {
        val target = if (collapsed) collapseOffset() else 0f
        val dimAlpha = if (collapsed) 0f else 1f
        sheet.animate().cancel()
        dim.animate().cancel()
        if (!animate) {
            sheet.translationY = target
            dim.alpha = dimAlpha
            return
        }
        sheet.animate()
            .translationY(target)
            .setDuration(ANIM_MS)
            .setInterpolator(DecelerateInterpolator())
            .start()
        // 原版 toggleBgView：收起 150ms AccelerateDecelerate、展开 150ms Decelerate
        dim.animate().alpha(dimAlpha).setDuration(ANIM_MS / 2).start()
    }

    /** 上滑恢复展开的最小位移（真实手势常态会有速度，这里只兜住没有速度的合成手势）。 */
    private fun expandSlop(): Float = EXPAND_SLOP_DP * density

    private fun minFling(): Float =
        android.view.ViewConfiguration.get(binding.root.context).scaledMinimumFlingVelocity.toFloat()

    private fun findScrollView(view: View): NestedScrollView? {
        if (view is NestedScrollView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findScrollView(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private companion object {
        /** 收起态上滑多少 dp 就恢复展开。 */
        const val EXPAND_SLOP_DP = 12f
        const val ANIM_MS = 220L

        /** 原版 AutoWidget.java:1087 用的同一个提示键。 */
        const val DRAG_TIP_KEY = "auto_drag_expand_tip"
    }
}
