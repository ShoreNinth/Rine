package dev.shoreninth.rine.budget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.extra.SearchFilterSelectActivity
import dev.shoreninth.rine.extra.TypeIconActivity
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.FormButtons
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SwitchPreference
import dev.shoreninth.rine.widget.keyboard.KeyboardDialog
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * 创建或编辑预算和收支目标，设置关联范围与结转规则（原布局 budget_create_activity.xml）。
 *
 * 迁移说明：改为 LedgerPage + Compose 表单，底部保存按钮复用 [FormButtons]；
 * 金额输入沿用 [KeyboardDialog]（View 弹窗），范围选择沿用
 * [SearchFilterSelectActivity] / [TypeIconActivity] 的 startActivityForResult 流程。
 */
class BudgetEditActivity : LedgerPage() {

    private lateinit var db: AppDatabase

    private var editMode: Boolean = false
    private var loaded: Boolean = false
    private var saving: Boolean = false

    private var item: BudgetItemEntity = BudgetItemEntity()

    // ---------------- UI 状态（实体字段在回调中同步写回 item） ----------------
    private var name by mutableStateOf("")
    private var amountText by mutableStateOf("")
    private var carryText by mutableStateOf("")
    private var repeatIdx by mutableStateOf(0)
    private var start by mutableStateOf(0L)
    private var end by mutableStateOf(0L)
    private var carryOn by mutableStateOf(false)
    private var showHome by mutableStateOf(false)
    private var hide by mutableStateOf(false)
    private var icon by mutableStateOf("")
    /** 关联范围显示文案（type/account/member/shop/tag）。 */
    private var scopeLabels by mutableStateOf(mapOf<String, String>())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = AppDatabase.get(this)
        val id = intent.getLongExtra(EXTRA_ID, 0L)
        val detailType = intent.getIntExtra(EXTRA_TYPE, 0)
        editMode = id > 0L
        lifecycleScope.launch {
            val repository = BudgetRepository.get(this@BudgetEditActivity)
            val bookId = Settings.get(this@BudgetEditActivity).currentBookId
            val exist = if (editMode) db.budgetDao().find(id) else null
            item = exist ?: repository.defaultItem(bookId, detailType)
            loaded = true
            bindAll()
        }
    }

    // ---------------- 渲染 ----------------

    private fun bindAll() {
        name = item.name
        icon = item.icon.orEmpty()
        repeatIdx = repeatIndexOf(item)
        start = item.startDate
        end = item.endDate
        amountText = AmountUtils.plain(item.amount)
        carryOn = item.isCarryOver
        carryText = AmountUtils.plain(item.carryOverAmount)
        showHome = item.showHome
        hide = item.isHide
        loadScopeLabels()
    }

    /** 结转金额行可见性（原版 updateCarryOver：按两位小数取整后 abs 差 >= 0.01）。 */
    private fun carryOverVisible(): Boolean =
        item.isCarryOver || BudgetCalc.round(Math.abs(item.carryOverAmount)) >= 0.01

    /** 总额说明行（原版 updateAmountInfo：总额 = 额度 + 自动结转 + 有效预算转移）。 */
    private fun amountInfo(): String? {
        val transfer = if (!item.isRepeat || System.currentTimeMillis() <= item.transferValidTime) {
            BudgetCalc.round(item.transferAmount)
        } else {
            0.0
        }
        val total = BudgetCalc.totalOf(item)
        if (BudgetCalc.round(Math.abs(total - item.amount)) < 0.01) return null
        val sb = StringBuilder("总额 ").append(AmountUtils.grouped(total))
        if (BudgetCalc.round(Math.abs(item.carryOverAmount)) >= 0.01) {
            sb.append("  结转 ")
            if (item.carryOverAmount > 0.0) sb.append("+")
            sb.append(AmountUtils.grouped(item.carryOverAmount))
        }
        if (BudgetCalc.round(Math.abs(transfer)) >= 0.01) {
            sb.append("  预算转移 ")
            if (transfer > 0.0) sb.append("+")
            sb.append(transfer)
        }
        return sb.toString()
    }

    private fun parseAmount(text: String?): Double =
        text.orEmpty().replace(",", "").toDoubleOrNull() ?: 0.0

    private fun formatDate(time: Long): String {
        if (time <= 0L) return getString(R.string.budget_transfer_hint)
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        return String.format(
            Locale.getDefault(), "%d-%02d-%02d",
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    private fun loadScopeLabels() {
        lifecycleScope.launch {
            val typeNames = loadSubTypeNames(item.detailType)
            scopeLabels = mapOf(
                "type" to namesLabel(item.itemTypes, typeNames),
                "account" to namesLabel(item.accounts, db.accountDao().all().map { it.id to it.name }),
                "member" to namesLabel(item.members, db.memberDao().all().map { it.id to it.name }),
                "shop" to namesLabel(item.shops, db.shopDao().all().map { it.id to it.name }),
                "tag" to namesLabel(item.tags, db.tagDao().all().map { it.id to it.name })
            )
        }
    }

    /** 原版 SearchFilterViewModel.getName：逗号拼接，超过 3 项追加「等 N 个」。 */
    private fun namesLabel(ids: List<Long>, names: List<Pair<Long, String>>): String {
        if (ids.isEmpty()) return getString(R.string.detail_type_all)
        val picked = ids.take(3).mapNotNull { id -> names.firstOrNull { it.first == id }?.second }
        if (picked.isEmpty()) return ""
        val sb = StringBuilder(picked.joinToString("，"))
        if (ids.size > 3) sb.append("等").append(ids.size).append("个")
        return sb.toString()
    }

    private fun repeatIndexOf(entity: BudgetItemEntity): Int {
        if (!entity.isRepeat) return REPEAT_CUSTOM
        return when (entity.type) {
            BudgetItemEntity.TYPE_YEAR -> 1
            BudgetItemEntity.TYPE_WEEK -> 2
            else -> 0
        }
    }

    private fun applyRepeat(which: Int) {
        when (which) {
            0 -> {
                item.isRepeat = true
                item.type = BudgetItemEntity.TYPE_MONTH
            }
            1 -> {
                item.isRepeat = true
                item.type = BudgetItemEntity.TYPE_YEAR
            }
            2 -> {
                item.isRepeat = true
                item.type = BudgetItemEntity.TYPE_WEEK
            }
            else -> {
                item.isRepeat = false
                item.type = BudgetItemEntity.TYPE_MONTH
                val cal = Calendar.getInstance()
                val (s, next) = DateUtils.monthRange(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), 1)
                if (item.startDate <= 0L) item.startDate = s
                if (item.endDate <= item.startDate) item.endDate = next - 1
            }
        }
        repeatIdx = repeatIndexOf(item)
        start = item.startDate
        end = item.endDate
    }

    // ---------------- 交互 ----------------

    private fun showKeyboard(init: String, negative: Boolean, onText: (String) -> Unit, onConfirm: (String) -> Unit) {
        val dialog = KeyboardDialog(this)
        dialog.setInitValue(init)
        dialog.setSupportNegative(negative)
        dialog.setKbOnTextChangeListener { value -> onText(value) }
        dialog.setKbOnConfirmListener { _, _ -> onConfirm(dialog.getValue()) }
        dialog.show()
    }

    // ---------------- 关联范围 ----------------

    private suspend fun loadSubTypeNames(detailType: Int): List<Pair<Long, String>> {
        val categories = db.categoryDao().all()
        val categoryNames = categories.associate { it.id to (it.name) }
        val subs = db.subCategoryDao().all().filter { sub ->
            when (detailType) {
                0 -> sub.detailType == 0
                1 -> sub.detailType == 1
                else -> true
            }
        }
        return subs.map { sub ->
            val parent = categoryNames[sub.categoryId] ?: ""
            sub.id to (if (parent.isEmpty()) sub.name else parent + "/" + sub.name)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        when (requestCode) {
            REQ_TYPE -> {
                item.itemTypes = data?.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)?.toList() ?: emptyList()
                loadScopeLabels()
            }
            REQ_ACCOUNT -> {
                item.accounts = data?.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)?.toList() ?: emptyList()
                loadScopeLabels()
            }
            REQ_MEMBER -> {
                item.members = data?.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)?.toList() ?: emptyList()
                loadScopeLabels()
            }
            REQ_SHOP -> {
                item.shops = data?.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)?.toList() ?: emptyList()
                loadScopeLabels()
            }
            REQ_TAG -> {
                item.tags = data?.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)?.toList() ?: emptyList()
                loadScopeLabels()
            }
            REQ_ICON -> {
                data?.getStringExtra(TypeIconActivity.RESULT_ICON)?.let { value ->
                    item.icon = value
                    icon = value
                }
            }
        }
    }

    // ---------------- Compose ----------------

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        val repeatArray = resources.getStringArray(R.array.budget_create_repeat)
        val title = stringResource(
            when (item.detailType) {
                2 -> R.string.budget_balance
                1 -> R.string.budget_income
                else -> R.string.budget_speeding
            }
        )
        val amountTitle = stringResource(
            if (item.detailType == 0) R.string.budget_create_amount else R.string.budget_create_amount_income
        )
        val info = amountInfo()
        val custom = !item.isRepeat

        Page(
            title = title,
            bottomBar = {
                // 原版 ledgerFormActions：固定在底部的保存按钮
                FormButtons(
                    if (editMode) "保存" else if (item.detailType == 0) "创建预算项目" else "创建目标",
                    delete = null, save = ::save
                )
            }
        ) {
            item {
                LedgerCard(Modifier.padding(12.dp)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // 图标行（原版 layout_icon + img_icon）
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.foundation.layout.Box(
                                Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainer)
                            ) {
                                AndroidView(
                                    factory = { ImageView(it) },
                                    update = { it.setImageResource(budgetIcon(icon)) },
                                    modifier = Modifier.size(34.dp).align(Alignment.Center)
                                )
                            }
                            Text(
                                "图标",
                                Modifier.padding(start = 12.dp),
                                color = colors.onSurface,
                                fontSize = 16.sp
                            )
                        }
                        // 名称（原版 edt_name）
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(R.string.budget_create_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            item {
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    Column {
                        // 金额行（原版 tv_amount，KeyboardDialog 输入）
                        ArrowPreference(
                            title = amountTitle,
                            summary = if (item.detailType == 2) "结余=收入-支出，可设置为负数" else null,
                            endActions = {
                                Text(amountText.ifEmpty { "0" }, color = colors.onSurfaceVariant, fontSize = 15.sp)
                            },
                            onClick = {
                                if (!loaded) return@ArrowPreference
                                showKeyboard(
                                    AmountUtils.plain(item.amount),
                                    editMode || item.detailType == 2,
                                    onText = { value ->
                                        amountText = value
                                        item.amount = parseAmount(value)
                                    },
                                    onConfirm = { value ->
                                        item.amount = parseAmount(value)
                                        amountText = AmountUtils.plain(item.amount)
                                    }
                                )
                            }
                        )
                        // 周期行（默认预算隐藏）
                        if (!item.isDefault) {
                            ArrowPreference(
                                title = stringResource(R.string.budget_create_repeat),
                                endActions = {
                                    Text(repeatArray[repeatIdx], color = colors.onSurfaceVariant, fontSize = 15.sp)
                                },
                                onClick = {
                                    if (!loaded || item.isDefault) return@ArrowPreference
                                    SimpleDialogs.singleChoice(
                                        this@BudgetEditActivity,
                                        getString(R.string.budget_create_repeat),
                                        repeatArray.map { it as CharSequence },
                                        repeatIdx
                                    ) { which ->
                                        applyRepeat(which)
                                    }
                                }
                            )
                        }
                        // 自定义周期才显示起止日期
                        if (custom) {
                            ArrowPreference(
                                title = stringResource(R.string.budget_create_start),
                                endActions = {
                                    Text(formatDate(start), color = colors.onSurfaceVariant, fontSize = 15.sp)
                                },
                                onClick = {
                                    if (!loaded) return@ArrowPreference
                                    SimpleDialogs.pickDate(this@BudgetEditActivity, item.startDate) { time ->
                                        item.startDate = time
                                        if (item.endDate < time) item.endDate = time
                                        start = item.startDate
                                        end = item.endDate
                                    }
                                }
                            )
                            ArrowPreference(
                                title = stringResource(R.string.budget_create_end),
                                endActions = {
                                    Text(formatDate(end), color = colors.onSurfaceVariant, fontSize = 15.sp)
                                },
                                onClick = {
                                    if (!loaded) return@ArrowPreference
                                    SimpleDialogs.pickDate(this@BudgetEditActivity, item.endDate) { time ->
                                        item.endDate = time
                                        end = item.endDate
                                    }
                                }
                            )
                        }
                        // 结转开关（仅周期预算）
                        if (item.isRepeat) {
                            SwitchPreference(
                                checked = carryOn,
                                onCheckedChange = { checked ->
                                    if (!loaded) return@SwitchPreference
                                    item.isCarryOver = checked
                                    carryOn = checked
                                    carryText = AmountUtils.plain(item.carryOverAmount)
                                },
                                title = stringResource(R.string.budget_create_carry_over_title),
                                summary = stringResource(
                                    if (item.detailType == 0) R.string.budget_create_carry_over
                                    else R.string.budget_create_carry_over_income
                                )
                            )
                        }
                        // 结转金额行
                        if (carryOverVisible()) {
                            ArrowPreference(
                                title = stringResource(R.string.budget_create_amount_over),
                                endActions = {
                                    Text(carryText.ifEmpty { "0" }, color = colors.onSurfaceVariant, fontSize = 15.sp)
                                },
                                onClick = {
                                    if (!loaded) return@ArrowPreference
                                    showKeyboard(
                                        AmountUtils.plain(item.carryOverAmount),
                                        true,
                                        onText = { value ->
                                            carryText = value
                                            item.carryOverAmount = parseAmount(value)
                                        },
                                        onConfirm = { value ->
                                            item.carryOverAmount = parseAmount(value)
                                            carryText = AmountUtils.plain(item.carryOverAmount)
                                        }
                                    )
                                }
                            )
                        }
                        // 总额说明
                        info?.let {
                            Text(it, Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                color = colors.onSurfaceVariant, fontSize = 13.sp)
                        }
                    }
                }
            }
            item {
                // 关联范围（原版 tv_type/account/member/shop/tag，直接一张卡）
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    Column {
                        ScopeRow(stringResource(R.string.budget_create_type), "type") {
                            val mode = when (item.detailType) {
                                2 -> 3
                                1 -> 2
                                else -> 1
                            }
                            SearchFilterSelectActivity.startForResult(
                                this@BudgetEditActivity, SearchFilterSelectActivity.KIND_TYPE,
                                item.itemTypes.toLongArray(), mode, REQ_TYPE
                            )
                        }
                        ScopeRow(stringResource(R.string.budget_create_account), "account") {
                            SearchFilterSelectActivity.startForResult(
                                this@BudgetEditActivity, SearchFilterSelectActivity.KIND_ACCOUNT,
                                item.accounts.toLongArray(), 0, REQ_ACCOUNT
                            )
                        }
                        ScopeRow(stringResource(R.string.budget_create_member), "member") {
                            SearchFilterSelectActivity.startForResult(
                                this@BudgetEditActivity, SearchFilterSelectActivity.KIND_MEMBER,
                                item.members.toLongArray(), 0, REQ_MEMBER
                            )
                        }
                        ScopeRow(stringResource(R.string.budget_create_shop), "shop") {
                            SearchFilterSelectActivity.startForResult(
                                this@BudgetEditActivity, SearchFilterSelectActivity.KIND_SHOP,
                                item.shops.toLongArray(), 0, REQ_SHOP
                            )
                        }
                        ScopeRow(stringResource(R.string.detail_tag), "tag") {
                            SearchFilterSelectActivity.startForResult(
                                this@BudgetEditActivity, SearchFilterSelectActivity.KIND_TAG,
                                item.tags.toLongArray(), 0, REQ_TAG
                            )
                        }
                    }
                }
            }
            item {
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    Column {
                        SwitchPreference(
                            checked = showHome,
                            onCheckedChange = { checked ->
                                if (!loaded) return@SwitchPreference
                                item.showHome = checked
                                showHome = checked
                            },
                            title = stringResource(R.string.budget_show_home)
                        )
                        SwitchPreference(
                            checked = hide,
                            onCheckedChange = { checked ->
                                if (!loaded) return@SwitchPreference
                                item.isHide = checked
                                hide = checked
                            },
                            title = stringResource(R.string.budget_hide)
                        )
                    }
                }
            }
        }
    }

    /** 范围行：左侧标题、右侧取值文案。 */
    @Composable
    private fun ScopeRow(title: String, key: String, onClick: () -> Unit) {
        ArrowPreference(
            title = title,
            endActions = {
                Text(
                    scopeLabels[key].orEmpty(),
                    Modifier.padding(end = 6.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    maxLines = 1
                )
            },
            onClick = { if (loaded) onClick() }
        )
    }

    // ---------------- 保存 ----------------

    private fun save() {
        if (saving) return
        if (!loaded) return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            Toast.makeText(this, getString(R.string.budget_create_tip_name), Toast.LENGTH_SHORT).show()
            return
        }
        item.name = trimmed
        item.icon = icon
        item.isCarryOver = carryOn
        item.showHome = showHome
        item.isHide = hide

        saving = true
        lifecycleScope.launch {
            val repository = BudgetRepository.get(this@BudgetEditActivity)
            val bookId = Settings.get(this@BudgetEditActivity).currentBookId
            item.bookId = bookId
            if (item.order == 0L) item.order = System.currentTimeMillis()
            val all = repository.all(bookId)

            fun tip(message: String) {
                Toast.makeText(this@BudgetEditActivity, message, Toast.LENGTH_SHORT).show()
            }
            if (all.any { it.id != item.id && it.detailType == item.detailType && it.name == trimmed }) {
                tip(getString(R.string.budget_create_tip_name2))
                return@launch
            }
            if (item.itemTypes.isEmpty() && item.accounts.isEmpty() && item.members.isEmpty() &&
                item.shops.isEmpty() && item.tags.isEmpty()
            ) {
                tip(getString(R.string.budget_create_tip_type))
                return@launch
            }
            if (item.icon.isNullOrEmpty()) {
                tip(getString(R.string.budget_create_tip_icon))
                return@launch
            }
            if (!item.isRepeat) {
                if (item.startDate <= 0L) {
                    tip(getString(R.string.budget_create_tip_start))
                    return@launch
                }
                if (item.endDate <= 0L) {
                    tip(getString(R.string.budget_create_tip_end))
                    return@launch
                }
                if (item.startDate >= item.endDate) {
                    tip(getString(R.string.budget_create_tip_date))
                    return@launch
                }
            }
            if (item.showHome) {
                // 原版查询只按书 + showHome，不分预算类型
                val shown = all.count { it.showHome }
                if (shown >= BudgetItemEntity.MAX_SHOW_HOME_COUNT) {
                    tip(getString(R.string.budget_show_home_tip, BudgetItemEntity.MAX_SHOW_HOME_COUNT))
                    return@launch
                }
            }
            if (!editMode && item.detailType != 2 && item.amount <= 0.0) {
                tip(getString(R.string.budget_create_tip_amount))
                return@launch
            }
            repository.save(item)
            finish()
        }.invokeOnCompletion { saving = false }
    }

    companion object {
        private const val EXTRA_ID = "init"
        private const val EXTRA_TYPE = "init2"
        private const val REPEAT_CUSTOM = 3
        private const val REQ_TYPE = 0
        private const val REQ_ICON = 1
        private const val REQ_ACCOUNT = 2
        private const val REQ_MEMBER = 3
        private const val REQ_SHOP = 4
        private const val REQ_TAG = 5

        /** 编辑已有预算。 */
        fun start(context: Context, id: Long) {
            val intent = Intent(context, BudgetEditActivity::class.java)
            intent.putExtra(EXTRA_ID, id)
            context.startActivity(intent)
        }

        /** 新建预算（detailType：0 支出预算 / 1 收入目标 / 2 结余目标）。 */
        fun startCreate(context: Context, detailType: Int) {
            val intent = Intent(context, BudgetEditActivity::class.java)
            intent.putExtra(EXTRA_ID, 0L)
            intent.putExtra(EXTRA_TYPE, detailType)
            context.startActivity(intent)
        }
    }
}
