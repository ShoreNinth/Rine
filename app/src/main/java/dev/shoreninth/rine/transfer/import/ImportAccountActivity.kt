package dev.shoreninth.rine.transfer.import

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountTypes
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.AutoAccountMapEntity
import dev.shoreninth.rine.transfer.TransferUi
import dev.shoreninth.rine.ui.FormButtons
import dev.shoreninth.rine.ui.GlassPage
import dev.shoreninth.rine.ui.chooseOne
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.ArrowPreference

/** XLS 只在确认导入时创建所选明细用到的账户。 */
class ImportAccountActivity : GlassPage() {
    private val pending = ImportSession.get()
    private val autoCreate = pending?.result?.autoCreateAccounts == true
    private val names = pending?.result?.accounts.orEmpty().toList()
    private var accounts = emptyList<AccountEntity>()
    private val mapping = mutableStateMapOf<BillAccount, Long>()
    private val newTypes = mutableStateMapOf<BillAccount, Int>()
    private var ready by mutableStateOf(false)
    private var saving by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (pending == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            val db = AppDatabase.get(this@ImportAccountActivity)
            accounts = db.accountDao().all()
            val ids = savedInstanceState?.getLongArray("mapping")
            val types = savedInstanceState?.getIntArray("types")
            names.forEachIndexed { index, key ->
                val choices = candidates(key)
                val selected = ids?.getOrNull(index)
                val matched = if (selected != null) choices.find { it.id == selected } else {
                    choices.find { it.name.trim() == key.name }
                }
                if (matched != null) {
                    mapping[key] = matched.id
                } else if (!autoCreate) {
                    val saved = runCatching { db.autoDao().accountMap(key.name) }.getOrNull()
                    if (saved != null && choices.any { it.id == saved.accountId }) mapping[key] = saved.accountId
                }
                types?.getOrNull(index)?.takeIf { it >= 0 }?.let { newTypes[key] = it }
            }
            ready = true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (ready) {
            outState.putLongArray("mapping", LongArray(names.size) { mapping[names[it]] ?: 0L })
            outState.putIntArray("types", IntArray(names.size) { newTypes[names[it]] ?: -1 })
        }
        super.onSaveInstanceState(outState)
    }

    @Composable
    override fun Content() {
        Page(getString(R.string.import_account), bottomBar = {
            if (ready) FormButtons(getString(R.string.next), save = ::save)
        }) {
            if (!ready) return@Page
            item {
                SmallTitle(if (autoCreate) {
                    getString(R.string.import_account_create_count, names.size, names.size - mapping.size)
                } else getString(R.string.import_account_title, names.size))
            }
            items(names, key = { "${it.borrowTarget}:${it.name}" }) { key ->
                val linked = accounts.firstOrNull { it.id == mapping[key] }
                val type = newTypes[key]
                val account = linked ?: remember(key, type) { if (autoCreate) key.suggestAccount(type) else null }
                val summary = when {
                    account == null -> getString(R.string.import_tip_account)
                    linked == null -> AccountTypes.nameOf(this@ImportAccountActivity, account.type) + " · 导入时新建"
                    else -> AccountTypes.nameOf(this@ImportAccountActivity, account.type) + " · 已关联 " + account.name
                }
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
                    ArrowPreference(
                        title = if (key.borrowTarget) getString(R.string.import_borrow_target, key.name) else key.name,
                        summary = summary,
                        startAction = {
                            if (account != null) AndroidView(
                                factory = { ImageView(it) },
                                modifier = Modifier.padding(end = 6.dp).size(34.dp),
                                update = { AccountIconBinder.bind(it, account) }
                            )
                        },
                        enabled = !saving,
                        onClick = { pickAccount(key) }
                    )
                }
            }
        }
    }

    private fun candidates(key: BillAccount): List<AccountEntity> {
        if (!autoCreate) return accounts
        val bookId = requireNotNull(pending).options.bookId
        return accounts.filter { key.accepts(it, bookId) }
    }

    private fun pickAccount(key: BillAccount) {
        val choices = candidates(key)
        val labels = choices.map { it.name + " · " + AccountTypes.nameOf(this, it.type) }.toMutableList()
        val canCreate = autoCreate && choices.none { it.name.trim() == key.name }
        if (canCreate) {
            labels.add(getString(R.string.import_account_create))
            if (!key.borrowTarget) labels.add("指定新账户类型")
        }
        if (labels.isEmpty()) {
            TransferUi.toast(this, getString(R.string.account_empty_tip))
            return
        }
        val selected = when {
            key in mapping -> choices.indexOfFirst { it.id == mapping[key] }
            key in newTypes -> labels.lastIndex
            canCreate -> choices.size
            else -> -1
        }
        chooseOne(key.name, labels, selected) { which ->
            when {
                which < choices.size -> {
                    mapping[key] = choices[which].id
                    newTypes.remove(key)
                }
                which == choices.size -> {
                    mapping.remove(key)
                    newTypes.remove(key)
                }
                else -> {
                    val types = AccountTypes.names(this).take(AccountEntity.TYPE_BORROW)
                    chooseOne("新账户类型", types, newTypes[key] ?: key.suggestAccount().type) { type ->
                        mapping.remove(key)
                        newTypes[key] = type
                    }
                }
            }
        }
    }

    private fun save() {
        if (saving) return
        if (!autoCreate && names.any { it !in mapping }) {
            TransferUi.toast(this, getString(R.string.import_tip_account_null))
            return
        }
        val data = pending ?: return
        saving = true
        val options = data.options.copy(accountMap = mapping.toMap(), newAccountTypes = newTypes.toMap())
        ImportSession.put(data.copy(options = options))
        lifecycleScope.launch {
            if (!autoCreate) runCatching {
                val dao = AppDatabase.get(this@ImportAccountActivity).autoDao()
                val now = System.currentTimeMillis()
                options.accountMap.forEach { (key, id) ->
                    dao.saveAccountMap(AutoAccountMapEntity(text = key.name, accountId = id, useTime = now))
                }
            }
            ImportPreviewActivity.start(this@ImportAccountActivity)
            finish()
        }
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, ImportAccountActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
