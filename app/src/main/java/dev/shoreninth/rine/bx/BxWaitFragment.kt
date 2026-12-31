package dev.shoreninth.rine.bx

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxFragment
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.BxWaitFragmentBinding
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.search.SearchActivity
import dev.shoreninth.rine.extra.DetailFilter
import kotlinx.coroutines.launch

/**
 * 待报销列表（原版 com.cxincx.xxjz.setting.bx.BxWaitFragment）。
 *
 * 布局：res/layout/bx_wait_fragment.xml
 * - 按月分组、可勾选（bx=1 的支出明细），底部「全选 + 合计 + 笔数 + 报销」
 * - 点复选框勾选，点整行进「记一笔」编辑（原版 setting/bx/g.java:38-47）
 * - 勾选后点「报销」直接进入 [BxConfirmActivity]（原版金额确认页）
 * - 长按明细：非报销 / 删除
 */
class BxWaitFragment : XxFragment<BxWaitFragmentBinding>() {

    private lateinit var adapter: BxListAdapter
    private lateinit var repository: BxRepository
    private var bookId: Long = 0L
    private var updatingAll = false
    private var relink: BxRelinkParams? = null

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): BxWaitFragmentBinding =
        BxWaitFragmentBinding.inflate(inflater, container, false)

    override fun initView(savedInstanceState: Bundle?) {
        bookId = arguments?.getLong(ARG_BOOK_ID) ?: 0L
        relink = BxRelinkParams.from(arguments)
        repository = BxRepository(requireContext())
        adapter = BxListAdapter(
            selectable = true,
            // 原版 setting/bx/g.java:38-47：整行点击 = 进「记一笔」编辑，勾选只由左侧复选框触发
            onItemClick = { detail ->
                dev.shoreninth.rine.main.entry.DetailCreateActivity.startEdit(requireContext(), detail.id)
            },
            amountOf = { detail -> BxFormat.bxRemain(detail) },
            onItemLongClick = { detail -> showItemMenu(detail) },
            onSelectionChanged = { updateBottomBar() }
        )
        binding.rvList.layoutManager = LinearLayoutManager(requireContext())
        binding.rvList.adapter = adapter
        binding.rvList.itemAnimator = null
        binding.rvList.setEmptyView(binding.emptyView)
        // 原版 setting/bx/BxWaitFragment.java:103 `u2.b.b(0, layoutButton)`：底部栏补导航栏内边距
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarPadding(binding.layoutButton)
        // 原版 BxFragment 从 Activity 的 mFilterModel 取筛选条件，条件变化后重查
        (activity as? BxActivity)?.filterLive?.observe(viewLifecycleOwner) { reload() }
        binding.btnBx.setOnClickListener { openCreate() }
        binding.ckbAll.setOnCheckedChangeListener { _, checked ->
            if (updatingAll) return@setOnCheckedChangeListener
            if (checked) adapter.selectAll() else adapter.clearSelection()
        }
        updateBottomBar()
    }

    override fun onResume() {
        super.onResume()
        if (::adapter.isInitialized) reload()
    }

    // ---------------- 数据 ----------------

    private fun reload() {
        lifecycleScope.launch {
            if (bookId <= 0L) bookId = repository.resolveBookId()
            val raw = repository.bxList(bookId, DetailEntity.BX_WAIT)
            val list = (activity as? BxActivity)?.filterLive?.value?.filter(raw) ?: raw
            val groups = repository.groupBx(list, DetailEntity.BX_WAIT)
            adapter.submit(groups, repository.accountNames(), repository.subIcons())
            updateBottomBar()
        }
    }

    private fun updateBottomBar() {
        val count = adapter.selectedIds().size
        val total = adapter.selectedTotal()
        // 原版 setting/bx/g.java:26-29：列表为空时整条底部栏隐藏；未勾选时「报销」禁用
        binding.layoutButton.visibility = if (adapter.isEmpty()) View.GONE else View.VISIBLE
        binding.btnBx.isEnabled = count > 0
        // 原版待报销/预收预付底栏合计不套用 hideAmount 遮罩，始终显示数值。
        binding.tvAmount.text = BxFormat.plain(total)
        binding.tvCount.visibility = if (count > 0) View.VISIBLE else View.GONE
        binding.tvCount.text = getString(R.string.account_bx, count)
        updatingAll = true
        binding.ckbAll.isChecked = count > 0 && adapter.isAllSelected()
        updatingAll = false
    }

    // ---------------- 操作 ----------------

    /**
     * 勾选后点「报销」直接进金额确认页（原版 c4/a.java:249-256 → BxConfirmActivity.start）。
     */
    private fun openCreate() {
        val ids = adapter.selectedIds().toLongArray()
        if (ids.isEmpty()) return
        BxConfirmActivity.start(
            requireContext(),
            ids,
            relink?.amount ?: adapter.selectedTotal(),
            relink?.accountId?.takeIf { it > 0L } ?: 0L,
            relink?.time?.takeIf { it > 0L } ?: System.currentTimeMillis(),
            relink = relink
        )
    }

    /**
     * 长按明细：复用明细页的通用长按菜单（原版 setting/bx/BxWaitFragment.java:36-39 调
     * account/vm/b.java:532-568 u(..., z4=true, ...)），批量位为 true 所以首项是「批量操作」；
     * 原版该菜单里没有「非报销」，改为待报销状态由「记一笔」的报销 chip 控制。
     */
    private fun showItemMenu(detail: DetailEntity) {
        DetailActions.show(
            requireActivity() as AppCompatActivity,
            detail,
            onBatch = { openBatch(detail) }
        ) { reload() }
    }

    /** 批量操作（原版 j7/d.java:372-384）：进搜索页批量模式，条件锁本账本 + 待报销。 */
    private fun openBatch(detail: DetailEntity) {
        SearchActivity.startForBatch(
            requireContext(),
            DetailFilter(
                bx = intArrayOf(DetailEntity.BX_WAIT),
                bookIds = longArrayOf(bookId),
                detailTypes = intArrayOf(DetailEntity.TYPE_SPEEDING)
            ),
            detail.id
        )
    }

    companion object {
        private const val ARG_BOOK_ID = "book_id"

        fun newInstance(bookId: Long, relink: BxRelinkParams? = null): BxWaitFragment = BxWaitFragment().apply {
            arguments = Bundle().apply {
                putLong(ARG_BOOK_ID, bookId)
                BxRelinkParams.put(this, relink)
            }
        }
    }
}
