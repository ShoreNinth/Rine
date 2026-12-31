package dev.shoreninth.rine.extra

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.databinding.DetailCommonRemarkItemBinding
import dev.shoreninth.rine.databinding.DetailCommonRemarkSettingActivityBinding
import kotlinx.coroutines.launch

/**
 * 常用备注管理（原版 detail/setting/DetailCommonRemarkManageActivity，
 * 布局 detail_common_remark_setting_activity.xml + 条目 detail_common_remark_item.xml）。
 *
 * 数据：AppConfigEntity JSON（见 [CommonRemarkStore]）。
 * 交互：FAB 新增、点条目编辑、删除按钮二次确认、长按拖动排序。
 */
class RemarkManageActivity : XxActivity() {

    private lateinit var binding: DetailCommonRemarkSettingActivityBinding
    private lateinit var adapter: RemarkAdapter

    override fun getAppBarLiftTargetView(view: View?): View? = binding.rvList

    override fun initContentView() {
        binding = DetailCommonRemarkSettingActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_remark_common)

        adapter = RemarkAdapter(
            onClick = { index -> editRemark(index) },
            onDelete = { index -> confirmDelete(index) }
        )
        binding.rvList.layoutManager = LinearLayoutManager(this)
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        binding.rvList.setHasFixedSize(true)
        binding.rvList.itemAnimator = null
        binding.rvList.setEmptyView(binding.emptyView)
        binding.rvList.adapter = adapter
        binding.emptyView.setText(R.string.setting_remark_common_empty)
        ExtraDrag.attach(binding.rvList) { from, to ->
            adapter.move(from, to)
            persistOrder()
        }

        binding.fab.setOnClickListener { addRemark() }
        reload()
    }

    private fun reload() {
        lifecycleScope.launch {
            val list = CommonRemarkStore.load(this@RemarkManageActivity)
            adapter.submit(list)
        }
    }

    /** 拖动排序后按当前顺序重写 order 并存盘。 */
    private fun persistOrder() {
        val list = adapter.currentItems().mapIndexed { index, item ->
            CommonRemark(remark = item.remark, order = index.toLong())
        }
        lifecycleScope.launch {
            CommonRemarkStore.saveOrder(this@RemarkManageActivity, list)
        }
    }

    private fun addRemark() {
        extraInputText(
            this,
            getString(R.string.action_add),
            "",
            getString(R.string.setting_remark_common_hint)
        ) { text ->
            if (text.isEmpty()) {
                extraToast(this, R.string.setting_remark_common_hint)
                return@extraInputText
            }
            lifecycleScope.launch {
                val ok = CommonRemarkStore.add(this@RemarkManageActivity, text)
                if (!ok) {
                    extraToast(this@RemarkManageActivity, "已存在相同的备注")
                }
                reload()
            }
        }
    }

    private fun editRemark(index: Int) {
        val item = adapter.itemAt(index) ?: return
        extraInputText(
            this,
            getString(R.string.action_edit),
            item.remark,
            getString(R.string.setting_remark_common_hint)
        ) { text ->
            if (text.isEmpty()) return@extraInputText
            lifecycleScope.launch {
                CommonRemarkStore.update(this@RemarkManageActivity, index, text)
                reload()
            }
        }
    }

    private fun confirmDelete(index: Int) {
        val item = adapter.itemAt(index) ?: return
        extraConfirm(
            this,
            getString(R.string.action_delete),
            getString(R.string.setting_remark_common_delete)
        ) {
            lifecycleScope.launch {
                CommonRemarkStore.delete(this@RemarkManageActivity, index)
                reload()
            }
        }
    }

    /** 列表适配器：detail_common_remark_item.xml。 */
    private class RemarkAdapter(
        private val onClick: (Int) -> Unit,
        private val onDelete: (Int) -> Unit
    ) : RecyclerView.Adapter<RemarkAdapter.Holder>() {

        private val items = mutableListOf<CommonRemark>()

        fun submit(list: List<CommonRemark>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        fun itemAt(position: Int): CommonRemark? = items.getOrNull(position)

        fun currentItems(): List<CommonRemark> = items.toList()

        fun move(from: Int, to: Int) {
            if (from !in items.indices || to !in items.indices) return
            val item = items.removeAt(from)
            items.add(to, item)
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(DetailCommonRemarkItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.binding.tvValue.text = item.remark
            holder.binding.root.setOnClickListener { onClick(position) }
            holder.binding.btnDelete.setOnClickListener { onDelete(position) }
        }

        class Holder(val binding: DetailCommonRemarkItemBinding) :
            RecyclerView.ViewHolder(binding.root)
    }

    companion object {
        /** 常用备注管理入口（原版 book/a.java:121 → DetailCommonRemarkManageActivity）。 */
        fun start(context: Context) {
            val intent = Intent(context, RemarkManageActivity::class.java)
            if (context !is android.app.Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
