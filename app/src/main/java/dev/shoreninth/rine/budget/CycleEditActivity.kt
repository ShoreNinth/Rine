package dev.shoreninth.rine.budget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.cycle.CycleDetailModel
import dev.shoreninth.rine.budget.cycle.CycleExecutor
import dev.shoreninth.rine.budget.cycle.CycleSchedule
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.main.entry.EntryAccounts
import dev.shoreninth.rine.ui.AmountPanel
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.FormButtons
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerAction
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.RemarkPanel
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.confirmWithOption
import dev.shoreninth.rine.ui.showLedgerActions
import dev.shoreninth.rine.ui.showLedgerPicker
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/** 普通周期任务的明细、重复频率与结束条件。也可从已有明细预填。 */
class CycleEditActivity : LedgerPage() {

    private lateinit var db: AppDatabase

    // CycleEntity / CycleDetailModel 是可变实体（非 data class），字段变更不触发重组；
    // 用 tick 统一驱动 UI 刷新（等价原版 bindAll）。
    private var tick by mutableIntStateOf(0)

    private var cycle: CycleEntity = CycleEntity()
    private var template: CycleDetailModel? = null
    private var editMode: Boolean = false
    /** 从某笔明细「创建周期记账」（原版 CycleEditActivity.create(context, detailEntity) 的 init2）。 */
    private var fromDetailId: Long = 0L
    private var loaded: Boolean = false
    private var subCategories: Map<Long, dev.shoreninth.rine.data.entity.SubCategoryEntity> = emptyMap()
    private var currencyCodes: Map<Long, String> = emptyMap()
    private var bookCurrency: Int = 0
    private var accountNames: Map<Long, String> = emptyMap()

    private val typeItems: Array<String> by lazy { resources.getStringArray(R.array.cycle_type) }
    private val endModeItems: Array<String> by lazy { resources.getStringArray(R.array.cycle_end_mode) }

