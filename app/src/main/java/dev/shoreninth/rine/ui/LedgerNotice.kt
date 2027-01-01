package dev.shoreninth.rine.ui

import android.app.Activity
import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.widget.LinearLayoutCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetConfig

@Composable
internal fun LedgerNotice(
    message: String,
    modifier: Modifier = Modifier,
    icon: Int = R.drawable.ic_ui_info,
    error: Boolean = false,
    action: String? = null,
    onOpen: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    if (message.isBlank()) return
    val colors = MaterialTheme.colorScheme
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
                Icon(painterResource(R.drawable.ic_ui_add), "关闭提示", Modifier.size(23.dp)
                    .background(tint.copy(.1f), CircleShape).padding(3.dp).rotate(45f), tint = tint)
            }
        } else if (onOpen != null) {
            Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(18.dp), tint = tint)
        }
    }
}

@Composable
internal fun DismissibleNotice(key: String, message: String, modifier: Modifier = Modifier,
                               icon: Int = R.drawable.ic_ui_info, onOpen: (() -> Unit)? = null) {
    val context = LocalContext.current
    var visible by remember(key) { mutableStateOf(!WidgetConfig.isTipDismissed(context, key)) }
    if (visible) LedgerNotice(message, modifier, icon, onOpen = onOpen, onDismiss = {
        WidgetConfig.setTipDismissed(context, key)
        visible = false
    })
}

private fun Context.canShowLedgerDialog(): Boolean =
    !(this is Activity && (isFinishing || isDestroyed))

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
    if (!canShowLedgerDialog()) return
    val builder = MaterialAlertDialogBuilder(this)
        .setTitle(title?.toString() ?: getString(R.string.tip))
        .setPositiveButton(positive) { _, _ -> onConfirm?.invoke() }
        .setCancelable(cancelable)
        .setOnCancelListener { onCancel?.invoke() }
    if (!message.isNullOrBlank()) builder.setMessage(message.toString())
    if (other != null && onOther != null) builder.setNeutralButton(other) { _, _ -> onOther() }
    if (onConfirm != null || onCancel != null) {
        builder.setNegativeButton("取消") { _, _ -> onCancel?.invoke() }
    }
    builder.show()
}

internal fun Context.confirmWithOption(
    title: String,
    option: String,
    checked: Boolean = false,
    positive: String = "确定",
    message: String? = null,
    onConfirm: (Boolean) -> Unit
) {
    if (!canShowLedgerDialog()) return
    val density = resources.displayMetrics.density
    val row = LinearLayoutCompat(this).apply {
        orientation = LinearLayoutCompat.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding((24 * density).toInt(), (8 * density).toInt(), (24 * density).toInt(), (8 * density).toInt())
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val ripple = TypedValue()
        if (theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)) {
            setBackgroundResource(ripple.resourceId)
        }
    }
    val label = TextView(this, null, 0, R.style.Text_SettingItemTitle).apply {
        text = option
        layoutParams = LinearLayoutCompat.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }
    val toggle = MaterialSwitch(this).apply { isChecked = checked }
    row.addView(label)
    row.addView(toggle)
    row.setOnClickListener { toggle.toggle() }
    val builder = MaterialAlertDialogBuilder(this)
        .setTitle(title)
        .setView(row)
        .setPositiveButton(positive) { _, _ -> onConfirm(toggle.isChecked) }
        .setNegativeButton("取消", null)
        .setCancelable(true)
    if (!message.isNullOrBlank()) builder.setMessage(message)
    builder.show()
}
