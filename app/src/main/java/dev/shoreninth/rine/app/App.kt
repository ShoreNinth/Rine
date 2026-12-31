package dev.shoreninth.rine.app

import android.app.Application
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.widget.AmountTextView
import kotlinx.coroutines.launch

class App : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        val settings = Settings.get(this)
        settings.applyNightMode()
        // 原版 BaseApplication 启动时把主题/字体/金额配色等读入全局开关
        dev.shoreninth.rine.core.widget.WidgetConfig.useSystemFont = settings.fontFollowSystem
        dev.shoreninth.rine.core.widget.WidgetConfig.expenseRed = settings.amountColorRed
        dev.shoreninth.rine.core.widget.WidgetConfig.hideAmount = settings.hideAmount
        AmountTextView.initFont(this)
        dev.shoreninth.rine.core.util.MemberNamesCache.refreshAsync(this)
        // 记账位置的地址文本（明细第二行「地址」用），与成员缓存同样启动时加载一次。
        dev.shoreninth.rine.core.util.LocationAddressCache.refreshAsync(this)
        dev.shoreninth.rine.core.util.AppLog.log(this, "App", "启动，版本 " + dev.shoreninth.rine.BuildConfig.VERSION_NAME)
        // 到期类提醒随设备重启/升级重排（原版 StartupActivity 里同样会重排）
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                dev.shoreninth.rine.setting.DueNotify.syncCredit(this@App)
                dev.shoreninth.rine.setting.DueNotify.syncBorrow(this@App)


            } catch (e: Exception) {
                android.util.Log.w("DueNotify", "sync failed", e)
            }
        }
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
