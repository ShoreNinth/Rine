package dev.shoreninth.rine.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.core.content.ContextCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetConfig
import dev.shoreninth.rine.core.widget.WidgetUtils

/**
 * 预算进度条（原版 com.cxincx.xxjz.widget.BudgetProgressBar）。
 *
 * 结构：一条 4dp 高的横向 ProgressBar（整体透明度 0.7），叠一个 1.6dp 宽的竖向游标，
 * 用来标出"第二进度"（例如已过天数 / 预算周期）对应的位置。
 *
 * 用法：
 * ```
 * bar.setType(0)              // 0=支出色，1=收入色，其它=余额色
 * bar.setProgress(usedPercent)
 * bar.setSecondaryProgress(timePercent)
 * ```
 */
open class BudgetProgressBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    /** 进度条本体（原版字段 a）。 */
    val progressBar: ProgressBar

    /** 第二进度游标（原版字段 c）。 */
    val markView: View

    init {
        progressBar = LayoutInflater.from(context)
            .inflate(R.layout.widget_budget_progress_layout, this, false) as ProgressBar
        progressBar.alpha = 0.7f
        addView(progressBar)

        markView = View(context)
        markView.setBackgroundColor(WidgetUtils.colorOnSurfaceVariant(context))
        addView(
            markView,
            FrameLayout.LayoutParams(WidgetUtils.dp(context, 1.6f), WidgetUtils.dp(context, 4f))
        )
        markView.visibility = GONE

        // 原版还有一个从未赋值的 TextView 字段（永远为 null），这里已删除。
        // 原版字段名保持：a=progressBar，c=markView。
    }

    /** 兼容原版字段名。 */
    @Suppress("PropertyName")
    val a: ProgressBar get() = progressBar

    /** 兼容原版字段名。 */
    @Suppress("PropertyName")
    val c: View get() = markView

    fun setProgress(progress: Int) {
        progressBar.progress = progress
    }

    fun setProgressDrawable(drawable: Drawable?) {
        progressBar.progressDrawable = drawable
    }

    /**
     * 设置第二进度（游标位置）。原版会把值夹在 0..max 之间，0 时隐藏游标。
     */
    fun setSecondaryProgress(secondary: Int) {
        var value = secondary
        if (value < 0) value = 0
        if (value > progressBar.max) value = progressBar.max

        if (value == 0) {
            markView.visibility = GONE
            return
        }
        markView.visibility = VISIBLE
        markView.setBackgroundColor(
            if (progressBar.progress > value) {
                WidgetUtils.colorOnPrimary(context)
            } else {
                WidgetUtils.colorOnSurfaceVariant(context)
            }
        )
        post { layoutMarkView(value) }
    }

    /**
     * 按比例摆放游标。
     *
     * 原版反编译代码在 Runnable 里写的是整数除法（`value / max` 恒为 0，游标永远在最左），
     * 这里按比例计算，位置与设计意图一致。
     */
    private fun layoutMarkView(secondary: Int) {
        val halfWidth = WidgetUtils.dp(context, 0.8f)
        val width = width
        if (width <= 0 || progressBar.max <= 0) return
        val maxX = width - WidgetUtils.dp(context, 1.6f)
        var x = ((secondary.toFloat() / progressBar.max) * width).toInt() - halfWidth
        x = when {
            x < 0 -> 0
            x > maxX -> maxX
            else -> x
        }
        WidgetUtils.setLeftMargin(markView, x)
    }

    /**
     * 设置进度条颜色类型：
     * 0 = 支出（默认红 / 反色为绿），1 = 收入，其它 = 余额色。
     */
    fun setType(type: Int) {
        val colorRes = when (type) {
            0 -> if (WidgetConfig.expenseRed) R.color.icon_type_red else R.color.icon_type_green
            1 -> if (WidgetConfig.expenseRed) R.color.icon_type_green else R.color.icon_type_red
            else -> R.color.budget_balance_icon
        }
        progressBar.progressTintList = ColorStateList.valueOf(ContextCompat.getColor(context, colorRes))
    }
}
