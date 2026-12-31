package dev.shoreninth.rine.core.widget

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.viewpager.widget.ViewPager

/**
 * 图片浏览用 ViewPager（原版 com.cxincx.base.widget.PhotoViewPager）：忽略 IndexOutOfBounds 类异常。
 */
open class PhotoViewPager @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewPager(context, attrs) {

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean =
        try {
            super.onInterceptTouchEvent(ev)
        } catch (ignored: IllegalArgumentException) {
            false
        }
}
