package dev.shoreninth.rine.core.util

import android.app.Activity
import android.app.ActivityManager
import android.os.Build
import android.util.Log
import dev.shoreninth.rine.core.Settings

/** 只调整当前任务，保留自动记账确认页和小组件独立任务的隐藏标记。 */
internal fun Activity.applyRecentsSetting() {
    val manager = getSystemService(ActivityManager::class.java) ?: return
    val currentTask = taskId
    try {
        val task = manager.appTasks.firstOrNull {
            val info = it.taskInfo ?: return@firstOrNull false
            @Suppress("DEPRECATION")
            val id = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.taskId else info.id
            id == currentTask
        }
        task?.setExcludeFromRecents(Settings.get(this).removeRecent)
    } catch (e: RuntimeException) {
        Log.w("RecentTasks", "无法更新最近任务的显示状态", e)
    }
}
