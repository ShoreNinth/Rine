package dev.shoreninth.rine.extra

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.chart.ChartStyles
import dev.shoreninth.rine.chart.PieSlice
import dev.shoreninth.rine.chart.ReportRing
import dev.shoreninth.rine.chart.TrendPlot
import dev.shoreninth.rine.chart.TrendSeries
import dev.shoreninth.rine.chart.reportMoney
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.detail.DetailFormat
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
private fun ReportHeading(title: String, options: List<String>, second: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 17.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        val backdrop = rememberLayerBackdrop(backgroundColor = colors.surface)
        Box(Modifier.width(132.dp)) {
            Box(Modifier.matchParentSize().clip(CircleShape).layerBackdrop(backdrop).background(colors.surface))
            GlassSegmentedTabRow(tabs = options, selectedIndex = if (second) 1 else 0,
                onSelect = { onChange(it == 1) }, backdrop = backdrop, modifier = Modifier.fillMaxWidth(),
                height = 36.dp, trackColor = colors.surface, indicatorColor = colors.surfaceContainer,
                selectedContentColor = Color.Transparent, contentColor = Color.Transparent)
            Row(Modifier.matchParentSize().clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
                options.forEachIndexed { index, label ->
                    val selected = (index == 1) == second
                    Text(label, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 14.sp, maxLines = 1,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) colors.primary else colors.onSurfaceVariantSummary)
                }
            }
        }
    }
}

private fun shares(rows: List<AccountShare>, byType: Boolean, limit: Int): List<PieSlice> {
    val all = rows.groupBy { if (byType) it.type else it.name }.map { (key, group) ->
        PieSlice(key, group.sumOf { it.amount.coerceAtLeast(0.0) })
    }.filter { it.amount > 0.0 }.sortedByDescending { it.amount }
    if (all.size <= limit) return all
    return all.take(limit - 1) + PieSlice("其他", all.drop(limit - 1).sumOf { it.amount })
}

