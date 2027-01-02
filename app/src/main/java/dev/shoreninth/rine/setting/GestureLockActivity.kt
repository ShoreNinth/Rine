package dev.shoreninth.rine.setting

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.ui.GesturePattern
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.showLedgerMessage

/**
 * 手势密码设置 / 校验（原版 com.cxincx.xxjz.setting.lock.LockActivity，布局 setting_lock_activity.xml）。
 *
 * 原版行为：
 * - 校验态（MODE_VERIFY）：标题「请验证手势密码」；「记一笔」按钮仅在「未解锁时允许快捷记账」时显示，
 *   点击直接进入记一笔；指纹按钮在开启指纹时显示；info 菜单隐藏；
 * - 设置态（MODE_CREATE / 重复绘制）：标题「请设置手势密码」/「请再次绘制确认手势密码」，
 *   成功后弹「设置成功」说明并结束；info 菜单显示应用锁帮助。
 * - 绘制不足 4 个点提示 lock_tip；校验失败提示错误文案；校验态按返回键直接退出应用。
 */
class GestureLockActivity : LedgerPage() {

    private var mode = MODE_CREATE
    private var firstPattern: String? = null
    private var patternError by mutableStateOf(false)
    private var patternReset by mutableIntStateOf(0)
    private var bodyTitleRes by mutableIntStateOf(R.string.lock_create)
    private var errorText by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getIntExtra(EXTRA_MODE, MODE_CREATE)
        // 校验态不允许返回，直接退出应用（原版 onBackPressedCompat -> finishAffinity）
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = finishAffinity()
        }.apply { isEnabled = mode == MODE_VERIFY })
        if (mode == MODE_VERIFY && LockStore.fingerEnabled(this) && hasFingerprint()) {
            showFingerprintPrompt()
        }
    }

    override fun onStart() {
        super.onStart()
        updateTitle()
    }

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        val fingerOverlay = mode == MODE_VERIFY && LockStore.fingerEnabled(this) && hasFingerprint()
        val showCreate = mode == MODE_VERIFY && LockStore.canCreateWhenLocked(this)
        // ListPage 的 Column 内容：标题（占剩余空间居中）+ 错误提示 + 手势盘 + 记一笔
        ListPage(
            title = getString(R.string.lock_title),
            actions = {
                // 原版：只有设置态才显示 info
                if (mode != MODE_VERIFY) {
                    IconButton(onClick = {
                        // 原版 dialog.d.u(ctx, lock_help)：标题「温馨提示」+ lock_help 说明弹窗
                        SettingNav.message(this@GestureLockActivity, getString(R.string.tip), getString(R.string.lock_help))
                    }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_action_info),
                            contentDescription = getString(R.string.auto_wiki),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        ) {
            // Column 内容：标题（占剩余空间居中）+ 错误提示 + 手势盘 + 记一笔
            Text(
                text = getString(bodyTitleRes),
                modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 24.dp),
                color = colors.primary,
                fontSize = 18.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (errorText.isNotEmpty()) {
                Text(
                    text = errorText,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    color = colors.error,
                    fontSize = 13.sp, textAlign = TextAlign.Center
                )
            } else {
                Text(
                    text = "",
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    fontSize = 13.sp
                )
            }
            Box(Modifier.fillMaxWidth().height(280.dp).padding(bottom = 48.dp), contentAlignment = Alignment.Center) {
                GesturePattern(
                    errorState = patternError,
                    resetKey = patternReset,
                    onStart = {
                        patternError = false
                        errorText = ""
                    },
                    onComplete = { pattern -> onPatternComplete(pattern) },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (showCreate) {
                Button(onClick = { dev.shoreninth.rine.main.entry.DetailCreateActivity.start(this@GestureLockActivity) }) {
                    Text(getString(R.string.shortcut_create))
                }
            } else {
                // 原版 layout_create 为 INVISIBLE，保留占位避免手势盘位置跳变
                Box(Modifier.height(40.dp))
            }
        }
        // 指纹解锁覆盖层（原版 layout_finger：全屏 colorSurface + 指纹按钮）
        if (fingerOverlay) {
            Box(
                Modifier.fillMaxSize().background(colors.surface),
                contentAlignment = Alignment.Center
            ) {
                Button(onClick = {
                    if (mode == MODE_VERIFY && LockStore.fingerEnabled(this@GestureLockActivity) && hasFingerprint()) {
                        showFingerprintPrompt()
                    } else {
                        SettingNav.toast(this@GestureLockActivity, getString(R.string.lock_finger_not_support))
                    }
                }) {
                    Icon(
                        painter = painterResource(R.drawable.biometricprompt_ic_finger_print),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("  指纹解锁")
                }
            }
        }
    }

    private fun updateTitle() {
        bodyTitleRes = when {
            mode == MODE_VERIFY -> R.string.lock_verify
            firstPattern == null -> R.string.lock_create
            else -> R.string.lock_create_repeat
        }
    }

    private fun onPatternComplete(value: String) {
        if (value.length < MIN_LENGTH) {
            showError(getString(R.string.lock_tip))
            return
        }
        if (mode == MODE_VERIFY) {
            verify(value)
        } else {
            createStep(value)
        }
    }

    private fun verify(value: String) {
        if (value == LockStore.gesture(this)) {
            setResult(Activity.RESULT_OK)
            finish()
        } else {
            // 原版 l.lock_error：手势密码错误，<u>忘记密码？</u>
            showError(getString(R.string.lock_error))
        }
    }

    private fun createStep(value: String) {
        val first = firstPattern
        if (first == null) {
            firstPattern = value
            patternReset++
            updateTitle()
            SettingNav.toast(this, getString(R.string.lock_create_repeat))
            return
        }
        if (first != value) {
            firstPattern = null
            updateTitle()
            showError(getString(R.string.lock_create_error))
            return
        }
        LockStore.setGesture(this, value)
        showCreateSuccess()
    }

    /** 原版 showCreateSuccess：标题「设置成功」+ 备份密钥提示。 */
    private fun showCreateSuccess() {
        fun done() {
            setResult(Activity.RESULT_OK)
            finish()
        }
        showLedgerMessage(getText(R.string.lock_create_success_title), getText(R.string.lock_create_success),
            onCancel = ::done, onConfirm = ::done)
    }

    private fun showError(message: String) {
        errorText = message
        patternError = true
    }

    /** 原版 LockActivity.showFinger()：锁定态自动/手动拉起系统指纹，成功后直接解锁。 */
    private fun hasFingerprint() = canAuthenticate()

    private fun showFingerprintPrompt() {
        authenticateBiometric(onSuccess = {
            setResult(Activity.RESULT_OK)
            finish()
        })
    }

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_CREATE = 0
        const val MODE_VERIFY = 1
        private const val MIN_LENGTH = 4

        fun start(context: Context, mode: Int) {
            val intent = Intent(context, GestureLockActivity::class.java).putExtra(EXTRA_MODE, mode)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}

internal fun androidx.fragment.app.FragmentActivity.canAuthenticate(): Boolean =
    BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
        BiometricManager.BIOMETRIC_SUCCESS

internal fun androidx.fragment.app.FragmentActivity.authenticateBiometric(
    onSuccess: () -> Unit,
    onError: (Int) -> Unit = {}
): BiometricPrompt {
    val prompt = BiometricPrompt(this, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onError(errorCode)
    })
    prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
        .setTitle(getString(R.string.setting_finger))
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .setNegativeButtonText(getString(R.string.lock_cancel))
        .build())
    return prompt
}
