package dev.shoreninth.rine.widget

import android.content.Context
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import com.google.android.material.materialswitch.MaterialSwitch
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetUtils

/**
 * 设置页开关条目：图标 + 标题（可带副标题 / 提示）+ 右侧开关（原版 com.cxincx.xxjz.widget.CommonSettingSwitch）。
 *
 * 属性：app:cs_icon / cs_title / cs_sub_title / cs_tip_text / cs_tip_title /
 *      app:cs_click_layout（点击整行切换，默认 true）/ cs_switch_clickable（默认 true）
 */
open class CommonSettingSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val titleView: TextView
    private var subTitleView: TextView? = null
    private val switchButton: MaterialSwitch
    private var tipView: CommonTipView? = null

    init {
        val paddingH = WidgetUtils.dp(context, 16f)
        gravity = Gravity.CENTER_VERTICAL
        orientation = HORIZONTAL
        minimumHeight = resources.getDimensionPixelSize(R.dimen.setting_item_height)
        setBackgroundResource(WidgetUtils.selectableItemBackground(context))

        titleView = TextView(context, null, 0, R.style.Text_SettingItemTitle)
        switchButton = MaterialSwitch(context)

        var csTipText: String? = null
        var csTipTitle: String? = null

        if (attrs != null) {
            val a = context.obtainStyledAttributes(
                attrs,
                intArrayOf(
                    R.attr.cs_icon,
                    R.attr.cs_title,
                    R.attr.cs_sub_title,
                    R.attr.cs_tip_text,
                    R.attr.cs_tip_title,
                    R.attr.cs_click_layout,
                    R.attr.cs_switch_clickable
                )
            )
            val iconRes = a.getResourceId(0, 0)
            if (iconRes != 0) {
                val iconView = ImageView(context)
                iconView.setImageResource(iconRes)
                val iconSize = WidgetUtils.dp(context, 24f)
                addView(iconView, LinearLayout.LayoutParams(iconSize, iconSize))
                WidgetUtils.setRightMargin(iconView, WidgetUtils.dp(context, 16f))
            }
            a.getString(1)?.let { titleView.text = it }
            val subTitle = a.getString(2)
            if (subTitle != null) {
                val tv = TextView(context, null, 0, R.style.Text_SettingItemSubTitle)
                tv.text = subTitle
                tv.setPadding(0, WidgetUtils.dp(context, 4f), 0, 0)
                subTitleView = tv
            } else {
                csTipText = a.getString(3)
                csTipTitle = a.getString(4)
            }
            if (a.getBoolean(5, true)) {
                setOnClickListener { switchButton.isChecked = !switchButton.isChecked }
            }
            if (!a.getBoolean(6, true)) {
                switchButton.isClickable = false
            }
            a.recycle()
        }

        val subTitle = subTitleView
        if (subTitle == null) {
            val paddingV = WidgetUtils.dp(context, 4f)
            setPadding(paddingH, paddingV, paddingH, paddingV)
            if (TextUtils.isEmpty(csTipText)) {
                addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            } else {
                addView(titleView)
                val tip = CommonTipView(context)
                tipView = tip
                tip.setTips(csTipTitle ?: titleView.text.toString(), csTipText)
                addView(tip)
                addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            }
        } else {
            val column = LinearLayout(context)
            column.orientation = VERTICAL
            column.addView(titleView)
            column.addView(subTitle)
            val paddingV = WidgetUtils.dp(context, 12f)
            column.setPadding(0, paddingV, 0, paddingV)
            setPadding(paddingH, 0, paddingH, 0)
            addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        addView(switchButton)
        WidgetUtils.setLeftMargin(switchButton, WidgetUtils.dp(context, 24f))

        // 点开关本身也要和点整行等价。
        // MaterialSwitch 在部分状态下仍会消费触摸，导致设置在 cs_click_layout=false 的页面里
        // （自动记账/短信识别等由 Activity 接管点击）点开关毫无反应，这里统一转发。
        // MaterialSwitch 的点击事件在 cs_switch_clickable=false 的页面里不会回调
        // （点击监听加在开关上实测无效），这里用触摸事件兜底：抬手即转发到整行。
        switchButton.setOnTouchListener { _, event ->
            if (event.actionMasked == android.view.MotionEvent.ACTION_UP) {
                performClick()
            }
            true
        }
    }

    fun getSubTitle(): String = subTitleView?.text?.toString() ?: ""

    fun getSwitch(): SwitchCompat = switchButton

    fun getTipView(): CommonTipView? = tipView

    fun getTitle(): String = titleView.text.toString()

    fun getTitleView(): TextView = titleView

    fun setChecked(checked: Boolean) {
        switchButton.isChecked = checked
    }

    /** 设置开关状态但不播放动画。 */
    fun setCheckedWithoutAnim(checked: Boolean) {
        switchButton.isChecked = checked
        switchButton.jumpDrawablesToCurrentState()
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        switchButton.isEnabled = enabled
    }

    fun setOnCheckedChangeListener(listener: CompoundButton.OnCheckedChangeListener?) {
        switchButton.setOnCheckedChangeListener(listener)
    }

    fun setTitle(title: String?) {
        titleView.text = title
    }

    fun setTitle(resId: Int) {
        titleView.setText(resId)
    }

    fun setSubTitle(subTitle: String?) {
        subTitleView?.text = subTitle
    }

    fun setSubTitle(resId: Int) {
        subTitleView?.setText(resId)
    }
}