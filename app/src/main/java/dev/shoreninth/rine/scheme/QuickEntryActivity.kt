package dev.shoreninth.rine.scheme

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.databinding.CommonGroupItemBinding
import dev.shoreninth.rine.databinding.MainHomeQuickEntryItemBinding
import dev.shoreninth.rine.databinding.QuickEntryActivityBinding
import kotlinx.coroutines.launch

/**
 * 快捷入口（原版 main/entry/QuickEntryActivity + quick_entry_activity.xml）。
 *
 * 页面结构与原版一致：
 * - 顶部「首页显示」卡片：显示首页快捷入口，点「编辑」进入编辑态，编辑态下点图标移出首页（至少保留 1 个），
 *   支持长按拖拽排序；
 * - 下面分组九宫格：常用功能 / 自动记账 / 设置 / 报表，入口顺序与原版 QuickEntryActivity.updateView 一致
 *   （报表含 300/301…317 全量维度入口，无独立模板组；模板入口 3 打开记一笔并弹出模板选择器）。
 *
 * 注意：布局里的两个列表是 com.yanzhenjie.recyclerview.SwipeRecyclerView（反编译桩，
 * AdapterWrapper.onBindViewHolder 为空实现，不会绑定数据），因此运行时换成普通 RecyclerView，
 * 首页快捷入口卡片也是同样的处理（见 HomeFragment.setupQuickEntry）。
 */
class QuickEntryActivity : XxActivity() {

    private lateinit var binding: QuickEntryActivityBinding
    private lateinit var rvHome: RecyclerView
    private lateinit var rvAll: RecyclerView
    private lateinit var homeAdapter: CellAdapter
    private lateinit var allAdapter: CellAdapter

    private var editMode = false

    private val homeIds = mutableListOf<Int>()
    private var counts: QuickEntryCounts.Counts = QuickEntryCounts.Counts()

    override fun initContentView() {
        binding = QuickEntryActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun getAppBarLiftTargetView(view: View?): View? = null

    override fun initView(savedInstanceState: Bundle?) {
        // P1-3：原版 main/entry/QuickEntryActivity.java 标题为 quick_entry_title1（常用功能）
        toolbar.title = getString(R.string.quick_entry_title1)
        // 列数按屏宽动态计算（原版 main/entry/d.java:146-153），首页与快捷入口页共用
        val spanCount = QuickEntryColumns.count(this)

        rvHome = installRecycler(binding.layoutTop.rvList)
        rvHome.layoutManager = GridLayoutManager(this, spanCount)
        rvHome.itemAnimator = null
        rvHome.isNestedScrollingEnabled = false
        homeAdapter = CellAdapter(
            maskKind = MASK_REMOVE,
            maskRule = { _, edit -> edit },
            onClick = { cell -> onHomeClick(cell) }
        )
        rvHome.adapter = homeAdapter

        rvAll = installRecycler(binding.rvEntry)
        allAdapter = CellAdapter(
            maskKind = MASK_ADD,
            maskRule = { cell, edit ->
                edit && cell.kind == Cell.KIND_DEF && !homeIds.contains(cell.defId)
            },
            onClick = { cell -> onAllClick(cell) }
        )
        val gridLayoutManager = GridLayoutManager(this, spanCount)
        gridLayoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int =
                if (allAdapter.getItemViewType(position) == Cell.KIND_GROUP) spanCount else 1
        }
        rvAll.layoutManager = gridLayoutManager
        rvAll.itemAnimator = null
        rvAll.adapter = allAdapter

        setupHomeDrag()
        binding.btnEdit.setOnClickListener { setEditMode(!editMode) }
        load()
    }

    /**
     * 首页宫格拖拽排序（原版 main/entry/QuickEntryActivity.java:194-196 的
     * `setLongPressDragEnabled(true, new b(this))` + main/entry/d.java:155-170 的回调）：
     * 编辑态长按磁贴拖动，移动即交换；松手后整体落库。
     */
    private fun setupHomeDrag() {
        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.START or ItemTouchHelper.END,
            0
        ) {
            override fun isLongPressDragEnabled(): Boolean = editMode

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                if (from == to) return false
                // 只允许移动真实入口（原版 d.d 对 d()==-1 的「全部」占位不放行；我方不放进位）
                if (homeAdapter.idAt(from) <= 0 || homeAdapter.idAt(to) <= 0) return false
                homeAdapter.move(from, to)
                if (from in homeIds.indices && to in homeIds.indices) {
                    val moved = homeIds.removeAt(from)
                    homeIds.add(to, moved)
                }
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                // 原版 y1.java:16-21 拖拽结束（i10 == 0）后统一落库
                persistHome()
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(rvHome)
    }

    // ---- 数据 ----

