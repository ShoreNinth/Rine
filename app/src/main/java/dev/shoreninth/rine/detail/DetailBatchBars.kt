package dev.shoreninth.rine.detail

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.chooseOne
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.InsetsUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.databinding.DetailBatchEditLayoutBinding
import dev.shoreninth.rine.extra.ExtraReconciliation
import kotlinx.coroutines.launch

/**
 * 批量操作条（原版 detail/base/l.java 的批量助手 mBatchUiHelper）。
 *
 * 明细列表页与搜索页共用同一套行为：页面只负责提供当前加载的明细、所属账本和刷新回调，
 * 进入/退出批量模式的页面修饰（隐藏 FAB、日期条、关联组底部条等）通过 [onChrome] 通知页面。
 */
/**
 * 批量条需要的适配器能力：明细列表页（DetailListAdapter）、搜索页、日历页（CalendarDayAdapter）共用。
 */
interface BatchSelectAdapter {
    var selectionMode: Boolean
    val selected: MutableSet<Long>
    var onSelectionChanged: (() -> Unit)?
    /** 导出 CSV 时用：账户 id → 账户名。 */
    val accountNames: Map<Long, String>

    fun toggleSelect(detail: DetailEntity)
    fun selectAll(details: List<DetailEntity>)
    fun clearSelection()

    /** 选中态变化后的刷新（通常= notifyDataSetChanged）。 */
    fun notifySelectionChanged()
}

