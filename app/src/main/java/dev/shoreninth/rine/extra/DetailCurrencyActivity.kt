package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.showLedgerPicker
import dev.shoreninth.rine.ui.AmountPanel
import dev.shoreninth.rine.ui.chooseOne
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.DetailCurrencyActivityBinding
import kotlinx.coroutines.launch

/**
 * 明细币种 / 汇率 / 折算金额（原版 detail/widget/DetailCurrencyActivity +
 * detail_currency_activity.xml + DetailCurrencyViewModel）。
 *
 * 三个金额口径：
 * - 币种金额（明细记录的原始金额，[currency] 币种）；
 * - 折合本位币金额（本位币由账本决定）；
 * - 折合账户币种金额（付款 / 收款账户各自的币种）。
 * 保存回传 result(金额) / result2(币种金额) / result3(币种) / result4 / result5(账户金额)。
 */
class DetailCurrencyActivity : XxSettingActivity() {

    private lateinit var binding: DetailCurrencyActivityBinding
    private lateinit var table: ExtraCurrencyTable

    private var amount = 0.0
    private var currencyAmount = 0.0
    private var currency = 0
    private var accountCurrency = 0
    private var accountCurrency2 = 0
    private var accountAmount = 0.0
    private var accountAmount2 = 0.0
    private var detailType = 0

    override fun initContentView() {
        binding = DetailCurrencyActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        readExtras()
        toolbar.title = getString(R.string.currency_detail)

        binding.layoutCurrencyAmount.setOnClickListener {
            inputAmount(R.string.currency_detail_currency_amount, currencyAmount) {
                setCurrencyAmount(it)
            }
        }
        binding.layoutCurrency.setOnClickListener { chooseCurrency() }
        binding.layoutAmount.setOnClickListener {
            inputAmount(R.string.currency_detail_amount, amount) { setAmount(it) }
        }
        binding.layoutAccountAmount.setOnClickListener {
            inputAmount(R.string.currency_detail_amount1, accountAmount) { setAccountAmount(it) }
        }
        binding.layoutAccountAmount2.setOnClickListener {
            inputAmount(R.string.currency_detail_amount1, accountAmount2) { setAccountAmount2(it) }
        }
        binding.btnSave.setOnClickListener { save() }

        lifecycleScope.launch { load() }
    }

    private fun readExtras() {
        amount = intent.getDoubleExtra(EXTRA_AMOUNT, 0.0)
        currencyAmount = intent.getDoubleExtra(EXTRA_CURRENCY_AMOUNT, 0.0)
        currency = intent.getIntExtra(EXTRA_CURRENCY, 0)
        accountCurrency = intent.getIntExtra(EXTRA_ACCOUNT_CURRENCY, 0)
        accountCurrency2 = intent.getIntExtra(EXTRA_ACCOUNT_CURRENCY2, 0)
        accountAmount = intent.getDoubleExtra(EXTRA_ACCOUNT_AMOUNT, 0.0)
        accountAmount2 = intent.getDoubleExtra(EXTRA_ACCOUNT_AMOUNT2, 0.0)
        detailType = intent.getIntExtra(EXTRA_DETAIL_TYPE, 0)
    }

    private suspend fun load() {
        table = ExtraCurrencyTable.load(AppDatabase.get(this), Settings.get(this))
        bindTitles()
        bindValues()
        updateVisibility()
    }

    private fun bindTitles() {
        binding.layoutAmount.setTitle(
            getString(R.string.currency_detail_amount, table.entity(table.baseCurrencyId).code)
        )
        binding.layoutAccountAmount.setTitle(
            getString(R.string.currency_detail_amount1, table.entity(accountCurrency).code)
        )
        binding.layoutAccountAmount2.setTitle(
            getString(R.string.currency_detail_amount1, table.entity(accountCurrency2).code)
        )
    }

    private fun bindValues() {
        binding.layoutCurrency.setText(table.nameOf(currency))
        binding.layoutCurrencyAmount.setText(AmountUtils.trim(currencyAmount))
        binding.layoutAmount.setText(AmountUtils.trim(amount))
        binding.layoutAccountAmount.setText(AmountUtils.trim(accountAmount))
        binding.layoutAccountAmount2.setText(AmountUtils.trim(accountAmount2))
    }

    /** 可见性规则对齐原版 updateView。 */
    private fun updateVisibility() {
        binding.layoutAmount.visibility =
            if (table.isBase(currency)) View.GONE else View.VISIBLE
        binding.layoutAccountAmount.visibility =
            if (currency == accountCurrency || table.isBase(accountCurrency)) View.GONE else View.VISIBLE
        binding.layoutAccountAmount2.visibility =
            if (singleAccount(detailType)) {
                View.GONE
            } else if (currency == accountCurrency2 || table.isBase(accountCurrency2)) {
                View.GONE
            } else {
                View.VISIBLE
            }
    }

    // ---------------- 联动（原版 DetailCurrencyViewModel 的 setter 口径） ----------------

    private fun setCurrencyAmount(value: Double) {
        currencyAmount = value
        amount = table.toBase(value, currency)
        accountAmount = table.convert(value, currency, accountCurrency)
        accountAmount2 = table.convert(value, currency, accountCurrency2)
        bindValues()
    }

    private fun setAmount(value: Double) {
        amount = value
        if (table.isBase(accountCurrency)) accountAmount = value
        if (table.isBase(accountCurrency2)) accountAmount2 = value
        bindValues()
    }

    private fun setAccountAmount(value: Double) {
        accountAmount = value
        if (table.isBase(accountCurrency)) amount = value
        if (accountCurrency == accountCurrency2) accountAmount2 = value
        bindValues()
    }

