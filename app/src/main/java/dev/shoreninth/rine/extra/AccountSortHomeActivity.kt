package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.chooseOne
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.AccountSortHomeActivityBinding
import kotlinx.coroutines.launch

/**
 * 排序管理入口（原版 AccountSortHomeActivity + account_sort_home_activity.xml）。
 *
 * - 「自定义类型顺序」→ [AccountGroupSortActivity]
 * - 「排序方式」→ array/sort_type（0 自定义 / 1 余额从高到低 / 2 余额从低到高），写 ConfigEntity.accountSort
 * - 「自定义账户顺序」→ [AccountSortActivity]，仅排序方式为自定义时可见
 * - 信用卡自动排序开关（原版存 app_config credit_sort_auto / credit_sort_auto_amount）
 */
class AccountSortHomeActivity : XxSettingActivity() {

    private lateinit var binding: AccountSortHomeActivityBinding

    private val database: AppDatabase get() = AppDatabase.get(this)

    override fun initContentView() {
        binding = AccountSortHomeActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.account_sort_manage)
        lifecycleScope.launch { load() }

        binding.tvGroupSort.setOnClickListener { AccountGroupSortActivity.start(this) }
        binding.tvSort.setOnClickListener { AccountSortActivity.start(this) }
        binding.tvSortType.setOnClickListener { showSortTypeDialog() }
        binding.ckbCredit.setOnCheckedChangeListener { _, checked ->
            lifecycleScope.launch {
                ExtraConfig.putBoolean(database, ExtraKeys.CREDIT_SORT_AUTO, checked)
            }
        }
        binding.ckbCreditAmount.setOnCheckedChangeListener { _, checked ->
            lifecycleScope.launch {
                ExtraConfig.putBoolean(database, ExtraKeys.CREDIT_SORT_AUTO_AMOUNT, checked)
            }
        }
    }

    private suspend fun load() {
        val db = database
        val mode = store().sortMode()
        binding.ckbCredit.setChecked(ExtraConfig.getBoolean(db, ExtraKeys.CREDIT_SORT_AUTO, false))
        binding.ckbCreditAmount.setChecked(
            ExtraConfig.getBoolean(db, ExtraKeys.CREDIT_SORT_AUTO_AMOUNT, false)
        )
        bindSortType(mode)
    }

    private fun store() = ExtraAccountStore(database)

    private fun bindSortType(mode: Int) {
        val names = resources.getStringArray(R.array.sort_type)
        binding.tvSortType.setText(names.getOrElse(mode) { names.first() })
        binding.tvSort.visibility = if (mode == 0) View.VISIBLE else View.GONE
    }

    companion object {

        fun start(context: Context) {
            context.startActivity(Intent(context, AccountSortHomeActivity::class.java))
        }
    }

    private fun showSortTypeDialog() {
        val names = resources.getStringArray(R.array.sort_type)
        lifecycleScope.launch {
            val current = store().sortMode()
            chooseOne(getString(R.string.account_sort_manage_type), names.toList(), current.coerceIn(0, names.size - 1)) { which ->
                lifecycleScope.launch {
                    store().saveSortMode(which)
                    bindSortType(which)
                }
            }
        }
    }
}
