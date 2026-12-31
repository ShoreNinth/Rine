package dev.shoreninth.rine.misc

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haibin.calendarview.Calendar as LunarDay
import com.haibin.calendarview.a0 as SolarTerms
import com.haibin.calendarview.z as LunarCalendar
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.cycle.LegalWorkDay
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailGrouping
import dev.shoreninth.rine.detail.DetailRepay
import dev.shoreninth.rine.ui.AmountLabel
import dev.shoreninth.rine.ui.LedgerSegments
import dev.shoreninth.rine.ui.PickerConfirm
import dev.shoreninth.rine.ui.PickerPanel
import java.util.Calendar
import kotlin.math.abs
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal class CalendarDay(val items: List<DetailEntity>) {
    val income = DetailGrouping.totalIncome(items)
    val expense = DetailGrouping.totalExpense(items)
    val balance = DetailFormat.round(income - expense)

    fun heat(mode: Int): Double = when (mode) {
        1 -> -expense
        2 -> income
        3 -> balance
        else -> 0.0
    }
}

internal class CalendarMonth(
    val days: Map<Long, CalendarDay> = emptyMap(),
    val due: Map<Long, DetailRepay.Day> = emptyMap(),
    val work: LegalWorkDay.Config = LegalWorkDay.Config(),
    val income: Double = 0.0,
    val expense: Double = 0.0,
    val repay: Double = 0.0
)

// 只复用本地农历和节气数据。农历库的年份表有上限，超出时仍绘制公历。
private fun lunarLabels(res: Resources, year: Int, month: Int, count: Int): List<String> {
    if (year !in 1970..2099) return emptyList()
    if (LunarCalendar.a == null) {
        SolarTerms.c = res.getStringArray(R.array.solar_term)
        SolarTerms.v = res.getStringArray(R.array.trunk_string_array)
        LunarCalendar.a = res.getStringArray(R.array.lunar_first_of_month)
        LunarCalendar.b = res.getStringArray(R.array.tradition_festival)
        LunarCalendar.c = res.getStringArray(R.array.lunar_str)
        LunarCalendar.d = res.getStringArray(R.array.special_festivals)
        LunarCalendar.f = res.getStringArray(R.array.solar_festival)
    }
    return List(count) { index ->
        val date = LunarDay().apply { setYear(year); setMonth(month + 1); setDay(index + 1) }
        LunarCalendar.f(date)
        date.lunar.orEmpty()
    }
}

