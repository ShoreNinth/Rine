package dev.shoreninth.rine.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R

/**
 * M3 版偏好设置组件，替代原 Miuix 的 SmallTitle / BasicComponent / ArrowPreference /
 * SwitchPreference / WindowDropdownPreference。参数名与调用方式与原组件对齐，便于页面逐个迁移。
 */

@Composable
fun LedgerCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(content = content)
    }
}

@Composable
fun SmallTitle(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    insideMargin: PaddingValues = PaddingValues(horizontal = 28.dp, vertical = 8.dp),
) {
    Text(
        text = text,
        modifier = modifier.padding(insideMargin),
        color = textColor,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun BasicComponent(
    title: String? = null,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    role: Role? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val titleColor = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)
    val summaryColor = if (enabled) colors.onSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.38f)
    val clickModifier = if (enabled && onClick != null) {
        Modifier.clickable(onClickLabel = onClickLabel, role = role, onClick = onClick)
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(clickModifier)
            .padding(insideMargin),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (startAction != null) {
                Box(Modifier.padding(end = 12.dp)) { startAction() }
            }
            Column(Modifier.weight(1f)) {
                if (title != null) {
                    Text(
                        text = title,
                        color = titleColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (summary != null) {
                    Text(
                        text = summary,
                        modifier = Modifier.padding(top = 2.dp),
                        color = summaryColor,
                        fontSize = 13.sp,
                    )
                }
            }
            if (endActions != null) {
                Row(
                    modifier = Modifier.padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = endActions,
                )
            }
        }
        if (bottomAction != null) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp)) { bottomAction() }
        }
    }
}

@Composable
fun ArrowPreference(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val arrowTint = if (enabled) colors.onSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.38f)
    BasicComponent(
        title = title,
        modifier = modifier,
        summary = summary,
        startAction = startAction,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        onClick = onClick,
        role = Role.Button,
        enabled = enabled,
        endActions = {
            if (endActions != null) endActions.invoke(this)
            Icon(
                painter = painterResource(R.drawable.ic_ui_arrow),
                contentDescription = null,
                modifier = Modifier.padding(start = 4.dp).size(18.dp),
                tint = arrowTint,
            )
        },
    )
}

@Composable
fun SwitchPreference(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    enabled: Boolean = true,
) {
    BasicComponent(
        title = title,
        modifier = modifier,
        summary = summary,
        startAction = startAction,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        onClick = { onCheckedChange(!checked) },
        role = Role.Switch,
        enabled = enabled,
        endActions = {
            if (endActions != null) endActions.invoke(this)
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                modifier = Modifier.padding(start = 8.dp),
            )
        },
    )
}

@Composable
fun WindowDropdownPreference(
    items: List<String>,
    selectedIndex: Int,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    maxHeight: Dp? = null,
    enabled: Boolean = true,
    showValue: Boolean = true,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    onSelectedIndexChange: ((Int) -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val actualEnabled = enabled && items.isNotEmpty()
    val colors = MaterialTheme.colorScheme
    val arrowTint = if (actualEnabled) colors.onSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.38f)
    val setExpanded: (Boolean) -> Unit = { value ->
        if (expanded != value) {
            expanded = value
            onExpandedChange?.invoke(value)
        }
    }
    Box(modifier = modifier.fillMaxWidth()) {
        BasicComponent(
            title = title,
            summary = summary,
            startAction = startAction,
            bottomAction = bottomAction,
            insideMargin = insideMargin,
            enabled = actualEnabled,
            role = Role.DropdownList,
            onClick = { if (actualEnabled) setExpanded(!expanded) },
            endActions = {
                if (showValue) {
                    val text = items.getOrNull(selectedIndex)
                    if (!text.isNullOrEmpty()) {
                        Text(
                            text = text,
                            modifier = Modifier.padding(end = 4.dp),
                            color = colors.onSurfaceVariant,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    painter = painterResource(R.drawable.ic_ui_down),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp).rotate(if (expanded) 180f else 0f),
                    tint = arrowTint,
                )
            },
        )
        val menuModifier = if (maxHeight != null) Modifier.heightIn(max = maxHeight) else Modifier
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { setExpanded(false) },
            modifier = menuModifier,
        ) {
            items.forEachIndexed { index, item ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = item,
                            color = if (index == selectedIndex) colors.primary else colors.onSurface,
                        )
                    },
                    onClick = {
                        setExpanded(false)
                        onSelectedIndexChange?.invoke(index)
                    },
                )
            }
        }
    }
}
