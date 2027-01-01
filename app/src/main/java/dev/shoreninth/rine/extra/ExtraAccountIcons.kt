package dev.shoreninth.rine.extra

import android.content.res.Resources
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.AccountEntity

/** 图标选择项：key 存进 [AccountEntity.icon]，res 用于展示。 */
data class ExtraIcon(val key: String, val res: Int)

/** 图标分组（通用 / 互联网 / 银行 / 自定义）。 */
data class ExtraIconGroup(val name: String, val icons: List<ExtraIcon>)

/**
 * 账户图标表，完整复刻原版 c3.a.j / c3.a.k / c3.a.l：
 *
 * 1. `AccountEntity.icon` 存图标 **名称**（"招商银行" / "支付宝" / "现金"），命中本表则用对应 drawable；
 * 2. 否则把 `icon` 当成 drawable 资源名尝试解析（本工程其它模块写过这种约定）；
 * 3. 再否则用 `iconRes`：既可能是银行编号（原版语义），也可能是 drawable 资源 id（本工程
 *    AccountEditActivity 的调用方式），用 [Resources.getResourceTypeName] 区分；
 * 4. 都没有时按账户类型取默认图标。
 */
object ExtraAccountIcons {

    // ---------------- 通用 ----------------

    private val general: List<ExtraIcon> = listOf(
        ExtraIcon("现金", R.drawable.ic_ui_wallet),
        ExtraIcon("储蓄卡", R.drawable.ic_ui_card),
        ExtraIcon("信用卡", R.drawable.ic_ui_credit),
        ExtraIcon("储值卡", R.drawable.ic_ui_pass),
        ExtraIcon("网络账户", R.drawable.ic_ui_globe),
        ExtraIcon("投资账户", R.drawable.ic_ui_stats),
        ExtraIcon("虚拟账户", R.drawable.ic_ui_cloud),
        ExtraIcon("债务", R.drawable.ic_ui_swap),
        ExtraIcon("公积金", R.drawable.ic_bank_gjj),
        ExtraIcon("医保", R.drawable.ic_bank_ylbz),
        ExtraIcon("加油", R.drawable.ic_account_jiayou),
        ExtraIcon("充电", R.drawable.ic_account_chongdian),
        ExtraIcon("NFC", R.drawable.ic_account_car),
        ExtraIcon("交通联合", R.drawable.ic_bank_jtlh),
        ExtraIcon("中国石油", R.drawable.bank_shiyou),
        ExtraIcon("中国石化", R.drawable.ic_zgsh)
    )

    // ---------------- 互联网 ----------------

    private val internet: List<ExtraIcon> = listOf(
        ExtraIcon("支付宝", R.drawable.ic_account_alipay),
        ExtraIcon("余额宝", R.drawable.ic_yeb),
        ExtraIcon("花呗", R.drawable.bank_hb),
        ExtraIcon("借呗", R.drawable.bank_jiebei),
        ExtraIcon("小荷包", R.drawable.bank_zfbhb),
        ExtraIcon("余利宝", R.drawable.bank_ylb),
        ExtraIcon("蚂蚁财富", R.drawable.ic_bank_mycf),
        ExtraIcon("网商贷", R.drawable.ic_bank_wsd),
        ExtraIcon("微信钱包", R.drawable.ic_wx),
        ExtraIcon("零钱通", R.drawable.ic_lqt),
        ExtraIcon("理财通", R.drawable.ic_lct),
        ExtraIcon("微粒贷", R.drawable.ic_wld),
        ExtraIcon("分付", R.drawable.ic_bank_ff),
        ExtraIcon("小鹅花钱", R.drawable.ic_bank_xshq),
        ExtraIcon("云闪付", R.drawable.ic_ysf),
        ExtraIcon("京东金融", R.drawable.ic_bank_jdjr),
        ExtraIcon("京东小金库", R.drawable.ic_bank_jdxjk),
        ExtraIcon("数字人民币", R.drawable.ic_bank_szrmb),
        ExtraIcon("翼支付", R.drawable.ic_bank_yzf),
        ExtraIcon("拼多多", R.drawable.ic_pdd),
        ExtraIcon("QQ钱包", R.drawable.ic_qq),
        ExtraIcon("美团月付", R.drawable.bank_mt),
        ExtraIcon("京东白条", R.drawable.bank_jd),
        ExtraIcon("饿了么", R.drawable.ic_bank_elm),
        ExtraIcon("度小满", R.drawable.bank_dxm),
        ExtraIcon("百度有钱花", R.drawable.ic_bank_baiduyqh),
        ExtraIcon("Dou分期", R.drawable.ic_doufq),
        ExtraIcon("360借条", R.drawable.ic_bank_360),
        ExtraIcon("挖财", R.drawable.ic_bank_wacai),
        ExtraIcon("东方财富", R.drawable.ic_bank_dfcf),
        ExtraIcon("抖音", R.drawable.bank_dy),
        ExtraIcon("快手", R.drawable.bank_ks),
        ExtraIcon("哔哩哔哩", R.drawable.bank_bili),
        ExtraIcon("微博", R.drawable.bank_wb),
        ExtraIcon("唯品会", R.drawable.ic_bank_wph),
        ExtraIcon("永辉", R.drawable.ic_bank_youhui),
        ExtraIcon("苏宁", R.drawable.ic_bank_shuning),
        ExtraIcon("小米", R.drawable.ic_bank_xiaomi),
        ExtraIcon("华为", R.drawable.ic_bank_huawei),
        ExtraIcon("中国移动", R.drawable.ic_bank_yidong),
        ExtraIcon("中国联通", R.drawable.ic_bank_liantong),
        ExtraIcon("中国电信", R.drawable.ic_bank_dianxing)
    )

