package dev.shoreninth.rine.account

import android.content.Context
import dev.shoreninth.rine.R

/** 新增账户时选择的银行 / 机构（原版 account/AccountBankSelectActivity.getBankList）。 */
data class AccountBankItem(val name: String, val iconRes: Int)

/**
 * 银行 / 机构清单与图标。
 *
 * 图标映射直接来自原版 c3.a.j("银行") / j("互联网")（y2.f.* → R.drawable.*），
 * 与原版 AccountIconActivity、AccountBankSelectActivity 完全一致。
 */
object AccountBanks {

    /** 网络账户在 arrays.account_type_name 中的下标（原版 AccountBankSelectActivity.mType==3）。 */
    const val TYPE_NET = 3

    /** 原版 getBankList 的银行顺序（列表展示名按账户类型追加后缀）。 */
    private val bankNames: List<String> = listOf(
        "北京银行", "百信银行", "重庆银行", "长沙银行", "成都银行", "达州银行",
        "工商银行", "甘肃银行", "光大银行", "广发银行", "广州银行", "贵州银行",
        "赣州银行", "河北银行", "湖北银行", "哈尔滨银行", "汇丰银行", "华融湘江银行",
        "杭州银行", "恒丰银行", "花旗银行", "徽商银行", "华夏银行", "建设银行",
        "江苏银行", "九江银行", "交通银行", "江西银行", "昆仑银行", "兰州银行",
        "柳州银行", "民生银行", "农村信用社", "南京银行", "宁波银行", "农业银行",
        "平安银行", "浦发银行", "青岛银行", "青海银行", "齐鲁银行", "上海银行",
        "盛京银行", "山西银行", "苏州银行", "台州银行", "乌鲁木齐银行", "网商银行",
        "微众银行", "温州银行", "西安银行", "厦门银行", "兴业银行", "邮政储蓄",
        "众邦银行", "珠海华润银行", "招商银行", "浙商银行", "中国银行", "中信银行",
        "中原银行", "郑州银行"
    )

