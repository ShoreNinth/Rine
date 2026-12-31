package dev.shoreninth.rine.extra

import dev.shoreninth.rine.data.entity.AccountEntity

/**
 * 银行 / 网络账户选择列表（原版 AccountBankSelectActivity.getBankList 与 initView 里的三张表）。
 *
 * id 与 [ExtraAccountIcons.bankDrawable] 的编号一一对应，银行按拼音首字母分组，多音字按地名读音标注。
 */
object ExtraBanks {

    /** 自定义项（原版固定最后一项）。 */
    const val CUSTOM_ID = 28

    internal val deposits: List<ExtraBankItem> = listOf(
        ExtraBankItem("北京银行", 1, 'B'),
        ExtraBankItem("百信银行", 121, 'B'),
        ExtraBankItem("重庆银行", 125, 'C'),
        ExtraBankItem("长沙银行", 2, 'C'),
        ExtraBankItem("成都银行", 3, 'C'),
        ExtraBankItem("达州银行", 128, 'D'),
        ExtraBankItem("工商银行", 4, 'G'),
        ExtraBankItem("甘肃银行", 104, 'G'),
        ExtraBankItem("光大银行", 5, 'G'),
        ExtraBankItem("广发银行", 6, 'G'),
        ExtraBankItem("广州银行", 7, 'G'),
        ExtraBankItem("贵州银行", 116, 'G'),
        ExtraBankItem("赣州银行", 123, 'G'),
        ExtraBankItem("河北银行", 122, 'H'),
        ExtraBankItem("湖北银行", 127, 'H'),
        ExtraBankItem("哈尔滨银行", 105, 'H'),
        ExtraBankItem("汇丰银行", 126, 'H'),
        ExtraBankItem("华融湘江银行", 112, 'H'),
        ExtraBankItem("杭州银行", 8, 'H'),
        ExtraBankItem("恒丰银行", 9, 'H'),
        ExtraBankItem("花旗银行", 106, 'H'),
        ExtraBankItem("徽商银行", 11, 'H'),
        ExtraBankItem("华夏银行", 10, 'H'),
        ExtraBankItem("建设银行", 12, 'J'),
        ExtraBankItem("江苏银行", 13, 'J'),
        ExtraBankItem("九江银行", 119, 'J'),
        ExtraBankItem("交通银行", 14, 'J'),
        ExtraBankItem("江西银行", 129, 'J'),
        ExtraBankItem("昆仑银行", 133, 'K'),
        ExtraBankItem("兰州银行", 107, 'L'),
        ExtraBankItem("柳州银行", 114, 'L'),
        ExtraBankItem("民生银行", 15, 'M'),
        ExtraBankItem("农村信用社", 102, 'N'),
        ExtraBankItem("南京银行", 16, 'N'),
        ExtraBankItem("宁波银行", 17, 'N'),
        ExtraBankItem("农业银行", 18, 'N'),
        ExtraBankItem("平安银行", 19, 'P'),
        ExtraBankItem("浦发银行", 20, 'P'),
        ExtraBankItem("青岛银行", 108, 'Q'),
        ExtraBankItem("青海银行", 109, 'Q'),
        ExtraBankItem("齐鲁银行", 120, 'Q'),
        ExtraBankItem("上海银行", 21, 'S'),
        ExtraBankItem("盛京银行", 115, 'S'),
        ExtraBankItem("山西银行", 113, 'S'),
        ExtraBankItem("苏州银行", 130, 'S'),
        ExtraBankItem("台州银行", 117, 'T'),
        ExtraBankItem("乌鲁木齐银行", 131, 'W'),
        ExtraBankItem("网商银行", 1010, 'W'),
        ExtraBankItem("微众银行", 103, 'W'),
        ExtraBankItem("温州银行", 118, 'W'),
        ExtraBankItem("西安银行", 101, 'X'),
        ExtraBankItem("厦门银行", 110, 'X'),
        ExtraBankItem("兴业银行", 22, 'X'),
        ExtraBankItem("邮政储蓄银行", 23, 'Y'),
        ExtraBankItem("众邦银行", 124, 'Z'),
        ExtraBankItem("珠海华润银行", 132, 'Z'),
        ExtraBankItem("招商银行", 24, 'Z'),
        ExtraBankItem("浙商银行", 25, 'Z'),
        ExtraBankItem("中国银行", 26, 'Z'),
        ExtraBankItem("中信银行", 27, 'Z'),
        ExtraBankItem("中原银行", 100, 'Z'),
        ExtraBankItem("郑州银行", 111, 'Z')
    )

    internal val wallets: List<ExtraBankItem> = listOf(
        ExtraBankItem("支付宝", 1000),
        ExtraBankItem("余额宝", 1015),
        ExtraBankItem("微信钱包", 1001),
        ExtraBankItem("零钱通", 1016),
        ExtraBankItem("分付", 1037),
        ExtraBankItem("QQ钱包", 1002),
        ExtraBankItem("云闪付", 1004),
        ExtraBankItem("数字人民币", 1017),
        ExtraBankItem("翼支付", 1013),
        ExtraBankItem("多多钱包", 1005),
        ExtraBankItem("余利宝", 1012),
        ExtraBankItem("网商贷", 1023),
        ExtraBankItem("支付宝小荷包", 1008),
        ExtraBankItem("饿了么", 1032),
        ExtraBankItem("蚂蚁财富", 1036),
        ExtraBankItem("东方财富", 1035),
        ExtraBankItem("京东金融", 1033),
        ExtraBankItem("京东小金库", 1034),
        ExtraBankItem("度小满", 1009),
        ExtraBankItem("百度有钱花", 1020),
        ExtraBankItem("360借条", 1014),
        ExtraBankItem("小鹅花钱", 1021),
        ExtraBankItem("挖财", 1030),
        ExtraBankItem("抖音", 1006),
        ExtraBankItem("快手", 1007),
        ExtraBankItem("哔哩哔哩", 1018),
        ExtraBankItem("微博", 1019),
        ExtraBankItem("唯品会", 1022),
        ExtraBankItem("永辉", 1024),
        ExtraBankItem("苏宁", 1025),
        ExtraBankItem("小米", 1029),
        ExtraBankItem("华为", 1031),
        ExtraBankItem("中国移动", 1026),
        ExtraBankItem("中国联通", 1027),
        ExtraBankItem("中国电信", 1028)
    )

    internal val credits: List<ExtraBankItem> = listOf(
        ExtraBankItem("花呗", 500),
        ExtraBankItem("京东白条", 502),
        ExtraBankItem("美团月付", 501),
        ExtraBankItem("抖音月付", 503)
    )

    /**
     * 某个账户类型对应的候选列表：
     * 1 储蓄卡 → 银行（名称带「储蓄卡」）；2 信用账户 → 花呗/白条/月付 + 银行（名称带「信用账户」）；3 网络账户 → 钱包类；
     * 其它类型原版直接 finish，这里返回空列表由调用方处理。
     */
    fun listOf(type: Int): List<ExtraBankItem> = when (type) {
        AccountEntity.TYPE_DEBIT ->
            deposits.map { it.copy(name = it.name + "储蓄卡") } +
                ExtraBankItem("自定义", CUSTOM_ID)
        AccountEntity.TYPE_CREDIT -> credits +
            deposits.map { it.copy(name = it.name + "信用账户") } +
            ExtraBankItem("自定义", CUSTOM_ID)
        AccountEntity.TYPE_NET -> wallets + ExtraBankItem("自定义", 1003)
        else -> emptyList()
    }
}
