package dev.shoreninth.rine.sms

import dev.shoreninth.rine.ui.showLedgerMessage
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.AutoPipeline
import dev.shoreninth.rine.auto.AutoSettingActivity
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.auto.parser.ParserModel
import dev.shoreninth.rine.budget.SimpleDialogs
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.databinding.SmsActivityBinding
import dev.shoreninth.rine.databinding.SmsListItemBinding
import dev.shoreninth.rine.widget.CommonLinearLayoutManager
import kotlinx.coroutines.launch

/**
 * 短信列表（原版 setting/auto/SmsActivity + sms_activity.xml / sms_list_item.xml）。
 *
 * 与原版一致：顶部「待处理 N 条」+「全部标记为已处理」，列表显示银行短信，点击解析入账，
 * 长按删除单条，右上角菜单「清空」，右下角 FAB「添加短信」可粘贴内容手动解析。
 *
 * 解析成功后与原版一致：弹「自动记账」确认面板（[SmsAuto.showPanel] → AutoConfirmHost），
 * 保存才落库；关掉确认面板时退回本地确认弹窗 + 自动记账的入账/草稿策略。
 * 识别失败弹窗：「立即上传」将失败短信复制到剪贴板，引导通过「帮助与反馈」发送给开发者
 * （不接入原版第三方统计 SDK 上报短信内容）；「去应用商店」打开应用商店详情页（同原版 utils.a.d）。
 */
class SmsActivity : XxActivity() {

    private lateinit var binding: SmsActivityBinding
    private lateinit var adapter: SmsAdapter
    private var lastFailedSms: String = ""

    override fun initContentView() {
        binding = SmsActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun getAppBarLiftTargetView(view: View?): View? = binding.rvList

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.sms_list_title)

        adapter = SmsAdapter(
            onClick = { record -> onItemClick(record) },
            onLongClick = { record -> confirmDelete(record) }
        )
        binding.rvList.layoutManager = CommonLinearLayoutManager(this)
        binding.rvList.adapter = adapter
        binding.rvList.setEmptyView(binding.emptyView)
        binding.rvList.itemAnimator = null