    // ---------------- 银行 ----------------

    private val bank: List<ExtraIcon> = listOf(
        ExtraIcon("包商银行", R.drawable.bank_71),
        ExtraIcon("北京银行", R.drawable.bank_35),
        ExtraIcon("百信银行", R.drawable.ic_bank_bxyh),
        ExtraIcon("重庆银行", R.drawable.ic_bank_chongqing),
        ExtraIcon("长沙银行", R.drawable.bank_38),
        ExtraIcon("成都银行", R.drawable.bank_42),
        ExtraIcon("达州银行", R.drawable.ic_bank_dazhou),
        ExtraIcon("工商银行", R.drawable.bank_gs),
        ExtraIcon("甘肃银行", R.drawable.ic_bank_gansu),
        ExtraIcon("光大银行", R.drawable.bank_gd),
        ExtraIcon("广发银行", R.drawable.bank_8),
        ExtraIcon("广州银行", R.drawable.bank_39),
        ExtraIcon("贵州银行", R.drawable.ic_bank_guizhou),
        ExtraIcon("赣州银行", R.drawable.ic_bank_ganzhou),
        ExtraIcon("河北银行", R.drawable.ic_bank_hebei),
        ExtraIcon("湖北银行", R.drawable.ic_bank_hubei),
        ExtraIcon("哈尔滨银行", R.drawable.ic_bank_haerbin),
        ExtraIcon("汇丰银行", R.drawable.ic_bank_huifeng),
        ExtraIcon("华融湘江银行", R.drawable.bank_hrjx),
        ExtraIcon("杭州银行", R.drawable.bank_19),
        ExtraIcon("恒丰银行", R.drawable.bank_112),
        ExtraIcon("花旗银行", R.drawable.ic_bank_huaqi),
        ExtraIcon("徽商银行", R.drawable.bank_44),
        ExtraIcon("华夏银行", R.drawable.bank_17),
        ExtraIcon("建设银行", R.drawable.bank_4),
        ExtraIcon("江苏银行", R.drawable.bank_43),
        ExtraIcon("九江银行", R.drawable.ic_bank_jiujiang),
        ExtraIcon("交通银行", R.drawable.bank_jt),
        ExtraIcon("江西银行", R.drawable.ic_bank_jiangxi),
        ExtraIcon("昆仑银行", R.drawable.ic_bank_klyh),
        ExtraIcon("兰州银行", R.drawable.ic_bank_lanzhou),
        ExtraIcon("柳州银行", R.drawable.bank_lzyh),
        ExtraIcon("民生银行", R.drawable.bank_9),
        ExtraIcon("农村信用社", R.drawable.bank_ncxys),
        ExtraIcon("南京银行", R.drawable.bank_62),
        ExtraIcon("宁波银行", R.drawable.bank_18),
        ExtraIcon("农业银行", R.drawable.bank_5),
        ExtraIcon("平安银行", R.drawable.bank_15),
        ExtraIcon("浦发银行", R.drawable.bank_14),
        ExtraIcon("青岛银行", R.drawable.ic_bank_qingdao),
        ExtraIcon("青海银行", R.drawable.ic_bank_qinghai),
        ExtraIcon("齐鲁银行", R.drawable.ic_bank_qilu),
        ExtraIcon("上海银行", R.drawable.bank_24),
        ExtraIcon("盛京银行", R.drawable.bank_sjyh),
        ExtraIcon("山西银行", R.drawable.bank_sxyh),
        ExtraIcon("苏州银行", R.drawable.ic_bank_szyh),
        ExtraIcon("台州银行", R.drawable.ic_bank_taizhou),
        ExtraIcon("乌鲁木齐银行", R.drawable.ic_bank_wlmq),
        ExtraIcon("网商银行", R.drawable.bank_wanshang),
        ExtraIcon("微众银行", R.drawable.ic_bank_weizhong),
        ExtraIcon("温州银行", R.drawable.ic_bank_wenzhou),
        ExtraIcon("西安银行", R.drawable.bank_xa),
        ExtraIcon("厦门银行", R.drawable.ic_bank_xiamen),
        ExtraIcon("兴业银行", R.drawable.bank_16),
        ExtraIcon("邮政储蓄", R.drawable.bank_11),
        ExtraIcon("众邦银行", R.drawable.ic_bank_zbyh),
        ExtraIcon("珠海华润银行", R.drawable.ic_bank_zhhr),
        ExtraIcon("招商银行", R.drawable.bank_3),
        ExtraIcon("浙商银行", R.drawable.bank_111),
        ExtraIcon("中国银行", R.drawable.bank_1),
        ExtraIcon("中信银行", R.drawable.bank_12),
        ExtraIcon("中原银行", R.drawable.bank_zy),
        ExtraIcon("郑州银行", R.drawable.ic_bank_zhengzhou),
        ExtraIcon("万事达卡", R.drawable.bank_wsd),
        ExtraIcon("美国运通", R.drawable.ic_bank_yuntong),
        ExtraIcon("VISA", R.drawable.ic_bank_visa),
        ExtraIcon("JCB", R.drawable.ic_bank_jcb)
    )

