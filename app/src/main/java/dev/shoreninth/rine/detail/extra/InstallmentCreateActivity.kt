package dev.shoreninth.rine.detail.extra

import dev.shoreninth.rine.ui.confirmWithOption
import dev.shoreninth.rine.ui.ledgerFormActions
import dev.shoreninth.rine.ui.showLedgerActions
import dev.shoreninth.rine.ui.LedgerAction
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.cycle.CycleDetailModel
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.InstallmentCreateActivityBinding
import dev.shoreninth.rine.detail.DetailRowRenderer
import kotlinx.coroutines.launch

/**
 * 消费分期 / 账单分期创建（原版 setting/cycle/InstallmentCreateActivity，
 * Manifest label=cycle_menu_installment「消费分期」）。
 *
 * 布局：res/layout/installment_create_activity.xml（原明细卡片 + 分期设置项 + 删除/保存按钮）。
 *
 * - cycleType=1（消费分期）：把一笔支出转成分期，保存后原明细物理删除，明细由分期任务按月生成；
 * - cycleType=2（账单分期）：指定信用账户与分期金额（金额为负，用于抵扣欠款）；
 * - 期数 / 已执行期数 / 首笔入账日期 / 手续费总额 / 手续费收取方式 / 余数计入方式均可编辑；
 * - 「下一步：预览分期账单」→ [InstallmentDetailActivity]（可逐期改金额），确认后落库。
 *
 * 明细模板：点明细区/顶部打开记一笔页（原版 DetailCreateStarter.createForCycle），
 * 确认后回传 CycleDetailModel 模板（仅支出、隐藏 Tab）。
 * 会员额度校验（s5.a）按产品取舍不实现（无会员、全部免费）。
 */
class InstallmentCreateActivity : XxSettingActivity() {

    private lateinit var binding: InstallmentCreateActivityBinding
    private lateinit var db: AppDatabase
    private val rowRenderer = DetailRowRenderer()

    private var rates: CurrencySnapshot = CurrencySnapshot(0, emptyMap(), emptyMap(), emptyMap(), emptyMap())
    private var accounts: List<AccountEntity> = emptyList()
    private var cycle: CycleEntity = CycleEntity()
    private var template: CycleDetailModel? = null
    private var account: AccountEntity? = null
    private var editMode: Boolean = false
    private var repay: Boolean = false
    private var detailId: Long = -1L
    private var bookId: Long = 0L
    private var customs: List<InstallmentCustom> = emptyList()
    private var repayTypeId: Long = 0L
    private var loaded: Boolean = false
    private var typeNames: Map<Long, String> = emptyMap()
    private var subNames: Map<Long, String> = emptyMap()

    private val handleFeeTypes: Array<String> by lazy {
        resources.getStringArray(R.array.cycle_installment_handle_fee)
    }
    private val recentTypes: Array<String> by lazy {
        resources.getStringArray(R.array.cycle_installment_recent)
    }
    private var saving = false

    override fun initContentView() {
        binding = InstallmentCreateActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        db = AppDatabase.get(this)
        val cycleId = intent.getLongExtra(EXTRA_CYCLE_ID, -1L)
        editMode = cycleId > 0L
        detailId = intent.getLongExtra(EXTRA_DETAIL_ID, -1L)
        repay = intent.getBooleanExtra(EXTRA_REPAY, false)
        setActionBarTitle(
            getString(if (repay) R.string.cycle_menu_installment2 else R.string.cycle_menu_installment)
        )

        ledgerFormActions(if (editMode) "保存分期" else "下一步", if (editMode) ::confirmDelete else null, ::showSaveOptions)
        binding.tvEditTip.visibility = View.GONE

        binding.layoutTop.setOnClickListener { pickDetailAccountOrTime() }
        binding.tvStartTime.setOnClickListener { pickStartTime() }
        binding.tvCount.setOnClickListener { pickCount() }
        binding.tvAddCount.setOnClickListener { pickAddCount() }
        binding.tvHandlingFee.setOnClickListener { pickHandleFee() }
        binding.tvHandlingFeeType.setOnClickListener { pickHandleFeeType() }
        binding.tvRecentType.setOnClickListener { pickRecentType() }
        binding.tvInstallmentAccount.setOnClickListener { pickRepayAccount() }
        binding.tvInstallmentAmount.setOnClickListener { pickRepayAmount() }
        binding.switchIncludeAll.setOnCheckedChangeListener { _, checked ->
            if (!loaded) return@setOnCheckedChangeListener
            cycle.notIncludeSum = !checked
            binding.switchInclude.visibility = if (cycle.notIncludeSum) View.GONE else View.VISIBLE
        }
        binding.switchInclude.setOnCheckedChangeListener { _, checked ->
            if (!loaded) return@setOnCheckedChangeListener
            cycle.handleFeeInLimit = checked
        }
        binding.layoutDetail.root.setOnClickListener { pickDetailAccountOrTime() }

        lifecycleScope.launch { loadData(cycleId) }
    }

