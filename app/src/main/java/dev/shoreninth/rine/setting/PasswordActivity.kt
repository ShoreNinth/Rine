package dev.shoreninth.rine.setting

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.View
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.databinding.AutoCustomPkgActivityBinding

/**
 * 数字密码设置 / 校验。
 *
 * 复用原版 res/layout/auto_custom_pkg_activity.xml（信息文字 + 输入框 + 保存按钮）作为输入页，
 * 密码以明文保存在 SharedPreferences（[LockStore]），与手势密码互不覆盖。
 */
class PasswordActivity : XxSettingActivity() {

    private lateinit var binding: AutoCustomPkgActivityBinding
    private var mode = MODE_SET
    private var firstInput: String? = null

    override fun initContentView() {
        binding = AutoCustomPkgActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        mode = intent.getIntExtra(EXTRA_MODE, MODE_SET)
        toolbar.title = if (mode == MODE_VERIFY) "验证密码" else "设置密码"

        binding.tvTip.visibility = View.GONE
        binding.tvInfo.text = if (mode == MODE_VERIFY) {
            "请输入 6 位数字密码"
        } else {
            "请输入 6 位数字密码，用于解锁 Rine"
        }
        binding.edt.hint = "请输入 6 位数字密码"
        binding.edt.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        binding.edt.filters = arrayOf<InputFilter>(InputFilter.LengthFilter(6))
        binding.btnSave.setOnClickListener { onConfirm() }
        binding.btnSave.setText(R.string.action_confirm)
    }

    private fun onConfirm() {
        val input = binding.edt.text?.toString().orEmpty()
        if (input.length != PASSWORD_LENGTH) {
            SettingNav.toast(this, "请输入 " + PASSWORD_LENGTH + " 位数字密码")
            return
        }
        if (mode == MODE_VERIFY) {
            verify(input)
        } else {
            createStep(input)
        }
    }

    private fun verify(input: String) {
        if (input == LockStore.password(this)) {
            setResult(Activity.RESULT_OK)
            finish()
        } else {
            binding.edt.text?.clear()
            SettingNav.toast(this, "密码错误")
        }
    }

    private fun createStep(input: String) {
        val first = firstInput
        if (first == null) {
            firstInput = input
            binding.edt.text?.clear()
            binding.tvInfo.text = "请再次输入以确认"
            SettingNav.toast(this, "请再次输入以确认")
            return
        }
        if (first != input) {
            firstInput = null
            binding.edt.text?.clear()
            binding.tvInfo.text = "请输入 6 位数字密码，用于解锁 Rine"
            SettingNav.toast(this, "两次输入的密码不一致")
            return
        }
        LockStore.setPassword(this, input)
        SettingNav.toast(this, "设置成功")
        setResult(Activity.RESULT_OK)
        finish()
    }

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_SET = 0
        const val MODE_VERIFY = 1
        private const val PASSWORD_LENGTH = 6

        fun start(context: Context, mode: Int) {
            val intent = Intent(context, PasswordActivity::class.java).putExtra(EXTRA_MODE, mode)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        fun startVerify(activity: Activity, requestCode: Int) {
            activity.startActivityForResult(
                Intent(activity, PasswordActivity::class.java).putExtra(EXTRA_MODE, MODE_VERIFY),
                requestCode
            )
        }
    }
}
