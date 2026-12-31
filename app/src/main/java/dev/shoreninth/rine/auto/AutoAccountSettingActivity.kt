package dev.shoreninth.rine.auto

import dev.shoreninth.rine.ui.chooseOne
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.SettingAutoAccountActivityBinding
import kotlinx.coroutines.launch

/**
 * 自动记账默认账户（原版 setting/auto/AutoAccountSettingActivity，布局 setting_auto_account_activity.xml）。
 *
 * 原版把默认账户存在 AccountBookEntity.defaultAccount（按账本）；新工程账本实体没有该字段，
 * 这里改为全局默认账户，存在 AutoSettings 里（识别不到账户时兜底）。
 */
class AutoAccountSettingActivity : XxActivity() {

    private lateinit var binding: SettingAutoAccountActivityBinding
    private val settings by lazy { AutoSettings.get(this) }

    override fun initContentView() {
        binding = SettingAutoAccountActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.auto_account_setting)
        binding.tvAccount.setOnClickListener { pickAccount() }
        binding.tvClear.setOnClickListener {
            settings.defaultAccountId = 0L
            updateAccount()
        }
        updateAccount()
    }

    override fun onResume() {
        super.onResume()
        updateAccount()
    }

    private fun updateAccount() {
        lifecycleScope.launch {
            val id = settings.defaultAccountId
            val account = if (id > 0L) AppDatabase.get(this@AutoAccountSettingActivity).accountDao().find(id) else null
            if (account == null || account.isDelete) {
                binding.tvAccount.setText(R.string.auto_account_default_none)
                binding.tvClear.visibility = android.view.View.GONE
            } else {
                binding.tvAccount.setText(account.name)
                binding.tvClear.visibility = android.view.View.VISIBLE
            }
        }
    }

    private fun pickAccount() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@AutoAccountSettingActivity)
            val accounts = db.accountDao().all()
            val names = ArrayList<String>()
            val ids = ArrayList<Long>()
            names.add(getString(R.string.auto_account_default_none))
            ids.add(0L)
            accounts.forEach {
                names.add(it.name)
                ids.add(it.id)
            }
            val checked = ids.indexOf(settings.defaultAccountId).coerceAtLeast(0)
            chooseOne(getString(R.string.auto_account_default), names, checked) { which ->
                settings.defaultAccountId = ids[which]
                updateAccount()
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, AutoAccountSettingActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