        binding.btnReadAll.setOnClickListener { markAllRead() }
        binding.fab.setOnClickListener { showAddDialog() }
        // 通知点进来（原版 SmsDialogReceiver 带 "init" extra）：直接打开该条短信的确认面板
        val smsId = intent.getLongExtra(EXTRA_SMS_ID, 0L)
        if (smsId > 0L && savedInstanceState == null) openSmsById(smsId)
    }

    /** 按 id 找到短信并弹面板；找不到就什么都不做（列表本身照常显示）。 */
    private fun openSmsById(smsId: Long) {
        lifecycleScope.launch {
            val rows = try {
                SmsStore.list(this@SmsActivity)
            } catch (e: Exception) {
                emptyList()
            }
            val record = rows.firstOrNull { it.id == smsId } ?: return@launch
            onItemClick(record)
        }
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
            confirmClearAll()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    // ---- 列表 ----

    private fun load() {
        lifecycleScope.launch {
            val rows = try {
                SmsStore.list(this@SmsActivity)
            } catch (e: Exception) {
                emptyList()
            }
            adapter.submit(rows)
            binding.layoutTop.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
            val unread = rows.count { !it.read }
            binding.tvNum.text = unread.toString()
            binding.btnReadAll.visibility = if (unread > 0) View.VISIBLE else View.GONE
        }
    }

    private fun markAllRead() {
        lifecycleScope.launch {
            SmsStore.markAllRead(this@SmsActivity)
            load()
        }
    }

    // ---- 点击：解析入账 ----

    private fun onItemClick(record: SmsRecord) {
        lifecycleScope.launch {
            if (!record.read) {
                SmsStore.markRead(this@SmsActivity, record.id)
                load()
            }
            val model = SmsStore.parse(record)
            if (model == null || !model.isValid()) {
                lastFailedSms = record.content
                showParseFailureDialog()
                return@launch
            }
            presentParsed(record, model)
        }
    }

    /**
     * 解析成功后：原版行为是弹确认面板（命中重复账单时进入「该账单已添加」模式），
     * 关掉确认面板时用本地确认弹窗兜底。
     */
    private suspend fun presentParsed(record: SmsRecord, model: ParserModel) {
        val settings = AutoSettings.get(this)
        val duplicateId = runCatching { AutoPipeline.findDuplicateId(this, model) }.getOrDefault(0L)
        if (duplicateId > 0L) {
            // 原版 j0.java：showRepeat 开 → 面板「已添加」；关 → 只提示
            if (!settings.showRepeat) {
                toast(getString(R.string.auto_tip_already_add))
                return
            }
            SmsAuto.showPanel(this, model, duplicateId)
            return
        }
        if (settings.confirmPanel) {
            SmsAuto.showPanel(this, model)
        } else {
            showEntryDialog(record, model)
        }
    }

    /** 关闭确认面板时的本地确认弹窗。 */
    private fun showEntryDialog(record: SmsRecord, model: ParserModel) {
        val typeName = when (model.entity.detailType) {
            DETAIL_TYPE_INCOME -> getString(R.string.income)
            DETAIL_TYPE_TRANSFER -> getString(R.string.transfer)
            else -> getString(R.string.speeding)
        }
        val message = buildString {
            append(typeName)
            append("  ¥")
            append(AmountUtils.plain(model.entity.amount))
            model.channel?.takeIf { it.isNotEmpty() }?.let { append("\n").append(it) }
            model.shop?.takeIf { it.isNotEmpty() && it != model.channel }?.let { append("\n").append(it) }
            append("\n\n")
            append(record.content)
        }
        showLedgerMessage(getText(R.string.sms_confirm), message,
            getText(R.string.sms_confirm)) { submit(model) }
    }

    private fun submit(model: ParserModel) {
        lifecycleScope.launch {
            when (SmsAuto.submit(this@SmsActivity, model)) {
                SmsAuto.RESULT_SAVED -> toast("已记账")
                SmsAuto.RESULT_DRAFT -> toast(getString(R.string.auto_draft_save_success))
                SmsAuto.RESULT_DUPLICATE -> toast(getString(R.string.auto_tip_already_add))
                SmsAuto.RESULT_PANEL -> Unit
                else -> showMissingSettingDialog()
            }
        }
    }

    /** 入账失败：缺默认类别/默认账户（原版草稿箱的同类提示）。 */
    private fun showMissingSettingDialog() {
        showLedgerMessage(getText(R.string.auto_no_type), "该短信缺少类别或账户，请先在自动记账设置里指定默认类别与默认账户，然后重试。",
            getText(R.string.auto_type_setting)) {
            AutoSettingActivity.start(this@SmsActivity)
        }
    }

    private fun showParseFailureDialog() {
        showLedgerMessage(getText(R.string.sms_fail_title), getText(R.string.sms_fail_msg),
            getText(R.string.sms_fail_btn),
            other = getText(R.string.sms_fail_btn_update), onOther = {
                // 原版 utils.a.d(context, true)：打开应用商店详情页，失败提示 setting_no_market
                try {
                    startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            android.net.Uri.parse("market://details?id=$packageName")
                        )
                    )
                } catch (e: Exception) {
                    toast(getString(R.string.setting_no_market))
                }
            }) {
            // 原版通过第三方统计 SDK 上报表单事件；重写版不收集上传短信样本，
            // 改为复制失败短信内容，用户可在「帮助与反馈」中直接发送给开发者。
            try {
                val clipboard = getSystemService(android.content.ClipboardManager::class.java)
                clipboard?.setPrimaryClip(
                    android.content.ClipData.newPlainText(
                        getString(R.string.sms_fail_title),
                        lastFailedSms
                    )
                )
                toast(getString(R.string.sms_fail_upload_copied))
            } catch (e: Exception) {
                toast(getString(R.string.sms_fail_upload_copy_failed))
            }
        }
    }

    // ---- 添加 / 删除 / 清空 ----

    /** 原版 SmsActivity.showAddDialog：粘贴短信内容后立即解析。 */
    private fun showAddDialog() {
        SimpleDialogs.inputText(
            this,
            R.string.sms_add_title,
            "",
            R.string.sms_add_msg
        ) { text ->
            if (text.isBlank()) {
                toast(getString(R.string.sms_add_msg))
                return@inputText
            }
            lifecycleScope.launch {
                val record = SmsStore.add(
                    this@SmsActivity,
                    text,
                    System.currentTimeMillis(),
                    applyFilter = false
                )
                load()
                if (record == null) return@launch
                val model = SmsStore.parse(record)
                if (model == null || !model.isValid()) {
                    lastFailedSms = record.content
                    showParseFailureDialog()
                } else {
                    presentParsed(record, model)
                }
            }
        }
    }

    private fun confirmDelete(record: SmsRecord) {
        showLedgerMessage(getText(R.string.action_delete), getText(R.string.sms_delete)) {
            lifecycleScope.launch {
                SmsStore.delete(this@SmsActivity, record.id)
                load()
            }
        }
    }

    private fun confirmClearAll() {
        if (adapter.itemCount == 0) {
            toast(getString(R.string.sms_list_empty))
            return
        }
        showLedgerMessage(getText(R.string.sms_delete_all), getText(R.string.sms_delete_all_msg)) {
            lifecycleScope.launch {
                SmsStore.clear(this@SmsActivity)
                load()
            }
        }
    }

    private fun toast(message: CharSequence?) {
        if (message.isNullOrEmpty()) return
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    // ---- 适配器 ----

    private class SmsAdapter(
        private val onClick: (SmsRecord) -> Unit,
        private val onLongClick: (SmsRecord) -> Unit
    ) : RecyclerView.Adapter<SmsAdapter.Holder>() {

        private val items = mutableListOf<SmsRecord>()

        fun submit(rows: List<SmsRecord>) {
            items.clear()
            items.addAll(rows)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(SmsListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.bind(items[position], onClick, onLongClick)
        }

        class Holder(private val binding: SmsListItemBinding) :
            RecyclerView.ViewHolder(binding.root) {

            fun bind(
                record: SmsRecord,
                onClick: (SmsRecord) -> Unit,
                onLongClick: (SmsRecord) -> Unit
            ) {
                binding.root.alpha = if (record.read) 0.5f else 1.0f
                binding.tvDetail.text = buildSmsText(binding.root.context, record)
                binding.root.setOnClickListener { onClick(record) }
                binding.root.setOnLongClickListener {
                    onLongClick(record)
                    true
                }
            }
        }

    }

    companion object {

        private const val DETAIL_TYPE_INCOME = 1

        private const val DETAIL_TYPE_TRANSFER = 2

        /** 通知点进来时携带的短信 id（原版 SmsDialogReceiver 的 "init" extra）。 */
        const val EXTRA_SMS_ID = "init"

        /** 短信列表入口（自动记账页「已接收的短信」、快捷入口「短信」）。 */
        fun start(context: Context, smsId: Long = 0L) {
            val intent = Intent(context, SmsActivity::class.java)
            if (smsId > 0L) intent.putExtra(EXTRA_SMS_ID, smsId)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}

/** 正文 + 一行灰色小字（时间 · 解析结果），原版只显示正文。 */
private fun buildSmsText(context: Context, record: SmsRecord): CharSequence {
    val builder = SpannableStringBuilder(record.content)
    val meta = buildSmsMeta(context, record)
    if (meta.isEmpty()) return builder
    val start = builder.length
    builder.append('\n').append(meta)
    builder.setSpan(
        RelativeSizeSpan(0.78f),
        start,
        builder.length,
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    val color = MaterialColors.getColor(
        context,
        com.google.android.material.R.attr.colorOnSurfaceVariant,
        0xFF6B7280.toInt()
    )
    builder.setSpan(
        ForegroundColorSpan(color),
        start,
        builder.length,
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    return builder
}

/** 第二行小字：发送方 + 时间 + 解析结果（未识别时只显示时间）。 */
private fun buildSmsMeta(context: Context, record: SmsRecord): String {
    val time = DateUtils.relativeDay(record.time) + " " + DateUtils.timeOfDay(record.time)
    val address = record.address?.takeIf { it.isNotEmpty() }
    val state = when (record.parseState) {
        SmsStore.PARSE_OK -> {
            val type = when (record.detailType) {
                1 -> context.getString(R.string.income)
                2 -> context.getString(R.string.transfer)
                else -> context.getString(R.string.speeding)
            }
            val channel = record.channel?.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
            type + " ¥" + AmountUtils.plain(record.amount) + channel
        }

        SmsStore.PARSE_FAIL -> "未识别"
        else -> ""
    }
    val head = if (address != null) address + " · " + time else time
    return if (state.isEmpty()) head else "$head · $state"
}
