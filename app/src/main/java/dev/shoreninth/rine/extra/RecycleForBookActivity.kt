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
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.databinding.RecycleBookListItemBinding
import dev.shoreninth.rine.databinding.RecycleListActivityBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 已删除账本（原版 setting/recycle/RecycleForBookActivity，布局 recycle_list_activity.xml）。
 *
 * 数据源：account_book 里 isDelete=1 的记录（见 [ExtraRaw]）。
 * 操作：多选后「还原数据」/「彻底删除」，文案沿用原版的 recycle_rollback / recycle_delete 系列。
 */
class RecycleForBookActivity : XxActivity() {

    private lateinit var binding: RecycleListActivityBinding
    private lateinit var adapter: BookAdapter

    override fun getAppBarLiftTargetView(view: View?): View? = binding.rvList

    override fun initContentView() {
        binding = RecycleListActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.recycle_label_book)
        binding.emptyView.setText(R.string.recycle_empty_tip)

        adapter = BookAdapter { updateButtons() }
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
            val list = withContext(Dispatchers.IO) { ExtraRaw.deletedBooks(this@RecycleForBookActivity) }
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
                    ids.forEach { ExtraRaw.restoreBook(this@RecycleForBookActivity, it) }
                }
                extraToast(this@RecycleForBookActivity, R.string.recycle_rollback_success)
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
                    ids.forEach { ExtraRaw.deleteBookForever(this@RecycleForBookActivity, it) }
                }
                extraToast(this@RecycleForBookActivity, R.string.recycle_delete_success)
                reload()
            }
        }
    }

    /** 列表适配器：recycle_book_list_item.xml。 */
    private class BookAdapter(
        private val onSelectionChanged: () -> Unit
    ) : RecyclerView.Adapter<BookAdapter.Holder>() {

        private val items = mutableListOf<ExtraRaw.DeletedBook>()
        private val selected = LinkedHashSet<Long>()

        fun submit(list: List<ExtraRaw.DeletedBook>) {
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
            Holder(RecycleBookListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.binding.tvName.text = item.name
            holder.binding.checkbox.isChecked = selected.contains(item.id)
            holder.binding.checkbox.isClickable = false
            holder.binding.root.setOnClickListener { toggle(item.id) }
        }

        private fun toggle(id: Long) {
            if (!selected.remove(id)) selected.add(id)
            notifyDataSetChanged()
            onSelectionChanged()
        }

        class Holder(val binding: RecycleBookListItemBinding) :
            RecyclerView.ViewHolder(binding.root)
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, RecycleForBookActivity::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
