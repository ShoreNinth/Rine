package dev.shoreninth.rine.misc

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CurrencyEntity
import dev.shoreninth.rine.databinding.CurrencyListItemBinding
import dev.shoreninth.rine.databinding.DetailTypeManageListAddItem2Binding
import dev.shoreninth.rine.manage.ManageActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 币种管理。与账本内其他管理页共用标题、搜索和列表容器。
 *
 * 与原版对齐：
 * - 列表排除当前账本的本位币（原版 CurrencyManageViewModel.loadData 里 c.i(id) 过滤）；
 * - 每行显示「名称 + 代码/汇率」、是否启用开关、自定义/手动汇率标记（ic_currency_custom）；
 * - 末尾「新增币种」项进入编辑页；点击已有币种进入编辑；
 * - 长按拖动排序（原版 setLongPressDragEnabled）；
 * - 按名称或代码搜索。
 *
 * 没有批量/分组/删除/转移：原版 CurrencyManageActivity 虽继承 BaseManageActivity，但把
 * getGroupView() 返回 null、hasGroup() 恒 false，且 showChildItemEditActivity /
 * showDeleteChildDialog / showGroupItem* / moveDetail / copyToOtherBook 全是空实现，
 * 币种页本来就只有单行编辑 + 拖动排序（与原版一致）。
 */
class CurrencyManageActivity : ManageActivity() {

    private val adapter = CurrencyAdapter()

    private val allCurrencies = mutableListOf<CurrencyEntity>()
    private val visibleCurrencies = mutableListOf<CurrencyEntity>()
    private var bookCurrency = 0
    private var baseRate = 1f
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pageTitle = getString(R.string.currency_label)
        binding.rvItem.layoutManager = LinearLayoutManager(this)
        binding.rvItem.adapter = adapter
        attachDrag()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    // ===== 数据 =====

    private fun reload() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            val db = AppDatabase.get(this@CurrencyManageActivity)
            val settings = Settings.get(this@CurrencyManageActivity)
            val bookId = settings.currentBookId.takeIf { it > 0L }
                ?: db.accountBookDao().all().firstOrNull()?.id
                ?: 1L
            if (settings.currentBookId != bookId) settings.currentBookId = bookId
            val book = db.accountBookDao().find(bookId)
            bookCurrency = book?.currency ?: 0
            baseRate = CurrencySupport.baseRateOf(db, bookCurrency)
            CurrencySupport.ensureSeed(db, settings)
            allCurrencies.clear()
            // 本位币不参与管理列表（原版 c.i(id) 过滤）
            allCurrencies.addAll(db.currencyDao().all().filter { it.id != bookCurrency.toLong() })
            applyFilter()
        }
    }

    override fun applyFilter() {
        visibleCurrencies.clear()
        if (keyword.isBlank()) {
            visibleCurrencies.addAll(allCurrencies)
        } else {
            val key = keyword
            visibleCurrencies.addAll(
                allCurrencies.filter {
                    it.name.contains(key, ignoreCase = true) || it.code.contains(key, ignoreCase = true)
                }
            )
        }
        adapter.submit(visibleCurrencies)
    }

    private fun persistOrder() {
        val snapshot = visibleCurrencies.toList()
        if (keyword.isNotBlank()) return
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@CurrencyManageActivity).currencyDao()
            snapshot.forEachIndexed { index, entity ->
                if (entity.order != index.toLong()) {
                    entity.order = index.toLong()
                    dao.update(entity)
                }
            }
        }
    }

    // ===== 交互 =====

    private fun openEdit(id: Long) {
        startActivity(CurrencyEditActivity.createIntent(this, id))
    }

    private fun toggleUse(position: Int, checked: Boolean) {
        val entity = visibleCurrencies.getOrNull(position) ?: return
        if (entity.id == 0L || entity.use == checked) return
        entity.use = checked
        lifecycleScope.launch {
            AppDatabase.get(this@CurrencyManageActivity).currencyDao().update(entity)
        }
    }

    private fun attachDrag() {
        val callback = object : ItemTouchHelper.Callback() {

            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                val position = viewHolder.bindingAdapterPosition
                if (keyword.isNotBlank()) return 0
                if (position == RecyclerView.NO_POSITION || position >= visibleCurrencies.size) return 0
                return makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                if (from >= visibleCurrencies.size || to >= visibleCurrencies.size) return false
                if (!adapter.move(from, to)) return false
                recyclerView.adapter?.notifyItemMoved(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = keyword.isBlank()

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                persistOrder()
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(binding.rvItem)
    }

    // ===== 适配器 =====

    private inner class CurrencyAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private var items: MutableList<CurrencyEntity> = mutableListOf()

        fun submit(list: MutableList<CurrencyEntity>) {
            items = list
            notifyDataSetChanged()
        }

        fun move(from: Int, to: Int): Boolean {
            if (from !in items.indices || to !in items.indices) return false
            items.add(to, items.removeAt(from))
            return true
        }

        override fun getItemCount(): Int = items.size + 1

        override fun getItemViewType(position: Int): Int =
            if (position >= items.size) TYPE_ADD else TYPE_ITEM

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_ADD) {
                val add = DetailTypeManageListAddItem2Binding.inflate(inflater, parent, false)
                add.tvName.setText(R.string.currency_add)
                AddHolder(add)
            } else {
                ItemHolder(CurrencyListItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is AddHolder) {
                holder.binding.root.setOnClickListener { openEdit(0L) }
                return
            }
            val itemHolder = holder as ItemHolder
            val entity = items.getOrNull(position) ?: return
            val row = itemHolder.binding
            val context = row.root.context
            row.tvName.text = entity.name
            row.tvSubName.text = context.getString(
                R.string.currency_sub_name,
                entity.code,
                CurrencySupport.formatRate(CurrencySupport.netRate(entity, bookCurrency, baseRate))
            )
            // 原版：自定义币种、或手动设置汇率（auto=false）时展示标记
            row.tvCustom.visibility = if (entity.custom || !entity.auto) View.VISIBLE else View.GONE
            row.ckb.setOnCheckedChangeListener(null)
            row.ckb.isChecked = entity.use
            row.ckb.setOnCheckedChangeListener { _, checked ->
                val index = itemHolder.bindingAdapterPosition
                if (index != RecyclerView.NO_POSITION) toggleUse(index, checked)
            }
            row.root.setOnClickListener {
                val index = itemHolder.bindingAdapterPosition
                if (index != RecyclerView.NO_POSITION) {
                    items.getOrNull(index)?.let { openEdit(it.id) }
                }
            }
        }
    }

    private class ItemHolder(val binding: CurrencyListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class AddHolder(val binding: DetailTypeManageListAddItem2Binding) :
        RecyclerView.ViewHolder(binding.root)

    companion object {
        private const val TYPE_ITEM = 0
        private const val TYPE_ADD = 1

        fun start(context: Context) {
            context.startActivity(Intent(context, CurrencyManageActivity::class.java))
        }
    }
}
