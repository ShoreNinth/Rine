package dev.shoreninth.rine.widget

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import dev.shoreninth.rine.R

/**
 * 明细页底部的"上一天 / 日期 / 下一天"切换条
 * （原版 com.cxincx.xxjz.widget.DateTitleBottomLayout）。
 *
 * 原版三个点击监听由宿主界面接管（反编译里是空实现），这里同样只暴露视图与设置入口。
 */
open class DateTitleBottomLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    val imgLeft: ImageView
    val imgRight: ImageView
    val titleView: TextView

    init {
        val root = LayoutInflater.from(context)
            .inflate(R.layout.widget_date_title_bottom_layout, this, false)
        addView(root)
        imgLeft = root.findViewById(R.id.img_left)
        imgRight = root.findViewById(R.id.img_right)
        titleView = root.findViewById(R.id.tv_title)
    }

    fun setTitle(title: CharSequence?) {
        titleView.text = title
    }

    fun getTitle(): CharSequence = titleView.text

    fun setOnPreviousClickListener(listener: OnClickListener?) {
        imgLeft.setOnClickListener(listener)
    }

    fun setOnNextClickListener(listener: OnClickListener?) {
        imgRight.setOnClickListener(listener)
    }

    fun setOnTitleClickListener(listener: OnClickListener?) {
        titleView.setOnClickListener(listener)
    }

    fun setLeftVisible(visible: Boolean) {
        imgLeft.visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }

    fun setRightVisible(visible: Boolean) {
        imgRight.visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }
}
