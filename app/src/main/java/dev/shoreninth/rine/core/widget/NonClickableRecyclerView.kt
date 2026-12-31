package dev.shoreninth.rine.core.widget

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.recyclerview.widget.RecyclerView

/**
 * 不可点击/不可滚动的 RecyclerView：把列表当成普通 View 使用（原版 com.cxincx.base.widget.NonClickableRecyclerView）。
 */
open class NonClickableRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RecyclerView(context, attrs, defStyleAttr) {

    init {
        isClickable = false
        isFocusable = false
        isEnabled = false
    }

    override fun onInterceptTouchEvent(e: MotionEvent?): Boolean = false

    override fun onTouchEvent(e: MotionEvent?): Boolean = false
}