@Composable
internal fun CalendarCard(
    year: Int, month: Int, selectedDay: Int, data: CalendarMonth, mode: Int, weekStart: Int,
    lunar: Boolean, marks: Boolean, hidden: Boolean, changeMode: (Int) -> Unit,
    shift: (Int) -> Unit, select: (Int) -> Unit
) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val income = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_INCOME, DetailEntity.BX_NONE, false))
    val expense = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_SPEEDING, DetailEntity.BX_NONE, false))
    val first = remember(year, month) { Calendar.getInstance().apply { clear(); set(year, month, 1) } }
    val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
    val offset = (first.get(Calendar.DAY_OF_WEEK) - 1 - weekStart + 7) % 7
    val timestamps = remember(first) {
        val date = first.clone() as Calendar
        List(days) { date.set(Calendar.DAY_OF_MONTH, it + 1); date.timeInMillis }
    }
    val labels = remember(first, lunar) {
        if (lunar) lunarLabels(context.resources, year, month, days) else emptyList()
    }
    val tags = remember(first, data.work) { timestamps.map { LegalWorkDay.tags(it, data.work) } }
    val maxHeat = if (hidden) 0.0 else data.days.values.maxOfOrNull { abs(it.heat(mode)) } ?: 0.0
    val today = DateUtils.dayStart(System.currentTimeMillis())
    val balance = DetailFormat.round(data.income - data.expense)
    Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(colors.surfaceContainer)
            .padding(horizontal = 6.dp, vertical = 10.dp)) {
            fun money(value: Double) = if (hidden) DetailFormat.HIDE_TEXT else AmountUtils.compactGrouped(value)
            CalendarTotal("收入", money(data.income), income)
            CalendarTotal("支出", money(data.expense), expense)
            CalendarTotal("结余", money(balance), colors.onSurface)
            if (data.repay > 0) CalendarTotal("待还", money(data.repay), colors.onSurface)
        }
        LedgerSegments(listOf("收支", "支出", "收入", "结余"), mode, onSelect = changeMode)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surfaceContainer)
            .pointerInput(year, month) {
                var distance = 0f
                detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
                    if (abs(distance) > 42.dp.toPx()) shift(if (distance < 0) 1 else -1)
                }) { _, delta -> distance += delta }
            }.padding(horizontal = 6.dp, vertical = 7.dp)) {
            Row(Modifier.padding(vertical = 6.dp)) {
                repeat(7) { column ->
                    val index = (weekStart + column) % 7
                    Text("日一二三四五六"[index].toString(), Modifier.weight(1f), textAlign = TextAlign.Center,
                        fontSize = 13.sp, color = if (index == 0 || index == 6) colors.primary else colors.onSurfaceVariantSummary)
                }
            }
            // 先按月首偏移补空格，再按周逐行测量，列表重绑或切换热力图时高度始终由整月内容决定。
            repeat((offset + days + 6) / 7) { week ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    repeat(7) { column ->
                        val index = week * 7 + column - offset
                        if (index !in timestamps.indices) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val time = timestamps[index]
                            val day = data.days[time]
                            val heat = day?.heat(mode) ?: 0.0
                            val tint = if (heat < 0) expense else income
                            val selected = index + 1 == selectedDay
                            val fill = when {
                                selected -> colors.primary.copy(.12f)
                                heat != 0.0 && maxHeat > 0 -> tint.copy(.06f + .22f * (abs(heat) / maxHeat).toFloat())
                                else -> Color.Transparent
                            }
                            val shape = RoundedCornerShape(13.dp)
                            val outline = if (selected) Modifier.border(1.5.dp, colors.primary, shape) else Modifier
                            val due = data.due[time]
                            Column(Modifier.weight(1f).fillMaxHeight().padding(1.dp).clip(shape).background(fill)
                                .then(outline).semantics { this.selected = selected }.clickable { select(index + 1) }
                                .heightIn(min = 48.dp).padding(horizontal = 1.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text((index + 1).toString(), color = if (selected || time == today) colors.primary else colors.onSurface,
                                        fontSize = 16.sp, fontWeight = if (selected || time == today) FontWeight.Bold else FontWeight.Medium)
                                    if (due != null) Text("还", fontSize = 9.sp, color = if (due.total > 0) expense else colors.onSurfaceVariantSummary)
                                }
                                val tag = tags[index]
                                if (tag.isNotEmpty()) CellLabel(tag, if (tag == "休") income else colors.primary)
                                else if (index in labels.indices) CellLabel(labels[index], colors.onSurfaceVariantSummary)
                                if (marks && day != null) {
                                    if (mode == 0) {
                                        if (day.income > 0) CellLabel(AmountUtils.compact(day.income), income)
                                        if (day.expense > 0) CellLabel(AmountUtils.compact(day.expense), expense)
                                    } else if (heat != 0.0) {
                                        CellLabel(AmountUtils.compact(if (mode == 3) heat else abs(heat)), tint)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.CalendarTotal(label: String, value: String, color: Color) {
    Column(Modifier.weight(1f).padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        AmountLabel(value, Modifier.fillMaxWidth().padding(top = 3.dp), 17.sp, color, TextAlign.Center)
    }
}

@Composable
private fun CellLabel(label: String, color: Color) {
    BasicText(label, maxLines = 1, style = TextStyle(color = color, fontWeight = FontWeight.Medium),
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 10.sp))
}

@Composable
internal fun CalendarOptions(initialWeek: Int, initialLunar: Boolean, initialAmounts: Boolean,
    close: () -> Unit, save: (Int, Boolean, Boolean) -> Unit) {
    val starts = listOf(1, 6, 7)
    var week by remember { mutableIntStateOf(initialWeek) }
    var lunar by remember { mutableStateOf(initialLunar) }
    var amounts by remember { mutableStateOf(initialAmounts) }
    PickerPanel("日历设置", close) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text("每周起始日", Modifier.padding(start = 6.dp, bottom = 10.dp), fontSize = 14.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            LedgerSegments(listOf("周一", "周六", "周日"), starts.indexOf(week), Modifier.padding(bottom = 12.dp)) { week = starts[it] }
            Card {
                SwitchPreference(title = "显示农历和节气", checked = lunar, onCheckedChange = { lunar = it })
                SwitchPreference(title = "显示每日金额", checked = amounts, onCheckedChange = { amounts = it })
            }
        }
        PickerConfirm { close(); save(week, lunar, amounts) }
    }
}