    private fun setAccountAmount2(value: Double) {
        accountAmount2 = value
        if (table.isBase(accountCurrency2)) amount = value
        if (accountCurrency == accountCurrency2) accountAmount = value
        bindValues()
    }

    private fun setCurrency(id: Int) {
        currency = id
        setCurrencyAmount(currencyAmount)
        updateVisibility()
    }

    // ---------------- 交互 ----------------

    private fun chooseCurrency() {
        if (!this::table.isInitialized) return
        lifecycleScope.launch {
            val used = AppDatabase.get(this@DetailCurrencyActivity).currencyDao().all()
                .filter { it.use }
                .map { ExtraCurrency(it.id.toInt(), it.name, it.code, it.rate) }
            val items = ExtraCurrencyTable.selectable(table, used)
            if (items.isEmpty()) return@launch
            val titles = items.map { it.name + " " + it.code }.toTypedArray()
            val current = items.indexOfFirst { it.id == currency }.coerceAtLeast(0)
            chooseOne(getString(R.string.currency_dialog_title), titles.toList(), current) { which ->
                setCurrency(items[which].id)
            }
        }
    }

    private fun inputAmount(titleRes: Int, initial: Double, onConfirm: (Double) -> Unit) {
        showLedgerPicker { close ->
            AmountPanel(getString(titleRes), initial, close) { value ->
                if (this::table.isInitialized) onConfirm(ExtraCurrencyTable.round(value))
            }
        }
    }

    private fun save() {
        if (!this::table.isInitialized) return
        val zero = currencyAmount > 0.0 &&
            (amount == 0.0 || accountAmount == 0.0 || accountAmount2 == 0.0)
        if (zero) {
            Toast.makeText(this, getString(R.string.detail_amount_paste_error2), Toast.LENGTH_SHORT).show()
            return
        }
        val data = Intent()
            .putExtra(EXTRA_RESULT_AMOUNT, amount)
            .putExtra(EXTRA_RESULT_CURRENCY_AMOUNT, currencyAmount)
            .putExtra(EXTRA_RESULT_CURRENCY, currency)
            .putExtra(EXTRA_RESULT_ACCOUNT_AMOUNT, accountAmount)
            .putExtra(EXTRA_RESULT_ACCOUNT_AMOUNT2, accountAmount2)
        setResult(Activity.RESULT_OK, data)
        finish()
    }

    companion object {
        private const val EXTRA_AMOUNT = "init"
        private const val EXTRA_CURRENCY_AMOUNT = "init2"
        private const val EXTRA_CURRENCY = "init3"
        private const val EXTRA_ACCOUNT_CURRENCY = "init4"
        private const val EXTRA_ACCOUNT_CURRENCY2 = "init5"
        private const val EXTRA_ACCOUNT_AMOUNT = "init6"
        private const val EXTRA_ACCOUNT_AMOUNT2 = "init7"
        private const val EXTRA_DETAIL_TYPE = "init8"

        const val EXTRA_RESULT_AMOUNT = "result"
        const val EXTRA_RESULT_CURRENCY_AMOUNT = "result2"
        const val EXTRA_RESULT_CURRENCY = "result3"
        const val EXTRA_RESULT_ACCOUNT_AMOUNT = "result4"
        const val EXTRA_RESULT_ACCOUNT_AMOUNT2 = "result5"

        /** 只有一个账户的明细类型（支出 / 收入 / 系统）：不显示第二个账户金额行。 */
        private fun singleAccount(detailType: Int): Boolean =
            detailType == 0 || detailType == 1 || detailType == 4

        /** 参数顺序与原版 create() 一致。 */
        fun create(
            context: Context,
            amount: Double,
            currencyAmount: Double,
            currency: Int,
            accountCurrency: Int,
            accountAmount: Double,
            accountCurrency2: Int,
            accountAmount2: Double,
            detailType: Int
        ): Intent = createIntent(context, amount, currencyAmount, currency, accountCurrency,
            accountAmount, accountCurrency2, accountAmount2, detailType)

        /** 便捷入口（不需要回传结果时可直接 start）。 */
        fun start(
            context: Context,
            amount: Double,
            currencyAmount: Double,
            currency: Int,
            accountCurrency: Int,
            accountAmount: Double,
            accountCurrency2: Int,
            accountAmount2: Double,
            detailType: Int
        ) {
            context.startActivity(
                create(context, amount, currencyAmount, currency, accountCurrency,
                    accountAmount, accountCurrency2, accountAmount2, detailType)
            )
        }

        private fun createIntent(
            context: Context,
            amount: Double,
            currencyAmount: Double,
            currency: Int,
            accountCurrency: Int,
            accountAmount: Double,
            accountCurrency2: Int,
            accountAmount2: Double,
            detailType: Int
        ): Intent = Intent(context, DetailCurrencyActivity::class.java).apply {
            putExtra(EXTRA_AMOUNT, amount)
            putExtra(EXTRA_CURRENCY_AMOUNT, currencyAmount)
            putExtra(EXTRA_CURRENCY, currency)
            putExtra(EXTRA_ACCOUNT_CURRENCY, accountCurrency)
            putExtra(EXTRA_ACCOUNT_CURRENCY2, accountCurrency2)
            putExtra(EXTRA_ACCOUNT_AMOUNT, accountAmount)
            putExtra(EXTRA_ACCOUNT_AMOUNT2, accountAmount2)
            putExtra(EXTRA_DETAIL_TYPE, detailType)
        }
    }
}
