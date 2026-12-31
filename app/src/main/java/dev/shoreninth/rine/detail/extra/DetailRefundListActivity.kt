package dev.shoreninth.rine.detail.extra

import android.app.Activity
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
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailRefundItemBinding
import dev.shoreninth.rine.databinding.DetailRefundListActivityBinding
import dev.shoreninth.rine.detail.DetailFormat
import kotlinx.coroutines.launch

/**
 * 退款记录列表（原版 detail/DetailRefundListActivity，Manifest label=detail_refund_list「退款记录」）。
 *
 * 布局：res/layout/detail_refund_list_activity.xml（RecyclerView + FAB），条目 detail_refund_item.xml。
 *
 * - 标题副标题：无退款 / 已退款 X / 已全额退款 X；
 * - FAB 新增退款，点条目编辑，长按删除；
 * - [saveDb] = true 时每次变更立即写库（主明细 refundAmount + 退款子明细）并重算余额；
 * - 返回时把最新的退款列表回传给调用方（[EXTRA_RESULT]）。
 */
class DetailRefundListActivity : XxActivity() {

    private lateinit var binding: DetailRefundListActivityBinding
    private lateinit var db: AppDatabase
    private lateinit var adapter: RefundAdapter

    private var rates: CurrencySnapshot = CurrencySnapshot(0, emptyMap(), emptyMap(), emptyMap(), emptyMap())
    private var type: Int = DetailEntity.TYPE_SPEEDING
    private var saveDb: Boolean = false
    private var detailId: Long = -1L
    private var accountId: Long = 0L
    private var currency: Int = 0
    private var maxAmount: Double = 0.0
    private var params: RefundParams? = null

    private val records = ArrayList<RefundRecord>()
    private var editPosition: Int = -1

    private val income: Boolean get() = type == DetailEntity.TYPE_INCOME

    private val sum: Double get() = ExtraRounding.round(records.sumOf { it.amount })

    override fun initContentView() {
        binding = DetailRefundListActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        db = AppDatabase.get(this)
        setActionBarTitle(getString(R.string.detail_refund_list))

        type = intent.getIntExtra(EXTRA_TYPE, DetailEntity.TYPE_SPEEDING)
        saveDb = intent.getBooleanExtra(EXTRA_SAVE_DB, false)
        detailId = intent.getLongExtra(EXTRA_DETAIL_ID, -1L)
        accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, 0L)
        currency = intent.getIntExtra(EXTRA_CURRENCY, 0)
        maxAmount = intent.getDoubleExtra(EXTRA_MAX, 0.0)
        params = RefundParamsCodec.read(intent)
        records.clear()
        records.addAll(RefundCodec.listFromJson(intent.getStringExtra(EXTRA_RECORDS)))

        adapter = RefundAdapter(
            onItemClick = { position -> openEditor(position) },
            onItemLongClick = { position -> confirmRemove(position) }
        )
        binding.rvList.layoutManager = LinearLayoutManager(this)
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        binding.rvList.adapter = adapter
        binding.fab.setOnClickListener { addRecord() }

