package dev.shoreninth.rine.auto

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.activity.result.contract.ActivityResultContracts
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.auto.data.AutoSourceConfig
import dev.shoreninth.rine.auto.data.AutoSourceMeta
import dev.shoreninth.rine.extra.HelpActivity
import dev.shoreninth.rine.ui.GlassPage
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import kotlin.reflect.KMutableProperty0

class AutoConfigActivity : GlassPage() {
    private val config by lazy { AutoSettings.get(this).sourceConfig() }
    private var dirty = false

    private val pickWxPkg = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val list = result.data?.getStringArrayListExtra(AutoCustomPkgActivity.EXTRA_RESULT)
            config.wxPkgs = list?.toList().orEmpty()
            dirty = true
        }
    }

    @Composable
    override fun Content() {
        BackHandler { saveAndClose() }
        var bankNotifications by remember { mutableStateOf(config.bankNotifications) }
        val group = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)
        Page(getString(R.string.auto_config_label), actions = {
            GlassIconButton(onClick = ::saveAndClose) {
                Icon(painterResource(R.drawable.ot_check), "保存", Modifier.size(24.dp))
            }
        }) {
            item {
                Card(group.padding(top = 10.dp)) {
                    ArrowPreference(title = getString(R.string.auto_config_tip), onClick = {
                        HelpActivity.start(this@AutoConfigActivity, "file:///android_asset/support/auto/1.html")
                    })
                }
            }
            item {
                SmallTitle("支付与金融")
                Card(group) {
                    Source(AutoSourceConfig.PKG_WX, config::wx)
                    ArrowPreference(title = getString(R.string.auto_config_wx_pkg), onClick = {
                        pickWxPkg.launch(AutoCustomPkgActivity.create(this@AutoConfigActivity,
                            R.string.auto_config_wx_pkg, config.wxPkgs))
                    })
                    Source(AutoSourceConfig.PKG_ALI, config::ali)
                    Source(AutoSourceConfig.PKG_YSF, config::ysf)
                    Source(AutoSourceConfig.PKG_DCEP, config::szrmb)
                    Source(AutoSourceConfig.PKG_WSBANK, config::wsbank)
                    Source(AutoSourceConfig.PKG_JDJR, config::jdjr)
                    SwitchPreference(title = "银行动账通知", checked = bankNotifications,
                        onCheckedChange = {
                            bankNotifications = it
                            config.bankNotifications = it
                            dirty = true
                        })
                }
            }
            item {
                SmallTitle("购物与生活")
                Card(group) {
                    Source(AutoSourceConfig.PKG_TB, config::taobao)
                    Source(AutoSourceConfig.PKG_TM, config::tmall)
                    Source(AutoSourceConfig.PKG_JD, config::jd)
                    Source(AutoSourceConfig.PKG_JDWM, config::jdwm)
                    Source(AutoSourceConfig.PKG_PDD, config::pdd)
                    Source(AutoSourceConfig.PKG_MT, config::mt)
                    Source(AutoSourceConfig.PKG_MTWM, config::mtwm)
                    Source(AutoSourceConfig.PKG_MTYX, config::mtyx)
                    Source(AutoSourceConfig.PKG_DZDP, config::dzdp)
                }
            }
            item {
                SmallTitle("短视频与商城")
                Card(group) {
                    Source(AutoSourceConfig.PKG_DY, config::dy)
                    Source(AutoSourceConfig.PKG_DYJS, config::dyjs)
                    Source(AutoSourceConfig.PKG_DYHS, config::dyhs)
                    Source(AutoSourceConfig.PKG_DYSC, config::dysc)
                    Source(AutoSourceConfig.PKG_DSS, config::dss)
                }
            }
        }
    }

    @Composable
    private fun Source(pkg: String, property: KMutableProperty0<Boolean>) {
        var checked by remember { mutableStateOf(property.get()) }
        SwitchPreference(
            title = AutoSourceMeta.appName(this, pkg),
            checked = checked,
            summary = if (pkg == AutoSourceConfig.PKG_WX) "支付成功页、账单详情和微信支付通知" else null,
            startAction = {
                Image(painterResource(AutoSourceMeta.appIcon(pkg)), null, Modifier.padding(end = 6.dp).size(28.dp))
            },
            onCheckedChange = {
                property.set(it)
                checked = it
                dirty = true
            }
        )
    }

    private fun saveAndClose() {
        val settings = AutoSettings.get(this)
        if (dirty || !settings.hasSourceConfig) {
            settings.saveSourceConfig(config)
            sendBroadcast(Intent(AutoServiceReceiver.ACTION_UPDATE).setPackage(packageName))
        }
        finish()
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, AutoConfigActivity::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
