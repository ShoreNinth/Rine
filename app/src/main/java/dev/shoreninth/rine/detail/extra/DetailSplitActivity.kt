package dev.shoreninth.rine.detail.extra

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.core.util.InsetsUtils
import dev.shoreninth.rine.core.util.UiUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.databinding.DetailSplitActivityBinding
import dev.shoreninth.rine.databinding.DetailSplitListItemBinding
import dev.shoreninth.rine.detail.DetailFormat
import kotlinx.coroutines.launch

/**
 * 拆分明细（原版 detail/DetailSplitActivity，Manifest label=detail_split「拆分」）。
 *
 * 布局：res/layout/detail_split_activity.xml（列表 + 底部取消/保存），条目 detail_split_list_item.xml。
 *
 * 把一笔明细按金额拆成多笔（每笔可改类别 / 账户 / 金额 / 备注），保存时：
 * 1. 要求至少 2 笔（detail_split_error_num）；
 * 2. 合计与原金额不一致时二次确认（detail_split_error_amount）；
 * 3. 每笔 clone 原明细后写库，原明细逻辑删除，并用 DetailLinkEntity（名称「交易拆分」）串联；
 * 4. 重算涉及账户的余额。
 */
class DetailSplitActivity : XxActivity() {

    private lateinit var binding: DetailSplitActivityBinding
    private lateinit var db: AppDatabase
    private lateinit var adapter: SplitAdapter

    private var rates: CurrencySnapshot = CurrencySnapshot(0, emptyMap(), emptyMap(), emptyMap(), emptyMap())
    private var detail: DetailEntity? = null
    private var accounts: List<AccountEntity> = emptyList()
    private var subCategories: List<SubCategoryEntity> = emptyList()
    private var categories: Map<Long, String> = emptyMap()

    /** 原金额（明细币种）。 */
    private var oldAmount: Double = 0.0
    private var loaded: Boolean = false

    private val splits = ArrayList<SplitItem>()

    override fun initContentView() {
        binding = DetailSplitActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        db = AppDatabase.get(this)
        setActionBarTitle(getString(R.string.detail_split))
        InsetsUtils.setNavigationBarPadding(binding.bottomBar)

        adapter = SplitAdapter(
            onRemove = { position -> removeSplit(position) },
            onPickType = { position -> pickType(position) },
            onPickAccount = { position -> pickAccount(position) },
            onPickAmount = { position -> pickAmount(position) },
            onPickRemark = { position -> pickRemark(position) },
            onAdd = {
                if (loaded) {
                    splits.add(createSplit())
                    refresh()
                }
            }
        )
        binding.rvList.layoutManager = LinearLayoutManager(this)
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        (binding.rvList.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)
            ?.supportsChangeAnimations = false
        binding.rvList.adapter = adapter
        binding.btnCancel.setOnClickListener { finish() }
        binding.btnSave.setOnClickListener { save() }

        lifecycleScope.launch { loadData() }
    }

    override fun getAppBarLiftTargetView(view: View?): View? =
        if (::binding.isInitialized) binding.rvList else view

    // ---------------- 数据 ----------------

    private suspend fun loadData() {
        val bookId = ExtraDb.bookId(this, db)
        rates = CurrencySnapshot.load(db, ExtraDb.bookCurrency(db, bookId))
        accounts = ExtraDb.accounts(db)
        categories = ExtraDb.categories(db).associate { it.id to it.name }
        val id = intent.getLongExtra(EXTRA_DETAIL_ID, 0L)
        val entity = if (id > 0L) db.detailDao().findById(id) else null
        if (entity == null) {
            ExtraUi.toast(this, R.string.cycle_error)
            finish()
            return
        }
        detail = entity
        subCategories = ExtraDb.subCategories(db).filter { it.detailType == entity.detailType }
        oldAmount = ExtraRounding.round(
            ExtraDetail.baseAmount(entity, rates.bookCurrency) -
                ExtraDetail.baseRefund(entity, rates.bookCurrency)
        )
        splits.clear()
        splits.add(createSplit())
        loaded = true
        refresh()
    }

    /** 新建一条拆分明细（默认沿用原明细的类别/账户/备注，金额为剩余可拆）。 */
    private fun createSplit(): SplitItem {
        val source = detail
        val remaining = ExtraRounding.round(oldAmount - sumAmount())
        val account = accounts.firstOrNull { it.id == source?.accountId }
        return SplitItem(
            categoryId = source?.typeId ?: 0L,
            itemTypeId = source?.itemTypeId ?: 0L,
            typeName = source?.typeName,
            itemTypeName = source?.itemTypeName,
            icon = subCategories.firstOrNull { it.id == source?.itemTypeId }?.icon,
            accountId = account?.id ?: 0L,
            accountName = account?.name,
            amount = if (remaining > 0.0) remaining else 0.0,
            remark = source?.remark
        )
    }

