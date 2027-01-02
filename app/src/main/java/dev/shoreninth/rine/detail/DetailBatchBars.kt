package dev.shoreninth.rine.detail

import android.view.View
import androidx.appcompat.app.AppCompatActivity
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.InsetsUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailBatchEditLayoutBinding

/**
 * 批量操作条（原版 detail/base/l.java 的批量助手 mBatchUiHelper）。
 *
 * 明细列表页与搜索页共用同一套行为；业务操作已抽到 [DetailBatchController]，
 * 本类只负责 XML 视图绑定与刷新（供仍使用 RecyclerView 的页面复用）。
 */
interface BatchSelectAdapter {
    var selectionMode: Boolean
    val selected: MutableSet<Long>
    var onSelectionChanged: (() -> Unit)?
    /** 导出 CSV 时用：账户 id → 账户名。 */
    val accountNames: Map<Long, String>

    fun toggleSelect(detail: DetailEntity)
    fun selectAll(details: List<DetailEntity>)
    fun clearSelection()

    /** 选中态变化后的刷新（通常= notifyDataSetChanged）。 */
    fun notifySelectionChanged()
}

class DetailBatchBars(
    private val activity: AppCompatActivity,
    private val binding: DetailBatchEditLayoutBinding,
    private val adapter: BatchSelectAdapter,
    /** 当前列表里已加载的明细（全选 / 金额合计 / 批量操作的数据源）。 */
    private val details: () -> List<DetailEntity>,
    /** 当前账本（迁移时排除自己）。 */
    private val bookId: () -> Long,
    /** 操作结束或退出批量模式后刷新列表。 */
    private val onFinished: () -> Unit,
    /** 进入（true）/退出（false）批量模式的页面修饰。 */
    private val onChrome: (Boolean) -> Unit = {}
) {

    var selectionMode: Boolean = false
        private set

    private val controller = DetailBatchController(
        activity = activity,
        details = details,
        selected = { adapter.selected.toSet() },
        setSelected = { ids ->
            adapter.selected.clear()
            adapter.selected.addAll(ids)
        },
        bookId = bookId,
        accountNames = { adapter.accountNames },
        onFinished = onFinished
    )

    fun setup() {
        binding.root.visibility = View.GONE
        adapter.onSelectionChanged = { if (selectionMode) update() }
        // 原版 u2.b.b(0, layoutEdit)：批量条底部 padding = 导航栏 inset（绝对值，幂等）
        InsetsUtils.setNavigationBarPadding(binding.root)
        binding.ckbAll.setOnClickListener {
            if (binding.ckbAll.isChecked) controller.selectAll() else controller.clearSelection()
        }
        binding.tvRemove.setOnClickListener { controller.confirmDeleteSelected() }
        binding.tvCheck.setOnClickListener { controller.markSelectedChecked() }
        binding.tvEdit.setOnClickListener { controller.openBatchEdit() }
        binding.tvMigrate.setOnClickListener { controller.migrateSelected() }
        binding.tvMerge.setOnClickListener { controller.mergeSelected() }
        binding.tvLink.setOnClickListener { controller.linkSelected() }
        binding.tvExport.setOnClickListener { controller.exportSelected() }
    }

    /** 进入批量模式；[preSelect] 非空时预选该笔（长按进入）。 */
    fun enter(preSelect: DetailEntity? = null) {
        if (selectionMode) return
        selectionMode = true
        adapter.selectionMode = true
        controller.enter(preSelect)
        adapter.notifySelectionChanged()
        binding.root.visibility = View.VISIBLE
        onChrome(true)
        update()
    }

    fun exit() {
        if (!selectionMode) return
        selectionMode = false
        controller.exit()
        adapter.selectionMode = false
        adapter.notifySelectionChanged()
        binding.root.visibility = View.GONE
        onChrome(false)
    }

    /** 刷新「已选 N 笔 / 合计 / 全选 / 按钮可用态」（原版批量条）。 */
    fun update() {
        if (!selectionMode) return
        val list = details()
        val count = adapter.selected.size
        binding.tvCount.text = activity.getString(R.string.batch_count, count)
        val total = list.filter { adapter.selected.contains(it.id) }
            .filter { it.detailType == DetailEntity.TYPE_SPEEDING }
            .sumOf { it.amount }
        val settings = Settings.get(activity)
        binding.tvAmount.text = if (settings.hideAmount) DetailFormat.HIDE_TEXT else AmountUtils.display(total, settings.amountCompact)
        binding.ckbAll.isChecked = count > 0 && count == list.size
        val enabled = count > 0
        binding.tvRemove.isEnabled = enabled
        binding.tvCheck.isEnabled = enabled
        binding.tvEdit.isEnabled = enabled
        binding.tvExport.isEnabled = enabled
        binding.tvMigrate.isEnabled = enabled
        binding.tvMerge.isEnabled = count >= 2
        binding.tvLink.isEnabled = count >= 2
    }
}
