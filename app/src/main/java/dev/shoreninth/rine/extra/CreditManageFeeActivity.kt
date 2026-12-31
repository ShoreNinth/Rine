package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.showLedgerPicker
import dev.shoreninth.rine.ui.AmountPanel
import dev.shoreninth.rine.ui.NumberInputPanel
import androidx.compose.ui.text.input.KeyboardType
import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.pickLedgerDate
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.CreditManageFeeActivityBinding
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 信用卡年费管理（原版 CreditManageFeeActivity + credit_manage_fee_activity.xml，
 * 数据来自 CreditManageFeeEntity → 本工程存 app_config，见 [ExtraCreditFeeStore]）。
 *
 * 免年费规则三种：累计交易次数 / 累计交易金额 / 累计交易月数；
 * 预览文案按当前周期（起始日起每满一年一个周期）生成。
 */
class CreditManageFeeActivity : XxSettingActivity() {

    private lateinit var binding: CreditManageFeeActivityBinding

    private var accountId = 0L
    private var entity = ExtraCreditFee()

    private val database: AppDatabase get() = AppDatabase.get(this)

    override fun initContentView() {
        binding = CreditManageFeeActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        accountId = intent.getLongExtra(EXTRA_ID, -1L)
        toolbar.title = getString(R.string.credit_fee_label)

        binding.ckbOpen.setOnCheckedChangeListener { _, checked ->
            binding.layoutSetting.visibility = if (checked) View.VISIBLE else View.GONE
        }
        binding.tvStartDate.setOnClickListener { chooseStartDate() }
        binding.tvType.setOnClickListener { chooseType() }
        binding.tvValue.setOnClickListener { inputValue() }
        binding.btnSave.setOnClickListener { save() }

        lifecycleScope.launch { load() }
    }

    private suspend fun load() {
        if (ExtraAccountStore(database).account(accountId) == null) {
            finish()
            return
        }
        val saved = ExtraCreditFeeStore.load(database, accountId)
        entity = saved ?: ExtraCreditFee(startTime = System.currentTimeMillis())
        binding.ckbOpen.setCheckedWithoutAnim(saved != null)
        binding.layoutSetting.visibility = if (saved != null) View.VISIBLE else View.GONE
        binding.tvStartDate.setText(formatDate(entity.startTime))
        updateType()
        updatePreview()
    }

    // ---------------- 展示 ----------------

    private fun typeName(): String {
        val names = resources.getStringArray(R.array.credit_fee_type)
        return names.getOrElse(entity.type) { names.first() }
    }

    /** 规则值的展示（原版 getValue()）。 */
    private fun valueText(): String = when (entity.type) {
        ExtraCreditFee.TYPE_COUNT -> getString(R.string.credit_fee_sum_count_value, entity.value.toInt())
        ExtraCreditFee.TYPE_MONTH -> getString(R.string.credit_fee_sum_month_value, entity.value.toInt())
        else -> AmountUtils.trim(entity.value)
    }

    private fun updateType() {
        binding.tvType.setText(typeName())
        binding.tvValue.setTitle(
            when (entity.type) {
                ExtraCreditFee.TYPE_COUNT -> R.string.credit_fee_sum_count
                ExtraCreditFee.TYPE_MONTH -> R.string.credit_fee_sum_month
                else -> R.string.credit_fee_sum_amount
            }
        )
        binding.tvValue.setText(valueText())
    }

    private fun updatePreview() {
        val start = if (entity.startTime > 0L) entity.startTime else System.currentTimeMillis()
        val periodStart = ExtraCreditFeeStore.currentPeriodStart(entity.copy(startTime = start))
        val periodEnd = ExtraCreditFeeStore.periodEnd(periodStart)
        val prefix = if (entity.startTime > System.currentTimeMillis()) {
            getString(R.string.credit_fee_preview_no_start, formatDate(periodStart)) + "\n\n"
        } else {
            ""
        }
        binding.tvPreview.text = if (entity.type == ExtraCreditFee.TYPE_MONTH) {
            prefix + getString(
                R.string.credit_fee_preview_month,
                formatDate(periodStart),
                formatDate(periodEnd),
                entity.value.toInt()
            )
        } else {
            prefix + getString(
                R.string.credit_fee_preview,
                formatDate(periodStart),
                formatDate(periodEnd),
                typeName(),
                valueText()
            )
        }
    }

    // ---------------- 交互 ----------------

    private fun chooseStartDate() {
        pickLedgerDate(entity.startTime) {
            entity = entity.copy(startTime = dev.shoreninth.rine.core.util.DateUtils.dayStart(it))
            binding.tvStartDate.setText(formatDate(entity.startTime))
            updatePreview()
        }
    }

    private fun chooseType() {
        val names = resources.getStringArray(R.array.credit_fee_type)
        chooseOne(getString(R.string.credit_fee_type), names.toList(), entity.type) { which ->
            // 原版 setType：金额规则默认 3000，其余默认 6
            entity = entity.copy(
                type = which,
                value = if (which == ExtraCreditFee.TYPE_AMOUNT) 3000.0 else 6.0
            )
            updateType()
            updatePreview()
        }
    }

    private fun inputValue() {
        fun update(value: Double) {
            entity = entity.copy(value = value)
            updateType()
            updatePreview()
        }
        showLedgerPicker { close ->
            if (entity.type == ExtraCreditFee.TYPE_AMOUNT) {
                AmountPanel(getString(R.string.credit_fee_sum_amount_hint), entity.value, close, save = ::update)
            } else {
                val title = if (entity.type == ExtraCreditFee.TYPE_COUNT) R.string.credit_fee_sum_count_hint
                    else R.string.credit_fee_sum_month_hint
                NumberInputPanel(getString(title), entity.value.toInt().toString(), close, hint = "0",
                    keyboard = KeyboardType.Number, error = "请输入有效整数",
                    parse = { it.toIntOrNull()?.takeIf { count -> count >= 0 } }, save = { update(it.toDouble()) })
            }
        }
    }

    private fun save() {
        lifecycleScope.launch {
            if (binding.ckbOpen.getSwitch().isChecked) {
                ExtraCreditFeeStore.save(database, accountId, entity)
            } else {
                ExtraCreditFeeStore.delete(database, accountId)
            }
            setResult(RESULT_OK)
            finish()
        }
    }

    private fun formatDate(time: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(time))

    companion object {
        private const val EXTRA_ID = "init"

        fun create(context: Context, accountId: Long): Intent =
            Intent(context, CreditManageFeeActivity::class.java).putExtra(EXTRA_ID, accountId)

        fun start(context: Context, accountId: Long) {
            context.startActivity(create(context, accountId))
        }
    }
}
