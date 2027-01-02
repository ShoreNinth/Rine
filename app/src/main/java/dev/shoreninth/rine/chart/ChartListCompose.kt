@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.shoreninth.rine.chart

import android.graphics.Color as AndroidColor
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.core.util.CategoryIconBinder
import dev.shoreninth.rine.core.util.TextTileDrawable
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.manage.ManageColors
import dev.shoreninth.rine.manage.ManageIcons
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SwitchPreference
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 图表明细列表的共享 Compose 组件：头卡 / 聚合行 / 收支差行 / 逐月行 / 弹层。
 * 供 [ChartListActivity] 使用，替代 chart_list_activity.xml、chart_list_header.xml、
 * chart_list_item.xml、chart_list_balance_day_item.xml、chart_list_month_item.xml、
 * chart_action_dialog.xml、chart_list_setting_dialog.xml 的 ViewBinding 渲染。
 */

/** 按维度解析行图标所需的实体表。 */
data class ChartIconMaps(
    val subCategories: Map<Long, SubCategoryEntity> = emptyMap(),
    val categories: Map<Long, CategoryEntity> = emptyMap(),
    val accounts: Map<Long, AccountEntity> = emptyMap(),
    val members: Map<Long, MemberEntity> = emptyMap(),
    val shops: Map<Long, ShopEntity> = emptyMap(),
    val tags: Map<Long, TagEntity> = emptyMap()
)

/** 头卡三栏（收支差模式）。 */
data class ChartBalanceColumns(
    val income: String,
    val expense: String,
    val balance: String,
    val avgIncome: String,
    val avgExpense: String,
    val avgBalance: String
)

/** 头卡饼图状态。 */
data class ChartPieState(
    val slices: List<PieSlice>,
    val palette: IntArray,
    val total: Double,
    val percent: Boolean
)

/** 头卡折线状态。 */
internal data class ChartTrendState(
    val labels: List<String>,
    val series: List<TrendSeries>
)

/** 头卡整体状态。 */
internal data class ChartHeaderState(
    val balanceColumns: ChartBalanceColumns? = null,
    val columnTitles: List<String>? = null,
    val centerAmount: String = "",
    val centerAmountColor: Int = 0,
    val centerSubtitle: String = "",
    val pie: ChartPieState? = null,
    val trend: ChartTrendState? = null,
    val showBalanceLineToggle: Boolean = false,
    val balanceLineSi: Boolean = false,
    val hidden: Boolean = false
)

