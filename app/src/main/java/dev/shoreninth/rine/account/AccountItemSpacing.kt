package dev.shoreninth.rine.account

import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.RecyclerView

/** 原版列表条目间距：o1.a.f(context, 2f) 只给条目底部留 2dp（顶部不额外留白）。 */
class AccountItemSpacing(private val space: Int) : RecyclerView.ItemDecoration() {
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
