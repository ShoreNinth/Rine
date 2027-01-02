package dev.shoreninth.rine.extra

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.manage.BookEditActivity
import dev.shoreninth.rine.ui.DismissibleNotice
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.RoundAction

class BookTemplateActivity : LedgerPage() {
    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        Page("选择账本模板", actions = {
            RoundAction(R.drawable.ic_ui_help, "账本帮助", ::showHelp)
        }) {
            item {
                DismissibleNotice(KEY_TIP, "如何复用已有账本的分类和标签？",
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp), R.drawable.ic_ui_help, ::showHelp)
            }
            items(ExtraBookTemplates.list, key = { it.type }) { template ->
                val (icon, tint) = when (template.type) {
                    0 -> R.drawable.ic_ui_home to colors.primary
                    2 -> R.drawable.ic_ui_store to Color(0xFF149C85)
                    3 -> R.drawable.ic_ui_travel to Color(0xFF178FC5)
                    4 -> R.drawable.ic_ui_gift to Color(0xFFDF6744)
                    5 -> R.drawable.ic_ui_heart to Color(0xFFDB658E)
                    6 -> R.drawable.ic_ui_car to Color(0xFF8968DC)
                    else -> R.drawable.ic_ui_add to colors.onSurfaceVariant
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(21.dp)).background(colors.surfaceContainer)
                    .clickable { deliver(template) }.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(icon), null, Modifier.size(46.dp).background(tint.copy(.12f), RoundedCornerShape(16.dp))
                        .padding(10.dp), tint = tint)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(template.name, fontSize = 17.sp, color = colors.onSurface, fontWeight = FontWeight.SemiBold)
                        Text(template.subName, fontSize = 13.sp, color = colors.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                }
            }
            item { Spacer(Modifier.height(14.dp)) }
        }
    }

    private fun showHelp() {
        HelpActivity.start(this, "file:///android_asset/support/common/book.html")
    }

    private fun deliver(template: ExtraBookTemplate) {
        val edit = BookEditActivity.getIntentForCreate(this, template.type, intent.getStringExtra("init"))
        startActivityForResult(edit, REQUEST_EDIT)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_EDIT && resultCode == RESULT_OK) {
            setResult(RESULT_OK, data)
            finish()
        }
    }

    companion object {
        private const val KEY_TIP = "book_template_activity_tip"
        private const val REQUEST_EDIT = 1

        fun createIntent(context: Context, init: String? = null): Intent =
            Intent(context, BookTemplateActivity::class.java).apply {
                if (!init.isNullOrEmpty()) putExtra("init", init)
            }

        fun start(context: Context, init: String? = null) {
            context.startActivity(createIntent(context, init))
        }
    }
}