/** 顶部汇总卡（对应 chart_list_header.xml）。 */
@Composable
internal fun ChartHeaderCard(
    state: ChartHeaderState,
    onTogglePiePercent: () -> Unit,
    onToggleBalanceLine: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        state.balanceColumns?.let { cols ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BalanceColumn(
                    stringResource(R.string.income), cols.income, cols.avgIncome,
                    Color(DetailFormat.amountColor(context, dev.shoreninth.rine.data.entity.DetailEntity.TYPE_INCOME, 0, false))
                )
                BalanceColumn(
                    stringResource(R.string.speeding), cols.expense, cols.avgExpense,
                    Color(DetailFormat.amountColor(context, dev.shoreninth.rine.data.entity.DetailEntity.TYPE_SPEEDING, 0, false))
                )
                BalanceColumn(stringResource(R.string.balance), cols.balance, cols.avgBalance, colors.onSurface)
            }
        }
        Spacer(Modifier.height(10.dp))
        LedgerCard(Modifier.fillMaxWidth()) {
            if (state.centerAmount.isNotEmpty() || state.centerSubtitle.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        state.centerAmount,
                        color = Color(state.centerAmountColor),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (state.centerSubtitle.isNotEmpty()) {
                        Text(
                            state.centerSubtitle,
                            Modifier.padding(top = 4.dp),
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (state.showBalanceLineToggle) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    ToggleChip(
                        stringResource(R.string.speeding_income),
                        selected = state.balanceLineSi,
                        onClick = { onToggleBalanceLine(true) }
                    )
                    Spacer(Modifier.width(8.dp))
                    ToggleChip(
                        stringResource(R.string.balance),
                        selected = !state.balanceLineSi,
                        onClick = { onToggleBalanceLine(false) }
                    )
                }
            }
            state.pie?.let { pie ->
                if (pie.slices.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.weight(2f).height(146.dp)) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    PieChart(ctx).apply {
                                        ChartStyles.setupInteractivePieChart(ctx, this)
                                        setHighlightPerTapEnabled(false)
                                        holeRadius = 71f
                                        transparentCircleRadius = 71f
                                        setExtraOffsets(0f, 0f, 0f, 0f)
                                    }
                                },
                                update = { chart ->
                                    val entries = pie.slices.map { PieEntry(it.amount.toFloat(), it.name) }
                                    val dataSet = PieDataSet(entries, null).apply {
                                        setDrawValues(false)
                                        setColors(*pie.palette)
                                        sliceSpace = if (entries.size > 1) 2.5f else 0f
                                        selectionShift = 0f
                                        setAutomaticallyDisableSliceSpacing(true)
                                    }
                                    chart.data = PieData(dataSet)
                                    chart.invalidate()
                                }
                            )
                            TextButton(
                                onClick = onTogglePiePercent,
                                modifier = Modifier.align(Alignment.Center)
                            ) {
                                Text(
                                    stringResource(
                                        if (pie.percent) R.string.chart_percent else R.string.chart_not_percent
                                    ),
                                    color = colors.onSurfaceVariant, fontSize = 12.sp
                                )
                            }
                        }
                        val legend = pie.slices.map { slice ->
                            val label = if (pie.percent) {
                                val ratio = if (pie.total <= 0.0) 0.0 else slice.amount / pie.total * 100.0
                                String.format(Locale.getDefault(), "%.2f%%", ratio)
                            } else {
                                reportMoney(slice.amount, state.hidden)
                            }
                            slice.name to label
                        }
                        Column(Modifier.weight(3f).padding(start = 16.dp)) {
                            DetailLegend(legend, pie.palette)
                        }
                    }
                }
            }
            state.trend?.let { trend ->
                if (trend.labels.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        DetailTrend(trend.labels, trend.series, state.hidden)
                    }
                }
            }
        }
        state.columnTitles?.let { titles ->
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                titles.forEach {
                    Text(
                        it, Modifier.weight(1f),
                        color = colors.onSurfaceVariant,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceColumn(title: String, value: String, avg: String, color: Color) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
        Text(
            value, color = color, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (avg.isNotEmpty()) {
            Text(avg, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun ToggleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        label,
        Modifier.clip(RoundedCornerShape(18.dp))
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        fontSize = 13.sp
    )
}

/** 普通报表聚合行（对应 chart_list_item.xml）。 */
@Composable
internal fun ChartGroupRow(
    row: ChartGroup,
    dimension: ChartDimension,
    detailType: Int,
    icons: ChartIconMaps,
    percent: Double,
    tint: Color,
    hideCount: Boolean,
    hidden: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val amountColor = Color(DetailFormat.amountColor(context, detailType, 0, false))
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChartRowIcon(dimension, row, icons)
        Text(
            row.name,
            Modifier.weight(1f).padding(start = 10.dp, end = 6.dp),
            color = colors.onSurface,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (hidden) "••••" else AmountUtils.grouped(row.amount),
                color = amountColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                if (hideCount) {
                    context.getString(R.string.chart_item_count_tag, row.count)
                } else {
                    String.format(Locale.getDefault(), "%.2f%%", percent) + " · " +
                        context.getString(R.string.chart_item_count, row.count)
                },
                color = colors.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1
            )
        }
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp)
            .height(6.dp).clip(CircleShape).background(colors.surfaceContainer)
    ) {
        Box(
            Modifier.fillMaxWidth((percent / 100.0).coerceIn(0.0, 1.0).toFloat())
                .height(6.dp).clip(CircleShape).background(tint)
        )
    }
}

/** 行图标：复用原版 Android 图标绑定逻辑，保证分类/账户/成员/商家/标签图标完全一致。 */
@Composable
private fun ChartRowIcon(dimension: ChartDimension, row: ChartGroup, maps: ChartIconMaps) {
    val context = LocalContext.current
    AndroidView(
        modifier = Modifier.size(34.dp),
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            }
        },
        update = { view -> bindChartRowIcon(view, context, dimension, row, maps) }
    )
}

private fun bindChartRowIcon(
    view: ImageView,
    context: android.content.Context,
    dimension: ChartDimension,
    row: ChartGroup,
    maps: ChartIconMaps
) {
    val detail = row.sample
    view.background = null
    view.setPadding(0, 0, 0, 0)
    view.imageTintList = null
    view.setImageDrawable(null)
    fun dp(value: Float) = (value * context.resources.displayMetrics.density).toInt()
    when (dimension) {
        ChartDimension.ITEM_TYPE -> {
            val sub = detail?.itemTypeId?.let { maps.subCategories[it] }
            if (sub != null) {
                ManageIcons.applySubCategory(view, sub)
            } else {
                view.setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
                view.setImageResource(CategoryIcon.of(null))
            }
        }
        ChartDimension.TYPE -> {
            val category = detail?.typeId?.let { maps.categories[it] }
            if (category != null) {
                ManageIcons.applyCategory(view, category)
            } else {
                view.setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
                view.setImageResource(CategoryIcon.of(null))
            }
        }
        ChartDimension.ACCOUNT -> {
            val account = detail?.accountId?.let { maps.accounts[it] }
            AccountIconBinder.bind(view, account)
        }
        ChartDimension.MEMBER -> {
            val member = maps.members.values.firstOrNull { it.name == row.name }
            if (member != null) ManageIcons.applyMember(view, member.icon)
            else view.setImageResource(R.drawable.bg_circle)
        }
        ChartDimension.SHOP -> {
            val shop = maps.shops.values.firstOrNull { it.name == row.name }
            if (shop != null && !CategoryIconBinder.bind(view, shop.icon)) {
                view.setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
                view.setImageResource(CategoryIcon.of(null))
            }
        }
        ChartDimension.TAG -> {
            val tag = maps.tags.values.firstOrNull { it.name == row.name }
            val color = ManageColors.tagColor(context, tag?.color ?: 0)
            view.setImageDrawable(
                TextTileDrawable(
                    color, row.name.take(1), AndroidColor.WHITE, 13.5f,
                    context.resources.getDimensionPixelSize(R.dimen.icon_bg_size)
                )
            )
            view.setPadding(0, 0, 0, 0)
            view.background = null
        }
    }
}