    // ---------------- 数据 ----------------

    private suspend fun loadData(cycleId: Long) {
        bookId = ExtraDb.bookId(this, db)
        rates = CurrencySnapshot.load(db, ExtraDb.bookCurrency(db, bookId))
        accounts = ExtraDb.accounts(db)
        repayTypeId = repayItemTypeId()
        rowRenderer.accountNames = accounts.associate { it.id to it.name }
        val subEntities = ExtraDb.subCategories(db)
        rowRenderer.subCategoryIcons = subEntities.associate { it.id to it.icon }
        subNames = subEntities.associate { it.id to it.name }
        typeNames = runCatching { db.categoryDao().all().associate { it.id to it.name } }
            .getOrDefault(emptyMap())

        if (editMode) {
            val entity = db.cycleDao().find(cycleId)
            if (entity == null) {
                ExtraUi.toast(this, R.string.cycle_error)
                finish()
                return
            }
            cycle = entity
            repay = cycle.cycleType == CycleEntity.KIND_BILL_INSTALLMENT
            setActionBarTitle(
                getString(if (repay) R.string.cycle_menu_installment2 else R.string.cycle_menu_installment)
            )
            template = CycleDetailModel.from(cycle.data)
            customs = InstallmentCustomCodec.fromJson(cycle.customList)
            account = accounts.firstOrNull { it.id == template?.accountId }
                ?: accounts.firstOrNull { it.id == cycle.accountId }
        } else {
            cycle = CycleEntity.createDefault()
            cycle.bookId = bookId
            cycle.cycleType = if (repay) CycleEntity.KIND_BILL_INSTALLMENT else CycleEntity.KIND_INSTALLMENT
            cycle.endMode = CycleEntity.END_COUNT
            cycle.executeCount = lastCycleCount(repay)
            cycle.addCount = 0
            cycle.nextCreateTime = cycle.startTime
            if (repay) {
                val accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, -1L)
                account = accounts.firstOrNull { it.id == accountId }
                    ?: accounts.firstOrNull { it.type == AccountEntity.TYPE_CREDIT }
                buildRepayTemplate(0.0)
            } else {
                val detail = if (detailId > 0L) db.detailDao().findById(detailId) else null
                if (detail != null) {
                    // 原版：首笔入账日期用「今天 0 点」，模板保留原明细的时分（不再沿用原明细日期，
                    // 避免历史账单一次性补齐多期）
                    template = CycleDetailModel.fromDetail(detail)
                    account = accounts.firstOrNull { it.id == detail.accountId }
                }
            }
        }
        loaded = true
        bindAll()
    }

    private suspend fun lastCycleCount(repay: Boolean): Int {
        val kinds = db.accountBookDao().all()
        var result = DEFAULT_COUNT
        kinds.forEach { book ->
            db.cycleDao().list(book.id)
                .filter { it.cycleType == if (repay) CycleEntity.KIND_BILL_INSTALLMENT else CycleEntity.KIND_INSTALLMENT }
                .maxByOrNull { it.id }
                ?.let { result = it.executeCount }
        }
        return result
    }

    /** 账单分期：按账户 + 分期金额构造明细模板（原版 updateRepayEntity）。 */
    private fun buildRepayTemplate(amount: Double) {
        val target = account ?: return
        val entity = DetailEntity()
        entity.time = System.currentTimeMillis()
        entity.bookId = bookId
        entity.detailType = DetailEntity.TYPE_SYSTEM
        entity.accountId = target.id
        entity.currency = target.currency
        ExtraDetail.setCurrencyAmount(entity, amount, target.currency, rates)
        entity.itemTypeId = repayTypeId
        entity.itemTypeName = REPAY_ITEM
        template = CycleDetailModel.fromDetail(entity)
    }

    private suspend fun repayItemTypeId(): Long =
        db.subCategoryDao().all()
            .firstOrNull { it.name == REPAY_ITEM }
            ?.id ?: 0L

    // ---------------- 界面 ----------------

    private fun bindAll() {
        if (repay) {
            binding.layoutAccount.visibility = View.VISIBLE
            binding.layoutDetail.root.visibility = View.GONE
            binding.tvEmpty.visibility = View.GONE
            binding.tvAddCount.visibility = View.GONE
            binding.switchIncludeAll.visibility = View.GONE
        } else {
            binding.layoutAccount.visibility = View.GONE
            binding.tvAddCount.visibility = View.VISIBLE
            binding.switchIncludeAll.visibility = View.VISIBLE
            binding.tvEmpty.setText(R.string.cycle_detail_empty_installment)
        }
        binding.switchInclude.setChecked(cycle.handleFeeInLimit)
        binding.switchInclude.visibility = if (cycle.notIncludeSum) View.GONE else View.VISIBLE
        binding.switchIncludeAll.setChecked(!cycle.notIncludeSum)
        binding.tvHandlingFee.setText(ExtraRounding.plain(cycle.handleFee))
        binding.tvStartTime.setText(ExtraUi.dateText(cycle.startTime))
        binding.tvCount.setText(getString(R.string.cycle_installment_count_text, cycle.executeCount))
        binding.tvAddCount.setText(getString(R.string.cycle_installment_count_text, cycle.addCount))
        binding.tvHandlingFeeType.setText(handleFeeTypes.getOrElse(cycle.handleFeeType) { handleFeeTypes[0] })
        binding.tvRecentType.setText(recentTypes.getOrElse(cycle.recentType) { recentTypes[0] })
        renderDetail()
        updateTip()
    }

    private fun renderDetail() {
        val model = template
        if (repay) {
            val target = account
            binding.tvInstallmentAccount.setText(
                if (target == null) getString(R.string.new_detail_tip_account_error) else target.name
            )
            binding.tvInstallmentAmount.setText(
                ExtraRounding.plain(model?.currencyAmount ?: 0.0)
            )
            return
        }
        if (model == null) {
            binding.layoutDetail.root.visibility = View.GONE
            binding.tvEmpty.visibility = View.VISIBLE
            return
        }
        binding.layoutDetail.root.visibility = View.VISIBLE
        binding.tvEmpty.visibility = View.GONE
        val detail = model.toDetail()
        if (detail.typeName.isNullOrEmpty()) detail.typeName = typeNames[model.typeId].orEmpty()
        if (detail.itemTypeName.isNullOrEmpty()) detail.itemTypeName = subNames[model.itemTypeId].orEmpty()
        rowRenderer.bind(binding.layoutDetail, detail)
        binding.layoutDetail.tvAmount.text = ExtraRounding.plain(model.currencyAmount)
    }

    /** 每期入账金额提示（原版 updateTip）。 */
    private fun updateTip() {
        val model = template
        binding.tvEditTip.visibility = if (model == null) View.GONE else View.VISIBLE
        if (model == null) return
        // 复用实际分期计划，首期手续费、尾差和自定义金额都与预览一致。
        val plan = InstallmentPlanner.generate(cycle, model, customs)
        val amounts = plan.map { ExtraRounding.plain(it.total) }
        val message = when {
            amounts.distinct().size == 1 -> getString(R.string.cycle_installment_amount_tip3, amounts.first())
            amounts.drop(1).distinct().size == 1 -> getString(R.string.cycle_installment_amount_tip1, amounts.first(), amounts.last())
            amounts.dropLast(1).distinct().size == 1 -> getString(R.string.cycle_installment_amount_tip2, amounts.last(), amounts.first())
            else -> "首期 " + amounts.first() + "，末期 " + amounts.last() + "，合计 " + ExtraRounding.plain(plan.sumOf { it.total })
        }
        binding.tvEditTip.setText(message)
    }

    private fun pickDetailAccountOrTime() {
        if (!loaded || repay) return
        // 原版 c4.a case15：打开记一笔页（INIT_FOR_CYCLE + INIT_ONLY_SPEEDING），
        // 确定后返回 CycleDetailModel 模板。
        dev.shoreninth.rine.main.entry.DetailCreateActivity.startForCycle(
            this,
            template?.toJson(),
            forInstallment = true,
            accountId = template?.accountId ?: account?.id ?: -1L,
            requestCode = REQUEST_DETAIL
        )
    }

    private fun pickStartTime() {
        if (!loaded) return
        ExtraUi.pickDate(this, cycle.startTime) { value ->
            cycle.startTime = value
            cycle.nextCreateTime = value
            template?.time = value
            binding.tvStartTime.setText(ExtraUi.dateText(value))
        }
    }

    private fun pickCount() {
        if (!loaded) return
        ExtraUi.inputInt(this, getString(R.string.cycle_installment_count), cycle.executeCount) { value ->
            if (value > InstallmentPlanner.MAX_COUNT) {
                ExtraUi.toast(this, "分期数最多为 " + InstallmentPlanner.MAX_COUNT + " 期")
                return@inputInt
            }
            cycle.executeCount = value
            if (cycle.addCount > value) cycle.addCount = value
            binding.tvCount.setText(getString(R.string.cycle_installment_count_text, cycle.executeCount))
            binding.tvAddCount.setText(getString(R.string.cycle_installment_count_text, cycle.addCount))
            updateTip()
        }
    }

    private fun pickAddCount() {
        if (!loaded || repay) return
        ExtraUi.inputInt(
            this, getString(R.string.cycle_installment_count_add), cycle.addCount, minimum = 0
        ) { value ->
            cycle.addCount = if (value > cycle.executeCount) cycle.executeCount else value
            binding.tvAddCount.setText(getString(R.string.cycle_installment_count_text, cycle.addCount))
        }
    }

    private fun pickHandleFee() {
        if (!loaded) return
        ExtraUi.inputAmount(
            this, getString(R.string.cycle_installment_handle_fee), cycle.handleFee, allowZero = true
        ) { value ->
            cycle.handleFee = value
            binding.tvHandlingFee.setText(ExtraRounding.plain(value))
            updateTip()
        }
    }

    private fun pickHandleFeeType() {
        if (!loaded) return
        val labels = handleFeeTypes.map { it as CharSequence }
        ExtraUi.singleChoice(
            this, getString(R.string.cycle_installment_handle_fee_type), labels,
            cycle.handleFeeType.coerceIn(0, labels.size - 1)
        ) { which ->
            cycle.handleFeeType = which
            binding.tvHandlingFeeType.setText(handleFeeTypes[which])
            updateTip()
        }
    }

    private fun pickRecentType() {
        if (!loaded) return
        val labels = recentTypes.map { it as CharSequence }
        ExtraUi.singleChoice(
            this, getString(R.string.cycle_installment_recent_type), labels,
            cycle.recentType.coerceIn(0, labels.size - 1)
        ) { which ->
            cycle.recentType = which
            binding.tvRecentType.setText(recentTypes[which])
            updateTip()
        }
    }

    private fun pickRepayAccount() {
        if (!loaded || !repay) return
        ExtraUi.pickAccount(
            this, accounts, account?.id ?: 0L, getString(R.string.cycle_installment_repay_account)
        ) { picked ->
            account = picked
            buildRepayTemplate(template?.currencyAmount ?: 0.0)
            renderDetail()
            updateTip()
        }
    }

    private fun pickRepayAmount() {
        if (!loaded || !repay) return
        ExtraUi.inputAmount(
            this,
            getString(R.string.cycle_installment_repay_amount),
            template?.currencyAmount ?: 0.0,
            allowZero = true
        ) { value ->
            buildRepayTemplate(value)
            renderDetail()
            updateTip()
        }
    }

    // ---------------- 保存 ----------------

    private fun showSaveOptions() {
        if (!loaded) return
        val model = template
        if (model == null) {
            ExtraUi.toast(this, R.string.cycle_tip_no_detail)
            return
        }
        if (saving) return
        showLedgerActions(getString(R.string.cycle_installment_setting), listOf(
            LedgerAction("预览并编辑每期金额", R.drawable.ic_ui_receipt, run = ::startPreview),
            LedgerAction(if (editMode) "保存修改" else "直接保存", R.drawable.ic_ui_check) { persist(customs) }
        ))
    }

    private fun startPreview() {
        val model = template ?: return
        val items = InstallmentPlanner.generate(cycle, model, customs)
        startActivityForResult(
            InstallmentDetailActivity.create(
                this,
                items,
                cycle.addCount,
                model.currencyAmount,
                cycle.handleFee,
                editMode,
                repay
            ),
            REQUEST_PREVIEW
        )
    }

    private fun persist(newCustoms: List<InstallmentCustom>) {
        val model = template ?: run {
            ExtraUi.toast(this, R.string.cycle_tip_no_detail)
            return
        }
        if (cycle.executeCount <= 0) {
            ExtraUi.toast(this, R.string.cycle_installment_count_tip)
            return
        }
        if (cycle.addCount > cycle.executeCount) cycle.addCount = cycle.executeCount
        cycle.handleFeeInLimit = binding.switchInclude.getSwitch().isChecked
        if (!repay) {
            cycle.notIncludeSum = !binding.switchIncludeAll.getSwitch().isChecked
        } else {
            cycle.notIncludeSum = false
        }
        if (bookId > 0L) cycle.bookId = bookId
        cycle.cycleType = if (repay) CycleEntity.KIND_BILL_INSTALLMENT else CycleEntity.KIND_INSTALLMENT
        cycle.endMode = CycleEntity.END_COUNT
        if (model.accountId <= 0L) model.accountId = account?.id ?: 0L
        if (model.accountId <= 0L) {
            ExtraUi.toast(this, R.string.new_detail_tip_account_error)
            return
        }
        model.bookId = if (bookId > 0L) bookId else model.bookId
        if (saving) return
        saving = true
        val pending = cycle.copy()
        lifecycleScope.launch {
            try {
                db.withTransaction {
                    val runner = CycleExtraRunner(db)
                    runner.saveCycle(pending, model, editMode, newCustoms)
                    runner.executeDue(System.currentTimeMillis())
                    if (!editMode && detailId > 0L) {
                        val detail = checkNotNull(db.detailDao().findById(detailId))
                        db.detailDao().deleteForever(detail.id)
                        ExtraDb.recompute(db, listOf(detail.accountId))
                    }
                }
                ExtraUi.toast(this@InstallmentCreateActivity, R.string.save_success)
                setResult(Activity.RESULT_OK)
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                saving = false
                ExtraUi.toast(this@InstallmentCreateActivity, R.string.cycle_error)
            }
        }
    }

    private fun confirmDelete() {
        if (saving) return
        if (!editMode || cycle.id <= 0L) {
            finish()
            return
        }
        confirmWithOption(getString(R.string.cycle_installment_delete), getString(R.string.cycle_delete_bill),
            positive = "删除") { deleteDetails ->
            lifecycleScope.launch {
                db.withTransaction { CycleExtraRunner(db).deleteCycle(cycle, deleteDetails) }
                setResult(Activity.RESULT_OK)
                finish()
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_DETAIL && resultCode == Activity.RESULT_OK && data != null) {
            val model = CycleDetailModel.from(
                data.getStringExtra(dev.shoreninth.rine.main.entry.DetailCreateActivity.RESULT_CYCLE_DATA)
            ) ?: return
            template = model
            account = accounts.firstOrNull { it.id == model.accountId } ?: account
            renderDetail()
            updateTip()
            return
        }
        if (requestCode != REQUEST_PREVIEW || resultCode != Activity.RESULT_OK || data == null) return
        val customsJson = data.getStringExtra(InstallmentDetailActivity.EXTRA_RESULT_CUSTOM)
        persist(InstallmentCustomCodec.fromJson(customsJson))
    }

    companion object {

        private const val EXTRA_CYCLE_ID = "init"
        private const val EXTRA_ACCOUNT_ID = "init2"
        private const val EXTRA_DETAIL_ID = "init3"
        private const val EXTRA_REPAY = "init4"

        private const val REQUEST_DETAIL = 0
        private const val REQUEST_PREVIEW = 1
        private const val DEFAULT_COUNT = 12
        private const val REPAY_ITEM = "账单分期"

        /** 与原版 InstallmentCreateActivity.create 参数一一对应。 */
        fun create(context: Context, cycleId: Long, accountId: Long, repay: Boolean): Intent {
            val intent = Intent(context, InstallmentCreateActivity::class.java)
            intent.putExtra(EXTRA_CYCLE_ID, cycleId)
            intent.putExtra(EXTRA_ACCOUNT_ID, accountId)
            intent.putExtra(EXTRA_REPAY, repay)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        /** 记一笔保存后「分期」入口：把 [detailId] 这笔消费转成分期。 */
        fun start(context: Context, detailId: Long, autoFlow: Boolean = false) {
            val intent = Intent(context, InstallmentCreateActivity::class.java)
            intent.putExtra(EXTRA_DETAIL_ID, detailId)
            intent.putExtra(EXTRA_REPAY, false)
            if (autoFlow || context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** 账户详情 / 周期页「分期管理」入口：新建账单分期。 */
        fun startForAccount(context: Context, accountId: Long, repay: Boolean = true) {
            val intent = create(context, -1L, accountId, repay)
            context.startActivity(intent)
        }

        /** 周期页编辑已有分期任务。 */
        fun startEdit(context: Context, cycleId: Long) {
            context.startActivity(create(context, cycleId, -1L, false))
        }
    }
}