        lifecycleScope.launch { loadData() }
    }

    override fun getAppBarLiftTargetView(view: View?): View? =
        if (::binding.isInitialized) binding.rvList else view

    override fun onBackPressedCompat(): Boolean {
        val data = Intent()
        data.putExtra(EXTRA_RESULT, RefundCodec.listToJson(records))
        setResult(Activity.RESULT_OK, data)
        return false
    }

    // ---------------- 数据 ----------------

    private suspend fun loadData() {
        val bookId = ExtraDb.bookId(this, db)
        val bookCurrency = ExtraDb.bookCurrency(db, bookId)
        rates = CurrencySnapshot.load(db, bookCurrency)
        if (saveDb && detailId > 0L) {
            val main = db.detailDao().findById(detailId)
            if (main != null) {
                currency = main.currency
                accountId = main.accountId
                maxAmount = ExtraDetail.currencyAmount(main)
                if (records.isEmpty()) records.addAll(RefundStore.records(db, main))
            }
        }
        if (records.isEmpty()) {
            refreshViews()
            return
        }
        val accounts = db.accountDao().all().associate { it.id to it.name }
        records.forEach { it.accountName = accounts[it.accountId] }
        refreshViews()
    }

    private fun refreshViews() {
        adapter.submit(records, income, currency, rates)
        updateSubtitle()
    }

    private fun updateSubtitle() {
        val value = sum
        val subtitle = when {
            value <= 0.0 -> getString(R.string.detail_refund_amount_none)
            value < maxAmount - 0.005 -> getString(
                R.string.detail_refund_amount, amountText(value)
            )
            else -> getString(R.string.detail_refund_amount_all, amountText(value))
        }
        setActionBarSubtitle(subtitle)
    }

    private fun amountText(value: Double): String =
        AmountUtils.withCurrency(ExtraRounding.plain(value), rates.code(currency))

    // ---------------- 操作 ----------------

    private fun addRecord() {
        val remaining = ExtraRounding.round(maxAmount - sum)
        val record = RefundRecord(
            amount = if (remaining > 0.0) remaining else 0.0,
            currency = currency,
            time = System.currentTimeMillis(),
            accountId = accountId
        )
        startActivityForResult(
            DetailRefundActivity.create(this, type, record, false, false, -1L, params),
            REQUEST_ADD
        )
    }

    private fun openEditor(position: Int) {
        val record = records.getOrNull(position) ?: return
        editPosition = position
        startActivityForResult(
            DetailRefundActivity.create(this, type, record.copy(), true, false, -1L, params),
            REQUEST_EDIT
        )
    }

    private fun confirmRemove(position: Int) {
        if (position < 0 || position >= records.size) return
        ExtraUi.confirm(
            this,
            getString(R.string.action_delete),
            getString(R.string.detail_refund_delete)
        ) {
            records.removeAt(position)
            persist { refreshViews() }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data == null) return
        val record = RefundCodec.recordFromJson(data.getStringExtra(DetailRefundActivity.EXTRA_RESULT))
        when (requestCode) {
            REQUEST_ADD -> {
                if (record == null || record.amount <= 0.0) return
                records.add(record)
                persist { refreshViews() }
            }
            REQUEST_EDIT -> {
                val position = editPosition
                editPosition = -1
                if (position < 0 || position >= records.size) return
                if (record == null || record.amount <= 0.0) {
                    records.removeAt(position)
                } else {
                    records[position] = record
                }
                persist { refreshViews() }
            }
        }
    }

    /** 变更后写库（saveDb 时）并刷新。 */
    private fun persist(onDone: () -> Unit) {
        if (!saveDb || detailId <= 0L) {
            onDone()
            return
        }
        lifecycleScope.launch {
            val main = db.detailDao().findById(detailId)
            if (main != null) {
                val touched = RefundStore.apply(db, main, records, rates)
                ExtraDb.recompute(db, touched)
            }
            onDone()
        }
    }

    // ---------------- 适配器 ----------------

    private class RefundAdapter(
        private val onItemClick: (Int) -> Unit,
        private val onItemLongClick: (Int) -> Unit
    ) : RecyclerView.Adapter<RefundAdapter.Holder>() {

        private val items = ArrayList<RefundRecord>()
        private var income: Boolean = false
        private var currency: Int = 0
        private var rates: CurrencySnapshot =
            CurrencySnapshot(0, emptyMap(), emptyMap(), emptyMap(), emptyMap())

        fun submit(list: List<RefundRecord>, income: Boolean, currency: Int, rates: CurrencySnapshot) {
            items.clear()
            items.addAll(list)
            this.income = income
            this.currency = currency
            this.rates = rates
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(DetailRefundItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            val context = holder.binding.root.context
            val color = DetailFormat.amountColor(
                context,
                if (income) DetailEntity.TYPE_INCOME else DetailEntity.TYPE_SPEEDING,
                DetailEntity.BX_NONE,
                false
            )
            holder.binding.tvAmount.setTextColor(color)
            val prefix = if (income) "-" else "+"
            holder.binding.tvAmount.text =
                prefix + AmountUtils.withCurrency(ExtraRounding.plain(item.amount), code(item.currency))
            holder.binding.tvAmountSub.text = item.accountName.orEmpty()
            holder.binding.tvDate.text = buildDateText(item)
            if (item.diff > 0.0) {
                holder.binding.tvAmount2.visibility = View.VISIBLE
                holder.binding.tvAmount2.setTextColor(color)
                holder.binding.tvAmount2.text = context.getString(
                    R.string.detail_refund_amount2,
                    AmountUtils.withCurrency(ExtraRounding.plain(item.diff), code(item.currency))
                )
            } else {
                holder.binding.tvAmount2.visibility = View.GONE
            }
            holder.binding.root.setOnClickListener { onItemClick(position) }
            holder.binding.root.setOnLongClickListener {
                onItemLongClick(position)
                true
            }
        }

        private fun code(currency: Int): String = rates.code(currency)

        private fun buildDateText(item: RefundRecord): String {
            val builder = StringBuilder()
            builder.append(ExtraUi.dateText(item.time)).append(" ").append(ExtraUi.clockText(item.time))
            val remark = item.remark?.trim().orEmpty()
            if (remark.isNotEmpty() && !remark.endsWith("-退款")) {
                builder.append("  ").append(remark)
            }
            return builder.toString()
        }

        class Holder(val binding: DetailRefundItemBinding) : RecyclerView.ViewHolder(binding.root)
    }

    companion object {

        private const val REQUEST_ADD = 0
        private const val REQUEST_EDIT = 1

        private const val EXTRA_TYPE = "init5"
        private const val EXTRA_RECORDS = "init"
        private const val EXTRA_MAX = "init2"
        private const val EXTRA_ACCOUNT_ID = "init3"
        private const val EXTRA_CURRENCY = "init4"
        private const val EXTRA_SAVE_DB = "init6"
        private const val EXTRA_DETAIL_ID = "init7"

        /** 返回：最新退款记录列表 JSON。 */
        const val EXTRA_RESULT = "result"

        /** 与原版 DetailRefundListActivity.create 参数一一对应。 */
        fun create(
            context: Context,
            type: Int,
            records: List<RefundRecord>,
            maxAmount: Double,
            accountId: Long,
            currency: Int,
            saveDb: Boolean,
            detailId: Long,
            params: RefundParams? = null
        ): Intent {
            val intent = Intent(context, DetailRefundListActivity::class.java)
            intent.putExtra(EXTRA_TYPE, type)
            intent.putExtra(EXTRA_RECORDS, RefundCodec.listToJson(records))
            intent.putExtra(EXTRA_MAX, maxAmount)
            intent.putExtra(EXTRA_ACCOUNT_ID, accountId)
            intent.putExtra(EXTRA_CURRENCY, currency)
            intent.putExtra(EXTRA_SAVE_DB, saveDb)
            intent.putExtra(EXTRA_DETAIL_ID, detailId)
            RefundParamsCodec.write(intent, params)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        /** 便捷入口：直接按明细打开（自动读取已退款记录与上限）。 */
        fun start(context: Context, detail: DetailEntity) {
            context.startActivity(
                create(
                    context,
                    detail.detailType,
                    emptyList(),
                    if (detail.currencyAmount != 0.0) detail.currencyAmount else detail.amount,
                    detail.accountId,
                    detail.currency,
                    true,
                    detail.id
                )
            )
        }
    }
}
