package dev.shoreninth.rine.detail

import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.extra.ExtraReconciliation
import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.showLedgerMessage
import kotlinx.coroutines.launch

/**
 * 批量操作的纯业务控制器（与 UI 解耦，供 Compose 页面与 XML 页面的 DetailBatchBars 共用）。
 *
 * 口径对齐原版 `detail/base/l.java` 的 mBatchUiHelper：删除、对账、编辑、迁出、合并、关联、导出。
 */
class DetailBatchController(
    private val activity: AppCompatActivity,
    private val details: () -> List<DetailEntity>,
    private val selected: () -> Set<Long>,
    private val setSelected: (Set<Long>) -> Unit,
    private val bookId: () -> Long,
    private val accountNames: () -> Map<Long, String>,
    private val onFinished: () -> Unit,
    private val onChrome: (Boolean) -> Unit = {}
) {
    var selectionMode: Boolean = false
        private set

    fun enter(preSelect: DetailEntity? = null) {
        if (selectionMode) return
        selectionMode = true
        setSelected(if (preSelect != null) setOf(preSelect.id) else emptySet())
        onChrome(true)
    }

    fun exit() {
        if (!selectionMode) return
        selectionMode = false
        setSelected(emptySet())
        onChrome(false)
    }

    fun toggleSelect(detail: DetailEntity) {
        val current = selected()
        setSelected(if (detail.id in current) current - detail.id else current + detail.id)
    }

    fun selectAll() = setSelected(details().map { it.id }.toSet())

    fun clearSelection() = setSelected(emptySet())

    private fun selectedIds(): List<Long> = selected().toList()

    private fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
    }

    fun confirmDeleteSelected() {
        val ids = selectedIds()
        if (ids.isEmpty()) return
        activity.showLedgerMessage(
            activity.getText(R.string.action_delete),
            activity.getString(R.string.batch_delete, ids.size),
            activity.getText(R.string.action_delete)
        ) {
            activity.lifecycleScope.launch {
                val db = AppDatabase.get(activity)
                val repo = LedgerRepository(db)
                ids.forEach { repo.delete(it) }
                db.accountDao().all().forEach { repo.recomputeAccountBalance(it.id) }
                exit()
                onFinished()
            }
        }
    }

    /** 批量对账：标记为已核对（口径同 ExtraReconciliation：refundAccountId == -100）。 */
    fun markSelectedChecked() {
        val ids = selectedIds()
        if (ids.isEmpty()) return
        activity.lifecycleScope.launch {
            val db = AppDatabase.get(activity)
            ids.forEach { id ->
                db.detailDao().findById(id)?.let { ExtraReconciliation.setChecked(db, it, true) }
            }
            toast(activity.getString(R.string.account_reconciliation_confirm_tip, ids.size))
            exit()
            onFinished()
        }
    }

    /** 批量编辑入口（原版 detail/base/i.java case 2）：按类型分组，多类型先选类型。 */
    fun openBatchEdit() {
        val selectedIds = selected()
        if (selectedIds.isEmpty()) return
        val byType = details()
            .filter { selectedIds.contains(it.id) && it.detailType != DetailEntity.TYPE_SYSTEM }
            .groupBy { it.detailType }
        if (byType.isEmpty()) {
            toast(activity.getString(R.string.batch_no_change))
            return
        }
        if (byType.size > 1) {
            val types = byType.keys.toList()
            val labels = types.map {
                activity.getString(R.string.batch_edit_item, byType.getValue(it).size, batchTypeLabel(it))
            }
            activity.chooseOne(activity.getString(R.string.batch_edit_dialog_title), labels, -1) { which ->
                val type = types[which]
                DetailBatchEditActivity.start(activity, byType.getValue(type).map { it.id }.toLongArray(), type)
            }
            return
        }
        val entry = byType.entries.first()
        DetailBatchEditActivity.start(activity, entry.value.map { it.id }.toLongArray(), entry.key)
    }

    private fun batchTypeLabel(type: Int): String = when (type) {
        DetailEntity.TYPE_INCOME -> "收入"
        DetailEntity.TYPE_TRANSFER -> "转账"
        DetailEntity.TYPE_BORROW -> "借贷"
        else -> "支出"
    }

    /** 批量迁移：移动到其它账本。 */
    fun migrateSelected() {
        val ids = selectedIds()
        if (ids.isEmpty()) return
        activity.lifecycleScope.launch {
            val db = AppDatabase.get(activity)
            val books = db.accountBookDao().all().filter { it.id != bookId() }
            if (books.isEmpty()) return@launch
            val names = books.map { it.name }
            activity.chooseOne(activity.getString(R.string.action_migrate), names, -1) { which ->
                activity.lifecycleScope.launch {
                    val target = books[which]
                    ids.forEach { id ->
                        db.detailDao().findById(id)?.let { detail ->
                            detail.bookId = target.id
                            detail.lastUpdateTime = System.currentTimeMillis()
                            db.detailDao().update(detail)
                        }
                    }
                    val repo = LedgerRepository(db)
                    db.accountDao().all().forEach { repo.recomputeAccountBalance(it.id) }
                    toast(activity.getString(R.string.batch_migrate_success, ids.size))
                    exit()
                    onFinished()
                }
            }
        }
    }

    /** 合并明细：金额相加，保留最早那笔的类别/账户。 */
    fun mergeSelected() {
        val ids = selectedIds()
        if (ids.size < 2) return
        activity.showLedgerMessage(activity.getText(R.string.detail_merge),
            activity.getString(R.string.detail_merge_msg, ids.size)) {
            activity.lifecycleScope.launch {
                val db = AppDatabase.get(activity)
                val repo = LedgerRepository(db)
                val list = ids.mapNotNull { db.detailDao().findById(it) }.sortedBy { it.time }
                if (list.size < 2) return@launch
                val base = list.first()
                base.amount = list.sumOf { it.amount }
                base.lastUpdateTime = System.currentTimeMillis()
                db.detailDao().update(base)
                list.drop(1).forEach { repo.delete(it.id) }
                db.accountDao().all().forEach { repo.recomputeAccountBalance(it.id) }
                exit()
                onFinished()
            }
        }
    }

    /** 关联明细：给选中的多笔明细打上同一个 linkId。 */
    fun linkSelected() {
        val ids = selectedIds()
        if (ids.size < 2) return
        activity.showLedgerMessage(activity.getText(R.string.detail_link),
            activity.getString(R.string.batch_link, ids.size)) {
            activity.lifecycleScope.launch {
                val db = AppDatabase.get(activity)
                val newLinkId = db.detailLinkDao().insert(
                    DetailLinkEntity(name = activity.getString(R.string.detail_link_default_name))
                )
                ids.forEach { id ->
                    db.detailDao().findById(id)?.let { detail ->
                        detail.linkId = newLinkId
                        detail.lastUpdateTime = System.currentTimeMillis()
                        db.detailDao().update(detail)
                    }
                }
                toast(activity.getString(R.string.batch_link_success))
                exit()
                onFinished()
            }
        }
    }

    /** 导出明细：把选中明细拼成 CSV 文本分享。 */
    fun exportSelected() {
        val selectedIds = selected()
        val list = details().filter { selectedIds.contains(it.id) }
        if (list.isEmpty()) return
        val accounts = accountNames()
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
        val sb = StringBuilder()
        sb.append("日期,类型,分类,账户,金额,备注\n")
        list.forEach { d ->
            val type = when (d.detailType) {
                DetailEntity.TYPE_INCOME -> "收入"
                DetailEntity.TYPE_TRANSFER -> "转账"
                DetailEntity.TYPE_BORROW -> "借贷"
                else -> "支出"
            }
            sb.append(fmt.format(java.util.Date(d.time))).append(',')
                .append(type).append(',')
                .append(d.typeName ?: "").append(',')
                .append(accounts[d.accountId] ?: "").append(',')
                .append(AmountUtils.plain(d.amount)).append(',')
                .append((d.remark ?: "").replace(",", " ")).append('\n')
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, activity.getString(R.string.action_export))
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.action_export)))
    }
}
