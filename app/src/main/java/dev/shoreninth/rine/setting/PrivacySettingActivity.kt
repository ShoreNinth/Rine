package dev.shoreninth.rine.setting

import dev.shoreninth.rine.ui.showLedgerMessage
import androidx.biometric.BiometricPrompt
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.databinding.LockConfigActivityBinding
import dev.shoreninth.rine.extra.HelpActivity

/**
 * 应用锁（原版 com.cxincx.xxjz.setting.SettingLockActivity，布局 lock_config_activity.xml）。
 *
 * 与原版一致的三行：指纹解锁、手势解锁、未解锁时允许快捷记账。
 * 右上角 info 菜单（原版 common_action_menu_info_circle）打开应用锁帮助页
 * （asset support/common/12.html）；onResume 复核手势状态（原版同款兜底）。
 */
class PrivacySettingActivity : XxSettingActivity() {

    private lateinit var binding: LockConfigActivityBinding
    private var syncing = false

    /** 正在显示的指纹验证（用于离开页面时取消）。 */
    private var fingerprintActive = false
    private var prompt: BiometricPrompt? = null

    override fun initContentView() {
        binding = LockConfigActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_lock)

        binding.switchLockCanCreate.setCheckedWithoutAnim(LockStore.canCreateWhenLocked(this))
        binding.switchLockCanCreate.setOnCheckedChangeListener { _, checked ->
            LockStore.setCanCreateWhenLocked(this, checked)
        }

        binding.switchLock.setCheckedWithoutAnim(LockStore.hasGesture(this))
        binding.switchLock.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                GestureLockActivity.start(this, GestureLockActivity.MODE_CREATE)
            } else {
                // 原版 a1 case 0：关闭时只清空手势密码，不弹提示
                if (LockStore.hasGesture(this)) {
                    LockStore.setGesture(this, "")
                }
            }
        }

        // 原版 SettingLockActivity：指纹开关勾选状态来自 lock_finger；打开时先做 VIP/硬件
        // 校验，再弹 BiometricPrompt，验证成功才写 lock_finger=true（setting/a1.java + b1.java）。
        binding.switchFinger.setCheckedWithoutAnim(LockStore.fingerEnabled(this))
        binding.switchFinger.setOnCheckedChangeListener { _, checked ->
            if (syncing) return@setOnCheckedChangeListener
            if (!checked) {
                LockStore.setFingerEnabled(this, false)
                return@setOnCheckedChangeListener
            }
            if (!hasFingerprint()) {
                resetFingerSwitch()
                SettingNav.toast(this, getString(R.string.lock_finger_not_support))
                return@setOnCheckedChangeListener
            }
            if (!hasEnrolledFingerprint()) {
                resetFingerSwitch()
                SettingNav.toast(this, getString(R.string.lock_finger_not_set))
                return@setOnCheckedChangeListener
            }
            showFingerprintPrompt()
        }
    }

    override fun onStop() {
        // 原版 onStop：指纹框还显示时 dismiss 并复位开关
        if (fingerprintActive) {
            prompt?.cancelAuthentication()
            fingerprintActive = false
            resetFingerSwitch()
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // 从手势设置/验证页返回后复核状态（原版 onResume 兜底）
        if (::binding.isInitialized && binding.switchLock.getSwitch().isChecked && !LockStore.hasGesture(this)) {
            syncing = true
            binding.switchLock.setCheckedWithoutAnim(false)
            syncing = false
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_info_circle, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_info) {
            HelpActivity.start(this, LOCK_HELP_URL)
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun hasFingerprint(): Boolean = packageManager.hasSystemFeature(
        android.content.pm.PackageManager.FEATURE_FINGERPRINT
    )

    private fun hasEnrolledFingerprint(): Boolean = canAuthenticate()

    private fun showFingerprintPrompt() {
        fingerprintActive = true
        prompt = authenticateBiometric(
            onSuccess = {
                fingerprintActive = false
                onFingerprintSuccess()
            },
            onError = { code ->
                fingerprintActive = false
                onFingerprintError(code)
            }
        )
    }

    private fun onFingerprintSuccess() {
        LockStore.setFingerEnabled(this, true)
        if (!LockStore.hasGesture(this)) {
            // 原版 main/home/f.java:72-82：无手势密码时提示继续设置手势，确认后打开手势开关
            showLedgerMessage(getText(R.string.lock_create_success_title), getText(R.string.setting_finger_success),
                cancelable = false) { binding.switchLock.setChecked(true) }
        } else {
            SettingNav.toast(this, getString(R.string.lock_create_success_title))
        }
    }

    /** 原版失败：硬件未录入 → lock_finger_not_set；不支持 → lock_finger_not_support，并复位开关。 */
    private fun onFingerprintError(errorCode: Int) {
        // 5=CANCELED / 10=USER_CANCELED / 13=NEGATIVE_BUTTON：用户主动取消，不弹提示
        if (errorCode == 5 || errorCode == 10 || errorCode == 13) {
            resetFingerSwitch()
            return
        }
        resetFingerSwitch()
        if (errorCode == 11 || errorCode == 12) {
            SettingNav.toast(this, getString(R.string.lock_finger_not_set))
        } else {
            SettingNav.toast(this, getString(R.string.lock_finger_not_set2))
        }
    }

    private fun resetFingerSwitch() {
        syncing = true
        binding.switchFinger.setCheckedWithoutAnim(false)
        syncing = false
        LockStore.setFingerEnabled(this, false)
    }

    companion object {
        /** 原版 SettingLockActivity 的 info 菜单地址。 */
        private const val LOCK_HELP_URL = "file:///android_asset/support/common/12.html"

        /** 应用锁是否已启用（数字密码或手势密码任一存在）。 */
        fun needsUnlock(context: android.content.Context): Boolean = LockStore.isLockEnabled(context)
    }
}
