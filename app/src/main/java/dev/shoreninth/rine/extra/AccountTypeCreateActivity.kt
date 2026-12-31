package dev.shoreninth.rine.extra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.AccountTypeCreateActivityBinding
import kotlinx.coroutines.launch

/**
 * 自定义账户类型（原版 AccountTypeCreateActivity + account_type_create_activity.xml）。
 *
 * 数据落在 AppConfigEntity（见 [ExtraAccountTypes]），id 从 100 起，
 * 供 [AccountTypeSelectActivity] 之类的入口列举；名称不能与内置类型或已有自定义类型重复。
 */
class AccountTypeCreateActivity : XxActivity() {

    private lateinit var binding: AccountTypeCreateActivityBinding
    private var editId = 0L

    private val database: AppDatabase get() = AppDatabase.get(this)

    override fun initContentView() {
        binding = AccountTypeCreateActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        editId = intent.getLongExtra(EXTRA_ID, 0L)
        toolbar.title = getString(
            if (editId > 0L) R.string.account_type_custom2 else R.string.account_type_add_item
        )
        binding.btnSave.setOnClickListener { save() }
        if (editId > 0L) {
            lifecycleScope.launch {
                val entity = ExtraAccountTypes.load(database).firstOrNull { it.id == editId }
                if (entity == null) {
                    finish()
                    return@launch
                }
                binding.edtName.setText(entity.name)
                binding.edtName.setSelection(binding.edtName.text?.length ?: 0)
                binding.edtRemark.setText(entity.remark)
                binding.edtRemark.setSelection(binding.edtRemark.text?.length ?: 0)
            }
        }
    }

    private fun save() {
        val name = binding.edtName.text?.toString()?.trim().orEmpty()
        val remark = binding.edtRemark.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            toast(getString(R.string.account_type_add_hint))
            return
        }
        lifecycleScope.launch {
            val db = database
            val duplicated = ExtraAccountTypes.isNameDuplicated(this@AccountTypeCreateActivity, db, name, editId)
            if (duplicated) {
                toast(getString(R.string.account_type_add_error_name))
                return@launch
            }
            val ok = if (editId > 0L) {
                ExtraAccountTypes.update(this@AccountTypeCreateActivity, db, editId, name, remark)
            } else {
                ExtraAccountTypes.create(this@AccountTypeCreateActivity, db, name, remark) != null
            }
            if (!ok) {
                toast(getString(R.string.account_type_add_error_name))
                return@launch
            }
            setResult(Activity.RESULT_OK)
            finish()
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val EXTRA_ID = "init"

        /** id <= 0 新建，> 0 编辑。 */
        fun create(context: Context, id: Long): Intent =
            Intent(context, AccountTypeCreateActivity::class.java).putExtra(EXTRA_ID, id)

        fun start(context: Context, id: Long = 0L) {
            context.startActivity(create(context, id))
        }
    }
}
