package dev.shoreninth.rine.widget

import android.content.Context
import android.content.res.TypedArray
import android.util.AttributeSet
import android.util.TypedValue
import com.google.android.material.card.MaterialCardView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetUtils

/**
 * 按列表位置决定圆角的卡片（原版 com.cxincx.xxjz.widget.PositionCardView）。
 *
 * 列表里连续卡片拼在一起时：顶部卡片只圆上面两角、中间卡片四角全小、
 * 底部卡片只圆下面两角、单张卡片四角全圆。
 *
 * 属性：app:position_mode = top / center / bottom / single（默认 single）
 */
open class PositionCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.materialCardViewStyle
) : MaterialCardView(context, attrs, defStyleAttr) {

    private var mode: Int = POSITION_SINGLE

    init {
        if (attrs != null) {
            // attrs.xml 只有 <attr>、没有 declare-styleable，按 attr id 读取
            val a = context.obtainStyledAttributes(attrs, intArrayOf(R.attr.position_mode))
            mode = readPositionMode(a, 0)
            a.recycle()
        }
        setCardBackgroundColor(WidgetUtils.colorSurfaceContainerLow(context))
        applyPositionMode()
    }

    fun getPositionMode(): Int = mode

    fun setPositionMode(positionMode: Int) {
        if (mode != positionMode) {
            mode = positionMode
            applyPositionMode()
        }
    }

    fun setAsTopItem() = setPositionMode(POSITION_TOP)

    fun setAsCenterItem() = setPositionMode(POSITION_CENTER)

    fun setAsBottomItem() = setPositionMode(POSITION_BOTTOM)

    fun setAsSingleItem() = setPositionMode(POSITION_SINGLE)

    private fun applyPositionMode() {
        val radius = context.resources.getDimension(R.dimen.card_radius)
        val smallRadius = context.resources.getDimension(R.dimen.card_radius_small)
        when (mode) {
            POSITION_TOP -> WidgetUtils.setCornerRadii(this, radius, radius, smallRadius, smallRadius)
            POSITION_CENTER -> setRadius(smallRadius)
            POSITION_BOTTOM -> WidgetUtils.setCornerRadii(this, smallRadius, smallRadius, radius, radius)
            else -> setRadius(radius)
        }
    }

    /**
     * 读取 position_mode。
     *
     * 原版这是 enum（top=0/center=1/bottom=2/single=3），但导入到本工程的 attrs.xml
     * 丢失了 enum 定义，aapt2 会把 "top" 编译成字符串，getInt 只会拿到默认值。
     * 这里同时兼容字符串与 int 两种取值，资源修好后行为不变。
     */
    private fun readPositionMode(a: TypedArray, index: Int): Int {
        val value = a.peekValue(index)
        if (value != null && value.type == TypedValue.TYPE_STRING) {
            return when (a.getString(index)) {
                "top" -> POSITION_TOP
                "center" -> POSITION_CENTER
                "bottom" -> POSITION_BOTTOM
                "single" -> POSITION_SINGLE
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
    }
}
