package dev.shoreninth.rine.detail.extra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import androidx.room.withTransaction
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.cycle.CycleDetailModel
import dev.shoreninth.rine.budget.cycle.CycleSchedule
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailListActivity
import dev.shoreninth.rine.ui.*
import kotlinx.coroutines.launch
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text

/** 预览和已保存分期共用一份期次数据。金额修改先在预览里汇总，确认后再交给创建页。 */
class InstallmentDetailActivity : LedgerPage() {
    private val db by lazy { AppDatabase.get(this) }
    private val cycleId by lazy { intent.getLongExtra(EXTRA_CYCLE_ID, -1L) }
    private val preview get() = cycleId <= 0L
    private val editMode by lazy { intent.getBooleanExtra(EXTRA_EDIT, false) }
    private val sumAmount by lazy { intent.getDoubleExtra(EXTRA_SUM_AMOUNT, 0.0) }
    private val sumFee by lazy { intent.getDoubleExtra(EXTRA_SUM_FEE, 0.0) }
    private var cycle by mutableStateOf<CycleEntity?>(null)
    private val items = mutableStateListOf<InstallmentItem>()
    private val addCount get() = (cycle?.addCount ?: intent.getIntExtra(EXTRA_ADD_COUNT, 0)).coerceIn(0, items.size)
    private val repay get() = cycle?.let { it.cycleType == CycleEntity.KIND_BILL_INSTALLMENT }
        ?: intent.getBooleanExtra(EXTRA_REPAY, false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (preview) {
            val json = savedInstanceState?.getString(EXTRA_ITEMS) ?: intent.getStringExtra(EXTRA_ITEMS)
            items.addAll(InstallmentItemCodec.fromJson(json))
            if (items.isEmpty()) finish()
        } else lifecycleScope.launch { loadData() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (preview) outState.putString(EXTRA_ITEMS, InstallmentItemCodec.toJson(items))
    }

    private suspend fun loadData() {
        val entity = db.cycleDao().find(cycleId)
        if (entity == null) {
            ExtraUi.toast(this, R.string.error_entity_null)
            finish()
            return
        }
        cycle = entity
        items.clear()
        items.addAll(InstallmentPlanner.generate(entity, CycleDetailModel.from(entity.data),
            InstallmentCustomCodec.fromJson(entity.customList)))
    }

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        val entries = items.toList()
        Page(getString(R.string.cycle_installment_detail), actions = {
            if (!preview && cycle != null) RoundAction(R.drawable.ic_ui_edit, "编辑分期") {
                startActivityForResult(InstallmentCreateActivity.create(this@InstallmentDetailActivity, cycleId, -1L, repay), REQUEST_EDIT)
            }
        }, bottomBar = {
            if (preview) FormButtons(if (editMode) "保存修改" else "创建分期", save = ::savePreview)
        }) {
            if (entries.isEmpty()) return@Page
            item {
                LedgerCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (repay) "账单分期" else "消费分期", fontWeight = FontWeight.SemiBold,
                                fontSize = 17.sp, color = colors.onSurface)
                            Spacer(Modifier.weight(1f))
                            Text("共 " + entries.size + " 期", color = colors.primary, fontSize = 14.sp)
                        }
                        Totals("总金额", entries)
                        if (!preview) {
                            Totals("已入账", entries.take(addCount))
                            Totals("未入账", entries.drop(addCount))
                            Row(Modifier.fillMaxWidth().padding(top = 15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilledTonalButton(onClick = {
                                    DetailListActivity.startForCycle(this@InstallmentDetailActivity, cycleId, installment = true)
                                }, modifier = Modifier.weight(1f)) {
                                    Text("查看明细")
                                }
                                val current = cycle
                                if (current != null && !CycleSchedule.isFinished(current)) {
                                    FilledTonalButton(onClick = ::confirmRepay, modifier = Modifier.weight(1f)) {
                                        Text("提前结清")
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (preview) item {
                DismissibleNotice("show_installment_edit_tip", "点按期次可修改本金和手续费",
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp), R.drawable.ic_ui_edit)
            }
            itemsIndexed(entries) { index, entry ->
                val posted = index < addCount
                val status = when {
                    posted && preview -> "跳过入账"
                    posted -> "已入账"
                    preview && entry.hasCustom -> "已调整"
                    preview -> ""
                    else -> "待入账"
                }
                val color = if (posted) colors.primary else Color(DetailFormat.amountColor(
                    this@InstallmentDetailActivity, DetailEntity.TYPE_SPEEDING, 0, false))
                val click = if (preview) Modifier.clickable { editItem(index) } else Modifier
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(19.dp)).background(colors.surfaceContainer).then(click)
                    .padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("第 " + (index + 1) + " 期", fontSize = 16.sp, fontWeight = FontWeight.Medium,
                            color = colors.onSurface)
                        if (status.isNotEmpty()) Text(status, Modifier.padding(start = 8.dp), fontSize = 12.sp,
                            color = if (posted || entry.hasCustom) colors.primary else colors.onSurfaceVariant)
                        AmountLabel("-" + money(entry.total), Modifier.weight(1f).padding(start = 8.dp), 18.sp, color, TextAlign.End)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Text(ExtraUi.dateText(entry.time), fontSize = 13.sp, color = colors.onSurfaceVariant)
                        val fee = if (entry.handlingFee > 0) "手续费 " + money(entry.handlingFee) else "无手续费"
                        Text("本金 " + money(entry.amount) + "  ·  " + fee, Modifier.weight(1f).padding(start = 6.dp),
                            textAlign = TextAlign.End, fontSize = 13.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    @Composable
    private fun Totals(label: String, entries: List<InstallmentItem>) {
        val colors = MaterialTheme.colorScheme
        val principal = ExtraRounding.round(entries.sumOf { it.amount })
        val fee = ExtraRounding.round(entries.sumOf { it.handlingFee })
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Metric(label, principal + fee, colors.primary)
            Metric("本金", principal, colors.onSurface)
            Metric("手续费", fee, colors.onSurface)
        }
    }

    @Composable
    private fun RowScope.Metric(label: String, value: Double, tint: Color) {
        Column(Modifier.weight(1f)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            AmountLabel(money(value), Modifier.fillMaxWidth().padding(top = 4.dp), 21.sp, tint)
        }
    }

    private fun money(value: Double) = ExtraRounding.plain(ExtraRounding.round(value))

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_EDIT && resultCode == Activity.RESULT_OK) {
            finish()
        }
    }

    // ---------------- 单期编辑（预览态） ----------------

    private fun InstallmentItem.resetAmounts() = copy(customPrincipal = -1.0, customFee = -1.0)

    private fun editItem(position: Int) {
        val entry = items.getOrNull(position) ?: return
        showLedgerPicker { close ->
            var principal by remember { mutableStateOf(money(entry.amount)) }
            var fee by remember { mutableStateOf(money(entry.handlingFee)) }
            fun parse(value: String) = value.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
            val amount = parse(principal)
            val charge = parse(fee)
            PickerPanel("编辑第 " + (position + 1) + " 期", close, actions = {
                PickerLink("重置") { items[position] = entry.resetAmounts(); close() }
            }) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyField("本金", principal) { principal = it }
                    MoneyField("手续费", fee) { fee = it }
                    if (amount == null || charge == null) {
                        Text("请输入有效的本金和手续费", color = MaterialTheme.colorScheme.error)
                    }
                }
                PickerConfirm("保存本期") {
                    if (amount != null && charge != null) {
                        items[position] = entry.copy(customPrincipal = ExtraRounding.round(amount), customFee = ExtraRounding.round(charge))
                        close()
                    }
                }
            }
        }
    }

    private fun savePreview() {
        var principal = 0.0
        var fee = 0.0
        items.forEach {
            principal += it.amount
            fee += it.handlingFee
        }
        principal = ExtraRounding.round(principal)
        fee = ExtraRounding.round(fee)
        val currentTotal = ExtraRounding.round(principal + fee)
        val expectedTotal = ExtraRounding.round(sumAmount + sumFee)
        if (currentTotal != expectedTotal) {
            val message = getString(
                R.string.cycle_installment_edit_tip_amount,
                money(currentTotal), money(principal), money(fee),
                money(expectedTotal), money(sumAmount), money(sumFee)
            )
            showLedgerMessage(getText(R.string.cycle_installment_edit_tip_amount_title), message,
                other = "全部重置", onOther = {
                    items.indices.forEach { index -> items[index] = items[index].resetAmounts() }
                }, onConfirm = ::finishWithResult)
            return
        }
        finishWithResult()
    }

    private fun finishWithResult() {
        val customs = items.mapNotNull { item ->
            if (!item.hasCustom) {
                null
            } else {
                InstallmentCustom(
                    index = item.index, amount = item.amount, fee = item.handlingFee
                )
            }
        }
        val data = Intent()
        data.putExtra(EXTRA_RESULT_CUSTOM, InstallmentCustomCodec.toJson(customs))
        setResult(Activity.RESULT_OK, data)
        finish()
    }

    // ---------------- 提前结清 / 查看明细 ----------------

    private fun confirmRepay() {
        val current = cycle ?: return
        if (CycleSchedule.isFinished(current)) {
            ExtraUi.toast(this, R.string.cycle_installment_repay_success)
            return
        }
        val (principal, fee) = InstallmentPlanner.unpaid(items, current.addCount)
        val message = getString(
            R.string.cycle_installment_repay_tip, money(ExtraRounding.round(principal + fee))
        )
        ExtraUi.confirm(
            this,
            getString(R.string.cycle_installment_detail_repay),
            message,
            getString(R.string.action_confirm)
        ) {
            lifecycleScope.launch {
                val ok = db.withTransaction { CycleExtraRunner(db).repay(current.id) }
                ExtraUi.toast(
                    this@InstallmentDetailActivity,
                    if (ok) R.string.cycle_installment_repay_success else R.string.cycle_error
                )
                loadData()
            }
        }
    }

    companion object {

        private const val REQUEST_EDIT = 0

        private const val EXTRA_ITEMS = "init"
        private const val EXTRA_CYCLE_ID = "init2"
        private const val EXTRA_ADD_COUNT = "init3"
        private const val EXTRA_SUM_AMOUNT = "init5"
        private const val EXTRA_SUM_FEE = "init6"
        private const val EXTRA_EDIT = "init7"
        private const val EXTRA_REPAY = "init8"

        /** 返回：自定义每期金额 JSON（[InstallmentCustomCodec]）。 */
        const val EXTRA_RESULT_CUSTOM = "result"

        /** 预览态入口（与原版 InstallmentDetailActivity.create 参数对应）。 */
        fun create(
            context: Context,
            items: List<InstallmentItem>,
            addCount: Int,
            sumAmount: Double,
            sumFee: Double,
            editMode: Boolean,
            repay: Boolean
        ): Intent {
            val intent = Intent(context, InstallmentDetailActivity::class.java)
            intent.putExtra(EXTRA_ITEMS, InstallmentItemCodec.toJson(items))
            intent.putExtra(EXTRA_ADD_COUNT, addCount)
            intent.putExtra(EXTRA_SUM_AMOUNT, sumAmount)
            intent.putExtra(EXTRA_SUM_FEE, sumFee)
            intent.putExtra(EXTRA_EDIT, editMode)
            intent.putExtra(EXTRA_REPAY, repay)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        /** 查看已有分期任务。 */
        fun start(context: Context, cycleId: Long) {
            val intent = Intent(context, InstallmentDetailActivity::class.java)
            intent.putExtra(EXTRA_CYCLE_ID, cycleId)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
