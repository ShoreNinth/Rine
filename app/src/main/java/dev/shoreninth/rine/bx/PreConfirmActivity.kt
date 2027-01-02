package dev.shoreninth.rine.bx

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.FormButtons
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.widget.keyboard.KeyboardWidget
import dev.shoreninth.rine.widget.keyboard.OnKbConfirmListener
import dev.shoreninth.rine.widget.keyboard.OnKbTextChangeListener
import kotlinx.coroutines.launch

/**
 * 收款 / 付款确认（原版 com.cxincx.xxjz.detail.PreIncomeConfirmActivity）。
 *
 * - 单笔：底部数字键盘可直接改本次收款/付款金额（不足额时剩余部分保留为未结清明细）
 * - 多笔：金额固定为所选合计，显示「合并为一笔明细」复选框和确认按钮（键盘隐藏）
 * - 确认页合计不减退款（原版 PreIncomeConfirmViewModel.java:92,102）；
 *   带 BxRelinkParams（改记）时金额/账户/日期由参数覆盖（:96-101）
 *
 * 保存逻辑见 [BxRepository.settlePre]：未结清明细转为普通明细（isPre=false）。
 */
class PreConfirmActivity : LedgerPage() {

    private lateinit var repository: BxRepository

    private var ids: List<Long> = emptyList()
    private var details: List<DetailEntity> = emptyList()
    private var accounts: List<AccountEntity> = emptyList()
    private var accountId: Long = 0L
    private var time: Long = System.currentTimeMillis()
    private var amount: Double = 0.0
    private var speeding: Boolean = false

    /** 原版 PreIncomeConfirmViewModel：改记携带的 BxParams（金额/账户/日期预填）。 */
    private var relink: BxRelinkParams? = null

    private var keyboard: KeyboardWidget? = null
    private var loaded = false

    // ---- UI state（原版直接操作 View，这里全部 state 驱动） ----
    private var amountText by mutableStateOf("")
    private var accountText by mutableStateOf("")
    private var dateText by mutableStateOf("")
    private var timeText by mutableStateOf("")
    private var mergeChecked by mutableStateOf(false)
    private var multi by mutableStateOf(false)
    private var saving by mutableStateOf(false)

    /** speeding 时全套文案切换（原版逐个 setText 的资源 id）。 */
    private val titleRes get() = if (speeding) R.string.pre_speeding_confirm else R.string.pre_income_confirm
    private val amountTitleRes get() = if (speeding) R.string.pre_amount_speeding else R.string.pre_amount_income
    private val accountTitleRes get() = if (speeding) R.string.pre_account_speeding else R.string.pre_account_income
    private val dateTitleRes get() = if (speeding) R.string.pre_speeding_date else R.string.pre_income_date
    private val timeTitleRes get() = if (speeding) R.string.pre_speeding_time else R.string.pre_income_time
    private val accountNoneRes get() = if (speeding) R.string.pre_speeding_account_none else R.string.pre_account_none

    override fun onCreate(savedInstanceState: Bundle?) {
        repository = BxRepository(this)
        ids = intent.getLongArrayExtra(EXTRA_IDS)?.toList().orEmpty()
        speeding = intent.getBooleanExtra(EXTRA_SPEEDING, false)
        relink = BxRelinkParams.from(intent)
        relink?.time?.takeIf { it > 0L }?.let { time = it }
        super.onCreate(savedInstanceState)
        renderDate()
        lifecycleScope.launch {
            details = repository.details(ids).filter { it.isPre && !it.isDelete }.sortedBy { it.time }
            accounts = repository.accounts()
            if (details.isEmpty()) {
                BxUi.toast(this@PreConfirmActivity, R.string.pre_income_empty)
                finish()
                return@launch
            }
            // 原版 PreIncomeConfirmViewModel.java:92,102：确认页合计不减退款；
            // 带 BxParams（改记）时金额/账户改由参数覆盖（:96-101）。
            val total = BxFormat.round(details.sumOf { BxFormat.preAmount(it) })
            amount = relink?.amount ?: total
            accountId = relink?.accountId?.takeIf { it > 0L }
                ?: details.firstOrNull()?.accountId
                ?: 0L
            renderAccount()
            amountText = BxFormat.plain(amount)
            multi = details.size > 1
            if (multi) {
                // 多笔：固定合计金额，可选合并为一笔（原版 PreIncomeConfirmActivity.java:97 → detail/g.java:105：
                // 多笔金额不可改，点了提示）
                mergeChecked = false
            } else {
                keyboard?.setInitValue(BxFormat.plain(amount))
            }
            loaded = true
        }
    }

