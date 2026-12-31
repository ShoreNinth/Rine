package dev.shoreninth.rine.extra

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.AccountSortGroupActivityBinding
import kotlinx.coroutines.launch

/**
 * 自定义账户类型顺序（原版 AccountGroupSortActivity + account_sort_group_activity.xml）。
 *
 * 原版拖动的是 AccountGroupEntity（分组实体）的顺序；新工程把顺序存在
 * app_config 的 [ExtraKeys.GROUP_ORDER]（逗号分隔 type），账户首页分组仍按此顺序展示。
 */
class AccountGroupSortActivity : XxActivity() {

    private lateinit var binding: AccountSortGroupActivityBinding
    private lateinit var adapter: ExtraGroupSortAdapter
    private lateinit var touchHelper: ItemTouchHelper

    private var changed = false
    private var saved = false

    private val database: AppDatabase get() = AppDatabase.get(this)

    override fun initContentView() {
        binding = AccountSortGroupActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = "自定义类型顺序"
        binding.rvList.layoutManager = LinearLayoutManager(this)
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        adapter = ExtraGroupSortAdapter()
        binding.rvList.adapter = adapter
        setupDrag()
        lifecycleScope.launch { load() }
    }

    private suspend fun load() {
        val db = database
        val names = ExtraAccountTypes.names(this, db)
        val groups = ExtraAccountTypes.sortGroups(
            ExtraAccountStore(db).rows().map { it.account.type }.distinct(),
            ExtraAccountTypes.loadGroupOrder(db)
        )
        adapter.submit(groups.map { it to (names[it] ?: getString(R.string.account_type_custom)) })
    }

    private fun setupDrag() {
        touchHelper = ItemTouchHelper(object : ItemTouchHelper.Callback() {
            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                if (!adapter.canDrag(viewHolder.bindingAdapterPosition)) return 0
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
        })
        touchHelper.attachToRecyclerView(binding.rvList)
        adapter.onHandleTouch = { holder -> touchHelper.startDrag(holder) }
    }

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
        val types = adapter.orderedTypes()
        if (types.isEmpty()) return
        lifecycleScope.launch { ExtraAccountTypes.saveGroupOrder(database, types) }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, AccountGroupSortActivity::class.java))
        }
    }
}