class DetailBatchBars(
    private val activity: AppCompatActivity,
    private val binding: DetailBatchEditLayoutBinding,
    private val adapter: BatchSelectAdapter,
    /** 当前列表里已加载的明细（全选 / 金额合计 / 批量操作的数据源）。 */
    private val details: () -> List<DetailEntity>,
    /** 当前账本（迁移时排除自己）。 */
    private val bookId: () -> Long,
    /** 操作结束或退出批量模式后刷新列表。 */
    private val onFinished: () -> Unit,
    /** 进入（true）/退出（false）批量模式的页面修饰。 */
    private val onChrome: (Boolean) -> Unit = {}
) {

    var selectionMode: Boolean = false
        private set

    fun setup() {
        binding.root.visibility = android.view.View.GONE
        adapter.onSelectionChanged = { if (selectionMode) update() }
        // 原版 u2.b.b(0, layoutEdit)：批量条底部 padding = 导航栏 inset（绝对值，幂等）
        InsetsUtils.setNavigationBarPadding(binding.root)
        binding.ckbAll.setOnClickListener {
            if (binding.ckbAll.isChecked) adapter.selectAll(details()) else adapter.clearSelection()
        }
        binding.tvRemove.setOnClickListener { confirmDeleteSelected() }
        binding.tvCheck.setOnClickListener { markSelectedChecked() }
        binding.tvEdit.setOnClickListener { openBatchEdit() }
        binding.tvMigrate.setOnClickListener { migrateSelected() }
        binding.tvMerge.setOnClickListener { mergeSelected() }
        binding.tvLink.setOnClickListener { linkSelected() }
        binding.tvExport.setOnClickListener { exportSelected() }
    }

    /** 进入批量模式；[preSelect] 非空时预选该笔（长按进入）。 */
    fun enter(preSelect: DetailEntity? = null) {
        if (selectionMode) return
        selectionMode = true
        adapter.selectionMode = true
        preSelect?.let { adapter.selected.add(it.id) }
        adapter.notifySelectionChanged()
        binding.root.visibility = android.view.View.VISIBLE
        onChrome(true)
        update()
    }

    fun exit() {
        if (!selectionMode) return
        selectionMode = false
        adapter.selectionMode = false
        adapter.clearSelection()
        binding.root.visibility = android.view.View.GONE
        onChrome(false)
    }

    /** 刷新「已选 N 笔 / 合计 / 全选 / 按钮可用态」（原版批量条）。 */
    fun update() {
        if (!selectionMode) return
        val list = details()
        val count = adapter.selected.size
        binding.tvCount.text = activity.getString(R.string.batch_count, count)
        val total = list.filter { adapter.selected.contains(it.id) }
            .filter { it.detailType == DetailEntity.TYPE_SPEEDING }
            .sumOf { it.amount }
        val settings = Settings.get(activity)
        binding.tvAmount.text = if (settings.hideAmount) DetailFormat.HIDE_TEXT else AmountUtils.display(total, settings.amountCompact)
        binding.ckbAll.isChecked = count > 0 && count == list.size
        val enabled = count > 0
        binding.tvRemove.isEnabled = enabled
        binding.tvCheck.isEnabled = enabled
        binding.tvEdit.isEnabled = enabled
        binding.tvExport.isEnabled = enabled
        binding.tvMigrate.isEnabled = enabled
        binding.tvMerge.isEnabled = count >= 2
        binding.tvLink.isEnabled = count >= 2
    }

    // ---------------- 批量操作 ----------------

    private fun selectedIds(): List<Long> = adapter.selected.toList()

    private fun confirmDeleteSelected() {
        val ids = selectedIds()
        if (ids.isEmpty()) return
        activity.showLedgerMessage(activity.getText(R.string.action_delete),
            activity.getString(R.string.batch_delete, ids.size),
            activity.getText(R.string.action_delete)) {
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
    private fun markSelectedChecked() {
        val ids = selectedIds()
        if (ids.isEmpty()) return
        activity.lifecycleScope.launch {
            val db = AppDatabase.get(activity)
            ids.forEach { id ->
                db.detailDao().findById(id)?.let { ExtraReconciliation.setChecked(db, it, true) }
            }
            android.widget.Toast.makeText(
                activity,
                activity.getString(R.string.account_reconciliation_confirm_tip, ids.size),
                android.widget.Toast.LENGTH_SHORT
            ).show()
            exit()
            onFinished()
        }
    }

    /** 批量编辑入口（原版 detail/base/i.java case 2）：按类型分组，多类型先选类型。 */
    private fun openBatchEdit() {
        val selected = adapter.selected.toSet()
        if (selected.isEmpty()) return
        val byType = details()
            .filter { selected.contains(it.id) && it.detailType != DetailEntity.TYPE_SYSTEM }
            .groupBy { it.detailType }
        if (byType.isEmpty()) {
            android.widget.Toast.makeText(activity, activity.getString(R.string.batch_no_change), android.widget.Toast.LENGTH_SHORT).show()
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
    private fun migrateSelected() {
        val ids = selectedIds()
        if (ids.isEmpty()) return
        activity.lifecycleScope.launch {
            val db = AppDatabase.get(activity)
            val books = db.accountBookDao().all().filter { it.id != bookId() }
            if (books.isEmpty()) return@launch
            val names = books.map { it.name }.toTypedArray()
            activity.chooseOne(activity.getString(R.string.action_migrate), names.toList(), -1) { which ->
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
                    android.widget.Toast.makeText(
                        activity,
                        activity.getString(R.string.batch_migrate_success, ids.size),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    exit()
                    onFinished()
                }
            }
        }
    }

    /** 合并明细：金额相加，保留最早那笔的类别/账户。 */
    private fun mergeSelected() {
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
    private fun linkSelected() {
        val ids = selectedIds()
        if (ids.size < 2) return
        activity.showLedgerMessage(activity.getText(R.string.detail_link),
            activity.getString(R.string.batch_link, ids.size)) {
            activity.lifecycleScope.launch {
                val db = AppDatabase.get(activity)
                val linkId = db.detailLinkDao().insert(
                    DetailLinkEntity(name = activity.getString(R.string.detail_link_default_name))
                )
                ids.forEach { id ->
                    db.detailDao().findById(id)?.let { detail ->
                        detail.linkId = linkId
                        detail.lastUpdateTime = System.currentTimeMillis()
                        db.detailDao().update(detail)
                    }
                }
                android.widget.Toast.makeText(
                    activity,
                    activity.getString(R.string.batch_link_success),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                exit()
                onFinished()
            }
        }
    }

    /** 导出明细：把选中明细拼成 CSV 文本分享。 */
    private fun exportSelected() {
        val selected = adapter.selected.toSet()
        val list = details().filter { selected.contains(it.id) }
        if (list.isEmpty()) return
        val accounts = adapter.accountNames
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
