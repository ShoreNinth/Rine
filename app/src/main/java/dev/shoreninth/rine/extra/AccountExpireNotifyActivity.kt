package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.pickLedgerDate
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.databinding.AccountExpireNotifyActivityBinding
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 到期提醒（原版 AccountExpireNotifyActivity + account_expire_notify_activity.xml）。
 *
 * 直接写 AccountEntity.expireDate / expireShowOnly：
 * 开启后首页账户行显示「N 天后到期」，expireShowOnly 控制是否只在 100 天内显示。
 */
class AccountExpireNotifyActivity : XxSettingActivity() {

    private lateinit var binding: AccountExpireNotifyActivityBinding

    private var accountId = 0L
    private var account: AccountEntity? = null
    private var expireDate: Long = 0L

    private val database: AppDatabase get() = AppDatabase.get(this)

    override fun initContentView() {
        binding = AccountExpireNotifyActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        accountId = intent.getLongExtra(EXTRA_ID, -1L)
        toolbar.title = getString(R.string.account_create_expire_title)
        binding.tvTip.autoVisibility(KEY_TIP)

        binding.ckbOpen.setOnCheckedChangeListener { _, _ -> updateView() }
        binding.tvType.setOnClickListener { chooseShowType() }
        binding.tvExpire.setOnClickListener { chooseDate() }
        binding.tvSubYear.setOnClickListener { shift(years = -1) }
        binding.tvAddYear.setOnClickListener { shift(years = 1) }
        binding.tvSubMonth.setOnClickListener { shift(months = -1) }
        binding.tvAddMonth.setOnClickListener { shift(months = 1) }
        binding.btnSave.setOnClickListener { save() }

        lifecycleScope.launch { load() }
    }

    private suspend fun load() {
        val found = ExtraAccountStore(database).account(accountId)
        if (found == null) {
            finish()
            return
        }
        account = found
        expireDate = found.expireDate
        binding.ckbOpen.setCheckedWithoutAnim(found.expireDate > 0L)
        updateType()
        updateTime()
        updateView()
    }

    // ---------------- 展示 ----------------

    private fun updateType() {
        val names = resources.getStringArray(R.array.account_create_expire_ckb_simple)
        val index = if (account?.expireShowOnly == true) 1 else 0
        binding.tvType.setText(names.getOrElse(index) { "" })
    }

    private fun updateTime() {
        binding.tvExpire.setText(if (expireDate <= 0L) "无" else formatDate(expireDate))
        updatePreview()
    }

    private fun updatePreview() {
        val open = binding.ckbOpen.getSwitch().isChecked
        if (!open || expireDate <= 0L) {
            binding.tvPreview.visibility = View.GONE
            return
        }
        binding.tvPreview.visibility = View.VISIBLE
        val days = ((DateUtils.dayStart(expireDate) - DateUtils.dayStart(System.currentTimeMillis())) / DAY).toInt()
        val date = formatDate(expireDate)
        binding.tvPreview.text = when {
            days > 0 -> getString(R.string.account_create_expire_tip, date, days)
            days == 0 -> getString(R.string.account_create_expire_tip3, date)
            else -> getString(R.string.account_create_expire_tip2, date)
        }
    }

    private fun updateView() {
        val open = binding.ckbOpen.getSwitch().isChecked
        val visibility = if (open) View.VISIBLE else View.GONE
        binding.tvType.visibility = visibility
        binding.tvExpire.visibility = visibility
        binding.chipGroup.visibility = visibility
        updatePreview()
        if (!open) binding.tvPreview.visibility = View.GONE
    }

    // ---------------- 交互 ----------------

    private fun chooseShowType() {
        val names = resources.getStringArray(R.array.account_create_expire_ckb)
        val current = if (account?.expireShowOnly == true) 1 else 0
        chooseOne(getString(R.string.account_create_expire_ckb_title), names.toList(), current) { which ->
            account = account?.copy(expireShowOnly = which == 1)
            updateType()
        }
    }

    private fun chooseDate() {
        pickLedgerDate(expireDate) {
            expireDate = dev.shoreninth.rine.core.util.DateUtils.dayStart(it)
            updateTime()
        }
    }

    private fun shift(years: Int = 0, months: Int = 0) {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = if (expireDate > 0L) expireDate else System.currentTimeMillis()
        if (years != 0) calendar.add(Calendar.YEAR, years)
        if (months != 0) calendar.add(Calendar.MONTH, months)
        expireDate = calendar.timeInMillis
        updateTime()
    }

    private fun save() {
        val entity = account ?: return
        val open = binding.ckbOpen.getSwitch().isChecked
        if (open && expireDate <= 0L) {
            android.widget.Toast.makeText(
                this,
                getString(R.string.account_create_expire_error),
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }
        lifecycleScope.launch {
            ExtraAccountStore(database).update(
                entity.copy(
                    expireDate = if (open) expireDate else 0L,
                    expireShowOnly = entity.expireShowOnly
                )
            )
            setResult(RESULT_OK)
            finish()
        }
    }

    private fun formatDate(time: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(time))

    companion object {
        private const val EXTRA_ID = "init"
        private const val KEY_TIP = "account_expire_notify_tip"
        private const val DAY = 24L * 60L * 60L * 1000L

        fun create(context: Context, accountId: Long): Intent =
            Intent(context, AccountExpireNotifyActivity::class.java).putExtra(EXTRA_ID, accountId)

        fun start(context: Context, accountId: Long) {
            context.startActivity(create(context, accountId))
        }
    }
}
