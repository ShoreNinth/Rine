package dev.shoreninth.rine.setting

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.BuildConfig
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AppLog
import dev.shoreninth.rine.core.util.UpdateChecker
import dev.shoreninth.rine.extra.HelpActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AboutActivity : LedgerPage() {
    private val settings by lazy { Settings.get(this) }
    private var logoClicks = 0

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        var logging by remember { mutableStateOf(settings.writeLog) }
        var checking by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val group = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        Page("关于 Rine") {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(R.drawable.rine_logo), "Rine",
                        Modifier.size(82.dp).combinedClickable(
                            onLongClick = ::copyVersion,
                            onClick = {
                                if (++logoClicks == 7) {
                                    logoClicks = 0
                                    setLogging(true)
                                    logging = true
                                    SettingNav.toast(this@AboutActivity, "已开启日志输出")
                                }
                            }
                        ))
                    Text("Rine", Modifier.padding(top = 16.dp), color = colors.onSurface,
                        fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    Text("版本 " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
                        Modifier.padding(top = 6.dp), color = colors.onSurfaceVariant, fontSize = 15.sp)
                }
            }
            item {
                LedgerCard(group) {
                    ArrowPreference(
                        title = getString(R.string.setting_update_check),
                        summary = if (checking) getString(R.string.setting_update_checking) else null,
                        enabled = !checking,
                        onClick = {
                            if (!checking) {
                                checking = true
                                scope.launch {
                                    try {
                                        checkForUpdates()
                                    } finally {
                                        checking = false
                                    }
                                }
                            }
                        }
                    )
                    ArrowPreference(title = "使用帮助", onClick = { HelpActivity.start(this@AboutActivity) })
                }
            }
            if (logging) {
                item {
                    val tail by produceState("") {
                        value = withContext(Dispatchers.IO) { AppLog.tail(applicationContext) }
                    }
                    LedgerCard(group) {
                        ArrowPreference(title = "关闭日志输出", onClick = {
                            setLogging(false)
                            logging = false
                        })
                        if (tail.isNotBlank()) Text(tail, Modifier.padding(16.dp), fontSize = 13.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }

    private suspend fun checkForUpdates() {
        val remote = UpdateChecker.fetch(BuildConfig.VERSION_NAME)
        when {
            remote == null -> SettingNav.toast(this, R.string.setting_update_check_failed)
            !remote.isNewer -> SettingNav.toast(this, R.string.setting_update_already_last)
            else -> SettingNav.confirm(
                this, getString(R.string.setting_update_title, remote.versionName),
                remote.notes.ifBlank { getString(R.string.setting_update_github) },
                R.string.setting_update_btn_download
            ) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(remote.url)))
                } catch (_: ActivityNotFoundException) {
                    SettingNav.message(this, getString(R.string.setting_update_no_browser), remote.url)
                }
            }
        }
    }

    private fun setLogging(enabled: Boolean) {
        settings.writeLog = enabled
        AppLog.invalidate()
        if (enabled) AppLog.log(this, "About", "日志输出已开启")
    }

    private fun copyVersion() {
        val version = getString(R.string.setting_version_name, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
        val info = version + " · " + Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE
        val manager = getSystemService(ClipboardManager::class.java) ?: return
        manager.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), info))
        SettingNav.toast(this, "已复制版本和设备信息")
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, AboutActivity::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