    /** 原版 c3.a.j("银行")。 */
    private val bankIcons: Map<String, Int> = mapOf(
            "包商银行" to R.drawable.bank_71,
            "北京银行" to R.drawable.bank_35,
            "百信银行" to R.drawable.ic_bank_bxyh,
            "重庆银行" to R.drawable.ic_bank_chongqing,
            "长沙银行" to R.drawable.bank_38,
            "成都银行" to R.drawable.bank_42,
            "达州银行" to R.drawable.ic_bank_dazhou,
            "工商银行" to R.drawable.bank_gs,
            "甘肃银行" to R.drawable.ic_bank_gansu,
            "光大银行" to R.drawable.bank_gd,
            "广发银行" to R.drawable.bank_8,
            "广州银行" to R.drawable.bank_39,
            "贵州银行" to R.drawable.ic_bank_guizhou,
            "赣州银行" to R.drawable.ic_bank_ganzhou,
            "河北银行" to R.drawable.ic_bank_hebei,
            "湖北银行" to R.drawable.ic_bank_hubei,
            "哈尔滨银行" to R.drawable.ic_bank_haerbin,
            "汇丰银行" to R.drawable.ic_bank_huifeng,
            "华融湘江银行" to R.drawable.bank_hrjx,
            "杭州银行" to R.drawable.bank_19,
            "恒丰银行" to R.drawable.bank_112,
            "花旗银行" to R.drawable.ic_bank_huaqi,
            "徽商银行" to R.drawable.bank_44,
            "华夏银行" to R.drawable.bank_17,
            "建设银行" to R.drawable.bank_4,
            "江苏银行" to R.drawable.bank_43,
            "九江银行" to R.drawable.ic_bank_jiujiang,
            "交通银行" to R.drawable.bank_jt,
            "江西银行" to R.drawable.ic_bank_jiangxi,
            "昆仑银行" to R.drawable.ic_bank_klyh,
            "兰州银行" to R.drawable.ic_bank_lanzhou,
            "柳州银行" to R.drawable.bank_lzyh,
            "民生银行" to R.drawable.bank_9,
            "农村信用社" to R.drawable.bank_ncxys,
            "南京银行" to R.drawable.bank_62,
            "宁波银行" to R.drawable.bank_18,
            "农业银行" to R.drawable.bank_5,
            "平安银行" to R.drawable.bank_15,
            "浦发银行" to R.drawable.bank_14,
            "青岛银行" to R.drawable.ic_bank_qingdao,
            "青海银行" to R.drawable.ic_bank_qinghai,
            "齐鲁银行" to R.drawable.ic_bank_qilu,
            "上海银行" to R.drawable.bank_24,
            "盛京银行" to R.drawable.bank_sjyh,
            "山西银行" to R.drawable.bank_sxyh,
            "苏州银行" to R.drawable.ic_bank_szyh,
            "台州银行" to R.drawable.ic_bank_taizhou,
            "乌鲁木齐银行" to R.drawable.ic_bank_wlmq,
            "网商银行" to R.drawable.bank_wanshang,
            "微众银行" to R.drawable.ic_bank_weizhong,
            "温州银行" to R.drawable.ic_bank_wenzhou,
            "西安银行" to R.drawable.bank_xa,
            "厦门银行" to R.drawable.ic_bank_xiamen,
            "兴业银行" to R.drawable.bank_16,
            "邮政储蓄" to R.drawable.bank_11,
            "众邦银行" to R.drawable.ic_bank_zbyh,
            "珠海华润银行" to R.drawable.ic_bank_zhhr,
            "招商银行" to R.drawable.bank_3,
            "浙商银行" to R.drawable.bank_111,
            "中国银行" to R.drawable.bank_1,
            "中信银行" to R.drawable.bank_12,
            "中原银行" to R.drawable.bank_zy,
            "郑州银行" to R.drawable.ic_bank_zhengzhou,
            "万事达卡" to R.drawable.bank_wsd,
            "美国运通" to R.drawable.ic_bank_yuntong,
            "VISA" to R.drawable.ic_bank_visa,
            "JCB" to R.drawable.ic_bank_jcb
        )

    /** 原版 c3.a.j("互联网")。 */
    private val internetIcons: Map<String, Int> = mapOf(
            "支付宝" to R.drawable.ic_account_alipay,
            "余额宝" to R.drawable.ic_yeb,
            "花呗" to R.drawable.bank_hb,
            "借呗" to R.drawable.bank_jiebei,
            "小荷包" to R.drawable.bank_zfbhb,
            "余利宝" to R.drawable.bank_ylb,
            "蚂蚁财富" to R.drawable.ic_bank_mycf,
            "网商贷" to R.drawable.ic_bank_wsd,
            "微信钱包" to R.drawable.ic_wx,
            "零钱通" to R.drawable.ic_lqt,
            "理财通" to R.drawable.ic_lct,
            "微粒贷" to R.drawable.ic_wld,
            "分付" to R.drawable.ic_bank_ff,
            "小鹅花钱" to R.drawable.ic_bank_xshq,
            "云闪付" to R.drawable.ic_ysf,
            "京东金融" to R.drawable.ic_bank_jdjr,
            "京东小金库" to R.drawable.ic_bank_jdxjk,
            "数字人民币" to R.drawable.ic_bank_szrmb,
            "翼支付" to R.drawable.ic_bank_yzf,
            "拼多多" to R.drawable.ic_pdd,
            "QQ钱包" to R.drawable.ic_qq,
            "美团月付" to R.drawable.bank_mt,
            "京东白条" to R.drawable.bank_jd,
            "饿了么" to R.drawable.ic_bank_elm,
            "度小满" to R.drawable.bank_dxm,
            "百度有钱花" to R.drawable.ic_bank_baiduyqh,
            "Dou分期" to R.drawable.ic_doufq,
            "360借条" to R.drawable.ic_bank_360,
            "挖财" to R.drawable.ic_bank_wacai,
            "东方财富" to R.drawable.ic_bank_dfcf,
            "抖音" to R.drawable.bank_dy,
            "快手" to R.drawable.bank_ks,
            "哔哩哔哩" to R.drawable.bank_bili,
            "微博" to R.drawable.bank_wb,
            "唯品会" to R.drawable.ic_bank_wph,
            "永辉" to R.drawable.ic_bank_youhui,
            "苏宁" to R.drawable.ic_bank_shuning,
            "小米" to R.drawable.ic_bank_xiaomi,
            "华为" to R.drawable.ic_bank_huawei,
            "中国移动" to R.drawable.ic_bank_yidong,
            "中国联通" to R.drawable.ic_bank_liantong,
            "中国电信" to R.drawable.ic_bank_dianxing
        )

