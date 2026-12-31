package dev.shoreninth.rine.ui

import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.core.base.XxSettingActivity
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 账户、预算和周期表单共用固定在底部的操作区。 */
internal fun XxSettingActivity.ledgerFormActions(label: String, delete: (() -> Unit)? = null, save: () -> Unit) {
    val bar = bottomBar as ViewGroup
    bar.removeAllViews()
    bar.addView(ComposeView(this).apply {
        ledgerContent { FormButtons(label, Modifier.navigationBarsPadding().imePadding(), delete, save = save) }
    }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    bar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (scrollView.paddingBottom != bar.height) {
            scrollView.setPadding(scrollView.paddingLeft, scrollView.paddingTop, scrollView.paddingRight, bar.height)
        }
    }
    bar.visibility = View.VISIBLE
}

@Composable
internal fun FormButtons(
    label: String,
    modifier: Modifier = Modifier.background(MiuixTheme.colorScheme.surface).navigationBarsPadding().imePadding()
        .padding(horizontal = 16.dp),
    delete: (() -> Unit)? = null,
    secondaryButton: @Composable (RowScope.() -> Unit)? = null,
    save: () -> Unit
) {
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (delete != null) TextButton(text = "删除", modifier = Modifier.weight(1f), onClick = delete)
        secondaryButton?.invoke(this)
        TextButton(text = label, modifier = Modifier.weight(2f),
            colors = ButtonDefaults.textButtonColorsPrimary(), onClick = save)
    }
}
