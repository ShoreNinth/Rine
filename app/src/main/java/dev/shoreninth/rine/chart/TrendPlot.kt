package dev.shoreninth.rine.chart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import kotlin.math.roundToInt

internal data class TrendSeries(val name: String, val values: List<Double>, val color: Color)

/** 横坐标按时间等距排列。折线、面积和负结余都用同一个零点。 */
@Composable
internal fun TrendPlot(
    labels: List<String>, series: List<TrendSeries>, hidden: Boolean,
    average: Double? = null, modifier: Modifier = Modifier,
    selectedIndex: Int? = null, onSelect: ((Int) -> Unit)? = null
) {
    if (labels.isEmpty() || series.isEmpty()) return
    val muted = colorResource(R.color.md_theme_onSurfaceVariant)
    val foreground = colorResource(R.color.md_theme_onSurface)
    val surface = colorResource(R.color.md_theme_surfaceContainerLow)
    val measurer = rememberTextMeasurer()
    val axisStyle = TextStyle(color = muted, fontSize = 11.sp)
    val valueStyle = TextStyle(color = foreground, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val low = minOf(0.0, series.minOf { it.values.min() })
    val high = maxOf(0.0, series.maxOf { it.values.max() }, average ?: 0.0)
    val range = if (high == low) 1.0 else high - low
    val progress = remember { Animatable(0f) }
    LaunchedEffect(series) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(420))
    }
    val description = remember(labels, series, hidden) {
        series.joinToString("，") { line ->
            val last = reportMoney(line.values.last(), hidden)
            line.name + "，" + labels.last() + " " + last
        }
    }
    val insetDp = 14.dp
    val touch = if (onSelect == null) Modifier else {
        fun select(offset: Float, width: Int, inset: Float) {
            val fraction = ((offset - inset) / (width - 2 * inset).coerceAtLeast(1f)).coerceIn(0f, 1f)
            onSelect((fraction * labels.lastIndex).roundToInt())
        }
        Modifier.pointerInput(labels) {
            detectTapGestures { select(it.x, size.width, insetDp.toPx()) }
        }.pointerInput(labels) {
            detectHorizontalDragGestures { change, _ -> select(change.position.x, size.width, insetDp.toPx()) }
        }
    }
    Canvas(modifier.then(touch).semantics { contentDescription = description }) {
        val axisHeight = measurer.measure(labels.first(), axisStyle).size.height.toFloat()
        val top = axisHeight + 7.dp.toPx()
        val bottom = (size.height - axisHeight - 11.dp.toPx()).coerceAtLeast(top + 1f)
        val inset = insetDp.toPx()
        val step = (size.width - 2 * inset).coerceAtLeast(1f) / labels.lastIndex.coerceAtLeast(1)
        fun x(index: Int) = if (labels.size == 1) size.width / 2 else inset + step * index
        fun y(value: Double) = bottom - ((value - low) / range).toFloat() * (bottom - top)
        val zero = y(0.0)
        val guide = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
        listOf(top, (top + bottom) / 2, bottom).forEach { y ->
            if (kotlin.math.abs(y - zero) > 4.dp.toPx()) {
                drawLine(muted.copy(alpha = .13f), Offset(inset, y), Offset(size.width - inset, y),
                    strokeWidth = 1.dp.toPx(), pathEffect = guide)
            }
        }
        drawLine(muted.copy(alpha = .2f), Offset(inset, zero), Offset(size.width - inset, zero), 1.dp.toPx())
        if (average != null) {
            drawLine(series.first().color.copy(alpha = .65f), Offset(inset, y(average)),
                Offset(size.width - inset, y(average)), 1.dp.toPx(), pathEffect = guide)
        }

        // 先固定首尾刻度，再按照实际文字宽度稀疏中间的日期。
        val labelWidth = measurer.measure(labels.maxBy { it.length }, axisStyle).size.width + 12.dp.toPx()
        val ticks = (size.width / labelWidth).toInt().coerceIn(2, 6).coerceAtMost(labels.size)
        var lastLabel = ""
        repeat(ticks) { tick ->
            val index = (labels.lastIndex * tick.toFloat() / (ticks - 1).coerceAtLeast(1)).roundToInt()
            val label = labels[index]
            if (label != lastLabel) {
                val text = measurer.measure(label, axisStyle)
                val left = (x(index) - text.size.width / 2f).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
                drawText(text, topLeft = Offset(left, size.height - text.size.height))
                lastLabel = label
            }
        }

        series.forEach { line ->
            val offset = if (labels.size == 1 && series.size > 1) {
                if (line === series.first()) -15.dp.toPx() else 15.dp.toPx()
            } else 0f
            val points = line.values.mapIndexed { index, value ->
                Offset(x(index) + offset, y(value * progress.value))
            }
            if (points.size == 1) {
                val point = points.single()
                drawLine(line.color.copy(alpha = .23f), Offset(point.x, zero), point, 12.dp.toPx(), StrokeCap.Round)
            }
            val path = Path().apply {
                moveTo(points.first().x, points.first().y)
                // 两端的控制点保持各自的高度，避免平滑曲线越过真实的最高值或最低值。
                for (i in 1..points.lastIndex) {
                    val a = points[i - 1]
                    val b = points[i]
                    val bend = (b.x - a.x) * .38f
                    cubicTo(a.x + bend, a.y, b.x - bend, b.y, b.x, b.y)
                }
            }
            if (series.size == 1 && points.size > 1) {
                val area = Path().apply {
                    addPath(path)
                    lineTo(points.last().x, zero)
                    lineTo(points.first().x, zero)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(line.color.copy(alpha = .24f),
                    line.color.copy(alpha = .035f)), startY = top, endY = bottom))
            }
            val tint = if (high == low) muted.copy(alpha = .35f) else line.color
            drawPath(path, tint, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            val peak = line.values.indices.maxBy { kotlin.math.abs(line.values[it]) }
            points.forEachIndexed { index, point ->
                if (step >= 15.dp.toPx() || index == peak || index == points.lastIndex) {
                    drawCircle(tint, 3.6.dp.toPx(), point)
                    drawCircle(surface, 1.8.dp.toPx(), point)
                }
            }
            if (selectedIndex != null && selectedIndex in points.indices) {
                val point = points[selectedIndex]
                drawLine(line.color.copy(alpha = .4f), Offset(point.x, top), Offset(point.x, bottom),
                    strokeWidth = 1.dp.toPx(), pathEffect = guide)
                drawCircle(line.color.copy(alpha = .16f), 10.dp.toPx(), point)
                drawCircle(line.color, 5.dp.toPx(), point)
                drawCircle(surface, 2.5.dp.toPx(), point)
            }
            if (series.size == 1 && !hidden && high != low && progress.value > .98f) {
                // 先放峰值，再给有足够间距的点加标签。
                val occupied = mutableListOf<ClosedFloatingPointRange<Float>>()
                val markers = if (points.size > 8) listOf(peak) else listOf(peak) + points.indices.filter { it != peak }
                markers.forEach marker@{ index ->
                    val amount = line.values[index]
                    if (amount == 0.0) return@marker
                    val text = measurer.measure(reportMoney(amount, false), valueStyle)
                    val left = (points[index].x - text.size.width / 2f).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
                    val right = left + text.size.width
                    if (occupied.none { left <= it.endInclusive && right >= it.start }) {
                        occupied.add((left - 6.dp.toPx())..(right + 6.dp.toPx()))
                        val topOfLine = points.subList((index - 1).coerceAtLeast(0), (index + 2).coerceAtMost(points.size))
                            .minOf { point ->
                                val distance = maxOf(left - point.x, point.x - right, 0f)
                                val weight = (1f - distance / step).coerceIn(0f, 1f)
                                points[index].y + (point.y - points[index].y) * weight
                            }
                        drawText(text, topLeft = Offset(left, topOfLine - text.size.height - 6.dp.toPx()))
                    }
                }
            }
        }
    }
}
