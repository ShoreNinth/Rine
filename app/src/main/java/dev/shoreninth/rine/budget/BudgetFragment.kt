package dev.shoreninth.rine.budget

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxFragment
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.databinding.BudgetFragmentBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 预算 Tab 内容（原版 main/budget/BudgetFragment）。
 *
 * 布局：res/layout/budget_fragment.xml（列表 + 空态），列表顶部插入
 * budget_fragment_header（周期过滤）——与原版一致，没有总预算卡。
 *
 * 三个 Tab 通过 [newInstance] 的 detailType 区分：0 支出预算 / 1 收入目标 / 2 结余目标。
 */
class BudgetFragment : XxFragment<BudgetFragmentBinding>() {

    private var detailType: Int = 0
    private var showHideOnly: Boolean = false
    private var dateType: Int = BudgetRepository.DATE_TYPE_ALL
    private var year: Int = 0
    private var month: Int = 0
    private var bookId: Long = 0L

    private var groups: List<BudgetGroup> = emptyList()
    private var loadJob: Job? = null

    private lateinit var adapter: BudgetListAdapter
    /** 正在拖动的分组下标（-1 表示未拖动） */
    private var draggingGroup: Int = -1

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): BudgetFragmentBinding =
        BudgetFragmentBinding.inflate(inflater, container, false)

    override fun initView(savedInstanceState: Bundle?) {
        val args = arguments
        detailType = args?.getInt(ARG_DETAIL_TYPE, 0) ?: 0
        showHideOnly = args?.getBoolean(ARG_SHOW_HIDE, false) ?: false

        val now = Calendar.getInstance()
        year = now.get(Calendar.YEAR)
        month = now.get(Calendar.MONTH)
        bookId = Settings.get(requireContext()).currentBookId

        adapter = BudgetListAdapter(detailType, object : BudgetListAdapter.Callbacks {
            override fun onDateTypeChanged(dateType: Int) {
                this@BudgetFragment.dateType = dateType
                reload()
            }

            override fun onGroupClick(group: BudgetGroup) {
                group.expanded = !group.expanded
                rebuildRows()
            }

            override fun onItemClick(item: BudgetItemEntity) {
                // 原版点预算条目进的是「预算详情」（头部进度 + 命中明细列表），
                // 编辑要走详情页里的「编辑」按钮。之前直接跳编辑页，导致详情页整页死代码。
                dev.shoreninth.rine.extra.BudgetDetailActivity.startForBudget(requireContext(), item.id)
            }
        })

        binding.rvList.layoutManager = LinearLayoutManager(requireContext())
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(requireContext(), 2f))
        )
        binding.rvList.setHasFixedSize(true)
        (binding.rvList.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        binding.rvList.adapter = adapter
        // The filter header stays visible when no budgets match.
        binding.rvList.setEmptyView(binding.emptyView, 1) { empty ->
            binding.emptyView.visibility = if (empty) View.VISIBLE else View.GONE
        }
        attachDragSort()

        reload()
    }

    override fun onResume() {
        super.onResume()
        if (::adapter.isInitialized) reload()
    }

    /** 数据重新加载（切 Tab / 切周期过滤 / 从编辑页返回）。 */
    fun reload() {
        if (!isAdded) return
        loadJob?.cancel()
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            val settings = Settings.get(requireContext())
            val repository = BudgetRepository.get(requireContext())
            bookId = settings.currentBookId
            groups = repository.loadGroups(
                bookId = bookId,
                detailType = detailType,
                dateType = dateType,
                year = year,
                month = month,
                monthStartDay = settings.monthStartDay,
                weekStartDay = settings.weekStartDay,
                showHideOnly = showHideOnly
            )
            rebuildRows()
        }
    }

    private fun rebuildRows() {
        if (!::adapter.isInitialized) return
        val settings = Settings.get(requireContext())
        val rows = mutableListOf<BudgetRow>()
        // 原版只有 budget_fragment_header（周期过滤）一个 header，没有总预算卡
        rows.add(BudgetRow.Toggle(dateType))
        groups.forEachIndexed { groupIndex, group ->
            rows.add(BudgetRow.GroupRow(group))
            if (group.expanded) {
                group.items.forEach { item ->
                    rows.add(
                        BudgetRow.ItemRow(
                            groupIndex = groupIndex,
                            item = item,
                            summary = BudgetCalc.summaryWith(
                                item = item,
                                used = item.speeding,
                                year = year,
                                month = month,
                                monthStartDay = settings.monthStartDay,
                                weekStartDay = settings.weekStartDay
                            )
                        )
                    )
                }
            }
        }
        adapter.submit(rows)
    }

    /**
     * 长按拖动排序（原版 BudgetFragment 的 setOnItemDragListener + main/budget/j.java）：
     * 长按预算项直接 startDrag，只允许同组内上下互换，松手后按新顺序落库。
     *
     * 原版预算列表没有长按菜单——编辑/首页显示/隐藏在预算编辑页，删除在预算详情页。
     */
    private fun attachDragSort() {
        val callback = object : ItemTouchHelper.Callback() {

            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                val position = viewHolder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return 0
                return if (adapter.rowAt(position) is BudgetRow.ItemRow) {
                    makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
                } else {
                    0
                }
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) return false
                val group = adapter.moveItem(from, to) ?: return false
                draggingGroup = group
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = true

            override fun isItemViewSwipeEnabled(): Boolean = false

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_IDLE && draggingGroup >= 0) {
                    val group = draggingGroup
                    draggingGroup = -1
                    persistGroupOrder(group)
                }
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(binding.rvList)
    }

    /** 拖动结束：把该分组的新顺序写回数据库（原版 i.java 的 onStateChanged IDLE 分支）。 */
    private fun persistGroupOrder(groupIndex: Int) {
        val items = adapter.itemsOfGroup(groupIndex)
        if (items.isEmpty()) return
        // 先同步内存中的分组，避免下一次 rebuildRows 用旧顺序闪回
        groups.getOrNull(groupIndex)?.let { group ->
            group.items.clear()
            group.items.addAll(items)
        }
        viewLifecycleOwner.lifecycleScope.launch {
            BudgetRepository.get(requireContext()).saveOrder(items)
            rebuildRows()
        }
    }

    companion object {
        const val ARG_DETAIL_TYPE = "detailType"
        const val ARG_SHOW_HIDE = "showHide"

        fun newInstance(detailType: Int, showHide: Boolean): BudgetFragment {
            val fragment = BudgetFragment()
            fragment.arguments = Bundle().apply {
                putInt(ARG_DETAIL_TYPE, detailType)
                putBoolean(ARG_SHOW_HIDE, showHide)
            }
            return fragment
        }
    }
}
