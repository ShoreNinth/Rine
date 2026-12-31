package dev.shoreninth.rine.detail.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.view.View
import com.google.android.material.chip.Chip
import dev.shoreninth.rine.core.widget.WidgetUtils

/**
 * 明细页功能开关 Chip（原版 com.cxincx.xxjz.detail.widget.DetailActionChip）。
 *
 * 只是给 Material Chip 加"按 order 排序 + 隐藏状态下强制 GONE + 选中/未选中配色"。
 */
open class DetailActionChip @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : Chip(context, attrs, defStyleAttr), Comparable<DetailActionChip> {

    /** 原版 DetailActionConfig.Item 在控件内的最小替代（只需要排序 + 隐藏两个字段）。 */
    data class Config(val order: Int = 0, val hide: Boolean = false)

    var config: Config? = null
        set(value) {
            field = value
            if (value != null) {
                order = value.order
                hidden = value.hide
            }
        }

    /** 排序权重（原版 config.order）。 */
    var order: Int = 0

    /** 原版 config.hide：隐藏后任何 setVisibility 都不会再显示。 */
    var hidden: Boolean = false
        set(value) {
            field = value
            if (value) super.setVisibility(View.GONE)
        }

    override fun setVisibility(visibility: Int) {
        if (!hidden) {
            super.setVisibility(visibility)
        } else if (getVisibility() != View.GONE) {
            super.setVisibility(View.GONE)
        }
    }

    /** 选中态配色：选中用 secondaryContainer，未选中用 surfaceContainerHigh。 */
    fun updateTextColor(selected: Boolean) {
        val textColor: Int
        val backgroundColor: Int
        if (selected) {
            textColor = WidgetUtils.colorOnSecondaryContainer(context)
            backgroundColor = WidgetUtils.colorSecondaryContainer(context)
        } else {
            textColor = WidgetUtils.colorOnSurfaceVariant(context)
            backgroundColor = WidgetUtils.themeColor(
                context,
                com.google.android.material.R.attr.colorSurfaceContainerHigh,
                Color.BLACK
            )
        }
        setTextColor(textColor)
        setChipBackgroundColor(ColorStateList.valueOf(backgroundColor))
    }

    override fun compareTo(other: DetailActionChip): Int = order - other.order
}
