package dev.shoreninth.rine.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.AmountUtils
import java.util.Locale
import kotlin.math.abs

internal fun reportMoney(value: Double, hidden: Boolean): String =
    if (hidden) "••••" else AmountUtils.compactGrouped(value)

@Composable
internal fun DetailLegend(rows: List<Pair<String, String>>, palette: IntArray) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { index, (name, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Spacer(Modifier.size(8.dp).background(Color(palette[index]), CircleShape))
                Text(name, Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun DetailTrend(labels: List<String>, series: List<TrendSeries>, hidden: Boolean) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (series.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                series.forEach { line ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Spacer(Modifier.size(8.dp).background(line.color, CircleShape))
                        Text(line.name, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        val height = if (labels.size == 1) 96.dp else 152.dp
        TrendPlot(labels, series, hidden, modifier = Modifier.fillMaxWidth().height(height))
    }
}

@Composable
private fun ReportCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(vertical = 10.dp), content = content)
}

@Composable
private fun DimensionTabs(options: List<ChartDimension>, selected: ChartDimension, onSelect: (ChartDimension) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceContainer).padding(3.dp).selectableGroup()) {
        options.forEach { item ->
            val label = when (item) {
                ChartDimension.ITEM_TYPE -> R.string.detail_select_item_type
                ChartDimension.TYPE -> if (ChartDimension.ITEM_TYPE in options) R.string.detail_select_type else R.string.auto_widget_type
                ChartDimension.TAG -> R.string.detail_tag
                ChartDimension.MEMBER -> R.string.detail_member_title
                ChartDimension.SHOP -> R.string.detail_shop_title
                ChartDimension.ACCOUNT -> R.string.menu_account
            }
            val active = item == selected
            val background = if (active) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent
            Box(Modifier.weight(1f).heightIn(min = 32.dp).clip(CircleShape).background(background)
                .selectable(active, role = Role.Tab) { onSelect(item) }, Alignment.Center) {
                Text(stringResource(label), fontSize = 14.sp, maxLines = 1,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ReportRing(slices: List<PieSlice>, palette: IntArray, modifier: Modifier) {
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val total = slices.sumOf { it.amount }
    Canvas(modifier) {
        val thickness = size.minDimension * .116f
        val diameter = size.minDimension - thickness
        val inset = Offset(thickness / 2, thickness / 2)
        if (total <= 0.0) {
            drawCircle(track, diameter / 2, style = Stroke(thickness))
            return@Canvas
        }
        var start = -90f
        slices.forEachIndexed { index, slice ->
            val sweep = (slice.amount / total * 360).toFloat()
            val gap = if (slices.size == 1) 0f else minOf(3f, sweep * .18f)
            drawArc(Color(palette[index]), start + gap / 2, sweep - gap, false, inset,
                Size(diameter, diameter), style = Stroke(thickness))
            start += sweep
        }
    }
}

@Composable
internal fun FlowReport(
    expense: Boolean, dimensions: List<ChartDimension>, selected: ChartDimension,
    slices: List<PieSlice>, palette: IntArray, hidden: Boolean, count: Int, daily: Double?,
    trend: List<TrendPoint>, values: List<Double>, averageMonths: Int?,
    onSelect: (ChartDimension) -> Unit, onBreakdown: () -> Unit, onTrend: () -> Unit
) {
    val total = slices.sumOf { it.amount }
    val tint = Color(palette.first())
    val title = stringResource(if (expense) R.string.speeding else R.string.income)
    ReportCard {
        DimensionTabs(dimensions, selected, onSelect)
        Row(Modifier.fillMaxWidth().clickable(onClick = onBreakdown).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // 限制环的宽度，窄屏给右侧金额留出空间。
            Box(Modifier.fillMaxWidth(.36f).wrapContentWidth().widthIn(max = 124.dp).aspectRatio(1f), Alignment.Center) {
                ReportRing(slices, palette, Modifier.fillMaxSize())
                Column(Modifier.fillMaxWidth(.66f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("总$title", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BasicText(reportMoney(total, hidden), maxLines = 1,
                        style = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold),
                        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 19.sp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val summary = when {
                        slices.isEmpty() -> stringResource(if (expense) R.string.chart_empty_speeding_month else R.string.chart_empty_income_month)
                        daily == null -> "共 $count 笔"
                        else -> "共 $count 笔  ·  日均 " + reportMoney(daily, hidden)
                    }
                    Text(summary, Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                slices.forEachIndexed { index, slice ->
                    val fraction = slice.amount / total
                    val percent = if (fraction == 1.0) "100%" else String.format(Locale.getDefault(), "%.1f%%", fraction * 100)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Spacer(Modifier.size(8.dp).background(Color(palette[index]), CircleShape))
                        Text(slice.name, Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(percent, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BasicText(reportMoney(slice.amount, hidden), Modifier.widthIn(max = 72.dp), maxLines = 1,
                            style = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium),
                            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp))
                    }
                }
            }
        }
        TrendSection(stringResource(if (expense) R.string.chart_type_speeding_month else R.string.chart_type_income_month),
            trend, TrendSeries(title, values, tint), averageMonths, hidden, onTrend)
    }
}

@Composable
internal fun BalanceReport(
    income: Double, expense: Double, daily: Double?, hidden: Boolean, redExpense: Boolean,
    trend: List<TrendPoint>, averageMonths: Int?, onBreakdown: () -> Unit, onTrend: () -> Unit
) {
    val balance = income - expense
    val peak = maxOf(abs(expense), abs(income), abs(balance))
    val blue = colorResource(R.color.line_chart_blue)
    val expenseTint = colorResource(if (redExpense) R.color.pie_chart_1 else R.color.pie_chart_7)
    val incomeTint = colorResource(if (redExpense) R.color.pie_chart_7 else R.color.pie_chart_1)
    ReportCard {
        Column(Modifier.fillMaxWidth().clickable(onClick = onBreakdown).padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)) {
            SectionTitle(stringResource(R.string.chart_balance), when {
                peak == 0.0 -> stringResource(R.string.chart_empty_balance_month)
                daily != null -> "日均结余 " + reportMoney(daily, hidden)
                else -> ""
            })
            val rows = listOf(
                Triple(R.string.speeding, expense, expenseTint),
                Triple(R.string.income, income, incomeTint),
                Triple(R.string.balance, balance, blue)
            )
            rows.forEach { (label, amount, color) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(label), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    Box(Modifier.weight(1f).height(9.dp).clip(CircleShape).background(color.copy(alpha = .12f))) {
                        if (peak > 0) Spacer(Modifier.fillMaxHeight().fillMaxWidth((abs(amount) / peak).toFloat()).background(color, CircleShape))
                    }
                    Box(Modifier.width(86.dp), Alignment.CenterEnd) {
                        BasicText(reportMoney(amount, hidden), maxLines = 1,
                            style = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium),
                            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp))
                    }
                }
            }
        }
        TrendSection(stringResource(R.string.chart_type_balance), trend,
            TrendSeries(stringResource(R.string.balance), trend.map { it.balance }, blue), averageMonths, hidden, onTrend)
    }
}

@Composable
private fun SectionTitle(title: String, note: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Text(note, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TrendSection(title: String, trend: List<TrendPoint>, series: TrendSeries,
    averageMonths: Int?, hidden: Boolean, onClick: () -> Unit) {
    val total = series.values.sum()
    val average = if (averageMonths != null && total > 0) total / averageMonths else null
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp)) {
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.surfaceContainer))
        Spacer(Modifier.height(5.dp))
        SectionTitle(title, if (average == null) "" else stringResource(R.string.chart_avg, reportMoney(average, hidden)))
        TrendPlot(trend.map { "${it.month + 1}月" }, listOf(series), hidden, average, Modifier.fillMaxWidth().height(118.dp))
    }
}
