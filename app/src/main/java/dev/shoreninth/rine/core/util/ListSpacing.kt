package dev.shoreninth.rine.core.util

import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.RecyclerView

/**
 * 列表条目间距，复刻原版 `o1.a.f(context, dp)` + `RecyclerViewItemDecoration`：
 * 原版是 `rect.set(0, 0, 0, mHeight)` —— **只留底部**。
 * 之前写成上下各留，导致每个条目多出 2dp，40+ 个页面的纵向节奏整体偏大。
 *
 * 原版的首页明细列表、账户列表、预算列表都加了它（2dp）。
 * 我们之前漏掉，导致「日汇总卡 / 明细行 / 账户分组头」彼此贴在一起。
 */
class ListSpacing(private val space: Int) : RecyclerView.ItemDecoration() {
    override fun getItemOffsets(
        outRect: Rect,
        view: View,
        parent: RecyclerView,
        state: RecyclerView.State
    ) {
        outRect.top = 0
        outRect.bottom = space
    }
}
