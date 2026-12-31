package dev.shoreninth.rine.core.util

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat

/** 通用界面小工具（复刻原版 q2.j / f1.b 的常用能力）。 */
object UiUtils {

    fun dp(context: Context, dp: Float): Int =
        (dp * context.resources.displayMetrics.density + 0.5f).toInt()

    /** 设置视图宽高（dp）。 */
    fun setSize(view: View, dp: Int) {
        val px = dp(view.context, dp.toFloat())
        val lp = view.layoutParams
        if (lp != null) {
            lp.width = px
            lp.height = px
            view.layoutParams = lp
        } else {
            view.layoutParams = ViewGroup.LayoutParams(px, px)
        }
    }

    /** 设置左边距（dp），其它边保持原值。 */
    fun setMarginStart(view: View, dp: Int) {
        val px = dp(view.context, dp.toFloat())
        val lp = view.layoutParams
        if (lp is ViewGroup.MarginLayoutParams) {
            lp.marginStart = px
            lp.leftMargin = px
            view.layoutParams = lp
        } else if (lp is LinearLayout.LayoutParams) {
            lp.marginStart = px
            view.layoutParams = lp
        }
    }

    /** 给 TextView 右侧追加带 tint 的图标。 */
    fun setCompoundDrawableEnd(view: android.widget.TextView, resId: Int, tint: Int) {
        val drawable: Drawable? = ContextCompat.getDrawable(view.context, resId)?.mutate()?.let {
            DrawableCompat.wrap(it).also { d -> DrawableCompat.setTint(d, tint) }
        }
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, drawable, null)
        view.compoundDrawablePadding = dp(view.context, 4f)
    }

    /** 轻微触感反馈。 */
    fun haptic(view: View) {
        view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
    }
}
