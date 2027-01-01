package dev.shoreninth.rine.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 胶囊分段选择器（MD3 配色 + 滑动指示块）。
 *
 * 轨道使用 `surfaceContainer → surfaceContainerHigh` 渐变，选中块为 `primary`，
 * 文字/图标按选中态做颜色过渡；整行宽度均分，文字过长时在 11–15sp 间自动收窄。
 */
@Composable
fun LedgerSegments(
    tabs: List<String>,
    selectedMode: Int,
    modifier: Modifier = Modifier,
    icons: List<Int>? = null,
    onSelect: (Int) -> Unit
) {
    if (tabs.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val trackHeight = if (icons == null) 44.dp else 48.dp
    val inset = 3.dp
    val selected = selectedMode.coerceIn(0, tabs.lastIndex)
    BoxWithConstraints(
        modifier.fillMaxWidth().height(trackHeight)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(colors.surfaceContainer, colors.surfaceContainerHigh)))
    ) {
        val itemWidth = (maxWidth - inset * 2) / tabs.size
        val indicatorOffset by animateDpAsState(
            targetValue = inset + itemWidth * selected,
            label = "segmentIndicator"
        )
        Box(
            Modifier.offset { IntOffset(indicatorOffset.roundToPx(), inset.roundToPx()) }
                .width(itemWidth).height(trackHeight - inset * 2)
                .clip(CircleShape)
                .background(colors.primary)
        )
        Row(
            Modifier.matchParentSize().padding(horizontal = inset),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, label ->
                val isSelected = index == selected
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
                    label = "segmentContent"
                )
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .selectable(selected = isSelected, onClick = { onSelect(index) }, role = Role.Tab)
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (icons != null) {
                        Icon(
                            painter = painterResource(icons[index]),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = contentColor
                        )
                    }
                    BasicText(
                        text = label,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = contentColor,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 15.sp)
                    )
                }
            }
        }
    }
}