    /** 原版 AccountBankSelectActivity 网络账户列表（名称与顺序照抄）。 */
    private val netNames: List<String> = listOf(
        "支付宝", "余额宝", "微信钱包", "零钱通", "分付", "QQ钱包", "云闪付", "数字人民币",
        "翼支付", "多多钱包", "余利宝", "网商贷", "支付宝小荷包", "饿了么", "蚂蚁财富",
        "东方财富", "京东金融", "京东小金库", "度小满", "百度有钱花", "360借条", "小鹅花钱",
        "挖财", "抖音", "快手", "哔哩哔哩", "微博", "唯品会", "永辉", "苏宁", "小米",
        "华为", "中国移动", "中国联通", "中国电信"
    )

    /** 网络账户列表名称 → 图标（同名图标取 internetIcons；别名按原版编号映射）。 */
    private val netIcons: Map<String, Int> = internetIcons + mapOf(
        "多多钱包" to R.drawable.ic_pdd,
        "支付宝小荷包" to R.drawable.bank_zfbhb,
        "抖音月付" to R.drawable.ic_doufq
    )

    /** 原版 AccountBankSelectActivity type=2 开头的花呗/白条等。 */
    private val creditNames: List<String> = listOf("花呗", "京东白条", "美团月付", "抖音月付")

    /** 账户图标选择页：通用 + 互联网 + 银行（原版 AccountIconActivity 的分组内容）。 */
    fun iconItems(context: Context): List<AccountBankItem> {
        val list = ArrayList<AccountBankItem>()
        val seen = HashSet<String>()
        AccountIcons.picker.forEach { if (seen.add(it.key)) list.add(AccountBankItem(it.key, it.res)) }
        internetIcons.forEach { (name, res) -> if (seen.add(name)) list.add(AccountBankItem(name, res)) }
        bankIcons.forEach { (name, res) -> if (seen.add(name)) list.add(AccountBankItem(name, res)) }
        return list
    }

    /** 原版 getBankList / AccountBankSelectActivity 的机构列表（末尾「自定义」）。 */
    fun items(context: Context, type: Int): List<AccountBankItem> {
        val fallback = AccountIcons.defaultOfType(type)
        val list = ArrayList<AccountBankItem>()
        when (type) {
            TYPE_NET -> netNames.forEach { name ->
                list.add(AccountBankItem(name, netIcons[name] ?: fallback))
            }
            2 -> {
                creditNames.forEach { name ->
                    list.add(AccountBankItem(name, netIcons[name] ?: fallback))
                }
                val suffix = AccountTypes.nameOf(context, type)
                bankNames.forEach { name ->
                    list.add(AccountBankItem(name + suffix, bankIcons[name] ?: fallback))
                }
            }
            else -> {
                val suffix = if (type == 1) AccountTypes.nameOf(context, type) else ""
                bankNames.forEach { name ->
                    list.add(AccountBankItem(name + suffix, bankIcons[name] ?: fallback))
                }
            }
        }
        list.add(AccountBankItem("自定义", fallback))
        return list
    }
}
