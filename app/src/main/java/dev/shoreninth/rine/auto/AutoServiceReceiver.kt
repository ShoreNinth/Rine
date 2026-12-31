package dev.shoreninth.rine.auto

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.shoreninth.rine.auto.AutoAccessibilityService
import dev.shoreninth.rine.auto.data.AutoSettings

/**
 * 自动记账广播接收器（原版 setting/auto/service/AutoServiceReceiver）。
 *
 * 动作与原版一致（原版前缀是 com.cxincx.free.auto.action.*，新包名 dev.shoreninth.rine）：
 * - PAUSE：暂停/恢复识别（常驻通知按钮）；
 * - UPDATE：应用开关变更后刷新监听范围和常驻通知；
 * - CLOSE：关闭自动记账总开关。
 *
 * 由无障碍服务动态注册（见 AutoAccessibilityService.registerReceivers）。
 */
class AutoServiceReceiver(private val refreshSources: () -> Unit) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action == null) return
        val settings = AutoSettings.get(context)
        try {
            when (intent.action) {
                ACTION_PAUSE -> {
                    AutoAccessibilityService.paused = !AutoAccessibilityService.paused
                    AutoAccessibilityService.refreshForegroundState()
                }
                ACTION_UPDATE -> refreshSources()
                ACTION_CLOSE -> {
                    settings.enabled = false
                    AutoAccessibilityService.paused = false
                    AutoAccessibilityService.refreshForegroundState()
                    AutoNotifyManager.cancel(context)
                }
            }
        } catch (e: Exception) {
            Log.w("XxAuto", "处理自动记账广播失败", e)
        }
    }

    companion object {
        const val ACTION_PAUSE = "dev.shoreninth.rine.auto.action.PAUSE"
        const val ACTION_UPDATE = "dev.shoreninth.rine.auto.action.UPDATE"
        const val ACTION_CLOSE = "dev.shoreninth.rine.auto.action.CLOSE"
    }
}
