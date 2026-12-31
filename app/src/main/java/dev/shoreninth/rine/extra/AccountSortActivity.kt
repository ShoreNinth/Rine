package dev.shoreninth.rine.extra

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.AccountSortActivityBinding
import kotlinx.coroutines.launch

/**
 * 自定义账户顺序（原版 AccountSortActivity + account_sort_activity.xml）。
 *
 * 拖动右侧把手在同一账户类型内上下排序（原版 SwipeRecyclerView.setOnItemMoveListener），
 * 退出时按新顺序写回 AccountEntity.order。账户数不足 2 个的类型不展示，
 * 全部类型都不足 2 个时显示空态 [R.string.account_sort_empty_tip]。
 */
class AccountSortActivity : XxActivity() {

    private lateinit var binding: AccountSortActivityBinding
    private lateinit var adapter: ExtraAccountSortAdapter
    private lateinit var touchHelper: ItemTouchHelper

    private var typeNames: Map<Int, String> = emptyMap()
    private var changed = false
    private var saved = false

    private val database: AppDatabase get() = AppDatabase.get(this)

    override fun initContentView() {
        binding = AccountSortActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = "自定义账户顺序"
        binding.emptyView.setText(R.string.account_sort_empty_tip)
        binding.rvList.layoutManager = LinearLayoutManager(this)
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        binding.rvList.setEmptyView(binding.emptyView, 1)

        adapter = ExtraAccountSortAdapter { }
        binding.rvList.adapter = adapter
        setupDrag()
        lifecycleScope.launch { load() }
    }

    private suspend fun load() {
        typeNames = ExtraAccountTypes.names(this, database)
        val rows = ExtraAccountStore(database).rows()
        val map = LinkedHashMap<Int, MutableList<ExtraAccountRow>>()
        rows.filterNot { it.account.isHide }.forEach { row ->
            map.getOrPut(row.account.type) { mutableListOf() }.add(row)
        }
        val groups = map.entries
            .filter { it.value.size >= 2 }
            .sortedBy { it.key }
            .map { (type, list) ->
                ExtraAccountGroup(
                    type = type,
                    name = typeNames[type] ?: getString(R.string.account_type_custom),
                    rows = list
                )
            }
        adapter.submit(groups)
    }

    // ---------------- 拖动 ----------------

    private fun setupDrag() {
        touchHelper = ItemTouchHelper(object : ItemTouchHelper.Callback() {
            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                val position = viewHolder.bindingAdapterPosition
                if (!adapter.canDrag(position)) return 0
                return makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val moved = adapter.moveRow(
                    viewHolder.bindingAdapterPosition,
                    target.bindingAdapterPosition
                )
                if (moved) changed = true
                return moved
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = false

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                viewHolder.itemView.alpha = 1f
            }

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                viewHolder?.itemView?.alpha = 0.6f
            }
        })
        touchHelper.attachToRecyclerView(binding.rvList)
        adapter.onHandleTouch = { holder -> touchHelper.startDrag(holder) }
    }

    // ---------------- 保存 ----------------

    override fun onBackPressedCompat(): Boolean {
        save()
        return false
    }

    override fun onPause() {
        super.onPause()
        save()
    }

    private fun save() {
        if (!changed || saved) return
        saved = true
        val ordered = adapter.orderedAccounts().map { it.account }
        if (ordered.isEmpty()) return
        lifecycleScope.launch { ExtraAccountStore(database).saveOrder(ordered) }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, AccountSortActivity::class.java))
        }
    }
}