    private fun load() {
        lifecycleScope.launch {
            val stored = try {
                QuickEntryStore.homeIds(this@QuickEntryActivity)
            } catch (e: Exception) {
                emptyList()
            }
            homeIds.clear()
            homeIds.addAll(stored.filter { QuickEntryDefs.find(it) != null })
            if (homeIds.isEmpty()) {
                homeIds.addAll(DEFAULT_HOME_IDS)
            }
            // 原版 t3/d.java:89-128 等：磁贴名在有待办时带数量
            counts = try {
                QuickEntryCounts.load(this@QuickEntryActivity)
            } catch (e: Exception) {
                QuickEntryCounts.Counts()
            }
            renderHome()
            renderAll()
        }
    }

    private fun renderHome() {
        val cells = homeIds.mapNotNull { id ->
            QuickEntryDefs.find(id)?.let { defCell(it) }
        }
        homeAdapter.submit(cells)
    }

    private fun renderAll() {
        val cells = ArrayList<Cell>()
        // P1-3：原版 main/entry/QuickEntryActivity.java:130-167 依次放入
        // 常用(0..11，除 8) → VIP(101..103) → 设置(200..206) → 报表(300..317)，没有独立「模板」分组。
        // QuickEntryDefs.groups() 的顺序与此一致。
        QuickEntryDefs.groups().forEach { addGroup(cells, it) }
        allAdapter.submit(cells)
    }

    private fun addGroup(cells: MutableList<Cell>, group: QuickEntryDefs.Group) {
        cells.add(groupCell(getString(group.titleRes)))
        group.ids.forEach { id ->
            QuickEntryDefs.find(id)?.let { cells.add(defCell(it)) }
        }
    }

    // ---- 点击 ----

    private fun onHomeClick(cell: Cell) {
        if (cell.kind != Cell.KIND_DEF) return
        if (editMode) {
            removeHome(cell.defId)
        } else {
            QuickEntryDefs.open(this, cell.defId)
        }
    }

    private fun onAllClick(cell: Cell) {
        if (cell.kind != Cell.KIND_DEF) return
        if (editMode) toggleHome(cell.defId) else QuickEntryDefs.open(this, cell.defId)
    }

    /** 编辑态点入口：已在首页的提示不能重复添加，否则加入首页（原版 main/entry/c.java:41）。 */
    private fun toggleHome(id: Int) {
        if (homeIds.contains(id)) {
            toast(getString(R.string.quick_entry_add_tip))
            return
        }
        homeIds.add(id)
        persistHome()
        renderHome()
        allAdapter.notifyDataSetChanged()
    }

    private fun removeHome(id: Int) {
        if (!homeIds.contains(id)) return
        if (homeIds.size <= 1) {
            toast(getString(R.string.quick_entry_count_tip))
            return
        }
        homeIds.remove(id)
        persistHome()
        renderHome()
        allAdapter.notifyDataSetChanged()
    }

    private fun persistHome() {
        lifecycleScope.launch {
            try {
                QuickEntryStore.save(this@QuickEntryActivity, homeIds.toList())
            } catch (e: Exception) {
                toast("保存失败，请稍后重试")
            }
        }
    }

    // ---- 编辑态 ----

    private fun setEditMode(edit: Boolean) {
        editMode = edit
        binding.btnEdit.setText(if (edit) "完成" else getString(R.string.action_edit))
        homeAdapter.editMode = edit
        allAdapter.editMode = edit
        homeAdapter.notifyDataSetChanged()
        allAdapter.notifyDataSetChanged()
    }

    // ---- 工具 ----

    /**
     * 把布局里的 SwipeRecyclerView 换成普通 RecyclerView（原因见类注释）。
     */
    private fun installRecycler(old: View): RecyclerView {
        val parent = old.parent as ViewGroup
        val index = parent.indexOfChild(old)
        val recycler = RecyclerView(this)
        recycler.layoutParams = old.layoutParams
        recycler.setPadding(old.paddingLeft, old.paddingTop, old.paddingRight, old.paddingBottom)
        recycler.clipToPadding = false
        recycler.overScrollMode = old.overScrollMode
        parent.removeViewAt(index)
        parent.addView(recycler, index)
        return recycler
    }

    private fun groupCell(title: String): Cell = Cell(
        kind = Cell.KIND_GROUP,
        title = title,
        iconRes = 0,
        tintRes = 0,
        onTintRes = 0,
        defId = 0
    )

    private fun defCell(def: QuickEntryDef): Cell = Cell(
        kind = Cell.KIND_DEF,
        title = QuickEntryCounts.title(this, def.id, counts),
        iconRes = def.iconRes,
        tintRes = def.tintRes,
        onTintRes = def.onTintRes,
        defId = def.id
    )