@Composable
internal fun CompositionCard(
    rows: List<AccountShare>, debt: Boolean, byType: Boolean, limit: Int, hidden: Boolean,
    onChange: (Boolean) -> Unit
) {
    val colors = MiuixTheme.colorScheme
    val palette = ChartStyles.pieColors(LocalContext.current, redFirst = debt)
    val slices = remember(rows, byType, limit) { shares(rows, byType, limit) }
    val total = AccountRepository.round(rows.sumOf { it.amount })
    val base = slices.sumOf { it.amount }
    var percent by rememberSaveable { mutableStateOf(true) }
    val title = if (debt) "负债" else "资产"
    Card(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
        ReportHeading(title + "构成", listOf("账户", "类型"), byType, onChange)
        if (slices.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(if (total < 0) "总资产" else "暂无" + title + "数据", Modifier.weight(1f),
                    color = colors.onSurfaceVariantSummary, fontSize = 14.sp)
                Text(reportMoney(total, hidden), fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.fillMaxWidth(.36f).wrapContentWidth().widthIn(max = 126.dp).aspectRatio(1f),
                    contentAlignment = Alignment.Center) {
                    ReportRing(slices, palette, Modifier.fillMaxSize())
                    Column(Modifier.fillMaxWidth(.68f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("总" + title, color = colors.onSurfaceVariantSummary, fontSize = 12.sp)
                        Money(reportMoney(total, hidden), colors.onSurface, 18)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable(onClickLabel = if (percent) "显示金额" else "显示占比") { percent = !percent }
                        .heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (byType) "账户类型" else "账户名称", Modifier.weight(1f),
                            color = colors.onSurfaceVariantSummary, fontSize = 12.sp)
                        Text(if (percent) "占比" else "金额", color = colors.primary, fontSize = 13.sp)
                        Icon(painterResource(R.drawable.ot_swap), null, Modifier.padding(start = 4.dp).size(14.dp),
                            tint = colors.primary)
                    }
                    slices.forEachIndexed { index, slice ->
                        Row(Modifier.heightIn(min = 29.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Spacer(Modifier.size(8.dp).background(Color(palette[index]), CircleShape))
                            Text(slice.name, Modifier.weight(1f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val label = when {
                                !percent -> reportMoney(slice.amount, hidden)
                                base == slice.amount -> "100%"
                                else -> String.format(Locale.CHINA, "%.2f%%", slice.amount / base * 100)
                            }
                            Money(label, colors.onSurface, 14, Modifier.widthIn(max = 96.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Money(label: String, color: Color, size: Int, modifier: Modifier = Modifier) {
    BasicText(label, modifier, maxLines = 1, style = TextStyle(color = color, textAlign = TextAlign.End,
        fontWeight = FontWeight.SemiBold), autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size.sp))
}

private const val RECENT_PERIODS = 6

@Composable
internal fun NetAssetCard(points: List<BalancePoint>, byYear: Boolean, hidden: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val plus = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_INCOME, DetailEntity.BX_NONE, false))
    val minus = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_SPEEDING, DetailEntity.BX_NONE, false))
    var expanded by rememberSaveable(byYear) { mutableStateOf(false) }
    val visible = remember(points, expanded) { if (expanded) points else points.takeLast(RECENT_PERIODS) }
    var selected by remember(visible) { mutableIntStateOf(visible.lastIndex) }
    val current = visible.getOrNull(selected)
    fun changeColor(point: BalancePoint) = when {
        point.change > 0 -> plus
        point.change < 0 -> minus
        else -> colors.onSurfaceVariantSummary
    }
    fun changeText(point: BalancePoint): String {
        if (hidden) return "••••"
        val prefix = if (point.change > 0) "+" else ""
        return prefix + AmountUtils.grouped(point.change)
    }
    Card(Modifier.padding(horizontal = 14.dp, vertical = 6.dp).padding(bottom = 12.dp)) {
        ReportHeading("净资产趋势", listOf("按月", "按年"), byYear, onChange)
        if (current == null) {
            Text("暂无净资产数据", Modifier.padding(start = 18.dp, bottom = 20.dp),
                color = colors.onSurfaceVariantSummary, fontSize = 14.sp)
            return@Card
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp)) {
            Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(current.date, fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
                    Money(if (hidden) "••••" else AmountUtils.grouped(current.sum), colors.onSurface, 24)
                }
                Column(Modifier.weight(.8f), horizontalAlignment = Alignment.End) {
                    Text("本期变化", fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
                    Money(changeText(current), changeColor(current), 17)
                }
            }
            val labels = visible.map { if (byYear || visible.size > 12) it.date else it.date.substringAfter("年") }
            TrendPlot(labels, listOf(TrendSeries("净资产", visible.map { it.sum }, colors.primary)), hidden,
                modifier = Modifier.fillMaxWidth().height(if (visible.size == 1) 92.dp else 150.dp),
                selectedIndex = selected, onSelect = { selected = it })
            Row(Modifier.padding(top = 16.dp, bottom = 6.dp, start = 8.dp, end = 8.dp)) {
                listOf("日期", "净资产", "本期变化").forEachIndexed { index, title ->
                    Text(title, Modifier.weight(1f), color = colors.onSurfaceVariantSummary, fontSize = 12.sp,
                        textAlign = if (index == 0) TextAlign.Start else TextAlign.End)
                }
            }
            for (index in visible.indices.reversed()) {
                val point = visible[index]
                val active = selected == index
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (active) colors.primary.copy(alpha = .08f) else Color.Transparent)
                    .clickable { selected = index }.heightIn(min = 44.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(point.date, Modifier.weight(1f), fontSize = 13.sp, color = if (active) colors.primary else colors.onSurface)
                    Money(if (hidden) "••••" else AmountUtils.grouped(point.sum), colors.onSurface, 14, Modifier.weight(1f))
                    Money(changeText(point), changeColor(point), 14, Modifier.weight(1f))
                }
            }
            if (points.size > RECENT_PERIODS) {
                Text(if (expanded) "收起" else "展开全部", Modifier.fillMaxWidth().clickable { expanded = !expanded }
                    .padding(vertical = 14.dp), textAlign = TextAlign.Center, fontSize = 15.sp, color = colors.primary)
            }
        }
    }
}