    /** 原版 AccountIconViewModel.BUTTON_MORE：自定义图标超过 10 个时的「更多」按钮。 */
    const val BUTTON_MORE = "#more$"

    /** 图标选择页的分组（原版 getIconList：自定义 / 通用 / 互联网 / 银行）。 */
    val groups: List<ExtraIconGroup>
        get() = groupsWithCustom(emptyList(), false)

    /**
     * 原版 AccountIconViewModel.getIconList：
     * 自定义图标 > 0 时排在最前；超过 10 个且未展开时只显示前 9 个 + 「更多」。
     */
    fun groupsWithCustom(customIcons: List<String>, loadAllCustom: Boolean): List<ExtraIconGroup> {
        val result = ArrayList<ExtraIconGroup>(4)
        if (customIcons.isNotEmpty()) {
            val shown = if (loadAllCustom || customIcons.size <= 10) {
                customIcons.map { ExtraIcon(it, R.drawable.ic_custom_icon) }
            } else {
                customIcons.take(9).map { ExtraIcon(it, R.drawable.ic_custom_icon) } +
                    ExtraIcon(BUTTON_MORE, R.drawable.ic_more_account_icon)
            }
            result.add(ExtraIconGroup("自定义", shown))
        }
        result.add(ExtraIconGroup("通用", general))
        result.add(ExtraIconGroup("互联网", internet))
        result.add(ExtraIconGroup("银行", bank))
        return result
    }

    private val byKey: Map<String, Int> by lazy {
        val map = HashMap<String, Int>(general.size + internet.size + bank.size)
        listOf(general, internet, bank).forEach { list ->
            list.forEach { map[it.key] = it.res }
        }
        map
    }

    /** 名称 → drawable；未命中返回 0。 */
    fun drawableOfKey(key: String?): Int {
        if (key.isNullOrEmpty()) return 0
        return byKey[key] ?: 0
    }