    private fun toast(message: CharSequence?) {
        if (message.isNullOrEmpty()) return
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    // ---- 表格模型 ----

    private data class Cell(
        val kind: Int,
        val title: String,
        val iconRes: Int,
        val tintRes: Int,
        val onTintRes: Int,
        val defId: Int
    ) {
        companion object {
            const val KIND_GROUP = 0
            const val KIND_DEF = 1
        }
    }

    private class CellAdapter(
        private val maskKind: Int,
        private val maskRule: (Cell, Boolean) -> Boolean,
        private val onClick: (Cell) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        var editMode: Boolean = false

        private val items = mutableListOf<Cell>()

        fun submit(cells: List<Cell>) {
            items.clear()
            items.addAll(cells)
            notifyDataSetChanged()
        }

        /** 某个位置对应的入口 id（0 = 分组标题/模板等非固定入口）。 */
        fun idAt(position: Int): Int =
            items.getOrNull(position)?.takeIf { it.kind == Cell.KIND_DEF }?.defId ?: 0

        /** 拖拽移动：交换两个位置的元素并通知（原版 d.java:167-168 的 Collections.swap + notifyItemMoved）。 */
        fun move(from: Int, to: Int) {
            if (from !in items.indices || to !in items.indices) return
            val item = items.removeAt(from)
            items.add(to, item)
            notifyItemMoved(from, to)
        }

        override fun getItemCount(): Int = items.size

        override fun getItemViewType(position: Int): Int = items[position].kind

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == Cell.KIND_GROUP) {
                GroupHolder(CommonGroupItemBinding.inflate(inflater, parent, false))
            } else {
                ItemHolder(MainHomeQuickEntryItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val cell = items[position]
            when (holder) {
                is GroupHolder -> holder.binding.tvName.text = cell.title
                is ItemHolder -> holder.bind(cell, maskRule(cell, editMode), maskKind, onClick)
                else -> Unit
            }
        }
    }

    private class GroupHolder(val binding: CommonGroupItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class ItemHolder(private val binding: MainHomeQuickEntryItemBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(
            cell: Cell,
            showMask: Boolean,
            maskKind: Int,
            onClick: (Cell) -> Unit
        ) {
            val context = binding.root.context
            binding.tvName.text = cell.title
            binding.imgIcon.setImageResource(cell.iconRes)
            if (cell.tintRes != 0 && cell.onTintRes != 0) {
                // 原版：图标前景 = on_type_N，图标底色 = type_N
                binding.imgIcon.imageTintList =
                    ColorStateList.valueOf(ContextCompat.getColor(context, cell.onTintRes))
                binding.imgIcon.backgroundTintList =
                    ColorStateList.valueOf(ContextCompat.getColor(context, cell.tintRes))
            }
            binding.imgMask.visibility = if (showMask) View.VISIBLE else View.GONE
            if (showMask) {
                bindMask(context, maskKind)
            }
            binding.root.setOnClickListener { onClick(cell) }
        }

        /** 遮罩：编辑态移出（减号）/ 加入首页（加号），对应原版 imgMask 的两种用法。 */
        private fun bindMask(context: Context, maskKind: Int) {
            val onSurfaceVariant = MaterialColors.getColor(
                context,
                com.google.android.material.R.attr.colorOnSurfaceVariant,
                0xFF44474F.toInt()
            )
            val surfaceVariant = MaterialColors.getColor(
                context,
                com.google.android.material.R.attr.colorSurfaceVariant,
                0xFFE6E1E5.toInt()
            )
            when (maskKind) {
                QuickEntryActivity.MASK_ADD -> {
                    val primary = MaterialColors.getColor(
                        context,
                        R.attr.colorPrimary,
                        0xFF6750A4.toInt()
                    )
                    val onPrimary = MaterialColors.getColor(
                        context,
                        R.attr.colorOnPrimary,
                        0xFFFFFFFF.toInt()
                    )
                    binding.imgMask.setImageResource(R.drawable.ic_action_add)
                    binding.imgMask.imageTintList = ColorStateList.valueOf(onPrimary)
                    binding.imgMask.backgroundTintList = ColorStateList.valueOf(primary)
                }

                else -> {
                    binding.imgMask.setImageResource(R.drawable.ic_cal_jian)
                    binding.imgMask.imageTintList = ColorStateList.valueOf(onSurfaceVariant)
                    binding.imgMask.backgroundTintList = ColorStateList.valueOf(surfaceVariant)
                }
            }
        }
    }

    companion object {

        private const val MASK_REMOVE = 0

        private const val MASK_ADD = 1

        private val DEFAULT_HOME_IDS = listOf(4, 7, 6, 5)

        /** 快捷入口页入口（首页「全部」磁贴、快捷入口自身）。 */
        fun start(context: Context) {
            val intent = Intent(context, QuickEntryActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
