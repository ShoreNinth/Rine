package dev.shoreninth.rine.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.ui.LedgerCard

/**
 * 明细列表的共享 Compose 组件：统计卡 / 日分组头 / 年分组头 / 批量条 / 关联组底栏。
 * 供 [DetailListActivity] 及后续明细类页面复用，替代 detail_list_header.xml、
 * detail_list_group.xml、detail_list_group_year.xml 等 XML 布局。
 */

/** 顶部统计卡 + 排序行（对应 detail_list_header.xml）。 */
@Composable
internal fun DetailStatsCard(
    stats: DetailStats,
    showStats: Boolean = true,
    showSortRow: Boolean = true,
    clickable: Boolean = true,
    listTitle: String = stringResource(R.string.detail_list),
    onStatsClick: (Int) -> Unit = {},
    onSortClick: () -> Unit = {}
) {
    if (!showStats && !showSortRow) return
    val context = LocalContext.current
    val settings = Settings.get(context)
    val colors = MaterialTheme.colorScheme
    val hide = settings.hideAmount
    val compact = settings.amountCompact

    fun amountText(value: Double): String =
        if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(value, compact)

    fun avgText(value: Double): String =
        if (hide) DetailFormat.HIDE_TEXT else context.getString(R.string.avg_day) + " " + AmountUtils.display(value, compact)

    if (showStats) {
        LedgerCard(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                Modifier.fillMaxWidth().height(if (stats.showAvg) 86.dp else 65.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatColumn(
                    title = stringResource(
                        if (stats.preferentialMode) R.string.detail_create_preferential_title else R.string.income
                    ),
                    value = amountText(if (stats.preferentialMode) stats.preferential else stats.income),
                    avg = avgText(if (stats.preferentialMode) stats.avgPreferential else stats.avgIncome),
                    showAvg = stats.showAvg,
                    color = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_INCOME, DetailEntity.BX_NONE, false)),
                    modifier = Modifier.weight(1f).clickable(enabled = clickable) { onStatsClick(0) }
                )
                Box(
                    Modifier.width(1.dp).height(44.dp)
                        .background(colors.onSurface.copy(alpha = 0.08f))
                )
                StatColumn(
                    title = stringResource(R.string.speeding),
                    value = amountText(stats.expense),
                    avg = avgText(stats.avgExpense),
                    showAvg = stats.showAvg,
                    color = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_SPEEDING, DetailEntity.BX_NONE, false)),
                    modifier = Modifier.weight(1f).clickable(enabled = clickable) { onStatsClick(1) }
                )
                if (!stats.preferentialMode) {
                    Box(
                        Modifier.width(1.dp).height(44.dp)
                            .background(colors.onSurface.copy(alpha = 0.08f))
                    )
                    StatColumn(
                        title = stringResource(R.string.balance),
                        value = amountText(stats.balance),
                        avg = avgText(stats.avgBalance),
                        showAvg = stats.showAvg,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f).clickable(enabled = clickable) { onStatsClick(2) }
                    )
                }
            }
        }
    }
    if (showSortRow) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                listTitle,
                Modifier.weight(1f),
                color = colors.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(onClick = onSortClick) {
                Text(
                    stats.sortText,
                    color = colors.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 1
                )
                Icon(
                    painterResource(R.drawable.ic_detail_sort), null,
                    Modifier.padding(start = 4.dp).size(16.dp),
                    tint = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatColumn(
    title: String,
    value: String,
    avg: String,
    showAvg: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 1
        )
        BasicText(
            value,
            Modifier.fillMaxWidth(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = color, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 17.sp)
        )
        if (showAvg) {
            BasicText(
                avg,
                Modifier.fillMaxWidth(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            )
        }
    }
}

/** 日分组标题（对应 detail_list_group.xml，点按在该日新建一笔）。 */
@Composable
internal fun DetailDayGroupHeader(group: DetailGroup, onClick: () -> Unit) {
    val context = LocalContext.current
    val settings = Settings.get(context)
    val hide = settings.hideAmount
    val compact = settings.amountCompact
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = 8.dp, bottom = 3.dp)
            .heightIn(min = 30.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            group.title,
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        if (group.income > 0.0) {
            Text(
                stringResource(R.string.income_sample),
                Modifier.padding(end = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
            Text(
                if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(group.income, compact),
                Modifier.padding(end = 8.dp),
                color = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_INCOME, DetailEntity.BX_NONE, false)),
                fontSize = 13.sp,
                maxLines = 1
            )
        }
        if (group.expense > 0.0) {
            Text(
                stringResource(R.string.speeding_sample),
                Modifier.padding(end = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
            Text(
                if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(group.expense, compact),
                color = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_SPEEDING, DetailEntity.BX_NONE, false)),
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

/** 年账单月份分组标题（对应 detail_list_group_year.xml，点按展开/收起）。 */
@Composable
internal fun DetailYearGroupHeader(group: DetailGroup, expanded: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val settings = Settings.get(context)
    val hide = settings.hideAmount
    val compact = settings.amountCompact
    val colors = MaterialTheme.colorScheme
    fun amountText(value: Double): String =
        if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(value, compact)

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            .heightIn(min = 56.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp)
                .widthIn(min = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                group.monthLabel ?: group.title,
                color = colors.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            if (!group.yearLabel.isNullOrEmpty()) {
                Text(group.yearLabel, color = colors.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.income_sample), color = colors.onSurfaceVariant, fontSize = 12.sp)
                Text(
                    amountText(group.income),
                    Modifier.padding(start = 4.dp),
                    color = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_INCOME, DetailEntity.BX_NONE, false)),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.speeding_sample), color = colors.onSurfaceVariant, fontSize = 12.sp)
                Text(
                    amountText(group.expense),
                    Modifier.padding(start = 4.dp),
                    color = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_SPEEDING, DetailEntity.BX_NONE, false)),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                amountText(DetailFormat.round(group.income - group.expense)),
                color = if (expanded) colors.onSurfaceVariant else colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(stringResource(R.string.balance), color = colors.onSurfaceVariant, fontSize = 11.sp)
        }
        Icon(
            painterResource(if (expanded) R.drawable.ic_group_arrow_bottom else R.drawable.ic_group_arrow_right),
            if (expanded) "收起" else "展开",
            Modifier.padding(start = 6.dp).size(18.dp),
            tint = colors.onSurfaceVariant
        )
    }
}

