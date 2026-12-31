package dev.shoreninth.rine.bx

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxFragment
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.BxFinishFragmentBinding
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.search.SearchActivity
import dev.shoreninth.rine.extra.DetailFilter
import kotlinx.coroutines.launch

/**
 * 已报销列表（原版 com.cxincx.xxjz.setting.bx.BxFinishFragment）。
 *
 * 布局：res/layout/bx_finish_fragment.xml（按月分组的已报销支出明细，无勾选）
 * - 点击明细进入「记一笔」编辑（原版 setting/bx/f.java:39-59 → DetailCreateStarter.startToEdit）
 * - 长按：改为待报销 / 删除（对应原版 bx_finish_tip_* 文案）
 */
class BxFinishFragment : XxFragment<BxFinishFragmentBinding>() {

    private lateinit var adapter: BxListAdapter
    private lateinit var repository: BxRepository
    private var bookId: Long = 0L

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): BxFinishFragmentBinding =
        BxFinishFragmentBinding.inflate(inflater, container, false)

    override fun initView(savedInstanceState: Bundle?) {
        bookId = arguments?.getLong(ARG_BOOK_ID) ?: 0L
        repository = BxRepository(requireContext())
        adapter = BxListAdapter(
            selectable = false,
            amountOf = { detail -> BxFormat.bxFinished(detail) },
            // 原版 setting/bx/f.java:39-59：整行点击 = 进「记一笔」编辑
            onItemClick = { detail ->
                dev.shoreninth.rine.main.entry.DetailCreateActivity.startEdit(requireContext(), detail.id)
            },
            onItemLongClick = { detail -> showItemMenu(detail) }
        )
        binding.rvList.layoutManager = LinearLayoutManager(requireContext())
        binding.rvList.adapter = adapter
        binding.rvList.itemAnimator = null
        binding.rvList.setEmptyView(binding.emptyView)
        // 原版 setting/bx/BxFinishFragment.java:95 `u2.b.b(10dp, rvList)`：列表底部补导航栏内边距
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarPadding(binding.rvList)
        // 原版 BxFragment 从 Activity 的 mFilterModel 取筛选条件，条件变化后重查
        (activity as? BxActivity)?.filterLive?.observe(viewLifecycleOwner) { reload() }
    }

    override fun onResume() {
        super.onResume()
        if (::adapter.isInitialized) reload()
    }

    private fun reload() {
        lifecycleScope.launch {
            if (bookId <= 0L) bookId = repository.resolveBookId()
            val raw = repository.bxList(bookId, DetailEntity.BX_FINISH)
            val list = (activity as? BxActivity)?.filterLive?.value?.filter(raw) ?: raw
            val groups = repository.groupBx(list, DetailEntity.BX_FINISH)
            adapter.submit(groups, repository.accountNames(), repository.subIcons())
        }
    }

    /**
     * 长按明细：复用明细页的通用长按菜单（原版 setting/bx/BxFinishFragment.java:30-33 →
     * account/vm/b.java:532-568 u(..., z4=true, ...)）。原版该菜单没有「改为待报销」，
     * 撤销报销由「记一笔」编辑页的报销 chip 二次确认完成（detail/v.java:123-141 case5）。
     */
    private fun showItemMenu(detail: DetailEntity) {
        DetailActions.show(
            requireActivity() as AppCompatActivity,
            detail,
            onBatch = { openBatch(detail) }
        ) { reload() }
    }

    /** 批量操作（原版 o0/a.java:319-327）：条件锁本账本 + 已报销。 */
    private fun openBatch(detail: DetailEntity) {
        SearchActivity.startForBatch(
            requireContext(),
            DetailFilter(
                bx = intArrayOf(DetailEntity.BX_FINISH),
                bookIds = longArrayOf(bookId),
                detailTypes = intArrayOf(DetailEntity.TYPE_SPEEDING)
            ),
            detail.id
        )
    }

    companion object {
        private const val ARG_BOOK_ID = "book_id"

        fun newInstance(bookId: Long): BxFinishFragment = BxFinishFragment().apply {
            arguments = Bundle().apply { putLong(ARG_BOOK_ID, bookId) }
        }
    }
}
