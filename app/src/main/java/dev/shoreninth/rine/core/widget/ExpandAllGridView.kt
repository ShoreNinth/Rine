package dev.shoreninth.rine.core.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.GridView

/**
 * 永远全部展开的 GridView（原版 com.cxincx.base.widget.ExpandAllGridView）。
 */
open class ExpandAllGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : GridView(context, attrs, defStyleAttr) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(
            widthMeasureSpec,
            View.MeasureSpec.makeMeasureSpec(FULL_SIZE, View.MeasureSpec.AT_MOST)
        )
    }

    private companion object {
        const val FULL_SIZE = 0x1FFFFFFF
    }
}
