package dev.shoreninth.rine.setting

import android.content.Context
import android.content.SharedPreferences

/**
 * 应用锁的密码 / 手势密码存储。
 * 独立于 dev.shoreninth.rine.core.Settings（安全相关数据单独放一份 prefs）。
 */
object LockStore {

    private const val PREFS = "xxjz_lock"
    private const val KEY_PASSWORD = "password"
    private const val KEY_GESTURE = "gesture"
    private const val KEY_FINGER = "finger"
    private const val KEY_CAN_CREATE = "can_create_unlocked"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------------- 数字密码 ----------------

    fun password(context: Context): String = prefs(context).getString(KEY_PASSWORD, "").orEmpty()

    fun setPassword(context: Context, value: String?) {
        prefs(context).edit().putString(KEY_PASSWORD, value.orEmpty()).apply()
    }

    fun hasPassword(context: Context): Boolean = password(context).isNotEmpty()

    // ---------------- 手势密码 ----------------

    fun gesture(context: Context): String = prefs(context).getString(KEY_GESTURE, "").orEmpty()

    fun setGesture(context: Context, value: String?) {
        prefs(context).edit().putString(KEY_GESTURE, value.orEmpty()).apply()
    }

    fun hasGesture(context: Context): Boolean = gesture(context).isNotEmpty()

    // ---------------- 开关 ----------------

    fun fingerEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_FINGER, false)

    fun setFingerEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_FINGER, value).apply()
    }

    /** 未解锁时允许快捷记账。 */
    fun canCreateWhenLocked(context: Context): Boolean = prefs(context).getBoolean(KEY_CAN_CREATE, true)

    fun setCanCreateWhenLocked(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_CAN_CREATE, value).apply()
    }

    /** 是否已启用应用锁（数字密码或手势密码任一存在）。 */
    fun isLockEnabled(context: Context): Boolean = hasPassword(context) || hasGesture(context)

    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
