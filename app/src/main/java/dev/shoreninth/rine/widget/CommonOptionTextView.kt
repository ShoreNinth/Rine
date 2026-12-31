package dev.shoreninth.rine.widget

import android.content.Context
import android.content.res.TypedArray
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetUtils

/**
 * "标题 + 值" 的选项卡片（原版 com.cxincx.xxjz.widget.CommonOptionTextView）。
 *
 * 属性：
 * - app:optionPosition     top / center / bottom / single / none（圆角形态，默认 single）
 * - app:optionTitle        左侧标题
 * - app:optionValue        右侧值
 * - app:optionHint         右侧占位提示
 * - app:optionValueIsAmount 值是否使用金额字体
 */
open class CommonOptionTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.materialCardViewStyle
) : MaterialCardView(context, attrs, defStyleAttr) {

    private val titleView: TextView
    private val valueView: TextView
    private var optionPosition: Int = POSITION_SINGLE

    init {
        // 原版 CommonOptionTextviewBinding.inflate(inflater, this, true)
        android.view.LayoutInflater.from(context).inflate(R.layout.common_option_textview, this, true)
        titleView = findViewById(R.id.common_option_tv_title)
        valueView = findViewById(R.id.common_option_tv_value)

        if (attrs != null) {
            // attrs.xml 只有 <attr>、没有 declare-styleable，按 attr id 读取
            val a = context.obtainStyledAttributes(
                attrs,
                intArrayOf( // 顺序必须与下方下标一致
                    R.attr.optionPosition,
                    R.attr.optionTitle,
                    R.attr.optionValue,
                    R.attr.optionHint,
                    R.attr.optionValueIsAmount
                )
            )
            optionPosition = readOptionPosition(a, 0)
            a.getString(1)?.let { titleView.text = it }
            a.getString(2)?.let { valueView.text = it }
            a.getString(3)?.let { valueView.hint = it }
            if (a.getBoolean(4, false)) {
                valueView.typeface = AmountTextView.getFont()
            }
            a.recycle()
        }

        val radius = context.resources.getDimension(R.dimen.card_radius)
        when (optionPosition) {
            POSITION_NONE -> {
                setRadius(0f)
                setCardBackgroundColor(0)
            }
            POSITION_SINGLE -> setRadius(radius)
            POSITION_TOP -> WidgetUtils.setCornerRadii(this, radius, radius, 0f, 0f)
            POSITION_BOTTOM -> WidgetUtils.setCornerRadii(this, 0f, 0f, radius, radius)
            else -> setRadius(0f)
        }
    }

    fun getText(): String = valueView.text.toString()

    fun getTitle(): String = titleView.text.toString()

    fun setHint(hint: CharSequence?) {
        valueView.hint = hint
    }

    fun setHint(resId: Int) {
        valueView.setHint(resId)
    }

    fun setText(text: CharSequence?) {
        valueView.text = text
    }

    fun setText(resId: Int) {
        valueView.setText(resId)
    }

    fun setTitle(title: CharSequence?) {
        titleView.text = title
    }

    fun setTitle(resId: Int) {
        titleView.setText(resId)
    }

    /** 设置右侧值的文字颜色（原版也是同名新方法，不是 TextView 的覆盖）。 */
    fun setTextColor(color: Int) {
        valueView.setTextColor(color)
    }

    /**
     * 读取 optionPosition。
     *
     * 原版这是 enum（top=0/center=1/bottom=2/single=3/none=4），但导入到本工程的 attrs.xml
     * 丢失了 enum 定义，aapt2 会把 "top" 编译成字符串，getInt 只会拿到默认值。
     * 这里同时兼容字符串与 int 两种取值，资源修好后行为不变。
     */
    private fun readOptionPosition(a: TypedArray, index: Int): Int {
        val value = a.peekValue(index)
        if (value != null && value.type == TypedValue.TYPE_STRING) {
            return when (a.getString(index)) {
                "top" -> POSITION_TOP
                "center" -> POSITION_CENTER
                "bottom" -> POSITION_BOTTOM
                "single" -> POSITION_SINGLE
                "none" -> POSITION_NONE
                else -> POSITION_SINGLE
            }
        }
        return a.getInt(index, POSITION_SINGLE)
    }

    companion object {
        const val POSITION_TOP = 0
        const val POSITION_CENTER = 1
        const val POSITION_BOTTOM = 2
        const val POSITION_SINGLE = 3
        const val POSITION_NONE = 4
    }
}