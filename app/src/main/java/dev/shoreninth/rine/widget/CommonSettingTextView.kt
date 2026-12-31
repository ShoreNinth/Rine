package dev.shoreninth.rine.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PorterDuff
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.UiUtils

/**
 * 设置页文字行（原版 CommonSettingTextView）：
 * [图标] 标题(+副标题?) [+提示] ---- 值/箭头
 */
@SuppressLint("ViewConstructor")
class CommonSettingTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    lateinit var iconView: ImageView
        private set
    lateinit var titleView: TextView
        private set
    lateinit var valueView: TextView
        private set
    var subTitleView: TextView? = null
        private set

    init {
        initView(context, attrs)
    }

    private fun initView(context: Context, attrs: AttributeSet?) {
        val pad16 = UiUtils.dp(context, 16f)
        val pad12 = UiUtils.dp(context, 12f)
        var iconRightMargin = UiUtils.dp(context, 8f)
        gravity = Gravity.CENTER_VERTICAL
        orientation = HORIZONTAL
        minimumHeight = resources.getDimensionPixelSize(R.dimen.setting_item_height)
        setPadding(pad16, 0, 0, 0)

        iconView = ImageView(context)
        val iconSize = UiUtils.dp(context, 24f)
        val iconLp = LayoutParams(iconSize, iconSize)
        iconLp.gravity = Gravity.CENTER_VERTICAL
        iconView.layoutParams = iconLp
        iconView.visibility = View.GONE

        titleView = TextView(context, null, 0, R.style.Text_SettingItemTitle)

        valueView = TextView(context, null, 0, R.style.Text_SettingItemValue).apply {
            compoundDrawablePadding = UiUtils.dp(context, 2f)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(pad16, pad16, pad16, pad16)
            (layoutParams as? LayoutParams)?.let { }
        }

        var tipText: String? = null
        var tipTitle: String? = null

        if (attrs != null) {
            // 本工程 attrs.xml 只有 <attr>，没有 declare-styleable，因此按 attr id 读取
            val ta = context.obtainStyledAttributes(
                attrs,
                intArrayOf(
                    R.attr.icon_src,
                    R.attr.icon_tint,
                    R.attr.icon_size,
                    R.attr.icon_padding,
                    R.attr.show_icon,
                    R.attr.title_text,
                    R.attr.value_text,
                    R.attr.value_hint,
                    R.attr.sub_title_text,
                    R.attr.ct_tip_text,
                    R.attr.ct_tip_title,
                    R.attr.ct_popup_mode,
                    R.attr.value_is_amount
                )
            )
            val iconRes = ta.getResourceId(0, 0)
            val iconTint = ta.getColor(1, 0)
            val iconSizePx = ta.getDimensionPixelSize(2, iconSize)
            val iconPadding = ta.getDimensionPixelSize(3, pad16)
            val showIcon = ta.getBoolean(4, false)
            ta.getString(5)?.let { titleView.text = it }
            ta.getString(6)?.let { valueView.text = it }
            ta.getString(7)?.let { valueView.hint = it }
            // 副标题：obtainStyledAttributes 取不到时，用命名空间直接读属性值兜底
            // （实测首页设置页的 8 个条目走这段时 ta.getString(8) 为 null，导致副标题整行不显示）
            // 注意：getAttributeValue 对 `@string/xxx` 返回的是 "@2131886167" 这类原始引用串，
            // 必须先用 getAttributeResourceValue 解成资源 id 再 getString，否则界面上会直接显示数字。
            val subTitle = ta.getString(8) ?: run {
                val resAutoNs = "http://schemas.android.com/apk/res-auto"
                val resId = attrs.getAttributeResourceValue(resAutoNs, "sub_title_text", 0)
                if (resId != 0) context.getString(resId)
                else attrs.getAttributeValue(resAutoNs, "sub_title_text")
            }
            if (subTitle != null) {
                val tv = TextView(context, null, 0, R.style.Text_SettingItemSubTitle)
                tv.text = subTitle
                tv.setPadding(0, UiUtils.dp(context, 4f), 0, 0)
                subTitleView = tv
            } else {
                tipText = ta.getString(9)
                tipTitle = ta.getString(10)
            }
            val defaultTint = MaterialColors.getColor(
                context,
                com.google.android.material.R.attr.colorOnSurfaceVariant,
                0xFF000000.toInt()
            )
            // 原版 CommonSettingTextView.java:87 读的是 styleable 里的 CommonSettingTextView_ct_popup_mode；
            // 本工程 attr 只声明在 declare-styleable 里，按 attr id 的 intArrayOf 下标读取在某些情况下取不到，
            // 因此再按命名空间直接读一次兜底（否则「封面文字」这类弹出选择行会被渲染成右箭头）。
            val resAuto = "http://schemas.android.com/apk/res-auto"
            val popup = ta.getBoolean(11, false) ||
                attrs.getAttributeBooleanValue(resAuto, "ct_popup_mode", false)
            if (popup) {
                UiUtils.setCompoundDrawableEnd(valueView, R.drawable.ic_arrow_up_down, defaultTint)
            } else if (!showIcon) {
                UiUtils.setCompoundDrawableEnd(valueView, R.drawable.ic_arrow_right, defaultTint)
            }
            if (ta.getBoolean(12, false)) {
                valueView.typeface = AmountTextView.getFont()
            }
            ta.recycle()

            if (showIcon && iconRes != 0) {
                iconView.visibility = View.VISIBLE
                iconView.setImageResource(iconRes)
                val lp = LayoutParams(iconSizePx, iconSizePx)
                lp.gravity = Gravity.CENTER_VERTICAL
                iconView.layoutParams = lp
                iconView.setColorFilter(
                    if (iconTint != 0) iconTint else defaultTint,
                    PorterDuff.Mode.SRC_IN
                )
            }
            if (iconSizePx > 0) iconRightMargin = iconPadding
        }

        (iconView.layoutParams as LayoutParams?)?.let {
            it.rightMargin = iconRightMargin
            it.marginEnd = iconRightMargin
            iconView.layoutParams = it
        }
        addView(iconView)

        val sub = subTitleView
        if (sub != null) {
            val column = LinearLayout(context)
            column.orientation = VERTICAL
            column.addView(titleView)
            column.addView(sub)
            column.setPadding(0, pad12, 0, pad12)
            addView(column, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        } else if (tipText.isNullOrEmpty()) {
            addView(titleView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        } else {
            addView(titleView)
            val tip = CommonTipView(context)
            tip.setTips(tipTitle ?: titleView.text.toString(), tipText!!)
            addView(tip)
            addView(View(context), LayoutParams(0, 0, 1f))
        }
        addView(valueView)
    }

    val subTitle: String get() = subTitleView?.text?.toString() ?: ""

    var title: String
        get() = titleView.text.toString()
        set(value) {
            titleView.text = value
        }

    var text: String
        get() = valueView.text.toString()
        set(value) {
            valueView.text = value
        }

    fun setIconResource(@DrawableRes resId: Int) {
        iconView.visibility = View.VISIBLE
        iconView.setImageResource(resId)
    }

    fun setIconSize(dp: Int) {
        val px = UiUtils.dp(context, dp.toFloat())
        val lp = iconView.layoutParams
        lp.width = px
        lp.height = px
        iconView.layoutParams = lp
    }

    fun setIconTint(@ColorInt color: Int) {
        iconView.setColorFilter(color, PorterDuff.Mode.SRC_IN)
    }

    fun setIconVisible(visible: Boolean) {
        iconView.visibility = if (visible) View.VISIBLE else View.GONE
    }

    override fun setOnClickListener(l: OnClickListener?) {
        super.setOnClickListener(l)
        if (background == null) setBackgroundResource(selectableItemBackgroundRes())
    }

    override fun setOnLongClickListener(l: OnLongClickListener?) {
        super.setOnLongClickListener(l)
        if (background == null) setBackgroundResource(selectableItemBackgroundRes())
    }

    fun setSubTitle(text: CharSequence?) {
        val v = subTitleView ?: return
        v.visibility = if (TextUtils.isEmpty(text)) View.GONE else View.VISIBLE
        v.text = text
    }

    fun setSubTitle(resId: Int) = setSubTitle(context.getString(resId))

    fun setText(text: CharSequence?) {
        valueView.text = text
    }

    fun setText(resId: Int) {
        valueView.setText(resId)
    }

    fun setTitle(text: CharSequence?) {
        titleView.text = text
    }

    fun setTitle(resId: Int) {
        titleView.setText(resId)
    }

    private fun selectableItemBackgroundRes(): Int {
        val ta = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
        val res = ta.getResourceId(0, 0)
        ta.recycle()
        return res
    }
}