    @Composable
    override fun Content() {
        Box(Modifier.fillMaxSize()) {
            Page(
                getString(titleRes),
                bottomBar = {
                    if (multi) {
                        // 多笔：确认按钮（原版 btn_save）
                        FormButtons(stringResource(R.string.action_confirm), save = ::save)
                    } else {
                        // 单笔：底部数字键盘（原 KeyboardWidget 经 AndroidView 保留，含计算器能力）
                        AndroidView(
                            factory = { ctx ->
                                KeyboardWidget(ctx).apply {
                                    setType(2)
                                    setKbOnTextChangeListener(object : OnKbTextChangeListener {
                                        override fun onTextChange(value: String) =
                                            this@PreConfirmActivity.onTextChange(value)
                                    })
                                    setKbOnConfirmListener(object : OnKbConfirmListener {
                                        override fun onConfirm(recreate: Boolean, fromCalculator: Boolean) =
                                            save()
                                    })
                                    if (loaded) setInitValue(BxFormat.plain(amount))
                                    keyboard = this
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            ) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            stringResource(amountTitleRes),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp
                        )
                        Text(
                            amountText,
                            Modifier.padding(top = 4.dp)
                                .clickable(enabled = loaded) {
                                    // 原版：多笔金额不可改（PreIncomeConfirmActivity.java:97 → detail/g.java:105），
                                    // 单笔提示用键盘输入（:108 → detail/u0.java case 1）
                                    BxUi.toast(
                                        this@PreConfirmActivity,
                                        if (multi) {
                                            if (speeding) R.string.pre_amount_speeding_not_support
                                            else R.string.pre_amount_income_not_support
                                        } else R.string.detail_refund_amount_tip
                                    )
                                },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                item {
                    LedgerCard(Modifier.padding(horizontal = 12.dp)) {
                        ArrowPreference(
                            title = stringResource(accountTitleRes),
                            endActions = { ValueText(accountText) },
                            onClick = { pickAccount() }
                        )
                    }
                }
                item {
                    LedgerCard(Modifier.padding(horizontal = 12.dp).padding(top = 12.dp)) {
                        ArrowPreference(
                            title = stringResource(dateTitleRes),
                            endActions = { ValueText(dateText) },
                            onClick = { pickDate() }
                        )
                        ArrowPreference(
                            title = stringResource(timeTitleRes),
                            endActions = { ValueText(timeText) },
                            onClick = { pickTime() }
                        )
                        // 多笔才出现的合并复选框（原版 ckb）
                        if (multi) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = mergeChecked,
                                    onCheckedChange = { mergeChecked = it }
                                )
                                Text(
                                    stringResource(
                                        R.string.pre_income_one,
                                        if (speeding) "付款" else "收款"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }
            // 保存中遮罩（原版 showLoadingDialog(R.string.doing)）
            if (saving) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
            }
        }
    }

    // ---------------- 金额 / 账户 / 时间 ----------------

    private fun onTextChange(value: String) {
        amount = BxFormat.parseAmount(value)
        amountText = value
    }

    private fun renderAccount() {
        val account = accounts.firstOrNull { it.id == accountId }
        accountText = account?.name ?: getString(accountNoneRes)
    }

    private fun renderDate() {
        dateText = BxFormat.dateText(time)
        timeText = BxFormat.timeText(time)
    }

    private fun pickAccount() {
        BxUi.showAccountPicker(this, accounts, accountId, accountTitleRes) { account ->
            accountId = account.id
            renderAccount()
        }
    }

    private fun pickDate() {
        BxUi.pickDate(this, time) { value ->
            time = value
            renderDate()
        }
    }

    private fun pickTime() {
        BxUi.pickTime(this, time) { value ->
            time = value
            renderDate()
        }
    }

    @Composable
    private fun ValueText(text: String) {
        Text(
            text,
            Modifier.padding(end = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            maxLines = 1
        )
    }

    // ---------------- 保存 ----------------

    private fun save() {
        if (!loaded) return
        if (accountId <= 0L) {
            // 原版 PreIncomeConfirmActivity.java:24-38 —— 账户为空只在账户行回显「未选择」，不弹 toast
            accountText = getString(accountNoneRes)
            return
        }
        if (amount <= 0.0) {
            BxUi.toast(this, R.string.budget_create_tip_amount)
            return
        }
        val merge = multi && mergeChecked
        saving = true
        lifecycleScope.launch {
            val result = repository.settlePre(ids, amount, accountId, time, merge)
            saving = false
            if (result.success) {
                BxUi.toast(
                    this@PreConfirmActivity,
                    if (speeding) R.string.pre_speeding_success else R.string.pre_income_success
                )
                finish()
            } else {
                BxUi.toast(this@PreConfirmActivity, result.message)
            }
        }
    }

    companion object {
        const val EXTRA_IDS = "init"
        const val EXTRA_SPEEDING = "init2"

        fun start(context: Context, ids: LongArray, speeding: Boolean, relink: BxRelinkParams? = null) {
            val intent = Intent(context, PreConfirmActivity::class.java)
                .putExtra(EXTRA_IDS, ids)
                .putExtra(EXTRA_SPEEDING, speeding)
            BxRelinkParams.put(intent, relink)
            if (context !is android.app.Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