    /**
     * 银行编号 → drawable（原版 c3.a.k(type, iconRes)）。
     * 0 号在储蓄卡下是「包商银行」占位，这里按原版口径处理。
     */
    fun bankDrawable(type: Int, bankId: Int): Int = when (bankId) {
        0 -> when (type) {
            AccountEntity.TYPE_CASH -> R.drawable.ic_ui_wallet
            AccountEntity.TYPE_BORROW -> R.drawable.ic_ui_swap
            else -> R.drawable.bank_71
        }
        1 -> R.drawable.bank_35
        2 -> R.drawable.bank_38
        3 -> R.drawable.bank_42
        4 -> R.drawable.bank_gs
        5 -> R.drawable.bank_gd
        6 -> R.drawable.bank_8
        7 -> R.drawable.bank_39
        8 -> R.drawable.bank_19
        9 -> R.drawable.bank_112
        10 -> R.drawable.bank_17
        11 -> R.drawable.bank_44
        12 -> R.drawable.bank_4
        13 -> R.drawable.bank_43
        14 -> R.drawable.bank_jt
        15 -> R.drawable.bank_9
        16 -> R.drawable.bank_62
        17 -> R.drawable.bank_18
        18 -> R.drawable.bank_5
        19 -> R.drawable.bank_15
        20 -> R.drawable.bank_14
        21 -> R.drawable.bank_24
        22 -> R.drawable.bank_16
        23 -> R.drawable.bank_11
        24 -> R.drawable.bank_3
        25 -> R.drawable.bank_111
        26 -> R.drawable.bank_1
        27 -> R.drawable.bank_12
        100 -> R.drawable.bank_zy
        101 -> R.drawable.bank_xa
        102 -> R.drawable.bank_ncxys
        103 -> R.drawable.ic_bank_weizhong
        104 -> R.drawable.ic_bank_gansu
        105 -> R.drawable.ic_bank_haerbin
        106 -> R.drawable.ic_bank_huaqi
        107 -> R.drawable.ic_bank_lanzhou
        108 -> R.drawable.ic_bank_qingdao
        109 -> R.drawable.ic_bank_qinghai
        110 -> R.drawable.ic_bank_xiamen
        111 -> R.drawable.ic_bank_zhengzhou
        112 -> R.drawable.bank_hrjx
        113 -> R.drawable.bank_sxyh
        114 -> R.drawable.bank_lzyh
        115 -> R.drawable.bank_sjyh
        116 -> R.drawable.ic_bank_guizhou
        117 -> R.drawable.ic_bank_taizhou
        118 -> R.drawable.ic_bank_wenzhou
        119 -> R.drawable.ic_bank_jiujiang
        120 -> R.drawable.ic_bank_qilu
        121 -> R.drawable.ic_bank_bxyh
        122 -> R.drawable.ic_bank_hebei
        123 -> R.drawable.ic_bank_ganzhou
        124 -> R.drawable.ic_bank_zbyh
        125 -> R.drawable.ic_bank_chongqing
        126 -> R.drawable.ic_bank_huifeng
        127 -> R.drawable.ic_bank_hubei
        128 -> R.drawable.ic_bank_dazhou
        129 -> R.drawable.ic_bank_jiangxi
        130 -> R.drawable.ic_bank_szyh
        131 -> R.drawable.ic_bank_wlmq
        132 -> R.drawable.ic_bank_zhhr
        133 -> R.drawable.ic_bank_klyh
        500 -> R.drawable.bank_hb
        501 -> R.drawable.bank_mt
        502 -> R.drawable.bank_jd
        503 -> R.drawable.ic_doufq
        1000 -> R.drawable.ic_account_alipay
        1001 -> R.drawable.ic_wx
        1002 -> R.drawable.ic_qq
        1003 -> R.drawable.ic_ui_globe
        1004 -> R.drawable.ic_ysf
        1005 -> R.drawable.ic_pdd
        1006 -> R.drawable.bank_dy
        1007 -> R.drawable.bank_ks
        1008 -> R.drawable.bank_zfbhb
        1009 -> R.drawable.bank_dxm
        1010 -> R.drawable.bank_wanshang
        1011 -> R.drawable.bank_jiebei
        1012 -> R.drawable.bank_ylb
        1013 -> R.drawable.ic_bank_yzf
        1014 -> R.drawable.ic_bank_360
        1015 -> R.drawable.ic_yeb
        1016 -> R.drawable.ic_lqt
        1017 -> R.drawable.ic_bank_szrmb
        1018 -> R.drawable.bank_bili
        1019 -> R.drawable.bank_wb
        1020 -> R.drawable.ic_bank_baiduyqh
        1021 -> R.drawable.ic_bank_xshq
        1022 -> R.drawable.ic_bank_wph
        1023 -> R.drawable.ic_bank_wsd
        1024 -> R.drawable.ic_bank_youhui
        1025 -> R.drawable.ic_bank_shuning
        1026 -> R.drawable.ic_bank_yidong
        1027 -> R.drawable.ic_bank_liantong
        1028 -> R.drawable.ic_bank_dianxing
        1029 -> R.drawable.ic_bank_xiaomi
        1030 -> R.drawable.ic_bank_wacai
        1031 -> R.drawable.ic_bank_huawei
        1032 -> R.drawable.ic_bank_elm
        1033 -> R.drawable.ic_bank_jdjr
        1034 -> R.drawable.ic_bank_jdxjk
        1035 -> R.drawable.ic_bank_dfcf
        1036 -> R.drawable.ic_bank_mycf
        1037 -> R.drawable.ic_bank_ff
        else -> defaultOfType(type)
    }

