package dev.shoreninth.rine.ui

import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.core.base.XxSettingActivity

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
    modifier: Modifier = Modifier.background(MaterialTheme.colorScheme.surface).navigationBarsPadding().imePadding()
        .padding(horizontal = 16.dp),
    delete: (() -> Unit)? = null,
    secondaryButton: @Composable (RowScope.() -> Unit)? = null,
    save: () -> Unit
) {
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (delete != null) FilledTonalButton(onClick = delete, modifier = Modifier.weight(1f)) { Text("删除") }
        secondaryButton?.invoke(this)
        Button(onClick = save, modifier = Modifier.weight(2f)) { Text(label) }
    }
}
