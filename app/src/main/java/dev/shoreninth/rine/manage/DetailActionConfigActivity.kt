package dev.shoreninth.rine.manage

import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.ConfigEntity
import dev.shoreninth.rine.databinding.AccountListGroupBinding
import dev.shoreninth.rine.databinding.AccountSortTipBinding
import dev.shoreninth.rine.databinding.DetailActionOrderItemBinding
import dev.shoreninth.rine.databinding.DetailActionSettingActivityBinding
import kotlinx.coroutines.launch

/** 记账选项（明细操作按钮）配置的持久化模型，JSON 形状与原版 DetailActionConfig 一致。 */
internal class DetailActionItemModel() {
    var type: Int = 0
    var order: Int = 0
    var hide: Boolean = false

    constructor(type: Int) : this() {
        this.type = type
        this.order = type
    }
}

internal class DetailActionGroupModel {
    var items: MutableList<DetailActionItemModel> = mutableListOf()
}

internal class DetailActionConfigModel {
    var list: MutableList<DetailActionGroupModel> = mutableListOf()
}

/**
 * 记账选项配置（原版 setting.DetailActionSettingActivity，布局 detail_action_setting_activity.xml）：
 * 两排共 16 个明细操作按钮：点击整行切换是否显示，按住行尾图标上下拖动排序，配置落在 ConfigEntity.detailAction。
 */
class DetailActionConfigActivity : XxActivity() {

    private lateinit var binding: DetailActionSettingActivityBinding
    private lateinit var adapter: ConfigAdapter

    private val gson = Gson()
    private val rows = mutableListOf<Row>()
    private var config = DetailActionConfigModel()
    private var dragTouchHelper: ItemTouchHelper? = null

    override fun initContentView() {
        binding = DetailActionSettingActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.detail_action_title)
        adapter = ConfigAdapter()
        binding.rvList.layoutManager = LinearLayoutManager(this)
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        binding.rvList.adapter = adapter
        setupDrag()
        lifecycleScope.launch { load() }
    }

    /**
     * 拖动排序：原版是按住行尾 img_sort 图标拖动（SwipeRecyclerView 的 setOnItemMoveListener），
     * 这里用 ItemTouchHelper 从右侧图标起拖，与「按住右侧的“”上下拖动排序」提示一致。
     */
    private fun setupDrag() {
        val touchHelper = ItemTouchHelper(object : ItemTouchHelper.Callback() {

            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                val position = viewHolder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION || rows.getOrNull(position) !is Row.Item) return 0
                return makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) return false
                val moved = moveRow(from, to)
                if (moved) recyclerView.adapter?.notifyItemMoved(from, to)
                return moved
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = false

            override fun isItemViewSwipeEnabled(): Boolean = false
        })
        touchHelper.attachToRecyclerView(binding.rvList)
        dragTouchHelper = touchHelper
    }

    override fun getAppBarLiftTargetView(view: View?): View = binding.rvList

    private suspend fun load() {
        val stored = AppDatabase.get(this).configDao().get()?.detailAction
        val parsed = if (stored.isNullOrEmpty()) null else try {
            gson.fromJson(stored, DetailActionConfigModel::class.java)
        } catch (e: Exception) {
            null
        }
        config = if (parsed == null || parsed.list.isEmpty() || parsed.list.all { it.items.isEmpty() }) {
            defaultConfig()
        } else {
            parsed
        }
        rebuildRows()
        adapter.notifyDataSetChanged()
    }

    private fun defaultConfig(): DetailActionConfigModel {
        val model = DetailActionConfigModel()
        val first = DetailActionGroupModel()
        for (type in 0..7) first.items.add(DetailActionItemModel(type))
        val second = DetailActionGroupModel()
        for (type in 8..15) {
            val item = DetailActionItemModel(type)
            item.order = if (type == 11) 8 else type + 1
            second.items.add(item)
        }
        model.list.add(first)
        model.list.add(second)
        return model
    }

    private fun rebuildRows() {
        rows.clear()
        config.list.forEachIndexed { groupIndex, group ->
            rows.add(Row.Header(groupIndex))
            group.items.forEachIndexed { itemIndex, _ -> rows.add(Row.Item(groupIndex, itemIndex)) }
        }
        // 底部提示条（原版由 SwipeRecyclerView.addFooterView 加入）
        rows.add(Row.Footer)
    }

    /** 只允许同组内移动（原版两组按钮各自排序）。 */
    private fun moveRow(from: Int, to: Int): Boolean {
        val fromRow = rows.getOrNull(from) as? Row.Item ?: return false
        val toRow = rows.getOrNull(to) as? Row.Item ?: return false
        if (fromRow.groupIndex != toRow.groupIndex) return false
        val items = config.list.getOrNull(fromRow.groupIndex)?.items ?: return false
        if (fromRow.itemIndex !in items.indices || toRow.itemIndex !in items.indices) return false
        items.add(toRow.itemIndex, items.removeAt(fromRow.itemIndex))
        items.forEachIndexed { index, item -> item.order = index }
        persist()
        return true
    }

    private fun persist() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailActionConfigActivity)
            val entity = db.configDao().get() ?: ConfigEntity()
            entity.detailAction = gson.toJson(config)
            db.configDao().save(entity)
        }
    }

    private sealed class Row {
        class Header(val groupIndex: Int) : Row()
        class Item(val groupIndex: Int, val itemIndex: Int) : Row()
        object Footer : Row()
    }

    /** 分组标题沿用原版 account_list_group 布局。 */
    private class HeaderHolder(val binding: AccountListGroupBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class ItemHolder(val binding: DetailActionOrderItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    /** 底部提示条（account_sort_tip）。 */
    private class FooterHolder(val binding: AccountSortTipBinding) :
        RecyclerView.ViewHolder(binding.root)

    private inner class ConfigAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private val names: Array<String> = resources.getStringArray(R.array.detail_action_name)

        override fun getItemCount(): Int = rows.size

        override fun getItemViewType(position: Int): Int = when (rows.getOrNull(position)) {
            is Row.Header -> TYPE_HEADER
            is Row.Footer -> TYPE_FOOTER
            else -> TYPE_ITEM
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return when (viewType) {
                TYPE_HEADER -> HeaderHolder(AccountListGroupBinding.inflate(inflater, parent, false))
                TYPE_FOOTER -> FooterHolder(AccountSortTipBinding.inflate(inflater, parent, false))
                else -> ItemHolder(DetailActionOrderItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val row = rows.getOrNull(position) ?: return
            if (row is Row.Footer) return
            if (holder is HeaderHolder && row is Row.Header) {
                holder.binding.tvName.text = getString(R.string.detail_action_group, row.groupIndex + 1)
                return
            }
            if (holder is ItemHolder && row is Row.Item) {
                val item = config.list.getOrNull(row.groupIndex)?.items?.getOrNull(row.itemIndex) ?: return
                holder.binding.tvName.text = names.getOrNull(item.type) ?: item.type.toString()
                // 原版 ckb 不可点击（clickable=false），由整行点击切换显示/隐藏
                holder.binding.ckb.setOnCheckedChangeListener(null)
                holder.binding.ckb.isChecked = !item.hide
                holder.binding.root.setOnClickListener {
                    item.hide = !item.hide
                    persist()
                    val index = holder.bindingAdapterPosition
                    if (index != RecyclerView.NO_POSITION) notifyItemChanged(index)
                }
                // 原版按住行尾图标拖动排序
                holder.binding.imgSort.setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) dragTouchHelper?.startDrag(holder)
                    false
                }
            }
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ITEM = 1
        private const val TYPE_FOOTER = 2
    }
}
