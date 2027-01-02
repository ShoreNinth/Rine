package dev.shoreninth.rine.setting

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.ui.LedgerPage

/**
 * 数字密码设置 / 校验（原版复用 auto_custom_pkg_activity.xml 作为输入页）。
 *
 * 密码以明文保存在 SharedPreferences（[LockStore]），与手势密码互不覆盖。
 * 设置态输入两次确认；校验态输入一次验证通过即返回 RESULT_OK。
 */
class PasswordActivity : LedgerPage() {

    private var mode = MODE_SET
    private var firstInput: String? = null
    private var input by mutableStateOf("")
    private var info by mutableStateOf("")

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        Page(if (mode == MODE_VERIFY) "验证密码" else "设置密码") {
            item {
                Text(
                    info,
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    color = colors.onSurface
                )
            }
            item {
                OutlinedTextField(
                    value = input,
                    onValueChange = { value ->
                        if (value.length <= PASSWORD_LENGTH) input = value.filter { it.isDigit() }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text("请输入 $PASSWORD_LENGTH 位数字密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
            }
            item {
                Button(
                    onClick = { onConfirm() },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        mode = intent.getIntExtra(EXTRA_MODE, MODE_SET)
        info = if (mode == MODE_VERIFY) {
            "请输入 $PASSWORD_LENGTH 位数字密码"
        } else {
            "请输入 $PASSWORD_LENGTH 位数字密码，用于解锁 Rine"
        }
    }

    private fun onConfirm() {
        if (input.length != PASSWORD_LENGTH) {
            SettingNav.toast(this, "请输入 $PASSWORD_LENGTH 位数字密码")
            return
        }
        if (mode == MODE_VERIFY) {
            verify(input)
        } else {
            createStep(input)
        }
    }

    private fun verify(value: String) {
        if (value == LockStore.password(this)) {
            setResult(Activity.RESULT_OK)
            finish()
        } else {
            input = ""
            SettingNav.toast(this, "密码错误")
        }
    }

    private fun createStep(value: String) {
        val first = firstInput
        if (first == null) {
            firstInput = value
            input = ""
            info = "请再次输入以确认"
            SettingNav.toast(this, "请再次输入以确认")
            return
        }
        if (first != value) {
            firstInput = null
            input = ""
            info = "请输入 $PASSWORD_LENGTH 位数字密码，用于解锁 Rine"
            SettingNav.toast(this, "两次输入的密码不一致")
            return
        }
        LockStore.setPassword(this, value)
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
