package dev.shoreninth.rine.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetConfig
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun LedgerNotice(
    message: String,
    modifier: Modifier = Modifier,
    icon: Int = R.drawable.ot_info,
    error: Boolean = false,
    action: String? = null,
    onOpen: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    if (message.isBlank()) return
    val colors = MiuixTheme.colorScheme
    val tint = if (error) colors.error else colors.primary
    val fill = Brush.horizontalGradient(listOf(tint.copy(.105f), tint.copy(.05f)))
    val click = if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onOpen)
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(fill).then(click)
        .heightIn(min = 54.dp).padding(start = 12.dp, end = if (onDismiss == null) 12.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(30.dp).background(tint.copy(.1f), CircleShape)
            .padding(5.dp), tint = tint)
        Text(message, Modifier.weight(1f).padding(start = 10.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            fontSize = 14.sp, lineHeight = 21.sp, color = if (error) tint else colors.onSurface)
        if (action != null) Text(action, fontSize = 14.sp, color = tint, fontWeight = FontWeight.Medium)
        if (onDismiss != null) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "关闭提示",
                onClick = onDismiss), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ot_add), "关闭提示", Modifier.size(23.dp)
                    .background(tint.copy(.1f), CircleShape).padding(3.dp).rotate(45f), tint = tint)
            }
        } else if (onOpen != null) {
            Icon(painterResource(R.drawable.ot_arrow), null, Modifier.size(18.dp), tint = tint)
        }
    }
}

@Composable
internal fun DismissibleNotice(key: String, message: String, modifier: Modifier = Modifier,
                               icon: Int = R.drawable.ot_info, onOpen: (() -> Unit)? = null) {
    val context = LocalContext.current
    var visible by remember(key) { mutableStateOf(!WidgetConfig.isTipDismissed(context, key)) }
    if (visible) LedgerNotice(message, modifier, icon, onOpen = onOpen, onDismiss = {
        WidgetConfig.setTipDismissed(context, key)
        visible = false
    })
}

internal fun Context.showLedgerMessage(
    title: CharSequence?,
    message: CharSequence?,
    positive: CharSequence = getText(R.string.action_confirm),
    other: CharSequence? = null,
    onOther: (() -> Unit)? = null,
    cancelable: Boolean = true,
    onCancel: (() -> Unit)? = null,
    onConfirm: (() -> Unit)? = null
) {
    showLedgerPicker(onCancel = onCancel, cancelable = cancelable) { close ->
        val closeLabel = when {
            onConfirm != null || onCancel != null -> "取消"
            cancelable -> "关闭"
            else -> null
        }
        PickerPanel(title?.toString() ?: getString(R.string.tip), { close(); onCancel?.invoke() }, closeLabel) {
            if (!message.isNullOrBlank()) {
                Text(message.toString(), Modifier.fillMaxWidth().weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 8.dp),
                    fontSize = 16.sp, lineHeight = 24.sp, color = MiuixTheme.colorScheme.onSurface)
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (other != null && onOther != null) {
                    TextButton(text = other.toString(), modifier = Modifier.weight(1f), onClick = { close(); onOther() })
                }
                TextButton(text = positive.toString(), modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(), onClick = { close(); onConfirm?.invoke() })
            }
        }
    }
}

internal fun Context.confirmWithOption(
    title: String,
    option: String,
    checked: Boolean = false,
    positive: String = "确定",
    message: String? = null,
    onConfirm: (Boolean) -> Unit
) {
    showLedgerPicker { close ->
        var enabled by remember { mutableStateOf(checked) }
        PickerPanel(title, close) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (message != null) Text(message, Modifier.padding(horizontal = 6.dp, vertical = 12.dp), fontSize = 16.sp)
                Card { SwitchPreference(title = option, checked = enabled, onCheckedChange = { enabled = it }) }
            }
            PickerConfirm(positive) { close(); onConfirm(enabled) }
        }
    }
}
