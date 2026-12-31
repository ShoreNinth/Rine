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
import dev.shoreninth.rine.databinding.PreIncomeActivityBinding
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.search.SearchActivity
import dev.shoreninth.rine.extra.DetailFilter
import kotlinx.coroutines.launch

/**
 * 应收 / 应付列表（原版 com.cxincx.xxjz.detail.PreFragment）。
 *
 * 布局：res/layout/pre_income_activity.xml（两个 Tab 共用，按 detailType 切换文案）
 * - 按月分组、可勾选的未结清明细（isPre=true）
 * - 底部「全选 + 合计 + 笔数 + 收款/付款」→ [PreConfirmActivity]
 * - 点击明细 → 主记账页编辑；长按：原版明细操作菜单
 */
class PreListFragment : XxFragment<PreIncomeActivityBinding>() {

    private lateinit var adapter: BxListAdapter
    private lateinit var repository: BxRepository
    private var bookId: Long = 0L
    private var detailType: Int = DetailEntity.TYPE_INCOME
    private var updatingAll = false
    private var relink: BxRelinkParams? = null

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): PreIncomeActivityBinding =
        PreIncomeActivityBinding.inflate(inflater, container, false)

    override fun initView(savedInstanceState: Bundle?) {
        bookId = arguments?.getLong(ARG_BOOK_ID) ?: 0L
        detailType = arguments?.getInt(ARG_DETAIL_TYPE) ?: DetailEntity.TYPE_INCOME
        relink = BxRelinkParams.from(arguments)
        repository = BxRepository(requireContext())
        adapter = BxListAdapter(
            selectable = true,
            amountOf = { detail -> BxFormat.preRemain(detail) },
            onItemClick = { detail ->
                // 原版 detail/c2.java:38-46 明细点击 → DetailCreateStarter.startToEdit（主记账页编辑）
                dev.shoreninth.rine.main.entry.DetailCreateActivity.startEdit(requireContext(), detail.id)
            },
            onItemLongClick = { detail -> showItemMenu(detail) },
            onSelectionChanged = { updateBottomBar() }
        )
        binding.rvList.layoutManager = LinearLayoutManager(requireContext())
        binding.rvList.adapter = adapter
        binding.rvList.itemAnimator = null
        binding.rvList.setEmptyView(binding.emptyView)
        // 原版 detail/PreFragment.java:97 `u2.b.b(0, layoutButton)`：底部栏补导航栏内边距
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarPadding(binding.layoutButton)
        // 原版 PreFragment 从 Activity 的 mFilterModel 取筛选条件，条件变化后重查
        (activity as? PreActivity)?.filterLive?.observe(viewLifecycleOwner) { reload() }
        binding.btnConfirm.setText(if (isSpeeding()) R.string.pre_speeding_confirm else R.string.pre_income_confirm)
        binding.emptyView.setText(if (isSpeeding()) R.string.pre_speeding_empty else R.string.pre_income_empty)
        binding.btnConfirm.setOnClickListener { openConfirm() }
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

    private fun isSpeeding(): Boolean = detailType == DetailEntity.TYPE_SPEEDING

    // ---------------- 数据 ----------------

    private fun reload() {
        lifecycleScope.launch {
            if (bookId <= 0L) bookId = repository.resolveBookId()
            val raw = repository.preList(bookId, detailType)
            val list = (activity as? PreActivity)?.filterLive?.value?.filter(raw) ?: raw
            adapter.submit(
                repository.groupPre(list),
                repository.accountNames(),
                repository.subIcons()
            )
            updateBottomBar()
        }
    }

    private fun updateBottomBar() {
        val count = adapter.selectedIds().size
        val total = adapter.selectedTotal()
        // 原版 detail/c2.java:23-26：列表为空时隐藏底部整条「全选 + 合计 + 收款/付款」
        binding.layoutButton.visibility = if (adapter.isEmpty()) View.GONE else View.VISIBLE
        binding.btnConfirm.isEnabled = count > 0
        // 原版待报销/预收预付底栏合计不套用 hideAmount 遮罩，始终显示数值。
        binding.tvAmount.text = BxFormat.plain(total)
        binding.tvCount.visibility = if (count > 0) View.VISIBLE else View.GONE
        binding.tvCount.text = getString(R.string.account_bx, count)
        updatingAll = true
        binding.ckbAll.isChecked = count > 0 && adapter.isAllSelected()
        updatingAll = false
    }

    // ---------------- 操作 ----------------

    private fun openConfirm() {
        val ids = adapter.selectedIds().toLongArray()
        if (ids.isEmpty()) return
        PreConfirmActivity.start(requireContext(), ids, isSpeeding(), relink)
    }

    /**
     * 长按明细：复用明细页的通用长按菜单（原版 detail/PreFragment.java:31-34 →
     * account/vm/b.java:532-568 u(..., z4=true, ...)）。原版的「编辑」由整行点击完成，
     * 该菜单里同样没有这一项。
     */
    private fun showItemMenu(detail: DetailEntity) {
        DetailActions.show(
            requireActivity() as AppCompatActivity,
            detail,
            onBatch = { openBatch(detail) }
        ) { reload() }
    }

    /** 批量操作（原版 detail/g0.java:84-92）：条件锁本账本 + 应收应付 + 当前类型。 */
    private fun openBatch(detail: DetailEntity) {
        SearchActivity.startForBatch(
            requireContext(),
            DetailFilter(
                preFlags = intArrayOf(PRE_FLAG_PRE),
                bookIds = longArrayOf(bookId),
                detailTypes = intArrayOf(detailType)
            ),
            detail.id
        )
    }

    companion object {
        private const val ARG_BOOK_ID = "book_id"
        private const val ARG_DETAIL_TYPE = "detail_type"

        /** 原版 DetailFilterModel.f1773t = {2}：只看应收应付明细。 */
        private const val PRE_FLAG_PRE = 2

        fun newInstance(bookId: Long, detailType: Int, relink: BxRelinkParams? = null): PreListFragment = PreListFragment().apply {
            arguments = Bundle().apply {
                putLong(ARG_BOOK_ID, bookId)
                putInt(ARG_DETAIL_TYPE, detailType)
                BxRelinkParams.put(this, relink)
            }
        }
    }
}
