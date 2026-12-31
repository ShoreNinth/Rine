package dev.shoreninth.rine.ui

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.TextButton
import java.util.Calendar
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun Context.showLedgerPicker(
    onCancel: (() -> Unit)? = null,
    cancelable: Boolean = true,
    content: @Composable (close: () -> Unit) -> Unit
) {
    if (this is Activity && (isFinishing || isDestroyed)) return
    val sheet = BottomSheetDialog(this)
    sheet.setCancelable(cancelable)
    if (onCancel != null) sheet.setOnCancelListener { onCancel() }
    sheet.setContentView(ComposeView(sheet.context).apply {
        setContent {
            LedgerTheme {
                // BottomSheetDialog 已为键盘留出高度。悬浮确认面板直接挂载，仍由 PickerPanel 处理。
                Box(Modifier.consumeWindowInsets(WindowInsets.ime)) { content { sheet.dismiss() } }
            }
        }
    })
    sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.background = null
    sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    sheet.behavior.skipCollapsed = true
    sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    sheet.show()
}

@Composable
internal fun PickerPanel(
    title: String,
    onClose: () -> Unit,
    closeLabel: String? = "取消",
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .92f)
        .clip(shape).background(colors.surface).navigationBarsPadding().imePadding()
        .padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
        Spacer(Modifier.align(Alignment.CenterHorizontally).padding(top = 9.dp).size(36.dp, 4.dp)
            .background(colors.onSurface.copy(.16f), CircleShape))
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.weight(1f).padding(start = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            actions()
            if (closeLabel != null) PickerLink(closeLabel, onClose)
        }
        content()
    }
}

@Composable
internal fun PickerLink(label: String, onClick: () -> Unit) {
    Text(label, Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 12.dp),
        fontSize = 15.sp, color = MiuixTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
}

@Composable
internal fun PickerConfirm(label: String = "确定", onClick: () -> Unit) {
    TextButton(text = label, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        colors = ButtonDefaults.textButtonColorsPrimary(), onClick = onClick)
}

@Composable
internal fun PickerChip(label: String, checked: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Box(modifier.clip(RoundedCornerShape(15.dp)).background(if (checked) colors.primary else colors.surfaceContainer)
        .clickable(onClick = onClick).heightIn(min = 46.dp).padding(horizontal = 7.dp, vertical = 8.dp), Alignment.Center) {
        Text(label, fontSize = 15.sp, fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
            color = if (checked) colors.onPrimary else colors.onSurface, textAlign = TextAlign.Center)
    }
}

internal enum class DatePart(val title: String) { DATE("选择日期"), TIME("选择时间"), BOTH("日期和时间") }

internal fun Context.pickLedgerDate(initial: Long, part: DatePart = DatePart.DATE, onPick: (Long) -> Unit) {
    showLedgerPicker { close ->
        DatePanel(initial, part, close) { close(); onPick(it) }
    }
}

@Composable
internal fun DatePanel(initial: Long, part: DatePart, close: () -> Unit, clear: (() -> Unit)? = null, title: String = part.title,
    onPick: (Long) -> Unit) {
    val base = remember { Calendar.getInstance().apply { if (initial > 0) timeInMillis = initial } }
    var year by remember { mutableIntStateOf(base.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(base.get(Calendar.MONTH) + 1) }
    var day by remember { mutableIntStateOf(base.get(Calendar.DAY_OF_MONTH)) }
    var hour by remember { mutableIntStateOf(base.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(base.get(Calendar.MINUTE)) }
    var timeMode by remember { mutableStateOf(part == DatePart.TIME) }
    val days = remember(year, month) {
        Calendar.getInstance().apply { clear(); set(year, month - 1, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val dateLabel = "%04d年%02d月%02d日".format(Locale.ROOT, year, month, day.coerceAtMost(days))
    val timeLabel = "%02d:%02d".format(Locale.ROOT, hour, minute)
    PickerPanel(title, close, actions = { if (clear != null) PickerLink("清除", clear) }) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (part == DatePart.BOTH) {
                LedgerSegments(listOf(dateLabel, timeLabel), if (timeMode) 1 else 0) { timeMode = it == 1 }
            }
            Card {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (timeMode) {
                        NumberPicker(value = hour, onValueChange = { hour = it }, range = 0..23,
                            label = { it.toString().padStart(2, '0') + " 时" }, wrapAround = true, modifier = Modifier.weight(1f))
                        NumberPicker(value = minute, onValueChange = { minute = it }, range = 0..59,
                            label = { it.toString().padStart(2, '0') + " 分" }, wrapAround = true, modifier = Modifier.weight(1f))
                    } else {
                        NumberPicker(value = year, onValueChange = { year = it }, range = minOf(1970, year)..maxOf(2100, year),
                            label = { "${it}年" }, modifier = Modifier.weight(1.35f))
                        NumberPicker(value = month, onValueChange = { month = it }, range = 1..12,
                            label = { "${it}月" }, wrapAround = true, modifier = Modifier.weight(1f))
                        key(days) {
                            NumberPicker(value = day.coerceAtMost(days), onValueChange = { day = it }, range = 1..days,
                                label = { "${it}日" }, wrapAround = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(text = if (timeMode) "现在" else "今天", modifier = Modifier.weight(1f), onClick = {
                val now = Calendar.getInstance()
                if (timeMode) {
                    hour = now.get(Calendar.HOUR_OF_DAY)
                    minute = now.get(Calendar.MINUTE)
                } else {
                    year = now.get(Calendar.YEAR)
                    month = now.get(Calendar.MONTH) + 1
                    day = now.get(Calendar.DAY_OF_MONTH)
                }
            })
            TextButton(text = "确定", modifier = Modifier.weight(1.5f), colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    val result = base.clone() as Calendar
                    result.set(year, month - 1, day.coerceAtMost(days), hour, minute)
                    if (part != DatePart.DATE) {
                        result.set(Calendar.SECOND, 0)
                        result.set(Calendar.MILLISECOND, 0)
                    }
                    onPick(result.timeInMillis)
                })
        }
    }
}
