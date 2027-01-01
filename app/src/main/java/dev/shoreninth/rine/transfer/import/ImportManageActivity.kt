package dev.shoreninth.rine.transfer.import

import dev.shoreninth.rine.ui.inputLedgerText
import dev.shoreninth.rine.ui.confirmWithOption
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.databinding.ImportListItemBinding
import dev.shoreninth.rine.databinding.ImportManageActivityBinding
import dev.shoreninth.rine.transfer.TransferUi
import dev.shoreninth.rine.widget.CommonLinearLayoutManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 导入管理（原版 `setting/export/ImportManageActivity`，布局 import_manage_activity.xml）。
 *
 * 展示每次导入的批次（「%s导入，共 N 笔明细」，%s 为导入时间），支持重命名与删除（可勾选连带删除已导入明细）。
 */
class ImportManageActivity : XxActivity() {

    private lateinit var binding: ImportManageActivityBinding
    private lateinit var adapter: ItemAdapter

    override fun initContentView() {
        binding = ImportManageActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun getAppBarLiftTargetView(view: View?): View? = binding.rvList

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.import_manage)
        binding.emptyView.setText(R.string.import_manage_empty)
        adapter = ItemAdapter(
            onRename = { batch -> rename(batch) },
            onDelete = { batch -> confirmDelete(batch) }
        )
        binding.rvList.layoutManager = CommonLinearLayoutManager(this)
        binding.rvList.adapter = adapter
        binding.rvList.setEmptyView(binding.emptyView)
        reload()
    }

    private fun reload() {
        // 批次已落库（原版 ImportBillEntity），读取是 suspend，放 IO 线程
        lifecycleScope.launch {
            val batches = withContext(Dispatchers.IO) { ImportBatchStore.list(this@ImportManageActivity) }
            if (!isFinishing && !isDestroyed) adapter.submit(batches)
        }
    }

    private fun rename(batch: ImportBatch) {
        inputLedgerText(getText(R.string.action_rename), batch.title, getText(R.string.common_error_name), maxLength = 30) { title ->
            if (title.isEmpty()) return@inputLedgerText
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    ImportBatchStore.rename(this@ImportManageActivity, batch.id, title)
                }
                reload()
            }
        }
    }

    private fun confirmDelete(batch: ImportBatch) {
        confirmWithOption(getString(R.string.import_manage_delete), getString(R.string.import_manage_delete_msg),
            checked = true, positive = "删除") { deleteBatch(batch, it) }
    }

    private fun deleteBatch(batch: ImportBatch, deleteDetails: Boolean) {
        showLoadingDialog(R.string.setting_importing)
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val db = AppDatabase.get(this@ImportManageActivity)
                    if (deleteDetails) {
                        val accounts = LinkedHashSet<Long>()
                        batch.detailIds.forEach { id ->
                            val detail = db.detailDao().findById(id) ?: return@forEach
                            accounts.add(detail.accountId)
                            if (detail.account2Id > 0) accounts.add(detail.account2Id)
                            db.detailDao().deleteForever(id)
                        }
                        val repository = LedgerRepository(db)
                        accounts.filter { it > 0 }.forEach { accountId ->
                            try {
                                repository.recomputeAccountBalance(accountId)
                            } catch (e: Exception) {
                                // 忽略单账户重算失败
                            }
                        }
                    }
                    ImportBatchStore.remove(this@ImportManageActivity, batch.id)
                }
            } catch (e: Exception) {
                TransferUi.toast(this@ImportManageActivity, "删除失败：" + e.message)
            }
            dismissLoadingDialog()
            if (!isFinishing) reload()
        }
    }

    private class ItemAdapter(
        private val onRename: (ImportBatch) -> Unit,
        private val onDelete: (ImportBatch) -> Unit
    ) : RecyclerView.Adapter<ItemAdapter.Holder>() {

        private val items = ArrayList<ImportBatch>()

        fun submit(list: List<ImportBatch>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        /** 导入批次时间文案（原版 o1/h.java:221 的 y(long)：yyyy-MM-dd HH:mm:ss）。 */
        private fun importTime(time: Long): String = java.text.SimpleDateFormat(
            "yyyy-MM-dd HH:mm:ss",
            java.util.Locale.getDefault()
        ).format(java.util.Date(time))

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ImportListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val batch = items[position]
            val context = holder.binding.root.context
            holder.binding.imgIcon.setImageResource(iconOf(batch.sourceName))
            holder.binding.tvName.text = batch.title
            // 原版 setting/export/ImportManageActivity.java:59 传的是导入时间（o1/h.java:221 格式），不是渠道名
            holder.binding.tvSubName.text = context.getString(
                R.string.import_manage_item_msg,
                importTime(batch.time),
                batch.count
            )
            holder.binding.imgEdit.setOnClickListener { onRename(batch) }
            holder.binding.imgCurrent.setOnClickListener { onDelete(batch) }
            // 原版：点击批次打开该次导入的明细列表（from=4，跨账本）
            holder.binding.root.setOnClickListener {
                // 原版 export/q.java:27-37：DetailQueryModel.D = 批次 id，只显示该次导入的明细
                dev.shoreninth.rine.detail.DetailListActivity.startFiltered(
                    context,
                    dev.shoreninth.rine.data.entity.DetailEntity.FROM_IMPORT,
                    title = batch.title,
                    crossBook = true,
                    limit = 0,
                    emptyTipRes = R.string.import_manage_empty,
                    ids = batch.detailIds
                )
            }
        }

        private fun sourceName(name: String): String = when (name) {
            ImportSource.WECHAT.name -> "微信支付账单"
            ImportSource.ALIPAY.name -> "支付宝账单"
            ImportSource.LCH.name -> "小星记账.lch"
            ImportSource.XXJZ.name -> "小星记账.xls"
            ImportSource.CUSTOM.name -> "通用模板"
            else -> "其他记账产品"
        }

        /** 导入渠道图标：品牌渠道保留品牌图标，其余统一使用一点记线性图标。 */
        private fun iconOf(name: String): Int = when (name) {
            ImportSource.WECHAT.name -> R.drawable.ic_pay_wx
            ImportSource.ALIPAY.name -> R.drawable.ic_pay_alipay
            ImportSource.LCH.name -> R.drawable.ic_ui_archive
            ImportSource.XXJZ.name -> R.drawable.ic_ui_sheet
            ImportSource.CUSTOM.name -> R.drawable.ic_ui_template
            else -> R.drawable.ic_ui_receipt
        }

        class Holder(val binding: ImportListItemBinding) : RecyclerView.ViewHolder(binding.root)
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, ImportManageActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
