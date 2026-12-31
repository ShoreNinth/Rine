package dev.shoreninth.rine.auto

import dev.shoreninth.rine.ui.showLedgerMessage
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.widget.CommonLinearLayoutManager
import dev.shoreninth.rine.auto.data.AutoSourceMeta
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AutoDraftEntity
import dev.shoreninth.rine.databinding.AutoDraftActivityBinding
import dev.shoreninth.rine.databinding.AutoDraftItemBinding
import kotlinx.coroutines.launch

/**
 * 草稿箱（原版 setting/auto/AutoDraftActivity，布局 auto_draft_activity.xml + auto_draft_item.xml）。
 *
 * 点草稿确认入账，长按删除。手选分类显示在摘要里。
 */
class AutoDraftActivity : XxActivity() {

    private lateinit var binding: AutoDraftActivityBinding
    private lateinit var adapter: DraftAdapter
    private val confirming = mutableSetOf<Long>()

    override fun initContentView() {
        binding = AutoDraftActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun getAppBarLiftTargetView(view: View?): View? = binding.rvList

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.auto_draft)
        adapter = DraftAdapter(
            onClick = { row -> confirmDraft(row.entity) },
            onLongClick = { row -> deleteDraft(row.entity) }
        )
        binding.rvList.layoutManager = CommonLinearLayoutManager(this)
        binding.rvList.adapter = adapter
        binding.rvList.setEmptyView(binding.emptyView)
        binding.rvList.itemAnimator = null
        binding.btnReadAll.setOnClickListener { markAllRead() }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_delete, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_delete) {
            clearAll()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun load() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@AutoDraftActivity)
            val drafts = try {
                db.autoDao().drafts()
            } catch (e: Exception) {
                emptyList()
            }
            val rows = drafts.map { draft ->
                val model = AutoPipeline.decodeDraft(draft)
                val selected = model?.selection
                val shop = model?.data?.shop ?: model?.data?.entity?.remark
                val summary = listOfNotNull(selected?.itemTypeName ?: selected?.typeName, shop)
                    .filter { it.isNotBlank() }.distinct().joinToString(" · ")
                val appName = AutoSourceMeta.appName(this@AutoDraftActivity, draft.packageName)
                    .ifEmpty { draft.packageName ?: "" }
                DraftRow(
                    entity = draft,
                    appName = appName.ifEmpty { "自动记账" },
                    iconRes = AutoSourceMeta.appIcon(draft.packageName),
                    title = DateUtils.relativeDay(draft.time) + " " + DateUtils.timeOfDay(draft.time) +
                        if (summary.isEmpty()) "" else "  $summary",
                    read = draft.read
                )
            }
            confirming.retainAll(drafts.map { it.id }.toSet())
            adapter.submit(rows)
            binding.layoutTop.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
            binding.tvNum.text = rows.count { !it.read }.toString()
            binding.btnReadAll.visibility =
                if (rows.any { !it.read }) View.VISIBLE else View.GONE
        }
    }

    private fun confirmDraft(draft: AutoDraftEntity) {
        if (!confirming.add(draft.id)) return
        lifecycleScope.launch {
            val ok = try {
                AutoPipeline.confirmDraft(this@AutoDraftActivity, draft)
            } catch (e: Exception) {
                false
            }
            if (ok) {
                AutoStarter.toast(this@AutoDraftActivity, "已记账")
                load()
            } else {
                confirming.remove(draft.id)
                this@AutoDraftActivity.showLedgerMessage(this@AutoDraftActivity.getText(R.string.auto_no_type),
                    "草稿已保留。请检查账本、分类和账户是否可用。未选择分类和账户时，可在自动记账设置中指定默认值。",
                    this@AutoDraftActivity.getText(R.string.auto_type_setting)) {
                    AutoSettingActivity.start(this@AutoDraftActivity)
                }
            }
        }
    }

    private fun deleteDraft(draft: AutoDraftEntity) {
        showLedgerMessage(getText(R.string.action_delete), getText(R.string.auto_draft_delete)) {
            lifecycleScope.launch {
                AppDatabase.get(this@AutoDraftActivity).autoDao().deleteDraft(draft.id)
                load()
            }
        }
    }

    private fun markAllRead() {
        lifecycleScope.launch {
            AppDatabase.get(this@AutoDraftActivity).autoDao().markAllDraftsRead()
            load()
        }
    }

    private fun clearAll() {
        if (adapter.itemCount == 0) {
            AutoStarter.toast(this, getString(R.string.auto_draft_list_empty))
            return
        }
        showLedgerMessage(getText(R.string.sms_delete_all), getText(R.string.auto_draft_delete_all_msg)) {
            lifecycleScope.launch {
                AppDatabase.get(this@AutoDraftActivity).autoDao().clearDrafts()
                load()
            }
        }
    }

    private data class DraftRow(
        val entity: AutoDraftEntity,
        val appName: String,
        val iconRes: Int,
        val title: String,
        val read: Boolean
    )

    private class DraftAdapter(
        private val onClick: (DraftRow) -> Unit,
        private val onLongClick: (DraftRow) -> Unit
    ) : RecyclerView.Adapter<DraftAdapter.Holder>() {

        private val items = mutableListOf<DraftRow>()

        fun submit(rows: List<DraftRow>) {
            items.clear()
            items.addAll(rows)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(AutoDraftItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = items[position]
            holder.bind(row, onClick, onLongClick)
        }

        class Holder(private val binding: AutoDraftItemBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(
                row: DraftRow,
                onClick: (DraftRow) -> Unit,
                onLongClick: (DraftRow) -> Unit
            ) {
                binding.root.alpha = if (row.read) 0.5f else 1.0f
                binding.tvMask.visibility = if (row.read) View.GONE else View.VISIBLE
                binding.tvName.text = row.appName
                binding.imgLogo.setImageResource(row.iconRes)
                binding.tvTime.text = row.title
                binding.root.setOnClickListener { onClick(row) }
                binding.root.setOnLongClickListener {
                    onLongClick(row)
                    true
                }
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, AutoDraftActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
