package dev.shoreninth.rine.core.util

import android.content.Context
import dev.shoreninth.rine.core.Settings
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 运行日志（原版「连续点 7 次 logo 开启日志输出」对应的落地）。
 *
 * - 只有 [Settings.writeLog] 打开时才写；关闭时零开销；
 * - 写到外部私有目录 oentap.log，超过 2MB 自动轮转；
 * - 全部包在 runCatching 里：日志本身永远不该影响主流程。
 */
object AppLog {

    private const val FILE_NAME = "oentap.log"
    private const val MAX_BYTES = 2L * 1024 * 1024

    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Volatile
    private var enabled: Boolean? = null

    fun log(context: Context, tag: String, message: String) {
        val app = context.applicationContext
        val on = enabled ?: run {
            val value = runCatching { Settings.get(app).writeLog }.getOrDefault(false)
            enabled = value
            value
        }
        if (!on) return
        runCatching {
            val file = file(app)
            if (file.exists() && file.length() > MAX_BYTES) file.delete()
            file.appendText(timeFormat.format(Date()) + " [" + tag + "] " + message + "\n")
        }
    }

    /** 设置开关变化后调用，刷新缓存。 */
    fun invalidate() {
        enabled = null
    }

    fun file(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, FILE_NAME)
    }

    /** 最后 [lines] 行，用于「关于」页展示。 */
    fun tail(context: Context, lines: Int = 20): String = runCatching {
        val file = file(context)
        if (!file.exists()) return@runCatching ""
        file.readLines().takeLast(lines).joinToString("\n")
    }.getOrDefault("")

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}
