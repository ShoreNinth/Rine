package dev.shoreninth.rine.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * 九宫格手势锁（Canvas 重写版，替代 com.andrognito.patternlockview.PatternLockView）。
 *
 * 保持与原库相同的图案编码：每个点按「列 + 行」写成两位十进制字符依序拼接，
 * 这样已存在 [dev.shoreninth.rine.setting.LockStore] 里的手势密码仍然可以校验。
 */
@Composable
fun GesturePattern(
    errorState: Boolean,
    modifier: Modifier = Modifier,
    resetKey: Int = 0,
    onStart: () -> Unit = {},
    onComplete: (String) -> Unit
) {
    val selected = remember { mutableStateListOf<Int>() }
    var dragging by remember { mutableStateOf(false) }
    var pointer by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(resetKey) {
        selected.clear()
        dragging = false
    }

    val primary = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val activeColor = if (errorState) errorColor else primary

    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnComplete by rememberUpdatedState(onComplete)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cellW = size.width / 3f
                    val cellH = size.height / 3f

                    fun cellAt(position: Offset): Int? {
                        if (position.x < 0f || position.y < 0f ||
                            position.x >= size.width || position.y >= size.height
                        ) return null
                        val col = (position.x / cellW).toInt().coerceIn(0, 2)
                        val row = (position.y / cellH).toInt().coerceIn(0, 2)
                        val center = Offset((col + 0.5f) * cellW, (row + 0.5f) * cellH)
                        // 原库命中区为格子中心 60% 的区域
                        if (abs(position.x - center.x) > cellW * 0.3f ||
                            abs(position.y - center.y) > cellH * 0.3f
                        ) return null
                        return row * 3 + col
                    }

                    selected.clear()
                    dragging = false
                    pointer = down.position
                    val start = cellAt(down.position)
                    if (start != null) {
                        currentOnStart()
                        selected.add(start)
                        dragging = true
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            val result = encodePattern(selected)
                            dragging = false
                            if (selected.isNotEmpty()) currentOnComplete(result)
                            break
                        }
                        pointer = change.position
                        val hit = cellAt(change.position)
                        if (hit != null) {
                            if (selected.isEmpty()) {
                                currentOnStart()
                                selected.add(hit)
                                dragging = true
                            } else if (hit !in selected) {
                                addDotWithMiddle(selected, hit)
                            }
                        }
                        change.consume()
                    }
                }
            }
    ) {
        val cellW = size.width / 3f
        val cellH = size.height / 3f
        fun centerOf(index: Int): Offset =
            Offset((index % 3 + 0.5f) * cellW, (index / 3 + 0.5f) * cellH)

        val strokeWidth = 3.dp.toPx()
        // 连线：已选中的点之间 + 当前手指位置
        if (selected.size > 1) {
            val path = Path().apply {
                val first = centerOf(selected.first())
                moveTo(first.x, first.y)
                for (i in 1 until selected.size) {
                    val p = centerOf(selected[i])
                    lineTo(p.x, p.y)
                }
            }
            drawPath(
                path = path,
                color = activeColor,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        if (dragging && selected.isNotEmpty()) {
            val last = centerOf(selected.last())
            drawLine(
                color = activeColor,
                start = last,
                end = pointer,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
        // 九个点
        for (index in 0 until 9) {
            val center = centerOf(index)
            val isSelected = index in selected
            val radius = if (isSelected) 12.dp.toPx() else 5.dp.toPx()
            drawCircle(
                color = if (isSelected) activeColor else primary,
                radius = radius,
                center = center
            )
        }
    }
}

private fun addDotWithMiddle(selected: MutableList<Int>, hit: Int) {
    val last = selected.last()
    val lastRow = last / 3
    val lastCol = last % 3
    val row = hit / 3
    val col = hit % 3
    val dr = row - lastRow
    val dc = col - lastCol
    // 跨过中间点时（如左上→右下、左上→右上）自动补上被越过的点
    if ((abs(dr) == 2 && abs(dc) != 1) || (abs(dc) == 2 && abs(dr) != 1)) {
        val mid = ((lastRow + row) / 2) * 3 + ((lastCol + col) / 2)
        if (mid !in selected) selected.add(mid)
    }
    selected.add(hit)
}

/** 与 PatternLockView.patternToString 完全一致的图案编码。 */
fun encodePattern(selected: List<Int>): String = buildString {
    for (index in selected) {
        append(index % 3)
        append(index / 3)
    }
}
