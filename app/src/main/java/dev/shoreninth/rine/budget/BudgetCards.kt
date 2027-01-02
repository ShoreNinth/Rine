package dev.shoreninth.rine.budget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.ImageView
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.extra.BudgetDetailUi
import dev.shoreninth.rine.ui.AmountLabel
import kotlin.math.abs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import dev.shoreninth.rine.R
import dev.shoreninth.rine.ui.LedgerCard

@Composable
internal fun BudgetCard(item: BudgetItemEntity, summary: BudgetItemSummary, onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null) {    val colors = MaterialTheme.colorScheme
    val negative = item.detailType == BudgetCalc.DETAIL_TYPE_BALANCE && summary.total < 0
    val expense = item.detailType == 0 || negative
    val remaining = if (negative) -summary.remain else summary.remain
    val active = item.isRepeat || System.currentTimeMillis() in summary.start until summary.end
    val accent = budgetTint(expense, remaining)
    val label = when {
        remaining >= 0 -> "剩余"
        expense -> "超支"
        else -> "超额"
    }
    LedgerCard(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AndroidView(factory = { ImageView(it) }, update = {
                    it.setImageResource(budgetIcon(item.icon))
                }, modifier = Modifier.size(38.dp).background(accent.copy(.1f), CircleShape).padding(7.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.name, Modifier.weight(1f, fill = false), fontSize = 16.sp,
                            color = colors.onSurface,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (item.showHome && onLongClick == null) Icon(painterResource(R.drawable.ic_ui_home),
                            "已在首页显示", Modifier.padding(start = 5.dp).size(14.dp), tint = colors.onSurfaceVariant)
                    }
                    if (!item.isRepeat) Text(BudgetPeriod.formatRange(summary.start, summary.end),
                        color = colors.onSurfaceVariant, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 148.dp)) {
                    Text(label, color = colors.onSurfaceVariant, fontSize = 12.sp)
                    AmountLabel(AmountUtils.compactGrouped(abs(remaining)), size = 21.sp, color = accent)
                }
            }
            BudgetTrack(summary.progress, summary.start, summary.end, active, accent)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val ratio = AmountUtils.grouped(summary.used) + " / " + AmountUtils.grouped(summary.total)
                Text(ratio, Modifier.weight(1f), fontSize = 13.sp, color = colors.onSurfaceVariant)
                if (active) {
                    val daily = remaining.coerceAtLeast(0.0) / BudgetPeriod.dayRemain(summary.start, summary.end).coerceAtLeast(1)
                    Text("剩余日均 " + AmountUtils.grouped(daily), Modifier.weight(1f),
                        fontSize = 13.sp, textAlign = TextAlign.End, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun budgetTint(expense: Boolean, remaining: Double): Color = when {
    expense && remaining < 0 -> colorResource(R.color.amount_red)
    expense -> MaterialTheme.colorScheme.primary
    else -> colorResource(R.color.amount_green)
}

@Composable
private fun BudgetTrack(progress: Int, start: Long, end: Long, active: Boolean, accent: Color) {
    val track = MaterialTheme.colorScheme.onSurface.copy(.08f)
    val marker = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(14.dp)) {
        val width = 7.dp.toPx()
        val left = Offset(width / 2, center.y)
        val right = Offset(size.width - width / 2, center.y)
        drawLine(track, left, right, width, StrokeCap.Round)
        if (progress > 0) drawLine(accent, left, left + (right - left) * (progress / 100f), width, StrokeCap.Round)
        if (active && end > start) {
            val elapsed = ((System.currentTimeMillis() - start).toFloat() / (end - start)).coerceIn(0f, 1f)
            val x = left.x + (right.x - left.x) * elapsed
            drawLine(marker, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun BudgetOverview(data: BudgetDetailUi, totalDays: Int, active: Boolean,
    edit: () -> Unit, transfer: () -> Unit, chart: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val summary = data.summary
    val negative = data.detailType == BudgetCalc.DETAIL_TYPE_BALANCE && summary.total < 0
    val remaining = if (negative) -summary.remain else summary.remain
    val expense = data.detailType == 0 || negative
    val accent = budgetTint(expense, remaining)
    val title = when {
        expense && remaining < 0 -> "预算超支"
        remaining < 0 -> "目标超额"
        expense -> "预算剩余"
        else -> "目标剩余"
    }
    LedgerCard(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), color = accent, fontSize = 15.sp)
                Text(data.dateText, fontSize = 13.sp, color = colors.onSurfaceVariant)
            }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AmountLabel(AmountUtils.compactGrouped(abs(remaining)), Modifier.weight(1f), 30.sp)
                Text("${summary.progress}%", color = accent, fontWeight = FontWeight.SemiBold)
            }
            BudgetTrack(summary.progress, summary.start, summary.end, active, accent)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                @Composable fun RowScope.metric(label: String, value: Double, days: Int) {
                    Column(Modifier.weight(1f)) {
                        Text(label, fontSize = 13.sp, color = colors.onSurfaceVariant)
                        AmountLabel(AmountUtils.grouped(value), Modifier.padding(vertical = 3.dp), 19.sp)
                        Text("日均 " + AmountUtils.grouped(value / days.coerceAtLeast(1)),
                            fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                }
                metric(if (data.detailType == 0) "总预算" else "总目标", abs(summary.total), totalDays)
                metric(when (data.detailType) { 1 -> "已收入"; 2 -> "已结余"; else -> "已支出" }, summary.used, data.dayPassed)
            }
            if (active) {
                val today = if (negative) -abs(data.todayUsed) else data.todayUsed
                val available = if (negative) abs(summary.remain) else summary.remain
                val quota = if (data.dayRemain > 0) ((available + today) / data.dayRemain).coerceAtLeast(0.0) else 0.0
                val label = if (expense) "今日额度 " else "今日目标 "
                Text(label + AmountUtils.grouped(quota) + "　剩余 " + AmountUtils.grouped((quota - abs(today)).coerceAtLeast(0.0)),
                    Modifier.fillMaxWidth().padding(top = 14.dp).background(accent.copy(.08f), RoundedCornerShape(12.dp))
                        .padding(12.dp), fontSize = 14.sp, color = accent)
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple("编辑", R.drawable.ic_ui_edit, edit), Triple("转移", R.drawable.ic_ui_swap, transfer),
                    Triple("报表", R.drawable.ic_ui_stats, chart)).forEach { (name, icon, action) ->
                    Row(Modifier.weight(1f).clip(CircleShape).background(colors.surface).clickable(onClick = action)
                        .height(44.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(icon), null, Modifier.size(17.dp), tint = colors.primary)
                        Text(name, fontSize = 14.sp, color = colors.onSurface)
                    }
                }
            }
        }
    }
}

/** 预算图标：原版 icon 存的是图标 key（如 iw7c_155），先按资源名查，再退回分类图标表。 */
internal fun budgetIcon(icon: String?): Int {
    if (icon.isNullOrEmpty()) return R.drawable.ic_cat_receipt
    val direct = try {
        R.drawable::class.java.fields.firstOrNull { it.name == icon }?.getInt(null) ?: 0
    } catch (e: Exception) {
        0
    }
    if (direct != 0) return direct
    return dev.shoreninth.rine.core.util.CategoryIcon.of(icon)
}
