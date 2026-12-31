package dev.shoreninth.rine.auto.data

import android.content.Context
import com.google.gson.Gson
import dev.shoreninth.rine.R

/**
 * 自动记账支持的来源 App 开关（原版 setting/auto/service/AutoConfig）。
 *
 * 除微信分身包名外全部是布尔开关；[packages] 对应原版 getSupportPackages()，
 * 无障碍服务直接用它设置 packageNames（因此改了开关要重启服务才生效）。
 */
data class AutoSourceConfig(
    var wx: Boolean = true,
    var ali: Boolean = true,
    var ysf: Boolean = true,
    var wsbank: Boolean = true,
    var taobao: Boolean = false,
    var tmall: Boolean = false,
    var bankNotifications: Boolean = true,
    var pdd: Boolean = true,
    var mt: Boolean = true,
    var mtwm: Boolean = true,
    var mtyx: Boolean = true,
    var dzdp: Boolean = true,
    var jd: Boolean = true,
    var jdjr: Boolean = true,
    var jdwm: Boolean = true,
    var dy: Boolean = true,
    var dyjs: Boolean = true,
    var dyhs: Boolean = true,
    var dysc: Boolean = true,
    var dss: Boolean = true,
    var szrmb: Boolean = true,
    /** 微信分身包名（原版 pkgWx） */
    var wxPkgs: List<String> = emptyList()
) {

    /** 无障碍服务监听的包名列表（原版 getSupportPackages）。 */
    fun packages(): List<String> {
        val list = mutableListOf<String>()
        if (wx) {
            list.add(PKG_WX)
            wxPkgs.filter { it.isNotBlank() }.forEach { list.add(it) }
        }
        if (ali) list.add(PKG_ALI)
        if (wsbank) list.add(PKG_WSBANK)
        if (ysf) list.add(PKG_YSF)
        if (taobao) list.add(PKG_TB)
        if (tmall) list.add(PKG_TM)
        if (pdd) list.add(PKG_PDD)
        if (mt) list.add(PKG_MT)
        if (mtwm) list.add(PKG_MTWM)
        if (mtyx) list.add(PKG_MTYX)
        if (dzdp) list.add(PKG_DZDP)
        if (jd) list.add(PKG_JD)
        if (jdjr) list.add(PKG_JDJR)
        if (jdwm) list.add(PKG_JDWM)
        if (dy) list.add(PKG_DY)
        if (dyjs) list.add(PKG_DYJS)
        if (dyhs) list.add(PKG_DYHS)
        if (dysc) list.add(PKG_DYSC)
        if (dss) list.add(PKG_DSS)
        if (szrmb) list.add(PKG_DCEP)
        return list.distinct()
    }

    /** 该包名是否在「自动记账」范围内（含微信分身）。 */
    fun isEnabled(pkg: String?): Boolean {
        if (pkg.isNullOrEmpty()) return false
        return when (pkg) {
            PKG_WX -> wx
            PKG_ALI -> ali
            PKG_WSBANK -> wsbank
            PKG_YSF -> ysf
            PKG_TB -> taobao
            PKG_TM -> tmall
            PKG_PDD -> pdd
            PKG_MT -> mt
            PKG_MTWM -> mtwm
            PKG_MTYX -> mtyx
            PKG_DZDP -> dzdp
            PKG_JD -> jd
            PKG_JDJR -> jdjr
            PKG_JDWM -> jdwm
            PKG_DY -> dy
            PKG_DYJS -> dyjs
            PKG_DYHS -> dyhs
            PKG_DYSC -> dysc
            PKG_DSS -> dss
            PKG_DCEP -> szrmb
            else -> wx && wxPkgs.contains(pkg)
        }
    }

    fun acceptsNotification(pkg: String): Boolean =
        if (pkg in BANK_PACKAGES) bankNotifications else isEnabled(pkg)

    /** 微信（含分身）。 */
    fun isWechat(pkg: String?): Boolean =
        wx && !pkg.isNullOrEmpty() && (pkg == PKG_WX || pkg in wxPkgs)

    fun encode(): String = gson.toJson(this)

    companion object {
        const val PKG_WX = "com.tencent.mm"
        const val PKG_ALI = "com.eg.android.AlipayGphone"
        const val PKG_YSF = "com.unionpay"
        const val PKG_WSBANK = "com.mybank.android.phone"
        const val PKG_TB = "com.taobao.taobao"
        const val PKG_TM = "com.tmall.wireless"
        const val PKG_PDD = "com.xunmeng.pinduoduo"
        const val PKG_MT = "com.sankuai.meituan"
        const val PKG_MTWM = "com.sankuai.meituan.takeoutnew"
        const val PKG_MTYX = "com.sankuai.youxuan"
        const val PKG_DZDP = "com.dianping.v1"
        const val PKG_JD = "com.jingdong.app.mall"
        const val PKG_JDJR = "com.jd.jrapp"
        const val PKG_JDWM = "com.jd.waimai"
        const val PKG_DY = "com.ss.android.ugc.aweme"
        const val PKG_DYJS = "com.ss.android.ugc.aweme.lite"
        const val PKG_DYHS = "com.ss.android.ugc.live"
        const val PKG_DYSC = "com.ss.android.ugc.livelite"
        const val PKG_DSS = "com.ss.android.ugc.lifeservices"
        const val PKG_DCEP = "cn.gov.pbc.dcep"

        private val BANK_PACKAGES = setOf(
            "com.icbc",
            "com.chinamworld.main",
            "com.android.bankabc",
            "com.bankcomm.Bankcomm",
            "cmb.pb",
            "com.cmbchina.ccd.pluto.cmbActivity",
            "com.pingan.paces.ccms",
            "com.spdbccc.app",
            "com.ecitic.bank.mobile",
            "com.cgbchina.xpt",
            "com.cebbank.mobile.cemb",
            "com.cib.cibmb",
            "cn.com.spdb.mobilebank.per",
            "com.bank.psbc.zx"
        )

        private val gson = Gson()

        fun decode(json: String?): AutoSourceConfig {
            if (json.isNullOrBlank()) return AutoSourceConfig()
            return try {
                gson.fromJson(json, AutoSourceConfig::class.java) ?: AutoSourceConfig()
            } catch (e: Exception) {
                AutoSourceConfig()
            }
        }
    }
}

