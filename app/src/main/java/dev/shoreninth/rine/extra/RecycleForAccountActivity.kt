package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.showLedgerMessage
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountTypes
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.databinding.RecycleAccountListItemBinding
import dev.shoreninth.rine.databinding.RecycleListActivityBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 已删除账户（原版 setting/recycle/RecycleForAccountActivity，布局 recycle_list_activity.xml）。
 *
 * 数据源：account 里 isDelete=1 且 deleteState != 2 的记录（见 [ExtraRaw]）。
 * 行布局 recycle_account_list_item.xml：名称 + 备注 + 类型。
 */
class RecycleForAccountActivity : XxActivity() {

    private lateinit var binding: RecycleListActivityBinding
    private lateinit var adapter: AccountAdapter

    override fun getAppBarLiftTargetView(view: View?): View? = binding.rvList

    override fun initContentView() {
        binding = RecycleListActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.recycle_label_account)
        binding.emptyView.setText(R.string.recycle_empty_tip)

        adapter = AccountAdapter(this) { updateButtons() }
        binding.rvList.layoutManager = LinearLayoutManager(this)
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        binding.rvList.setHasFixedSize(true)
        binding.rvList.itemAnimator = null
        binding.rvList.setEmptyView(binding.emptyView)
        binding.rvList.adapter = adapter

        binding.ckbAll.setOnCheckedChangeListener { _, checked -> adapter.selectAll(checked) }
        binding.btnRollback.setOnClickListener { confirmRestore() }
        binding.btnDelete.setOnClickListener { confirmDelete() }
        updateButtons()

        reload()
    }

    private fun reload() {
        lifecycleScope.launch {
            val list = withContext(Dispatchers.IO) {
                ExtraRaw.deletedAccounts(this@RecycleForAccountActivity)
            }
            adapter.submit(list)
            binding.ckbAll.isChecked = false
            updateButtons()
        }
    }

    private fun updateButtons() {
        val enabled = adapter.selectedIds().isNotEmpty()
        binding.btnDelete.isEnabled = enabled
        binding.btnRollback.isEnabled = enabled
    }

    private fun confirmRestore() {
        val ids = adapter.selectedIds()
        if (ids.isEmpty()) return
        showLedgerMessage(getText(R.string.recycle_rollback), getText(R.string.recycle_rollback_msg)) {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    ids.forEach { ExtraRaw.restoreAccount(this@RecycleForAccountActivity, it) }
                }
                extraToast(this@RecycleForAccountActivity, R.string.recycle_rollback_success)
                reload()
            }
        }
    }

    private fun confirmDelete() {
        val ids = adapter.selectedIds()
        if (ids.isEmpty()) return
        showLedgerMessage(getText(R.string.action_delete), getText(R.string.recycle_delete_msg)) {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    ids.forEach { ExtraRaw.deleteAccountForever(this@RecycleForAccountActivity, it) }
                }
                extraToast(this@RecycleForAccountActivity, R.string.recycle_delete_success)
                reload()
            }
        }
    }

    /** 列表适配器：recycle_account_list_item.xml。 */
    private class AccountAdapter(
        private val host: Context,
        private val onSelectionChanged: () -> Unit
    ) : RecyclerView.Adapter<AccountAdapter.Holder>() {

        private val items = mutableListOf<ExtraRaw.DeletedAccount>()
        private val selected = LinkedHashSet<Long>()

        fun submit(list: List<ExtraRaw.DeletedAccount>) {
            items.clear()
            items.addAll(list)
            selected.retainAll(list.map { it.id }.toSet())
            notifyDataSetChanged()
            onSelectionChanged()
        }

        fun selectAll(checked: Boolean) {
            selected.clear()
            if (checked) items.forEach { selected.add(it.id) }
            notifyDataSetChanged()
            onSelectionChanged()
        }

        fun selectedIds(): List<Long> = selected.toList()

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(RecycleAccountListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            val binding = holder.binding
            binding.tvName.text = item.name
            binding.tvRemark.text = item.remark
            binding.tvType.text = AccountTypes.nameOf(host, item.type)
            binding.checkbox.isChecked = selected.contains(item.id)
            binding.checkbox.isClickable = false
            binding.root.setOnClickListener { toggle(item.id) }
        }

        private fun toggle(id: Long) {
            if (!selected.remove(id)) selected.add(id)
            notifyDataSetChanged()
            onSelectionChanged()
        }

        class Holder(val binding: RecycleAccountListItemBinding) :
            RecyclerView.ViewHolder(binding.root)
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, RecycleForAccountActivity::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
