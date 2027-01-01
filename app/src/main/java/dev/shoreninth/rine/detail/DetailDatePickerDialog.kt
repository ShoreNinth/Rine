package dev.shoreninth.rine.detail

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.ui.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DetailDatePickerDialog {
    private val QUICK_RANGES = listOf(
        R.string.detail_type_all to 0,
        R.string.date_picker_date_1 to 1,
        R.string.date_picker_date_week to -1,
        R.string.date_picker_date_7 to 7,
        R.string.date_picker_date_30 to 30,
        R.string.date_picker_date_90 to 90,
        R.string.date_picker_date_180 to 180,
        R.string.date_picker_date_365 to 365
    )

    fun show(
        activity: Activity,
        mode: Int,
        year: Int,
        month: Int,
        start: Long = 0L,
        end: Long = 0L,
        allowTabs: Boolean = true,
        onPicked: (mode: Int, year: Int, month: Int, start: Long, end: Long) -> Unit
    ) {
        activity.showLedgerPicker { close ->
            val now = remember { Calendar.getInstance() }
            val currentYear = now.get(Calendar.YEAR)
            val initialYear = year.takeIf { it >= 1970 } ?: currentYear
            var page by remember { mutableIntStateOf(if (allowTabs) mode.coerceIn(0, 2) else 0) }
            var displayYear by remember { mutableIntStateOf(initialYear) }
            var decade by remember { mutableIntStateOf(initialYear / 10 * 10) }
            var first by remember { mutableLongStateOf(start) }
            var last by remember { mutableLongStateOf(end) }
            var quick by remember { mutableStateOf<Int?>(null) }
            var editing by remember { mutableStateOf<Boolean?>(null) }
            val editStart = editing
            if (editStart != null) {
                DatePanel(if (editStart) first else last, DatePart.DATE, { editing = null }) { value ->
                    if (editStart) first = DateUtils.dayStart(value) else last = dayEnd(value)
                    quick = null
                    editing = null
                }
                return@showLedgerPicker
            }
            fun choose(y: Int, m: Int) {
                close()
                onPicked(page, y, m, if (page == 2) first else 0L, if (page == 2) last else 0L)
            }
            PickerPanel(if (allowTabs) "选择日期范围" else "选择月份", close, actions = {
                when (page) {
                    0 -> PickerLink("本月") { choose(currentYear, now.get(Calendar.MONTH)) }
                    1 -> PickerLink("今年") { choose(currentYear, 0) }
                }
            }) {
                if (allowTabs) LedgerSegments(listOf("按月", "按年", "自定义"), page) { page = it }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (page != 2) {
                        val months = page == 0
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            RoundAction(R.drawable.ic_ui_back, if (months) "上一年" else "前十年") {
                                if (months) displayYear = (displayYear - 1).coerceAtLeast(1970)
                                else decade = (decade - 10).coerceAtLeast(1970)
                            }
                            Text(if (months) "${displayYear}年" else "$decade – ${decade + 9}年",
                                fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                            RoundAction(R.drawable.ic_ui_arrow, if (months) "下一年" else "后十年") {
                                if (months) displayYear++ else decade += 10
                            }
                        }
                        val values = if (months) 0..11 else decade..decade + 9
                        values.chunked(if (months) 4 else 5).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                row.forEach { value ->
                                    val selected = if (months) displayYear == initialYear && value == month else value == initialYear
                                    PickerChip(if (months) "${value + 1}月" else value.toString(), selected, Modifier.weight(1f)) {
                                        if (months) choose(displayYear, value) else choose(value, 0)
                                    }
                                }
                            }
                        }
                    } else {
                        QUICK_RANGES.chunked(4).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                row.forEach { (res, days) ->
                                    PickerChip(stringResource(res), quick == days, Modifier.weight(1f)) {
                                        quick = days
                                        first = quickStart(days)
                                        last = dayEnd(System.currentTimeMillis())
                                    }
                                }
                            }
                        }
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(true, false).forEach { from ->
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(if (from) "起始日期" else "截止日期", fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    val time = if (from) first else last
                                    val label = when {
                                        time > 0 -> formatDay(time)
                                        from && last > 0 -> "不限"
                                        else -> "请选择"
                                    }
                                    PickerChip(label, false, Modifier.fillMaxWidth()) { editing = from }
                                }
                            }
                        }
                        if (last > 0 && first > last) {
                            Text("截止日期应晚于或等于起始日期", color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                        }
                    }
                }
                if (page == 2) PickerConfirm {
                    if (last <= 0L) editing = false
                    else if (first > last) editing = true
                    else choose(initialYear, month)
                }
            }
        }
    }

    private fun formatDay(time: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(time))

    private fun quickStart(days: Int): Long = when (days) {
        0 -> 0L
        90 -> monthsAgo(3)
        180 -> monthsAgo(6)
        -1 -> weekStart()
        else -> dayStartOf(days - 1)
    }

    private fun dayEnd(time: Long): Long = Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    private fun dayStartOf(daysAgo: Int): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_MONTH, -daysAgo)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun monthsAgo(months: Int): Long = Calendar.getInstance().apply {
        add(Calendar.MONTH, -months)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun weekStart(): Long = Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.MONDAY
        set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