    private fun sumAmount(): Double = ExtraRounding.round(splits.sumOf { it.amount })

    private fun refresh() {
        adapter.submit(splits, detail?.detailType ?: DetailEntity.TYPE_SPEEDING, accounts)
        setActionBarSubtitle(getString(R.string.detail_split_info, amountText(oldAmount), splits.size))
    }

    private fun amountText(value: Double): String =
        dev.shoreninth.rine.core.util.AmountUtils.withCurrency(
            ExtraRounding.plain(value), rates.code(detail?.currency ?: 0)
        )

    // ---------------- 条目编辑 ----------------

    private fun removeSplit(position: Int) {
        if (position < 0 || position >= splits.size) return
        splits.removeAt(position)
        refresh()
    }

    private fun pickType(position: Int) {
        val item = splits.getOrNull(position) ?: return
        if (subCategories.isEmpty()) {
            ExtraUi.toast(this, R.string.cycle_tip_no_detail)
            return
        }
        val labels = subCategories.map { sub ->
            val parent = categories[sub.categoryId].orEmpty()
            (if (parent.isEmpty()) sub.name else parent + "/" + sub.name) as CharSequence
        }
        val checked = subCategories.indexOfFirst { it.id == item.itemTypeId }
        ExtraUi.singleChoice(
            this, getString(R.string.budget_create_type), labels, checked
        ) { which ->
            val sub = subCategories[which]
            item.itemTypeId = sub.id
            item.categoryId = sub.categoryId
            item.itemTypeName = sub.name
            item.typeName = categories[sub.categoryId]
            item.icon = sub.icon
            refresh()
        }
    }

    private fun pickAccount(position: Int) {
        val item = splits.getOrNull(position) ?: return
        ExtraUi.pickAccount(
            this, accounts, item.accountId, getString(R.string.menu_account)
        ) { account ->
            item.accountId = account.id
            item.accountName = account.name
            refresh()
        }
    }

    private fun pickAmount(position: Int) {
        val item = splits.getOrNull(position) ?: return
        ExtraUi.inputAmount(
            this, getString(R.string.budget_create_amount), item.amount, allowZero = true
        ) { value ->
            item.amount = value
            refresh()
        }
    }

    private fun pickRemark(position: Int) {
        val item = splits.getOrNull(position) ?: return
        ExtraUi.inputText(this, getString(R.string.new_detail_remark), item.remark) { value ->
            item.remark = value
            refresh()
        }
    }

    // ---------------- 保存 ----------------

    private fun save() {
        if (!loaded) return
        if (splits.size < 2) {
            ExtraUi.toast(this, R.string.detail_split_error_num)
            return
        }
        if (splits.any { it.accountId <= 0L }) {
            ExtraUi.toast(this, R.string.new_detail_tip_account_error)
            return
        }
        val total = sumAmount()
        if (kotlin.math.abs(total - oldAmount) > 0.005) {
            ExtraUi.confirm(
                this,
                getString(R.string.tip),
                getString(
                    R.string.detail_split_error_amount, amountText(total), amountText(oldAmount)
                )
            ) { doSave() }
            return
        }
        doSave()
    }

    private fun doSave() {
        val source = detail ?: return
        lifecycleScope.launch {
            try {
                val linkId = ensureLink(source)
                val touched = LinkedHashSet<Long>()
                touched.add(source.accountId)
                val repository = LedgerRepository(db)
                splits.forEachIndexed { index, item ->
                    val target = ExtraDetail.clone(source)
                    target.id = 0L
                    target.time = source.time
                    target.accountId = item.accountId
                    target.typeId = item.categoryId
                    target.itemTypeId = item.itemTypeId
                    target.typeName = item.typeName
                    target.itemTypeName = item.itemTypeName
                    target.linkId = linkId
                    target.remark = item.remark
                    target.from = source.from
                    target.refundAmount = 0.0
                    target.refundCurrencyAmount = 0.0
                    target.refundList = null
                    target.refundAccountId = 0L
                    target.isDelete = false
                    target.lastUpdateTime = System.currentTimeMillis()
                    if (index > 0) target.preferentialAmount = 0.0
                    ExtraDetail.setCurrencyAmount(target, item.amount, source.currency, rates)
                    val account = accounts.firstOrNull { it.id == item.accountId }
                    if (account != null) {
                        ExtraDetail.applyAccountAmount(target, account.currency, rates)
                    } else {
                        target.accountAmount = target.amount
                    }
                    ExtraDb.fillNames(db, target)
                    repository.save(target)
                    touched.add(item.accountId)
                }
                repository.delete(source.id)
                ExtraDb.recompute(db, touched)
                finish()
            } catch (e: Exception) {
                ExtraUi.toast(this@DetailSplitActivity, e.message)
            }
        }
    }

