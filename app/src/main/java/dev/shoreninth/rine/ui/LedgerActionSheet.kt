package dev.shoreninth.rine.ui

import android.app.Activity
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import dev.shoreninth.rine.R

internal class LedgerAction(
    val label: String,
    val icon: Int,
    val destructive: Boolean = false,
    val run: () -> Unit
)

/** 从原生列表和 Compose 页共用的操作面板，跟随弹窗的生命周期释放。 */
internal fun Activity.showLedgerActions(
    title: String,
    actions: List<LedgerAction>,
    subtitle: String? = null,
    amount: String? = null,
    amountColor: Color = Color.Unspecified
) {
    if (isFinishing || isDestroyed) return
    val sheet = BottomSheetDialog(this)
    val content = ComposeView(sheet.context)
    content.setContent {
        LedgerTheme {
            val colors = MaterialTheme.colorScheme
            Column(Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                Spacer(Modifier.padding(top = 9.dp).align(Alignment.CenterHorizontally).size(36.dp, 4.dp)
                    .background(colors.onSurface.copy(alpha = .16f), CircleShape))
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!subtitle.isNullOrEmpty()) {
                            Text(subtitle, Modifier.padding(top = 4.dp), fontSize = 13.sp,
                                color = colors.onSurfaceVariant)
                        }
                    }
                    if (amount != null) Text(amount, Modifier.padding(start = 10.dp), fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (amountColor == Color.Unspecified) colors.onSurface else amountColor)
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    actions.groupBy { it.destructive }.forEach { (destructive, group) ->
                        val tint = if (destructive) colors.error else colors.primary
                        Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer) {
                            Column(Modifier.fillMaxWidth()) {
                                group.forEach { item ->
                                    Row(Modifier.fillMaxWidth().clickable {
                                        if (sheet.isShowing) {
                                            sheet.dismiss()
                                            item.run()
                                        }
                                    }.heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Icon(painterResource(item.icon), null, Modifier.size(32.dp)
                                            .background(tint.copy(alpha = .09f), CircleShape).padding(6.dp), tint = tint)
                                        Text(item.label, Modifier.weight(1f), fontSize = 16.sp,
                                            color = if (destructive) tint else colors.onSurface)
                                        if (item.icon == R.drawable.ic_ui_more) {
                                            Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(17.dp),
                                                tint = colors.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                FilledTonalButton(onClick = { sheet.dismiss() },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text(getString(R.string.action_cancel))
                }
            }
        }
    }
    sheet.setContentView(content)
    sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.background = null
    sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    sheet.show()
}
