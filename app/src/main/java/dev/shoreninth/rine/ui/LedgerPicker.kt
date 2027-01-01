package dev.shoreninth.rine.ui

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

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
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .92f)
        .clip(shape).background(colors.surface).navigationBarsPadding().imePadding()
        .padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
        Spacer(Modifier.align(Alignment.CenterHorizontally).padding(top = 9.dp).size(36.dp, 4.dp)
            .background(colors.onSurface.copy(.16f), CircleShape))
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.weight(1f).padding(start = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            actions()
            if (closeLabel != null) PickerLink(closeLabel, onClose)
        }
        content()
    }
}

@Composable
internal fun PickerLink(label: String, onClick: () -> Unit) {
    Text(label, Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 12.dp),
        fontSize = 15.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
}

@Composable
internal fun PickerConfirm(label: String = "确定", onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(label)
    }
}

@Composable
internal fun PickerChip(label: String, checked: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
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
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (timeMode) {
                        LedgerNumberPicker(value = hour, onValueChange = { hour = it }, range = 0..23,
                            label = { it.toString().padStart(2, '0') + " 时" }, wrapAround = true, modifier = Modifier.weight(1f))
                        LedgerNumberPicker(value = minute, onValueChange = { minute = it }, range = 0..59,
                            label = { it.toString().padStart(2, '0') + " 分" }, wrapAround = true, modifier = Modifier.weight(1f))
                    } else {
                        LedgerNumberPicker(value = year, onValueChange = { year = it }, range = minOf(1970, year)..maxOf(2100, year),
                            label = { "${it}年" }, modifier = Modifier.weight(1.35f))
                        LedgerNumberPicker(value = month, onValueChange = { month = it }, range = 1..12,
                            label = { "${it}月" }, wrapAround = true, modifier = Modifier.weight(1f))
                        key(days) {
                            LedgerNumberPicker(value = day.coerceAtMost(days), onValueChange = { day = it }, range = 1..days,
                                label = { "${it}日" }, wrapAround = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = {
                val now = Calendar.getInstance()
                if (timeMode) {
                    hour = now.get(Calendar.HOUR_OF_DAY)
                    minute = now.get(Calendar.MINUTE)
                } else {
                    year = now.get(Calendar.YEAR)
                    month = now.get(Calendar.MONTH) + 1
                    day = now.get(Calendar.DAY_OF_MONTH)
                }
            }, modifier = Modifier.weight(1f)) { Text(if (timeMode) "现在" else "今天") }
            Button(onClick = {
                val result = base.clone() as Calendar
                result.set(year, month - 1, day.coerceAtMost(days), hour, minute)
                if (part != DatePart.DATE) {
                    result.set(Calendar.SECOND, 0)
                    result.set(Calendar.MILLISECOND, 0)
                }
                onPick(result.timeInMillis)
            }, modifier = Modifier.weight(1.5f)) { Text("确定") }
        }
    }
}

/**
 * 纯 Compose 滚轮数字选择器：5 行可见，居中项高亮，松手后自动吸附到最近一项。
 * 用三份列表模拟 `wrapAround` 无限滚动。
 */
@Composable
private fun LedgerNumberPicker(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    label: (Int) -> String,
    modifier: Modifier = Modifier,
    wrapAround: Boolean = false
) {
    val count = range.last - range.first + 1
    if (count <= 0) return
    val colors = MaterialTheme.colorScheme
    val itemHeight = 45.dp
    val half = 2
    val itemPx = with(LocalDensity.current) { itemHeight.roundToPx() }
    val multiplier = if (wrapAround && count > 1) 3 else 1
    val totalActual = count * multiplier
    val coerced = value.coerceIn(range)
    val valueIndex = coerced - range.first
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = if (multiplier == 3) count + valueIndex else valueIndex
    )
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = state)
    val scope = rememberCoroutineScope()
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    fun valueAt(listIndex: Int): Int? {
        val actual = listIndex - half
        if (actual !in 0 until totalActual) return null
        return range.first + (actual % count)
    }

    val centeredIndex by remember(itemPx) {
        derivedStateOf {
            val first = state.firstVisibleItemIndex
            val offset = state.firstVisibleItemScrollOffset
            first + half + if (offset * 2 >= itemPx) 1 else 0
        }
    }

    LaunchedEffect(centeredIndex) {
        val current = valueAt(centeredIndex) ?: return@LaunchedEffect
        if (current != coerced) currentOnValueChange(current)
    }

    // 停滚后若滑出了中间一份副本，静默回中，避免连续滚动超过一圈半后撞到边界。
    LaunchedEffect(state.isScrollInProgress, multiplier, count) {
        if (multiplier == 3 && !state.isScrollInProgress) {
            val actual = (centeredIndex - half).coerceIn(0, totalActual - 1)
            if (actual !in count until count * 2) {
                state.scrollToItem(count + (actual % count))
            }
        }
    }

    // 外部改值（例如「今天」「现在」或日期联动）时把滚轮滚到对应位置。
    LaunchedEffect(coerced, count, wrapAround) {
        if (valueAt(centeredIndex) == coerced) return@LaunchedEffect
        val currentActual = (centeredIndex - half).coerceIn(0, totalActual - 1)
        val target = if (multiplier == 3) {
            // 三份副本里挑离当前位置最近的一份，避免跨过整轮滚动
            listOf(valueIndex, count + valueIndex, count * 2 + valueIndex)
                .minByOrNull { abs(it - currentActual) } ?: (count + valueIndex)
        } else {
            valueIndex
        }
        state.scrollToItem(target)
    }

    Box(modifier.fillMaxWidth().height(itemHeight * 5).clipToBounds()) {
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(itemHeight)
            .background(colors.surfaceContainerHigh, RoundedCornerShape(14.dp)))
        LazyColumn(Modifier.fillMaxSize(), state = state, flingBehavior = flingBehavior) {
            items(totalActual + half * 2, key = { it }) { listIndex ->
                val actual = listIndex - half
                if (actual !in 0 until totalActual) {
                    Spacer(Modifier.height(itemHeight).fillMaxWidth())
                } else {
                    val itemValue = range.first + (actual % count)
                    val distance = remember(listIndex, itemPx) {
                        derivedStateOf {
                            ((listIndex - state.firstVisibleItemIndex - half) * itemPx -
                                state.firstVisibleItemScrollOffset) / itemPx.toFloat()
                        }
                    }
                    Box(
                        Modifier.height(itemHeight).fillMaxWidth()
                            .clickable(interactionSource = null, indication = null) {
                                if (listIndex != centeredIndex) {
                                    scope.launch { state.animateScrollToItem(actual) }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label(itemValue),
                            color = colors.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer {
                                val normalized = (abs(distance.value) / (half + 0.5f)).coerceIn(0f, 1f)
                                alpha = (1f - normalized) * (1f - normalized * 0.5f)
                                val scale = 1f - 0.2f * normalized
                                scaleX = scale
                                scaleY = scale
                            }
                        )
                    }
                }
            }
        }
    }
}