    /** 复用已有「交易拆分」关联组，否则新建。 */
    private suspend fun ensureLink(source: DetailEntity): Long {
        val existing = if (source.linkId > 0L) db.detailLinkDao().find(source.linkId) else null
        if (existing != null) return existing.id
        val id = db.detailLinkDao().insert(DetailLinkEntity(name = LINK_SPLIT))
        return id
    }

    // ---------------- 模型 ----------------

    private data class SplitItem(
        var categoryId: Long = 0L,
        var itemTypeId: Long = 0L,
        var typeName: String? = null,
        var itemTypeName: String? = null,
        var icon: String? = null,
        var accountId: Long = 0L,
        var accountName: String? = null,
        var amount: Double = 0.0,
        var remark: String? = null
    )

    private class SplitAdapter(
        private val onRemove: (Int) -> Unit,
        private val onPickType: (Int) -> Unit,
        private val onPickAccount: (Int) -> Unit,
        private val onPickAmount: (Int) -> Unit,
        private val onPickRemark: (Int) -> Unit,
        private val onAdd: () -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private val items = ArrayList<SplitItem>()
        private var detailType: Int = DetailEntity.TYPE_SPEEDING
        private var accounts: Map<Long, AccountEntity> = emptyMap()

        fun submit(list: List<SplitItem>, detailType: Int, accounts: List<AccountEntity>) {
            items.clear()
            items.addAll(list)
            this.detailType = detailType
            this.accounts = accounts.associateBy { it.id }
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size + 1

        override fun getItemViewType(position: Int): Int =
            if (position == items.size) TYPE_FOOTER else TYPE_ITEM

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            if (viewType == TYPE_FOOTER) {
                // 「添加拆分明细」底部按钮（原版 detail_splti_list_foot 布局，这里用代码构造避免新增布局）
                val button = MaterialButton(parent.context).apply {
                    setText(R.string.detail_split_add)
                    gravity = Gravity.CENTER
                    val margin = UiUtils.dp(context, 16f)
                    val params = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    params.setMargins(margin, margin, margin, margin)
                    layoutParams = params
                    setOnClickListener { onAdd() }
                }
                return FootHolder(button)
            }
            return Holder(
                DetailSplitListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            )
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder !is Holder) return
            val item = items.getOrNull(position) ?: return
            val binding = holder.binding
            val context = binding.root.context
            binding.tvTypeName.text = item.itemTypeName
                ?: context.getString(R.string.new_detail_no_type)
            binding.imgIcon.setImageResource(CategoryIcon.ofSubItem(item.icon ?: item.itemTypeName))
            binding.tvAccount.text = item.accountName
                ?: context.getString(R.string.new_detail_tip_account_error)
            AccountIconBinder.bind(binding.imgAccount, accounts[item.accountId])
            binding.tvAmount.text = ExtraRounding.plain(item.amount)
            binding.tvAmount.setTextColor(DetailFormat.amountColor(context, detailType, 0, false))
            binding.tvRemark.text = item.remark.orEmpty()
            binding.layoutRemove.setOnClickListener { onRemove(holder.bindingAdapterPosition) }
            binding.layoutType.setOnClickListener { onPickType(holder.bindingAdapterPosition) }
            binding.layoutAccount.setOnClickListener { onPickAccount(holder.bindingAdapterPosition) }
            binding.layoutAmount.setOnClickListener { onPickAmount(holder.bindingAdapterPosition) }
            binding.tvRemark.setOnClickListener { onPickRemark(holder.bindingAdapterPosition) }
        }

        class Holder(val binding: DetailSplitListItemBinding) : RecyclerView.ViewHolder(binding.root)

        class FootHolder(view: View) : RecyclerView.ViewHolder(view)

        companion object {
            private const val TYPE_ITEM = 0
            private const val TYPE_FOOTER = 1
        }
    }

    companion object {

        private const val EXTRA_DETAIL_ID = "init"
        private const val LINK_SPLIT = "交易拆分"

        /** 原版 DetailSplitActivity.start(context, detailId)。 */
        fun start(context: Context, detailId: Long) {
            val intent = Intent(context, DetailSplitActivity::class.java)
            intent.putExtra(EXTRA_DETAIL_ID, detailId)
            if (context !is android.app.Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}