/** App 名称/图标（原版 AutoConfig.getAppName / getAppIcon）。 */
object AutoSourceMeta {

    fun appName(context: Context, pkg: String?): String {
        if (pkg.isNullOrEmpty()) return ""
        val res = when (pkg) {
            AutoSourceConfig.PKG_WX -> R.string.auto_config_wx
            AutoSourceConfig.PKG_ALI -> R.string.auto_config_ali
            AutoSourceConfig.PKG_YSF -> R.string.auto_config_ysf
            AutoSourceConfig.PKG_WSBANK -> R.string.auto_config_wsbank
            AutoSourceConfig.PKG_TB -> R.string.auto_config_tb
            AutoSourceConfig.PKG_TM -> R.string.auto_config_tm
            AutoSourceConfig.PKG_PDD -> R.string.auto_config_pdd
            AutoSourceConfig.PKG_MT -> R.string.auto_config_mt
            AutoSourceConfig.PKG_MTWM -> R.string.auto_config_mtwm
            AutoSourceConfig.PKG_MTYX -> R.string.auto_config_mtyx
            AutoSourceConfig.PKG_DZDP -> R.string.auto_config_dzdp
            AutoSourceConfig.PKG_JD -> R.string.auto_config_jd
            AutoSourceConfig.PKG_JDJR -> R.string.auto_config_jdjr
            AutoSourceConfig.PKG_JDWM -> R.string.auto_config_jdwm
            AutoSourceConfig.PKG_DY -> R.string.auto_config_dy
            AutoSourceConfig.PKG_DYJS -> R.string.auto_config_dyjs
            AutoSourceConfig.PKG_DYHS -> R.string.auto_config_dyhs
            AutoSourceConfig.PKG_DYSC -> R.string.auto_config_dysc
            AutoSourceConfig.PKG_DSS -> R.string.auto_config_dss
            AutoSourceConfig.PKG_DCEP -> R.string.auto_config_szrmb
            else -> 0
        }
        return if (res != 0) context.getString(res) else pkg
    }

    fun appIcon(pkg: String?): Int = when (pkg) {
        AutoSourceConfig.PKG_WX -> R.drawable.ic_pay_wx
        AutoSourceConfig.PKG_ALI -> R.drawable.ic_pay_alipay
        AutoSourceConfig.PKG_YSF -> R.drawable.ic_ysf
        AutoSourceConfig.PKG_TB -> R.drawable.ic_taobao
        AutoSourceConfig.PKG_TM -> R.drawable.ic_tianmao
        AutoSourceConfig.PKG_PDD -> R.drawable.ic_pdd
        AutoSourceConfig.PKG_MT -> R.drawable.ic_meituan
        AutoSourceConfig.PKG_MTWM -> R.drawable.bank_mt
        AutoSourceConfig.PKG_MTYX -> R.drawable.ic_app_mtyx
        AutoSourceConfig.PKG_JD, AutoSourceConfig.PKG_JDJR, AutoSourceConfig.PKG_JDWM -> R.drawable.bank_jd
        AutoSourceConfig.PKG_DY,
        AutoSourceConfig.PKG_DYJS,
        AutoSourceConfig.PKG_DYHS,
        AutoSourceConfig.PKG_DYSC,
        AutoSourceConfig.PKG_DSS -> R.drawable.bank_dy
        AutoSourceConfig.PKG_DCEP -> R.drawable.ic_bank_szrmb
        AutoSourceConfig.PKG_DZDP -> R.drawable.ic_app_dzdp
        AutoSourceConfig.PKG_WSBANK -> R.drawable.bank_wanshang
        else -> R.drawable.ic_pay_wx
    }
}
