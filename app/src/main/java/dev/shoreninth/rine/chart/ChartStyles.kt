package dev.shoreninth.rine.chart

import android.content.Context
import android.graphics.Color
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.AmountUtils

/**
 * MPAndroidChart 统一样式（复刻原版 h3.j 的图表初始化/数据集配置）。
 * 各页面只负责塞数据，坐标轴/图例/配色都在这里统一。
 */
object ChartStyles {

    private val PIE_COLOR_RES = intArrayOf(
        R.color.pie_chart_1,
        R.color.pie_chart_2,
        R.color.pie_chart_3,
        R.color.pie_chart_4,
        R.color.pie_chart_5,
        R.color.pie_chart_6,
        R.color.pie_chart_7,
        R.color.pie_chart_8,
        R.color.pie_chart_9,
        R.color.pie_chart_10
    )

    fun pieColors(context: Context, redFirst: Boolean): IntArray {
        val colors = PIE_COLOR_RES.map { ContextCompat.getColor(context, it) }.toIntArray()
        // 前七色按收支方向排列，扩展的三色供报表详情中第 8 至 10 项使用。
        if (!redFirst) colors.reverse(0, 7)
        return colors
    }

    fun colorOnSurface(context: Context): Int = MaterialColors.getColor(
        context,
        com.google.android.material.R.attr.colorOnSurface,
        0xFF191C20.toInt()
    )

    fun colorOnSurfaceVariant(context: Context): Int = MaterialColors.getColor(
        context,
        com.google.android.material.R.attr.colorOnSurfaceVariant,
        0xFF42474E.toInt()
    )

    /** 原版 q2.c.f：colorOutline（对比统计里「入不敷出」的结余柱用它）。 */
    fun colorOutline(context: Context): Int = MaterialColors.getColor(
        context,
        com.google.android.material.R.attr.colorOutline,
        0xFF000000.toInt()
    )

    fun colorError(context: Context): Int =
        ContextCompat.getColor(context, R.color.md_theme_error)

    fun setupInteractivePieChart(context: Context, chart: PieChart) {
        chart.setUsePercentValues(false)
        chart.getDescription().setEnabled(false)
        chart.setDrawEntryLabels(false)
        chart.setDrawHoleEnabled(true)
        chart.setCenterTextColor(colorOnSurface(context))
        chart.setNoDataTextColor(colorOnSurfaceVariant(context))
        chart.setNoDataText("")
        chart.getLegend().setEnabled(false)
        chart.setTouchEnabled(true)
        // 原版环图支持单指拖动旋转
        chart.setRotationEnabled(true)
        chart.setHighlightPerTapEnabled(true)
        chart.setHoleRadius(55f)
        chart.setTransparentCircleRadius(60f)
        chart.setHoleColor(Color.TRANSPARENT)
        chart.setRotationAngle(45f)
        chart.setExtraOffsets(16f, 16f, 16f, 16f)
        chart.setCenterTextSize(13f)
    }

    /** 折线图：只保留底部月份标签，Y 轴不画刻度（与原版首页折线一致）。 */
    fun setupLineChart(context: Context, chart: LineChart) {
        chart.getDescription().setEnabled(false)
        chart.setDrawGridBackground(false)
        chart.setDragEnabled(false)
        chart.setScaleEnabled(false)
        chart.setTouchEnabled(false)
        // 原版 h3.j.f()：右侧留 32f（否则最后一个月的数值标签会被裁掉）；
        // 顶部留 16f 给最高点的数值标签——原版轴不显式设 topOffset，这里按实际绘制补足。
        chart.setExtraOffsets(4f, 16f, 32f, 18f)
        chart.setNoDataTextColor(colorOnSurfaceVariant(context))
        chart.setNoDataText("")

        val xAxis = chart.getXAxis()
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM)
        xAxis.setDrawGridLines(false)
        xAxis.setDrawAxisLine(false)
        xAxis.setGranularity(1f)
        xAxis.setTextSize(11f)
        xAxis.setTextColor(colorOnSurfaceVariant(context))

        chart.getAxisLeft().setEnabled(true)
        chart.getAxisLeft().setDrawAxisLine(false)
        chart.getAxisLeft().setDrawGridLines(false)
        chart.getAxisLeft().setDrawLabels(false)
        chart.getAxisRight().setEnabled(false)
        chart.getLegend().setEnabled(false)
    }

    fun styleLineDataSet(
        context: Context,
        dataSet: LineDataSet,
        @ColorRes colorRes: Int,
        @DrawableRes fillRes: Int? = null
    ) {
        dataSet.setDrawValues(true)
        dataSet.setDrawIcons(false)
        dataSet.setDrawCircles(false)
        dataSet.setDrawCircleHole(false)
        dataSet.setMode(LineDataSet.Mode.HORIZONTAL_BEZIER)
        dataSet.setLineWidth(2f)
        dataSet.setColor(ContextCompat.getColor(context, colorRes))
        dataSet.setValueTextSize(12f)
        dataSet.setValueTextColor(colorOnSurfaceVariant(context))
        // 原版 h3.j.h(..., filled)：只有「结余」单线填充，收支双线不填充
        if (fillRes != null) {
            dataSet.setDrawFilled(true)
            dataSet.setFillDrawable(ContextCompat.getDrawable(context, fillRes))
        } else {
            dataSet.setDrawFilled(false)
        }
        dataSet.setValueFormatter(amountValueFormatter())
    }

    /** 金额数值标签：千分位 + 亿/万缩写。 */
    fun amountValueFormatter(): ValueFormatter = object : ValueFormatter() {
        override fun getFormattedValue(value: Float): String =
            // 原版 h3.g.getPointLabel：0 值不画标签（空数据折线不应出现一排 0.00）
            if (kotlin.math.abs(value) < 0.000001f) "" else AmountUtils.compact(value.toDouble())
    }

    /** X 轴文案。 */
    fun axisLabels(labels: List<String>): IndexAxisValueFormatter =
        IndexAxisValueFormatter(labels.toTypedArray())
}
