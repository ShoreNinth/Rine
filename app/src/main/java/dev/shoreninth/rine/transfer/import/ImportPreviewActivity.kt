package dev.shoreninth.rine.transfer.import

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.chooseOne
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.RecycleListActivityBinding
import dev.shoreninth.rine.widget.CommonLinearLayoutManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 导入预览页（原版 `setting/export/ImportDetailActivity`，布局 recycle_list_activity.xml）。
 *
 * 与原版一致：
 * - 标题「共%d笔明细」；
 * - 底部「全选」勾选框 + 「取消 / 导入」两个按钮，导入按钮在有勾选时才可用；
 * - 点击某行可修改该行的关联类别（原版 ImportTypeDialog）；
 * - 导入完成的弹窗：无失败 -> 「导入完成 / 成功导入%d笔…」+「好的」；
 *   有失败 -> 「成功%d笔，失败%d笔…」+「查看失败数据 / 离开」。
 */
class ImportPreviewActivity : XxActivity() {

    private lateinit var binding: RecycleListActivityBinding
    private lateinit var adapter: ImportPreviewAdapter

    private var pending: ImportSession.PendingImport? = null
    private var importing: Boolean = false

    override fun initContentView() {
        binding = RecycleListActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun getAppBarLiftTargetView(view: View?): View? = binding.rvList

    override fun initView(savedInstanceState: Bundle?) {
        val data = ImportSession.get()
        if (data == null) {
            toast(getString(R.string.import_detail_empty))
            finish()
            return
        }
        pending = data

        toolbar.title = getString(R.string.import_detail_title, data.result.rows.size)
        binding.emptyView.setText(R.string.import_detail_empty)
        adapter = ImportPreviewAdapter({ position -> showTypeDialog(position) }) { updateButtons() }
        binding.rvList.layoutManager = CommonLinearLayoutManager(this)
        binding.rvList.setHasFixedSize(true)
        binding.rvList.itemAnimator = null
        binding.rvList.setEmptyView(binding.emptyView)
        binding.rvList.adapter = adapter
        // 原版会在预览阶段把「库内已有同一笔」的行标记成 sameImport（账户栏显示「该账单已添加」），
        // 但仍照常导入；标记计算放 IO，避免几百行时卡主线程。
        lifecycleScope.launch {
            adapter.submit(markDuplicates(data))
            updateButtons()
        }

        binding.ckbAll.visibility = View.VISIBLE
        binding.ckbAll.setOnCheckedChangeListener { _, checked ->
            adapter.selectAll(checked)
            updateButtons()
        }
        binding.btnDelete.setText(R.string.action_cancel)
        binding.btnDelete.isEnabled = true
        binding.btnDelete.setOnClickListener { finish() }
        binding.btnRollback.setText(R.string.import_detail)
        binding.btnRollback.setOnClickListener { runImport() }
        updateButtons()
    }

    private fun updateButtons() {
        binding.btnRollback.isEnabled = adapter.selectionCount() > 0
    }

    /**
     * 给「库内已有同一笔」的行打标记（原版 s4/a.java:339-342 的 sameImport）。
     *
     * 注意这里只做标记，不会把行从列表里去掉 —— 原版同样保留该行并允许导入。
     */
    private suspend fun markDuplicates(data: ImportSession.PendingImport): List<ParsedRow> =
        withContext(Dispatchers.IO) {
            if (!data.options.checkDuplicate) return@withContext data.result.rows
            val db = AppDatabase.get(this@ImportPreviewActivity)
            val keys = HashSet<String>()
            db.detailDao().listRange(data.options.bookId, 0L, Long.MAX_VALUE).forEach { detail ->
                keys.add(importDupKey(detail.time, detail.amount, detail.detailType))
            }
            if (keys.isEmpty()) return@withContext data.result.rows
            data.result.rows.map { row ->
                if (importDupKey(row.time, row.amount, row.detailType) in keys) {
                    row.copy(duplicate = true)
                } else {
                    row
                }
            }
        }
    /**
     * 修改某一行的关联类别（原版 ImportTypeDialog）。
     *
     * 原版弹层内容：标题「账单类别：%s」+ 该行备注 + 可打开带搜索/新建的分类选择器 +
     * 「记住此规则」勾选框；确定后**把同一交易描述的所有行一起改成该分类**
     * （见 orig setting/export/widget/ImportTypeDialog.java:40-70）。
     * 这里用 Material 弹窗实现同样的三项：备注、分类下拉（当前账本全部一级/二级）、
     * 「记住此规则」勾选框；确认后按交易描述批量替换。
     */
    private fun showTypeDialog(position: Int) {
        val row = adapter.rows().getOrNull(position) ?: return
        val label = row.sourceText.ifEmpty { row.itemName.ifEmpty { row.categoryName } }
        lifecycleScope.launch {
            val entries = withContext(Dispatchers.IO) {
                val db = AppDatabase.get(this@ImportPreviewActivity)
                val result = ArrayList<Triple<String, Long, Long>>()
                db.categoryDao().list(row.detailType).forEach { category ->
                    val subs = db.subCategoryDao().listByCategory(category.id)
                    if (subs.isEmpty()) {
                        result.add(Triple(category.name, category.id, category.id))
                    } else {
                        subs.forEach { sub ->
                            result.add(Triple(category.name + "-" + sub.name, category.id, sub.id))
                        }
                    }
                }
                result
            }
            if (isFinishing || isDestroyed) return@launch
            if (entries.isEmpty()) {
                toast(getString(R.string.import_tip_type_null))
                return@launch
            }
            val current = row.categoryName + "-" + row.itemName
            var picked = entries.indexOfFirst { it.first == current || it.first == label }.coerceAtLeast(0)
            // 原版 ImportTypeDialog：BottomSheet 布局（标题/备注/关联至/批量勾选/取消·保存）
            val view = layoutInflater.inflate(R.layout.dialog_import_type, null)
            val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this@ImportPreviewActivity)
            sheet.setContentView(view)
            view.findViewById<android.widget.TextView>(R.id.tv_title)
                .text = getString(R.string.import_type, label)
            view.findViewById<android.widget.TextView>(R.id.tv_remark).apply {
                text = row.remark.ifBlank { label }
                visibility = if (row.remark.isBlank()) View.GONE else View.VISIBLE
            }
            // 原版勾选框文案是「批量修改所有同类别的明细」，默认勾选
            val ckb = view.findViewById<com.google.android.material.checkbox.MaterialCheckBox>(R.id.ckb)
            ckb.isChecked = true
            val tvType = view.findViewById<android.widget.TextView>(R.id.tv_type)
            tvType.text = entries[picked].first
            tvType.setOnClickListener {
                chooseOne(getString(R.string.import_type), entries.map { it.first }, picked) { which ->
                    picked = which
                    tvType.text = entries[which].first
                }
            }
            view.findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_cancel)
                .setOnClickListener { sheet.dismiss() }
            view.findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_save)
                .setOnClickListener {
                    val choice = entries[picked]
                    sheet.dismiss()
                    val categoryName = choice.first.substringBefore("-")
                    val itemName = choice.first.substringAfter("-", choice.first)
                    applyTypeRule(row, categoryName, itemName, choice.second, choice.third, ckb.isChecked)
                }
            sheet.show()
        }
    }

    /**
     * 把「同一交易描述」的所有行一起改成目标分类（原版 ImportTypeDialog 的批量语义）；
     * 勾了「记住此规则」再写入 import_type_map，下一批导入自动命中。
     */
    private fun applyTypeRule(
        row: ParsedRow,
        categoryName: String,
        itemName: String,
        typeId: Long,
        itemTypeId: Long,
        remember: Boolean
    ) {
        // 与原版一致：批量范围与规则键都取「渠道原文」（同一交易描述的行一起改），
        // 而不是我们派生出来的通用分类名，否则所有「小吃」会被绑成同一条规则。
        val key = row.sourceText.ifEmpty { row.itemName.ifEmpty { row.categoryName } }
        var changed = 0
        adapter.rows().forEachIndexed { index, item ->
            val itemKey = item.sourceText.ifEmpty { item.itemName.ifEmpty { item.categoryName } }
            val sameText = key.isNotEmpty() && itemKey == key && item.detailType == row.detailType
            if (sameText) {
                adapter.replaceRow(index, item.copy(categoryName = categoryName, itemName = itemName))
                changed++
            }
        }
        if (!remember || key.isBlank()) return
        val bookId = pending?.options?.bookId ?: 0L
        val detailType = row.detailType
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    ImportEngine(AppDatabase.get(this@ImportPreviewActivity))
                        .rememberTypeRule(bookId, detailType, key, typeId, itemTypeId)
                }
            }
            if (!isFinishing && !isDestroyed) toast(getString(R.string.import_type_remembered, changed))
        }
    }

    private fun runImport() {
        val data = pending ?: return
        val rows = adapter.selectedRows()
        if (rows.isEmpty()) return
        if (importing) return
        importing = true
        showLoadingDialog(R.string.setting_importing)
        lifecycleScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    ImportEngine(AppDatabase.get(this@ImportPreviewActivity))
                        .run(
                            this@ImportPreviewActivity,
                            data.result.copy(rows = rows),
                            data.options
                        )
                }
            } catch (e: Exception) {
                null
            }
            importing = false
            if (isFinishing || isDestroyed) return@launch
            dismissLoadingDialog()
            if (result == null) {
                toast(getString(R.string.setting_import_data_error, sourceName(data.result.source)))
                return@launch
            }
            showFinish(result)
        }
    }

    /** 原版 book/d.java case 6：无失败 -> import_finish_msg1 + 好的；有失败 -> msg2 + 查看失败数据 / 离开。 */
    private fun showFinish(result: ImportResult) {
        val title = getText(R.string.import_finish_title)
        if (result.failed == 0) {
            showLedgerMessage(title, getString(R.string.import_finish_msg1, result.success),
                getText(R.string.tip_confirm), onConfirm = ::finishImport)
        } else {
            val message = getString(R.string.import_finish_msg2, result.success, result.failed, result.failedLines.joinToString("\n"))
            showLedgerMessage(title, message, getText(R.string.import_finish_btn),
                other = getText(R.string.import_exit), onOther = ::finishImport) {
                showFailedLines(result)
            }
        }
    }

    private fun showFailedLines(result: ImportResult) {
        val message = result.failedLines.joinToString("\n").ifEmpty { getString(R.string.import_detail_empty) }
        showLedgerMessage(getText(R.string.import_finish_btn), message, getText(R.string.tip_confirm), onConfirm = ::finishImport)
    }

    private fun sourceName(source: ImportSource): String = when (source) {
        ImportSource.WECHAT -> "微信支付账单"
        ImportSource.ALIPAY -> "支付宝账单"
        ImportSource.XXJZ -> getString(R.string.import_xxjz)
        ImportSource.LCH -> getString(R.string.import_lch)
        ImportSource.OTHER -> "其他记账产品"
        ImportSource.CUSTOM -> "通用模板"
    }

    private fun finishImport() {
        ImportSession.clear()
        finish()
    }

    private fun toast(message: CharSequence) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        fun start(context: android.content.Context) {
            val intent = android.content.Intent(context, ImportPreviewActivity::class.java)
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