    private var saving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        db = AppDatabase.get(this)
        val id = intent.getLongExtra(EXTRA_ID, 0L)
        fromDetailId = intent.getLongExtra(EXTRA_FROM_DETAIL_ID, 0L)
        editMode = id > 0L
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val exist = if (editMode) db.cycleDao().find(id) else null
            if (exist != null) {
                cycle = exist
                template = CycleDetailModel.from(cycle.data)
            } else {
                cycle = CycleEntity.createDefault()
                // 原版 CycleEditViewModel:115-124：从明细创建时用该明细预填模板并沿用其账本
                if (fromDetailId > 0L) {
                    val source = db.detailDao().findById(fromDetailId)
                    if (source != null) {
                        cycle.bookId = source.bookId
                        // 原版 CycleEditViewModel.setArguments：先 detail.time = m.o(new Date())
                        // （当天 00:00:00，与 createDefault 的 startTime 一致），再由明细生成模板
                        template = CycleDetailModel.fromDetail(source).apply { time = cycle.startTime }
                    }
                }
                if (template == null) {
                    template = CycleDetailModel(time = System.currentTimeMillis())
                }
            }
            loaded = true
            loadRendererMaps()
            tick++
        }
    }

    private suspend fun loadRendererMaps() {
        accountNames = db.accountDao().all().associate { it.id to it.name }
        val subs = db.subCategoryDao().all()
        subCategories = subs.associateBy { it.id }
        categoryNames = db.categoryDao().all().associate { it.id to it.name }
        currencyCodes = db.currencyDao().all().associate { it.id to it.code }
        bookCurrency = dev.shoreninth.rine.detail.extra.ExtraDb.bookCurrency(db, cycle.bookId)
    }

    private var categoryNames: Map<Long, String> = emptyMap()

    private fun refresh() { tick++ }

    // ---------------- 渲染 ----------------

    @Composable
    override fun Content() {
        // 读取 tick 并透传到各 item / 预览，防止 Strong Skipping 跳过可变实体更新
        val renderTick = tick
        Page(
            getString(R.string.cycle_add_cycle),
            bottomBar = {
                // 保存 / 删除（原版 ledgerFormActions）
                FormButtons(
                    if (editMode) "保存" else "创建周期任务",
                    delete = if (editMode) ::confirmDelete else null,
                    save = ::save
                )
            }
        ) {
            if (editMode) {
                item {
                    LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                        Text(
                            getString(R.string.cycle_edit_tip),
                            Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            item {
                LedgerCard(
                    Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp)
                        .fillMaxWidth()
                        .clickable(enabled = loaded) { showDetailMenu() }
                ) {
                    DetailPreview(renderTick)
                }
            }
            item {
                val startText = if (renderTick >= 0) formatDate(cycle.startTime) else ""
                val freqText = typeItems[CycleSchedule.frequencyIndex(cycle).coerceIn(0, typeItems.size - 1)]
                val customType = cycle.type == CycleEntity.CUSTOM
                val customDays = cycle.num
                val endMode = cycle.endMode
                val endText = if (endMode == CycleEntity.END_COUNT) {
                    getString(R.string.cycle_end_count, cycle.executeCount)
                } else {
                    formatDate(cycle.endTime)
                }
                SmallTitle(getString(R.string.cycle_setting))
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    ArrowPreference(
                        title = getString(R.string.cycle_start_time),
                        endActions = { ValueText(startText) },
                        onClick = { pickStartTime() }
                    )
                    ArrowPreference(
                        title = getString(R.string.cycle_cycle),
                        endActions = { ValueText(freqText) },
                        onClick = { pickType() }
                    )
                    if (customType) {
                        ArrowPreference(
                            title = getString(R.string.custom),
                            endActions = { ValueText(getString(R.string.cycle_end_custom, customDays)) },
                            onClick = { pickCustomDays() }
                        )
                    }
                    ArrowPreference(
                        title = "结束条件",
                        endActions = { ValueText(endModeItems[endMode.coerceIn(0, endModeItems.size - 1)]) },
                        onClick = { pickEndMode() }
                    )
                    if (endMode != CycleEntity.END_NEVER) {
                        ArrowPreference(
                            title = if (endMode == CycleEntity.END_COUNT) {
                                getString(R.string.cycle_end_count_edit_title)
                            } else {
                                getString(R.string.cycle_end_time)
                            },
                            endActions = { ValueText(endText) },
                            onClick = { pickEndTime() }
                        )
                    }
                }
            }
        }
    }

    /** 明细模板预览（原版 layout_top 内嵌 detail_list_item + tvAmount 金额覆写）。 */
    @Composable
    private fun DetailPreview(@Suppress("UNUSED_PARAMETER") renderTick: Int) {
        val current = template
        if (current == null || current.itemTypeId <= 0L) {
            // 原版 tv_empty：居中 + ic_ui_add + cycle_detail_empty，高 76dp
            Column(
                Modifier.fillMaxWidth().height(76.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
            ) {
                Icon(
                    painterResource(R.drawable.ic_ui_add),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    getString(R.string.cycle_detail_empty),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 15.sp
                )
            }
            return
        }
        val detail = current.toDetail()
        detail.time = cycle.startTime
        subCategories[detail.itemTypeId]?.let { sub ->
            detail.itemTypeName = sub.name
            if (sub.categoryId > 0L) detail.typeName = categoryNames[sub.categoryId]
        }
        if (detail.typeName.isNullOrEmpty()) detail.typeName = categoryNames[detail.typeId]
        val name = listOfNotNull(detail.typeName, detail.itemTypeName)
            .filter { !it.isNullOrEmpty() }.joinToString("/")
            .ifEmpty { getString(R.string.cycle_add_cycle) }
        // 原版 CycleEditActivity.updateDetail：utils.b.b(detailEntity.h(), detailEntity.currency)
        // h() 在明细币种等于账本本位币时取 amount，否则取 currencyAmount（明细币种金额）；
        // 非本位币追加币种 code。
        val ownAmount = if (detail.currency == bookCurrency) detail.amount else detail.currencyAmount
        var amountText = AmountUtils.plain(ownAmount)
        if (detail.currency != bookCurrency) {
            val code = currencyCodes[detail.currency.toLong()]?.takeIf { it.isNotEmpty() } ?: "CNY"
            amountText += " " + code
        }
        val amountColor = Color(
            DetailFormat.amountColor(this, detail.detailType, detail.bx, detail.isNotInclude)
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
            Box(
                Modifier.size(40.dp).background(
                    MaterialTheme.colorScheme.primaryContainer, CircleShape
                ),
                contentAlignment = Alignment.Center
            ) {
                // 原版 DetailRowRenderer：优先子分类 icon 键，回退按分类名匹配
                val iconRes = subCategories[detail.itemTypeId]?.icon
                    ?.let { CategoryIcon.ofOrNull(it) }
                    ?: CategoryIcon.ofSubItem(name)
                Icon(
                    painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                val account = accountNames[detail.accountId].orEmpty()
                if (account.isNotEmpty()) {
                    Text(
                        account,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!detail.remark.isNullOrEmpty()) {
                    Text(
                        detail.remark!!,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(amountText, color = amountColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    @Composable
    private fun ValueText(text: String) {
        Text(
            text,
            Modifier.padding(end = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp
        )
    }

    private fun formatDate(time: Long): String {
        if (time <= 0L) return getString(R.string.budget_transfer_hint)
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        return String.format(
            Locale.getDefault(), "%d-%02d-%02d",
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    // ---------------- 明细模板 ----------------

    private fun showDetailMenu() {
        if (!loaded) return
        showLedgerActions("设置明细", listOf(
            LedgerAction(getString(R.string.budget_create_type), R.drawable.ic_ui_grid, run = ::pickCategory),
            LedgerAction(getString(R.string.budget_create_account), R.drawable.ic_ui_wallet, run = ::pickAccount),
            LedgerAction(AMOUNT_TITLE, R.drawable.ic_ui_coin, run = ::pickAmount),
            LedgerAction("备注", R.drawable.ic_ui_edit, run = ::pickRemark)
        ))
    }

    private fun pickCategory() {
        lifecycleScope.launch {
            val categories = db.categoryDao().all().associate { it.id to it.name }
            val subs = db.subCategoryDao().all()
            if (subs.isEmpty()) return@launch
            val current = template
            val checked = subs.indexOfFirst { it.id == current?.itemTypeId }
            val labels = subs.map {
                val parent = categories[it.categoryId] ?: ""
                (if (parent.isEmpty()) it.name else parent + "/" + it.name) as CharSequence
            }
            SimpleDialogs.singleChoice(this@CycleEditActivity, getString(R.string.budget_create_type), labels, checked) { which ->
                val sub = subs[which]
                val value = template ?: CycleDetailModel()
                value.itemTypeId = sub.id
                value.typeId = sub.categoryId
                value.detailType = sub.detailType
                template = value
                refresh()
            }
        }
    }

    private fun pickAccount() {
        val current = template ?: return
        lifecycleScope.launch {
            val accounts = db.accountDao().all()
            accountNames = accounts.associate { it.id to it.name }
            showLedgerPicker { close ->
                EntryAccounts(
                    accounts, current.accountId, current.amount, emptyList(), close,
                    onCombo = null,
                    emptyText = getString(R.string.account_empty_tip),
                    onAdd = { dev.shoreninth.rine.account.AccountTypeSelectActivity.start(this@CycleEditActivity) },
                    onPick = { account ->
                        current.accountId = account.id
                        refresh()
                    }
                )
            }
        }
    }

    private fun pickAmount() {
        val current = template ?: return
        showLedgerPicker { close ->
            AmountPanel(AMOUNT_TITLE, current.amount, close) { value ->
                current.amount = value
                current.currencyAmount = value
                current.accountAmount = value
                refresh()
            }
        }
    }

    private fun pickRemark() {
        val current = template ?: return
        showLedgerPicker { close ->
            RemarkPanel(current.remark.orEmpty(), close) { value ->
                current.remark = value.trim()
                refresh()
            }
        }
    }

    // ---------------- 周期与结束条件 ----------------

    private fun pickStartTime() {
        if (!loaded) return
        SimpleDialogs.pickDate(this, cycle.startTime) { time ->
            cycle.startTime = time
            cycle.nextCreateTime = time
            template?.time = time
            refresh()
        }
    }

    private fun pickType() {
        if (!loaded) return
        val labels = typeItems.map { it as CharSequence }
        SimpleDialogs.singleChoice(
            this, getString(R.string.cycle_cycle), labels,
            CycleSchedule.frequencyIndex(cycle).coerceIn(0, typeItems.size - 1)
        ) { which ->
            cycle.type = typeOfIndex(which)
            refresh()
        }
    }

    private fun pickCustomDays() {
        SimpleDialogs.inputInt(this, R.string.cycle_end_custom_edit_hint, cycle.num,
            R.string.cycle_end_custom_edit_tip) { value ->
            cycle.num = value
            refresh()
        }
    }

    private fun pickEndMode() {
        if (!loaded) return
        val labels = endModeItems.map { it as CharSequence }
        SimpleDialogs.singleChoice(
            this, "结束条件", labels,
            cycle.endMode.coerceIn(0, endModeItems.size - 1)
        ) { which ->
            cycle.endMode = which
            if (which == CycleEntity.END_DATE && cycle.endTime < cycle.startTime) {
                cycle.endTime = cycle.startTime
            }
            refresh()
        }
    }

    private fun pickEndTime() {
        if (!loaded) return
        if (cycle.endMode == CycleEntity.END_COUNT) {
            SimpleDialogs.inputInt(this, R.string.cycle_end_count_edit_title, cycle.executeCount,
                R.string.cycle_end_count_edit_tip) { value ->
                cycle.executeCount = value
                refresh()
            }
            return
        }
        SimpleDialogs.pickDate(this, cycle.endTime) { time ->
            cycle.endTime = time
            refresh()
        }
    }

    /** cycle_type 数组下标 → 内部频率（原版 CycleEntity.d 的反向映射）。 */
    private fun typeOfIndex(index: Int): Int = when (index) {
        5 -> CycleEntity.WORK_DAY
        6 -> CycleEntity.WORK_DAY_LEGAL
        7 -> CycleEntity.CUSTOM
        else -> index
    }

    // ---------------- 保存 / 删除 ----------------

    private fun save() {
        if (saving) return
        if (!loaded) return
        val current = template
        if (current == null || current.itemTypeId <= 0L) {
            toast(getString(R.string.cycle_tip_no_detail))
            return
        }
        val now = System.currentTimeMillis()
        if (now - cycle.startTime > MAX_START_TIME_OFFSET) {
            toast(getString(R.string.cycle_tip_start))
            return
        }
        if (cycle.endMode == CycleEntity.END_DATE && cycle.startTime > cycle.endTime) {
            toast(getString(R.string.cycle_tip_end))
            return
        }
        if (cycle.endMode == CycleEntity.END_COUNT && cycle.executeCount <= 0) {
            toast(getString(R.string.cycle_end_count_edit_tip))
            return
        }
        if (current.accountId <= 0L) {
            toast(getString(R.string.new_detail_tip_account_error))
            return
        }

        val bookId = Settings.get(this).currentBookId
        current.bookId = bookId
        cycle.bookId = bookId
        cycle.accountId = current.accountId
        cycle.data = current.toJson()
        if (cycle.id == 0L) cycle.order = now
        cycle.error = false
        cycle.errorMsg = null
        CycleSchedule.normalizeOnSave(cycle, editMode, now)

        saving = true
        lifecycleScope.launch {
            if (cycle.id == 0L) db.cycleDao().insert(cycle) else db.cycleDao().update(cycle)
            CycleExecutor(db).executeDue(now)
            finish()
        }.invokeOnCompletion { saving = false }
    }

    private fun confirmDelete() {
        if (cycle.id == 0L) {
            finish()
            return
        }
        confirmWithOption(getString(R.string.cycle_delete_normal), getString(R.string.cycle_delete_bill2),
            positive = "删除") { deleteDetails ->
            lifecycleScope.launch {
                if (deleteDetails) {
                    val now = System.currentTimeMillis()
                    db.detailDao().listRange(cycle.bookId, 0L, Long.MAX_VALUE)
                        .filter { it.cycleId == cycle.id && !it.isDelete }
                        .forEach { db.detailDao().softDelete(it.id, now) }
                }
                db.cycleDao().delete(cycle.id)
                finish()
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val AMOUNT_TITLE = "每期金额"
        private const val EXTRA_ID = "init"
        private const val EXTRA_FROM_DETAIL_ID = "init2"

        /** 首笔入账日期最多允许早于当前 30 年（原版 CycleEditActivity.save 的 946080000000L 判定）。 */
        private const val MAX_START_TIME_OFFSET = 946080000000L

        /** 编辑已有任务。 */
        fun start(context: Context, id: Long) {
            val intent = Intent(context, CycleEditActivity::class.java)
            intent.putExtra(EXTRA_ID, id)
            context.startActivity(intent)
        }

        /** 新建周期任务。 */
        fun startCreate(context: Context) {
            start(context, 0L)
        }

        /** 从某笔明细创建周期任务（原版 CycleEditActivity.create(context, DetailEntity)）。 */
        fun startCreateFromDetail(context: Context, detailId: Long) {
            val intent = Intent(context, CycleEditActivity::class.java)
            intent.putExtra(EXTRA_FROM_DETAIL_ID, detailId)
            context.startActivity(intent)
        }
    }
}
