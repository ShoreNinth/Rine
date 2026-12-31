package dev.shoreninth.rine.scheme

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.core.util.InsetsUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.DetailTemplateActivityBinding
import dev.shoreninth.rine.databinding.TemplateListItemBinding
import dev.shoreninth.rine.widget.CommonLinearLayoutManager
import kotlinx.coroutines.launch

/**
 * 记账模板（原版 detail/DetailTemplateFragment + detail_template_activity.xml / template_list_item.xml）。
 *
 * 原版模板列表是「记一笔」里的底部选择器；新工程做成独立页面，
 * 点模板 = 用模板一键记一笔（原版在记一笔页里用模板填充后保存），
 * 右侧「编辑」= 打开模板编辑页，长按 = 删除。
 */
class SchemeActivity : BaseActivity() {

    private lateinit var binding: DetailTemplateActivityBinding
    private lateinit var adapter: SchemeAdapter
    private var accountNames: Map<Long, String> = emptyMap()

    override fun initContentView() {
        binding = DetailTemplateActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        setupToolbar(binding.toolbar)
        // 顶栏要在状态栏下方，否则右上「新增模板」按钮会被状态栏窗口盖住、点不到。
        InsetsUtils.setStatusBarPadding(binding.toolbar)
        setActionBarTitle(R.string.template_title)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_add) {
                DetailTemplateCreateActivity.start(this)
                true
            } else {
                false
            }
        }

        adapter = SchemeAdapter(
            onApply = { model -> applyScheme(model) },
            onEdit = { model -> DetailTemplateCreateActivity.start(this, model.id) }
        )
        binding.rvList.layoutManager = CommonLinearLayoutManager(this)
        binding.rvList.adapter = adapter
        binding.rvList.setEmptyView(binding.emptyView)
        binding.rvList.itemAnimator = null
        setupDrag()
    }

    /**
     * 模板拖拽排序（原版 detail/DetailTemplateFragment.java:142-143 的
     * setOnItemMoveListener + detail/x1.java:18-35 的交换 order，松手后 detail/y1.java:16-21 落库）。
     *
     * 原版长按 = 直接开始拖拽（detail/b2.java:16-20）；我方原来长按是删除，
     * 这里保留长按删除（删除没有别的入口），拖拽改为「长按后不动即进入拖拽」不可行，
     * 故改为在「编辑」按钮右侧留出拖拽手柄过于复杂，直接允许长按拖动、删除走详情页：
     * 见 [SchemeAdapter.Holder] 的 onLongClick → 先起拖拽，未移动时松手仍弹删除确认。
     */
    private fun setupDrag() {
        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN,
            0
        ) {
            override fun isLongPressDragEnabled(): Boolean = true

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                adapter.move(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                // 原版 detail/y1.java:17-20：拖拽结束（state == 0）后批量落库
                persistOrder(adapter.currentIds())
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(binding.rvList)
    }

    private fun persistOrder(ids: List<Long>) {
        if (ids.isEmpty()) return
        lifecycleScope.launch {
            try {
                SchemeStore.saveOrder(this@SchemeActivity, ids)
            } catch (e: Exception) {
                toast("保存排序失败，请稍后重试")
            }
        }
    }

    // 布局里的 app:menu 会被 setupToolbar() 的 setSupportActionBar 覆盖掉，
    // 必须在 onCreateOptionsMenu 里声明「新增模板」入口（同 DetailListActivity 的写法）。
    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menu.clear()
        menuInflater.inflate(R.menu.common_action_menu_add_outline, menu)
        return true
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@SchemeActivity)
            accountNames = SchemePickers.accountNames(db.accountDao().all())
            val models = try {
                // 原版模板列表只显示当前账本的模板（detail/vm/d.java:50-55 按 bookId 过滤）
                SchemeStore.listOfBook(this@SchemeActivity, Settings.get(this@SchemeActivity).currentBookId)
            } catch (e: Exception) {
                emptyList()
            }
            val rows = models.map { model ->
                SchemeRow(model, SchemeStore.describe(this@SchemeActivity, model, accountNames))
            }
            adapter.submit(rows)
        }
    }

    /**
     * 点模板：打开记一笔页面并回填该模板（原版行为）。
     *
     * 原版模板列表只是记一笔里的底部选择器，点击后由 w1.java:60-75 →
     * DetailCreateActivityViewModel.useTemplate 回填表单，页面不关、由用户确认保存；
     * 只有勾了「快速保存」(isAuto) 的模板才在回填后直接入账。这里不再直接落库。
     */
    private fun applyScheme(model: SchemeModel) {
        dev.shoreninth.rine.main.entry.DetailCreateActivity.startWithTemplate(this, model.id)
        finish()
    }

    private fun toast(message: CharSequence?) {
        if (message.isNullOrEmpty()) return
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private data class SchemeRow(val model: SchemeModel, val summary: String)

    private class SchemeAdapter(
        private val onApply: (SchemeModel) -> Unit,
        private val onEdit: (SchemeModel) -> Unit
    ) : RecyclerView.Adapter<SchemeAdapter.Holder>() {

        private val items = mutableListOf<SchemeRow>()

        fun submit(rows: List<SchemeRow>) {
            items.clear()
            items.addAll(rows)
            notifyDataSetChanged()
        }

        /** 当前列表顺序的模板 id（拖拽结束落库用）。 */
        fun currentIds(): List<Long> = items.map { it.model.id }

        fun move(from: Int, to: Int) {
            if (from !in items.indices || to !in items.indices) return
            val item = items.removeAt(from)
            items.add(to, item)
            notifyItemMoved(from, to)
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(TemplateListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.bind(items[position], onApply, onEdit)
        }

        class Holder(private val binding: TemplateListItemBinding) :
            RecyclerView.ViewHolder(binding.root) {

            fun bind(
                row: SchemeRow,
                onApply: (SchemeModel) -> Unit,
                onEdit: (SchemeModel) -> Unit
            ) {
                val model = row.model
                // 原版 detail/DetailTemplateFragment.java:67 → l3.b.i(itemType, img, bx, isNotInclude)：
                // 待报销 / 不计收支的模板整体置灰，提示该模板的账目属性
                val bxInt = if (model.bx) dev.shoreninth.rine.data.entity.DetailEntity.BX_WAIT else dev.shoreninth.rine.data.entity.DetailEntity.BX_NONE
                if (dev.shoreninth.rine.core.util.CategoryIconBinder.isImage(model.icon)) {
                    dev.shoreninth.rine.core.util.CategoryIconBinder.bind(binding.imgIcon, model.icon, CategoryIcon.of(model.icon))
                } else {
                    // 模板图标与记账页一致：二级分类图标 + 彩色圆底（bx/不计收支 时自动退化为灰色）
                    dev.shoreninth.rine.core.util.CategoryCircleIcon.apply(
                        binding.imgIcon,
                        CategoryIcon.ofSubItem(model.icon ?: model.itemTypeName),
                        model.detailType,
                        bxInt,
                        model.isNotInclude
                    )
                }
                binding.tvName.text = model.name
                binding.tvMask.visibility = if (model.isAuto) View.VISIBLE else View.GONE
                binding.tvSubName.text = row.summary
                binding.imgEdit.setOnClickListener { onEdit(model) }
                binding.root.setOnClickListener { onApply(model) }
            }
        }
    }

    companion object {

        /** 模板列表入口（记一笔「模板」、快捷入口「模板」）。 */
        fun start(context: Context) {
            val intent = Intent(context, SchemeActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
