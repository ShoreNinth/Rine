package dev.shoreninth.rine.account

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.extra.AccountBankSelectActivity
import dev.shoreninth.rine.extra.AccountTypeCreateActivity
import dev.shoreninth.rine.extra.ExtraAccountTypes
import dev.shoreninth.rine.ui.LedgerPage
import kotlinx.coroutines.launch
import androidx.compose.material3.IconButton
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import dev.shoreninth.rine.ui.LedgerCard

class AccountTypeSelectActivity : LedgerPage() {
    private val editMode by lazy { intent.getBooleanExtra(EXTRA_EDIT_MODE, false) }
    private var custom by mutableStateOf(emptyList<AccountTypeItem>())

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            custom = ExtraAccountTypes.load(AppDatabase.get(this@AccountTypeSelectActivity)).map {
                AccountTypeItem(it.id.toInt(), it.name, it.remark, R.drawable.ic_ui_wallet)
            }
        }
    }

    @Composable
    override fun Content() {
        val defaults = AccountTypes.items(this)
        Page(if (editMode) "选择账户类型" else "添加账户", actions = {
            IconButton(onClick = { AccountTypeCreateActivity.start(this@AccountTypeSelectActivity) }) {
                Icon(painterResource(R.drawable.ic_ui_add), "添加自定义类型", Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
            }
        }) {
            val sections = listOf("日常账户" to defaults.take(4), "其他账户" to defaults.drop(4), "自定义" to custom)
            sections.forEach { (title, section) ->
                if (section.isNotEmpty()) {
                    item {
                        Text(title, Modifier.padding(start = 24.dp, top = 12.dp, bottom = 8.dp),
                            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(section, key = { it.type }) { option -> TypeCard(option) }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    @Composable
    private fun TypeCard(option: AccountTypeItem) {
        val colors = MaterialTheme.colorScheme
        val (icon, tint) = when (option.type) {
            AccountEntity.TYPE_CASH -> R.drawable.ic_ui_coin to Color(0xff299b79)
            AccountEntity.TYPE_DEBIT -> R.drawable.ic_ui_card to colors.primary
            AccountEntity.TYPE_CREDIT -> R.drawable.ic_ui_credit to Color(0xff9366d6)
            AccountEntity.TYPE_NET -> R.drawable.ic_ui_pay to Color(0xff247fca)
            AccountEntity.TYPE_INVEST -> R.drawable.ic_ui_stats to Color(0xffdc7843)
            AccountEntity.TYPE_STORED -> R.drawable.ic_ui_gift to Color(0xffd45d76)
            AccountEntity.TYPE_VIRTUAL -> R.drawable.ic_ui_layers to Color(0xff5490be)
            AccountEntity.TYPE_BORROW -> R.drawable.ic_ui_loan to Color(0xff319993)
            else -> R.drawable.ic_ui_wallet to colors.primary
        }
        LedgerCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)) {
            Row(Modifier.fillMaxWidth().clickable { select(option) }.padding(horizontal = 15.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(icon), null, Modifier.size(42.dp).background(tint.copy(.11f), CircleShape)
                    .padding(9.dp), tint = tint)
                Column(Modifier.weight(1f)) {
                    Text(option.name, fontSize = 17.sp, color = colors.onSurface, fontWeight = FontWeight.Medium)
                    if (option.subName.isNotBlank()) Text(option.subName, Modifier.padding(top = 3.dp),
                        fontSize = 13.sp, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(17.dp), tint = colors.onSurfaceVariant)
            }
        }
    }

    private fun select(item: AccountTypeItem) {
        if (editMode) {
            setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_RESULT_TYPE, item.type)
                .putExtra(EXTRA_RESULT_TYPE_NAME, item.name))
            finish()
            return
        }
        when (item.type) {
            AccountEntity.TYPE_DEBIT, AccountEntity.TYPE_CREDIT, AccountEntity.TYPE_NET ->
                AccountBankSelectActivity.start(this, item.type)
            else -> AccountEditActivity.start(this, item.type, item.iconRes, "", item.name)
        }
    }

    companion object {
        const val EXTRA_EDIT_MODE = "init"
        const val EXTRA_RESULT_TYPE = "result"
        const val EXTRA_RESULT_TYPE_NAME = "result2"

        /** 新增账户：选择类型。 */
        fun start(context: Context) {
            context.startActivity(Intent(context, AccountTypeSelectActivity::class.java))
        }

        /** 编辑账户时换类型（for result）。 */
        fun createForEdit(context: Context): Intent =
            Intent(context, AccountTypeSelectActivity::class.java).putExtra(EXTRA_EDIT_MODE, true)
    }
}
