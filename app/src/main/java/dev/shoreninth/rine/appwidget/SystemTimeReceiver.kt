package dev.shoreninth.rine.appwidget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 系统时间变化接收器（原版 utils/SystemTimeBroadcastReceiver.java:12,54）。
 *
 * TIME_TICK 每分钟一次，跨天后「今日支出 / 今日预算 / 剩余日均」这类数字会变，需要重绘桌面小组件；
 * 为避免每分钟都刷新，只在「日期」真的变化时才调用 [AppWidgetRefresher.refresh]。
 * 改系统时间 / 改时区立即刷新一次。
 */
class SystemTimeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val dayChanged = action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED
        if (action != Intent.ACTION_TIME_TICK && !dayChanged) return
        val today = dayKey(System.currentTimeMillis())
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getString(KEY_LAST_DAY, null)
        if (action == Intent.ACTION_TIME_TICK && today == last) return
        prefs.edit().putString(KEY_LAST_DAY, today).apply()
        android.util.Log.d("XxWidgetTime", "refresh on " + action + " day=" + today)
        AppWidgetRefresher.refresh(context)
    }

    private fun dayKey(time: Long): String =
        SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(time))

    companion object {
        private const val PREFS = "xxjz_widget"
        private const val KEY_LAST_DAY = "last_day"
    }
}