/** 收支差行（对应 chart_list_balance_day_item.xml）。 */
@Composable
internal fun ChartBalanceRowItem(
    row: ChartBalanceRow,
    format: (Double) -> String,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            row.title, Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(
            format(row.income), Modifier.weight(1f),
            color = Color(DetailFormat.amountColor(context, dev.shoreninth.rine.data.entity.DetailEntity.TYPE_INCOME, 0, false)),
            fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 1
        )
        Text(
            format(row.speeding), Modifier.weight(1f),
            color = Color(DetailFormat.amountColor(context, dev.shoreninth.rine.data.entity.DetailEntity.TYPE_SPEEDING, 0, false)),
            fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 1
        )
        Text(
            format(row.balance), Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 1
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
}

/** 逐月行（对应 chart_list_month_item.xml）。 */
@Composable
internal fun ChartMonthRowItem(
    row: ChartMonthRow,
    format: (Double) -> String,
    highestAmount: Double,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val speeding = row.detailType != dev.shoreninth.rine.data.entity.DetailEntity.TYPE_INCOME
    val red = speeding == Settings.get(context).amountColorRed
    val tint = Color(ContextCompat.getColor(context, if (red) R.color.pie_chart_1 else R.color.pie_chart_7))
    val amountColor = Color(
        DetailFormat.amountColor(
            context, row.detailType, dev.shoreninth.rine.data.entity.DetailEntity.BX_NONE, false
        )
    )
    val circleBg = Color(
        dev.shoreninth.rine.core.util.CategoryCircleIcon.circleColor(
            context, row.detailType, dev.shoreninth.rine.data.entity.DetailEntity.BX_NONE, false, 0
        )
    )
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(circleBg),
                contentAlignment = Alignment.Center
            ) {
                Text(row.monthLabel, color = amountColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    row.title, color = colors.onSurface, fontSize = 14.sp, maxLines = 1
                )
                Box(
                    Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp)
                        .clip(CircleShape).background(colors.surfaceContainer)
                ) {
                    val ratio = if (highestAmount > 0.0) (row.amount / highestAmount).coerceIn(0.0, 1.0) else 0.0
                    Box(
                        Modifier.fillMaxWidth(ratio.toFloat()).height(6.dp)
                            .clip(CircleShape).background(tint)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
                Text(
                    format(row.amount), color = amountColor, fontSize = 15.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1
                )
                Text(
                    if (row.ring.isNotEmpty()) {
                        row.ring + " · " + context.getString(R.string.chart_item_count_tag, row.count)
                    } else {
                        context.getString(R.string.chart_item_count_tag, row.count)
                    },
                    color = when {
                        row.ring.contains("↑") -> Color(ContextCompat.getColor(context, R.color.amount_red))
                        row.ring.contains("↓") -> Color(ContextCompat.getColor(context, R.color.amount_green))
                        else -> colors.onSurfaceVariant
                    },
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
    }
}

/** 报表设置底部弹层（对应 chart_list_setting_dialog.xml）。 */
@Composable
internal fun ChartSettingSheet(
    show: Boolean,
    tagVisible: Boolean,
    shopVisible: Boolean,
    pieCountText: String,
    onTagChange: (Boolean) -> Unit,
    onShopChange: (Boolean) -> Unit,
    onPickPieCount: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!show) return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            SwitchPreference(
                checked = tagVisible,
                onCheckedChange = onTagChange,
                title = stringResource(R.string.setting_chart_tag)
            )
            SwitchPreference(
                checked = shopVisible,
                onCheckedChange = onShopChange,
                title = stringResource(R.string.setting_chart_shop)
            )
            ArrowPreference(
                title = stringResource(R.string.setting_chart_count2),
                summary = pieCountText,
                onClick = onPickPieCount
            )
        }
    }
}

/** 报表下钻操作底部弹层（对应 chart_action_dialog.xml）。 */
@Composable
internal fun ChartActionSheet(
    title: String,
    actions: List<String>,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                title,
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            actions.forEachIndexed { index, label ->
                Text(
                    label,
                    Modifier.fillMaxWidth().clickable { onPick(index) }
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )
            }
            Text(
                stringResource(R.string.action_cancel),
                Modifier.fillMaxWidth().clickable(onClick = onDismiss)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
