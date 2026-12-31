package dev.shoreninth.rine.core.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.GridView

/**
 * 可切换「全部展开 / 按高度滚动」的 GridView（原版 com.cxincx.base.widget.ExpandableGridView）。
 */
open class ExpandableGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : GridView(context, attrs, defStyleAttr) {

    private var expanded: Boolean = true

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (!expanded) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        super.onMeasure(
            widthMeasureSpec,
            View.MeasureSpec.makeMeasureSpec(FULL_SIZE, View.MeasureSpec.AT_MOST)
        )
        layoutParams.height = measuredHeight
    }

    fun setExpanded(expanded: Boolean) {
        this.expanded = expanded
    }

    private companion object {
        const val FULL_SIZE = 0x1FFFFFFF
    }
}
