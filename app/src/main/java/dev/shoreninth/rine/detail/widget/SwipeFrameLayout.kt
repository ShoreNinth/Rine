package dev.shoreninth.rine.detail.widget

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.atan2

/**
 * 横向滑动手势容器（原版 com.cxincx.xxjz.detail.widget.SwipeFrameLayout）。
 *
 * 手指横向移动超过 100px 且角度小于 30° 时判定为左右滑动，回调给 [OnSwipeListener]。
 */
open class SwipeFrameLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    /** 原版 com.cxincx.xxjz.detail.widget.w。 */
    interface OnSwipeListener {
        /** 手指向右滑（原版 w.c()）。 */
        fun onSwipeRight()

        /** 手指向左滑（原版 w.e()）。 */
        fun onSwipeLeft()
    }

    private var listener: OnSwipeListener? = null
    private var downX: Float = 0f
    private var downY: Float = 0f
    private var tracking: Boolean = false
    private var swiping: Boolean = false

    init {
        isClickable = true
        isFocusable = true
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!swiping) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    tracking = true
                    swiping = false
                    parent?.requestDisallowInterceptTouchEvent(true)
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracking = false
                    swiping = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                }

                MotionEvent.ACTION_MOVE -> if (tracking) {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    val absDx = abs(dx)
                    val absDy = abs(dy)
                    if (absDx > 100f && absDx > absDy &&
                        Math.toDegrees(atan2(absDy.toDouble(), absDx.toDouble())) < 30.0
                    ) {
                        swiping = true
                        tracking = false
                        val current = listener
                        if (current != null) {
                            if (dx > 0f) {
                                current.onSwipeRight()
                                return true
                            }
                            current.onSwipeLeft()
                        }
                    }
                }
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            tracking = false
            swiping = false
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        if (swiping) return true
        return super.onTouchEvent(ev)
    }

    fun setOnSwipeListener(listener: OnSwipeListener?) {
        this.listener = listener
    }
}
