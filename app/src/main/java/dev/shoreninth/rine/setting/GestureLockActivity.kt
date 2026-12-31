package dev.shoreninth.rine.setting

import dev.shoreninth.rine.ui.showLedgerMessage
import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import com.andrognito.patternlockview.PatternLockView
import com.andrognito.patternlockview.listener.PatternLockViewListener
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.databinding.SettingLockActivityBinding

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
class GestureLockActivity : XxActivity() {

    private lateinit var binding: SettingLockActivityBinding
    private var mode = MODE_CREATE
    private var firstPattern: String? = null

    override fun initContentView() {
        binding = SettingLockActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        mode = intent.getIntExtra(EXTRA_MODE, MODE_CREATE)
        toolbar.title = getString(R.string.lock_title)

        binding.tvSubTitle.visibility = View.INVISIBLE
        // 指纹验证：有指纹且开启后显示指纹按钮，校验走平台 BiometricPrompt
        binding.layoutFinger.visibility =
            if (mode == MODE_VERIFY && LockStore.fingerEnabled(this) && hasFingerprint()) View.VISIBLE
            else View.GONE
        if (binding.layoutFinger.visibility == View.VISIBLE) showFingerprintPrompt()

        // 校验态：允许快捷记账时显示「记一笔」（原版 updateState）
        binding.layoutCreate.visibility =
            if (mode == MODE_VERIFY && LockStore.canCreateWhenLocked(this)) View.VISIBLE
            else View.INVISIBLE
        binding.layoutCreate.setOnClickListener {
            dev.shoreninth.rine.main.entry.DetailCreateActivity.start(this)
        }
        binding.btnUnlock.setOnClickListener {
            if (mode == MODE_VERIFY && LockStore.fingerEnabled(this) && hasFingerprint()) {
                showFingerprintPrompt()
            } else {
                SettingNav.toast(this, getString(R.string.lock_finger_not_support))
            }
        }

        updateTitle()

        binding.lockView.addPatternLockListener(object : PatternLockViewListener {
            override fun onStarted() {
                binding.tvSubTitle.visibility = View.INVISIBLE
            }

            override fun onProgress(progressPattern: List<PatternLockView.Dot>?) {
                // 绘制过程中不处理
            }

            override fun onComplete(pattern: List<PatternLockView.Dot>?) {
                onPatternComplete(pattern)
            }

            override fun onCleared() {
                // 松开时未构成图案，忽略
            }
        })
    }

    private fun updateTitle() {
        val textRes = when {
            mode == MODE_VERIFY -> R.string.lock_verify
            firstPattern == null -> R.string.lock_create
            else -> R.string.lock_create_repeat
        }
        binding.tvTitle.setText(textRes)
    }

    private fun onPatternComplete(pattern: List<PatternLockView.Dot>?) {
        val value = PatternLockView.patternToString(pattern)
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
            showError(
                androidx.core.text.HtmlCompat.fromHtml(
                    getString(R.string.lock_error),
                    androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY
                )
            )
        }
    }

    private fun createStep(value: String) {
        val first = firstPattern
        if (first == null) {
            firstPattern = value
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

    private fun showError(message: CharSequence) {
        binding.tvSubTitle.visibility = View.VISIBLE
        binding.tvSubTitle.setText(message)
        binding.lockView.setViewMode(2)
    }

    // ---------------- 菜单 ----------------

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_info_circle, menu)
        // 原版：只有设置态才显示 info
        menu.findItem(R.id.action_info)?.isVisible = mode != MODE_VERIFY
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_info) {
            // 原版 dialog.d.u(ctx, lock_help)：标题「温馨提示」+ lock_help 说明弹窗
            SettingNav.message(this, getString(R.string.tip), getString(R.string.lock_help))
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onBackPressedCompat(): Boolean {
        // 校验态不允许返回，直接退出应用（原版 com.bumptech.glide.c.h(this)）
        if (mode == MODE_VERIFY) {
            finishAffinity()
            return true
        }
        return false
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