/** 批量操作条的一个按钮。 */
data class DetailBatchAction(
    val label: String,
    val icon: Int,
    val enabled: Boolean,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

/** 批量操作条（对应 detail_batch_edit_layout.xml）。 */
@Composable
internal fun DetailBatchBar(
    count: Int,
    totalText: String,
    allSelected: Boolean,
    actions: List<DetailBatchAction>,
    onSelectAll: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth()
            .background(colors.surfaceContainer)
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = allSelected, onCheckedChange = onSelectAll)
                Text(
                    stringResource(R.string.action_select_all),
                    color = colors.onSurface, fontSize = 14.sp
                )
            }
            Text(
                stringResource(R.string.batch_count, count),
                color = colors.onSurfaceVariant, fontSize = 13.sp
            )
            Spacer(Modifier.width(8.dp))
            Text(
                totalText,
                color = colors.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        HorizontalDivider(color = colors.onSurface.copy(alpha = 0.07f))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions.forEach { action ->
                TextButton(
                    onClick = action.onClick,
                    enabled = action.enabled
                ) {
                    Icon(
                        painterResource(action.icon), null,
                        Modifier.size(16.dp),
                        tint = if (action.destructive) colors.error else colors.onSurfaceVariant
                    )
                    Text(
                        action.label,
                        Modifier.padding(start = 2.dp),
                        color = if (action.destructive) colors.error else colors.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** 关联组底部操作条（对应 widget_link_bottom_layout.xml）。 */
@Composable
internal fun DetailLinkBottomBar(
    currentDetailName: String?,
    showRename: Boolean,
    onOpenCurrent: () -> Unit,
    onRename: () -> Unit,
    onLinkOff: () -> Unit,
    onCopy: () -> Unit,
    onBatch: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        if (!currentDetailName.isNullOrEmpty()) {
            Box(
                Modifier.padding(16.dp).clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceContainer)
                    .clickable(onClick = onOpenCurrent)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    currentDetailName,
                    color = colors.onSurface,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().background(colors.surfaceContainer),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LinkAction(R.drawable.ic_rename_box_outline, R.string.action_rename, showRename, onRename)
            LinkAction(R.drawable.ic_link_off, R.string.detail_cancel_link, true, onLinkOff)
            LinkAction(R.drawable.ic_action_copy, R.string.detail_link_copy, true, onCopy)
            LinkAction(R.drawable.ic_check_circle_outline, R.string.batch, true, onBatch)
        }
    }
}

@Composable
private fun RowScope.LinkAction(icon: Int, label: Int, visible: Boolean, onClick: () -> Unit) {
    if (!visible) return
    TextButton(onClick = onClick, modifier = Modifier.weight(1f)) {
        Icon(painterResource(icon), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            stringResource(label),
            Modifier.padding(start = 2.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 1
        )
    }
}