    fun defaultKey(type: Int): String = when (type) {
        AccountEntity.TYPE_DEBIT -> "储蓄卡"
        AccountEntity.TYPE_CREDIT -> "信用卡"
        AccountEntity.TYPE_NET -> "网络账户"
        AccountEntity.TYPE_INVEST -> "投资账户"
        AccountEntity.TYPE_STORED -> "储值卡"
        AccountEntity.TYPE_VIRTUAL -> "虚拟账户"
        AccountEntity.TYPE_BORROW -> "债务"
        else -> "现金"
    }

    fun defaultOfType(type: Int): Int = drawableOfKey(defaultKey(type))

    /** 导入时只保存稳定的图标名称，忽略其他应用的 Android 资源 ID 和自定义占位项。 */
    fun bankKey(bankId: Int): String? {
        if (bankId <= 0) return null
        val res = bankDrawable(AccountEntity.TYPE_CASH, bankId)
        return (internet.firstOrNull { it.res == res } ?: bank.firstOrNull { it.res == res })?.key
    }

    /** 资源 id 是否是合法 drawable（用于区分「银行编号」与「drawable id」两种 iconRes 口径）。 */
    private fun isDrawable(res: Resources, id: Int): Boolean = try {
        res.getResourceTypeName(id) == "drawable"
    } catch (ignored: Exception) {
        false
    }

    /** 账户最终展示的图标（原版 c3.a.l）。 */
    fun of(res: Resources, account: AccountEntity?): Int {
        if (account == null) return R.drawable.ic_ui_wallet
        val key = account.icon
        if (!key.isNullOrEmpty()) {
            drawableOfKey(key).takeIf { it != 0 }?.let { return it }
            // 兼容「icon 里存 drawable 资源名」的写法
            val id = try {
                if (key.startsWith("ic_") || key.startsWith("ot_") || key.startsWith("bank_") || key.startsWith("home")) {
                    res.getIdentifier(key, "drawable", res.getResourcePackageName(R.drawable.ic_ui_wallet))
                } else {
                    0
                }
            } catch (ignored: Exception) {
                0
            }
            if (id != 0 && isDrawable(res, id)) return id
            // 自定义图片图标（.jpg / .png 文件名）交给调用方用 Glide 加载，这里给占位
            if (key.endsWith(".jpg") || key.endsWith(".png")) return R.drawable.ic_custom_icon
        }
        val iconRes = account.iconRes
        if (iconRes != 0) {
            return if (isDrawable(res, iconRes)) iconRes else bankDrawable(account.type, iconRes)
        }
        return defaultOfType(account.type)
    }
}

/** 银行 / 网络账户选择列表里的一项（原版 account/f）。 */
data class ExtraBankItem(val name: String, val id: Int, val initial: Char? = null)
