package dev.shoreninth.rine.chart

import dev.shoreninth.rine.widget.BookSelectSheet
import dev.shoreninth.rine.ui.DismissibleNotice
import androidx.compose.foundation.shape.RoundedCornerShape
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.backdrop.shadow.Shadow
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.ui.RoundAction
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun ChartHeader(
    period: ChartPeriod, books: List<AccountBookEntity>, selection: List<Long>,
    onMenu: () -> Unit, onDate: () -> Unit, onShift: (Int) -> Unit, onSelect: (Long) -> Unit
) {
    val colors = MiuixTheme.colorScheme
    val compact = LocalConfiguration.current.screenWidthDp < 390
    val context = LocalContext.current
    val label = when {
        selection.singleOrNull() == -1L -> stringResource(R.string.chart_all_book)
        selection.size > 1 -> "${selection.size}本账本"
        else -> books.find { it.id == selection.firstOrNull() }?.name ?: "选账本"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RoundAction(R.drawable.ot_menu, "打开菜单", onMenu)
        PeriodSelector(period.pickerTitle(), !period.isCustom, onDate, onShift, Modifier.weight(1f))
        Row(Modifier.widthIn(max = if (compact) 96.dp else 122.dp).clip(CircleShape).background(colors.surfaceContainer)
            .clickable(enabled = books.isNotEmpty(), onClickLabel = "选择统计账本") {
                BookSelectSheet.show(context, books, selection.firstOrNull() ?: -1L, showAllEntry = true,
                    selectedIds = selection, title = "选择统计账本") { onSelect(it?.id ?: -1L) }
            }
            .heightIn(min = 44.dp).padding(start = 11.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!compact) {
                Icon(painterResource(R.drawable.ot_book), null, Modifier.size(18.dp), tint = colors.primary)
            }
            Text(label, Modifier.weight(1f, fill = false), color = if (compact) colors.primary else colors.onSurface,
                fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(painterResource(R.drawable.ot_down), null, Modifier.size(15.dp), tint = colors.onSurfaceVariantSummary)
        }
    }

}

@Composable
private fun PeriodSelector(
    label: String, canShift: Boolean, onDate: () -> Unit, onShift: (Int) -> Unit,
    modifier: Modifier = Modifier, showCalendar: Boolean = false
) {
    val colors = MiuixTheme.colorScheme
    val arrowWidth = if (!showCalendar && LocalConfiguration.current.screenWidthDp < 390) 36.dp else 44.dp
    @Composable fun Arrow(previous: Boolean) {
        Box(Modifier.size(arrowWidth, 44.dp).clip(CircleShape).clickable { onShift(if (previous) -1 else 1) },
            contentAlignment = Alignment.Center) {
            Icon(painterResource(if (previous) R.drawable.ot_back else R.drawable.ot_arrow),
                if (previous) "上一期" else "下一期", Modifier.size(21.dp), tint = colors.onSurface)
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (canShift) Arrow(true)
        Row(Modifier.weight(1f).clip(CircleShape).clickable(onClickLabel = "选择日期", onClick = onDate)
            .heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center) {
            if (showCalendar) Icon(painterResource(R.drawable.ot_calendar), null,
                Modifier.padding(end = 8.dp).size(20.dp), tint = colors.primary)
            val longRange = label.length > 10
            BasicText(label, Modifier.weight(1f, fill = false), maxLines = if (longRange) 2 else 1,
                style = MiuixTheme.textStyles.body1.copy(color = colors.onSurface, fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = if (longRange) 14.sp else 17.sp))
            if (showCalendar) Icon(painterResource(R.drawable.ot_down), null,
                Modifier.padding(start = 4.dp).size(16.dp), tint = colors.onSurfaceVariantSummary)
        }
        if (canShift) Arrow(false)
    }
}

private fun periodSwipe(canShift: Boolean, onShift: (Int) -> Unit): Modifier {
    return if (!canShift) Modifier else Modifier.pointerInput(Unit) {
        var distance = 0f
        detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
            if (kotlin.math.abs(distance) >= 36.dp.toPx()) onShift(if (distance > 0) -1 else 1)
        }) { _, delta -> distance += delta }
    }
}

@Composable
internal fun DetailPeriodBar(label: String, canShift: Boolean, showTip: Boolean, onDate: () -> Unit, onShift: (Int) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 86.dp, top = 8.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (showTip && canShift) {
            DismissibleNotice("period_swipe_tip", "左右滑动切换日期",
                Modifier.widthIn(max = 286.dp).padding(bottom = 6.dp).background(colors.surfaceContainer, RoundedCornerShape(18.dp)),
                R.drawable.ot_swap)
        }
        PeriodSelector(label, canShift, onDate, onShift, Modifier.widthIn(max = 340.dp).fillMaxWidth()
            .clip(CircleShape).background(colors.surfaceContainer).then(periodSwipe(canShift, onShift)).padding(6.dp),
            showCalendar = true)
    }
}

@Composable
internal fun ChartListWithPeriodBar(
    content: View, label: String, canShift: Boolean, showTip: Boolean,
    onDate: () -> Unit, onShift: (Int) -> Unit
) {
    val backdrop = rememberLayerBackdrop()
    val colors = MiuixTheme.colorScheme
    val surface = colors.surfaceContainer.copy(alpha = if (isRenderEffectSupported()) .76f else .97f)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(colorResource(R.color.md_theme_background))) {
            AndroidView(factory = { content }, modifier = Modifier.fillMaxSize().statusBarsPadding())
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (showTip && canShift) {
                DismissibleNotice("period_swipe_tip", "左右滑动切换日期",
                    Modifier.widthIn(max = 286.dp).padding(bottom = 6.dp).background(colors.surfaceContainer, RoundedCornerShape(18.dp)),
                    R.drawable.ot_swap)
            }
            PeriodSelector(label, canShift, onDate, onShift,
                Modifier.widthIn(max = if (label.length > 10) 358.dp else 286.dp).fillMaxWidth()
                    .drawBackdrop(backdrop, shape = { CircleShape }, effects = {
                        if (isRenderEffectSupported()) {
                            vibrancy()
                            blur(9.dp.toPx())
                        }
                        if (isRuntimeShaderSupported()) lens(6.dp.toPx(), 11.dp.toPx(), depthEffect = true)
                    }, highlight = { Highlight.Plain }, shadow = { Shadow(radius = 14.dp) },
                        onDrawSurface = { drawRect(surface) })
                    .then(periodSwipe(canShift, onShift)).padding(6.dp), showCalendar = true)
        }
    }
}
