package dev.shoreninth.rine.setting

import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.extra.HelpActivity
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SwitchPreference
import dev.shoreninth.rine.ui.showLedgerMessage

/**
 * 应用锁（原版 com.cxincx.xxjz.setting.SettingLockActivity，布局 lock_config_activity.xml）。
 *
 * 与原版一致的三行：指纹解锁、手势解锁、未解锁时允许快捷记账。
 * 右上角 info 菜单打开应用锁帮助页（asset support/common/12.html）；
 * onResume 复核手势/指纹状态（原版同款兜底）。
 */
class PrivacySettingActivity : LedgerPage() {

    /** 正在显示的指纹验证（用于离开页面时取消）。 */
    private var fingerprintActive = false
    private var prompt: BiometricPrompt? = null

    private var fingerOn by mutableStateOf(false)
    private var gestureOn by mutableStateOf(false)
    private var canCreateOn by mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        syncFromStore()
    }

    @Composable
    override fun Content() {
        Page(
            title = getString(R.string.setting_lock),
            actions = {
                IconButton(onClick = { HelpActivity.start(this@PrivacySettingActivity, LOCK_HELP_URL) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_action_info),
                        contentDescription = getString(R.string.auto_wiki),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        ) {
            item {
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(top = 4.dp)) {
                    // 原版 SettingLockActivity：指纹开关勾选状态来自 lock_finger；打开时先做硬件
                    // 校验，再弹 BiometricPrompt，验证成功才写 lock_finger=true（setting/a1.java + b1.java）。
                    SwitchPreference(
                        checked = fingerOn,
                        onCheckedChange = { checked -> onFingerChange(checked) },
                        title = getString(R.string.setting_finger)
                    )
                    SwitchPreference(
                        checked = gestureOn,
                        onCheckedChange = { checked ->
                            if (checked) {
                                GestureLockActivity.start(this@PrivacySettingActivity, GestureLockActivity.MODE_CREATE)
                            } else {
                                // 原版 a1 case 0：关闭时只清空手势密码，不弹提示
                                if (LockStore.hasGesture(this@PrivacySettingActivity)) {
                                    LockStore.setGesture(this@PrivacySettingActivity, "")
                                }
                                gestureOn = false
                            }
                        },
                        title = getString(R.string.lock_title)
                    )
                    SwitchPreference(
                        checked = canCreateOn,
                        onCheckedChange = { checked ->
                            canCreateOn = checked
                            LockStore.setCanCreateWhenLocked(this@PrivacySettingActivity, checked)
                        },
                        title = getString(R.string.lock_can_create)
                    )
                }
            }
        }
    }

    private fun onFingerChange(checked: Boolean) {
        if (!checked) {
            LockStore.setFingerEnabled(this, false)
            fingerOn = false
            return
        }
        if (!hasFingerprint()) {
            fingerOn = false
            SettingNav.toast(this, getString(R.string.lock_finger_not_support))
            return
        }
        if (!hasEnrolledFingerprint()) {
            fingerOn = false
            SettingNav.toast(this, getString(R.string.lock_finger_not_set))
            return
        }
        showFingerprintPrompt()
    }

    override fun onStop() {
        // 原版 onStop：指纹框还显示时 dismiss 并复位开关
        if (fingerprintActive) {
            prompt?.cancelAuthentication()
            fingerprintActive = false
            fingerOn = false
            LockStore.setFingerEnabled(this, false)
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // 从手势设置/验证页返回后复核状态（原版 onResume 兜底）
        syncFromStore()
    }

    private fun syncFromStore() {
        fingerOn = LockStore.fingerEnabled(this)
        gestureOn = LockStore.hasGesture(this)
        canCreateOn = LockStore.canCreateWhenLocked(this)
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
        fingerOn = true
        if (!LockStore.hasGesture(this)) {
            // 原版 main/home/f.java:72-82：无手势密码时提示继续设置手势，确认后打开手势开关
            showLedgerMessage(getText(R.string.lock_create_success_title), getText(R.string.setting_finger_success),
                cancelable = false) {
                gestureOn = true
                GestureLockActivity.start(this@PrivacySettingActivity, GestureLockActivity.MODE_CREATE)
            }
        } else {
            SettingNav.toast(this, getString(R.string.lock_create_success_title))
        }
    }

    /** 原版失败：硬件未录入 → lock_finger_not_set；不支持 → lock_finger_not_support，并复位开关。 */
    private fun onFingerprintError(errorCode: Int) {
        // 5=CANCELED / 10=USER_CANCELED / 13=NEGATIVE_BUTTON：用户主动取消，不弹提示
        fingerOn = false
        LockStore.setFingerEnabled(this, false)
        if (errorCode == 5 || errorCode == 10 || errorCode == 13) return
        if (errorCode == 11 || errorCode == 12) {
            SettingNav.toast(this, getString(R.string.lock_finger_not_set))
        } else {
            SettingNav.toast(this, getString(R.string.lock_finger_not_set2))
        }
    }

    companion object {
        /** 原版 SettingLockActivity 的 info 菜单地址。 */
        private const val LOCK_HELP_URL = "file:///android_asset/support/common/12.html"

        /** 应用锁是否已启用（数字密码或手势密码任一存在）。 */
        fun needsUnlock(context: android.content.Context): Boolean = LockStore.isLockEnabled(context)
    }
}
