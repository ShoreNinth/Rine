package dev.shoreninth.rine.transfer.import

import dev.shoreninth.rine.data.entity.DetailEntity

/**
 * 微信 / 支付宝账单的「交易描述 → 内置分类」匹配（对齐原版 s4/a.java:222-279 的
 * `e(detailType, 父类名, 分类名)` 文本匹配语义，以及 r4/a.java、r4/c.java 的
 * 退款返款 / 信用还款 / 账户互转 / 备用金 特殊业务规则）。
 *
 * 原版的做法是用账单里的分类文本命中 `ItemTypeEntity`（同名即复用，否则新建）；
 * 本工程默认分类表结构不同，这里用关键词表把渠道分类/商品说明映射到内置的一级/二级分类，
 * 命中不了再由 [ImportEngine] 落「导入支出」等根分类 —— 这样导入几百笔后绝大多数行
 * 已经是可用分类，用户只需要处理少数没命中的（transfer.md #3）。
 */
object ChannelClassifier {

    /** 命中结果：一级分类名 + 二级分类名。 */
    data class Match(val categoryName: String, val itemName: String)

    private data class Rule(
        val categoryName: String,
        val itemName: String,
        val keywords: List<String>
    )

    /** 支出关键词表（按「先命中先用」排序，靠前的更具体）。 */
    private val EXPENSE = listOf(
        Rule("餐饮", "小吃", listOf("外卖", "美团", "饿了么", "快餐", "小吃", "沙县", "肯德基", "麦当劳", "汉堡", "麻辣烫", "包子", "面馆", "餐厅", "饭店", "食堂")),
        Rule("餐饮", "饮料", listOf("奶茶", "咖啡", "星巴克", "瑞幸", "喜茶", "蜜雪", "茶饮", "饮料", "可乐", "矿泉水")),
        Rule("餐饮", "买菜原料", listOf("超市", "生鲜", "菜市场", "买菜", "果蔬", "盒马", "永辉", "沃尔玛", "家乐福")),
        Rule("交通", "打车", listOf("滴滴", "打车", "曹操", "T3", "出租车", "网约车")),
        Rule("交通", "地铁", listOf("地铁", "轨道交通")),
        Rule("交通", "公交", listOf("公交", "巴士")),
        Rule("交通", "加油", listOf("加油", "中石化", "中石油", "壳牌")),
        Rule("交通", "火车", listOf("铁路", "12306", "火车票", "高铁")),
        Rule("交通", "飞机", listOf("航空", "机票", "航班")),
        Rule("交通", "停车费", listOf("停车", "ETC", "过路", "高速")),
        Rule("购物", "生活用品", listOf("便利店", "百货", "日用品", "超市便利", "名创优品")),
        Rule("购物", "服饰鞋包", listOf("服装", "服饰", "鞋", "箱包", "优衣库", "淘宝", "天猫", "京东", "拼多多", "网购")),
        Rule("购物", "电子数码", listOf("电子", "数码", "手机", "电脑", "小米", "华为", "苹果")),
        Rule("购物", "化妆护肤", listOf("化妆", "护肤", "美妆", "屈臣氏", "丝芙兰")),
        Rule("娱乐", "影视会员", listOf("视频会员", "腾讯视频", "爱奇艺", "优酷", "Netflix", "会员")),
        Rule("娱乐", "电影", listOf("电影", "影城", "万达影", "猫眼", "淘票票")),
        Rule("娱乐", "网游电玩", listOf("游戏", "Steam", "点卡", "手游")),
        Rule("娱乐", "旅游度假", listOf("旅游", "携程", "去哪儿", "飞猪", "酒店", "民宿")),
        Rule("居家", "水电燃气", listOf("电费", "水费", "燃气", "国家电网", "水务")),
        Rule("居家", "话费", listOf("话费", "移动", "联通", "电信", "充值")),
        Rule("居家", "电脑宽带", listOf("宽带", "广电")),
        Rule("居家", "物业费", listOf("物业")),
        Rule("居家", "快递邮政", listOf("快递", "顺丰", "邮政", "菜鸟")),
        Rule("居家", "住宿房租", listOf("房租", "租金", "租房")),
        Rule("医疗", "医疗药品", listOf("医院", "药房", "药店", "诊所", "大药房", "卫生院")),
        Rule("教育", "学费", listOf("学费", "学校", "大学")),
        Rule("教育", "培训考试", listOf("培训", "教育", "网课", "考试")),
        Rule("投资", "基金", listOf("基金")),
        Rule("投资", "保险", listOf("保险")),
        Rule("人情", "礼金红包", listOf("红包", "转账给", "礼金")),
        Rule("人情", "慈善捐款", listOf("捐款", "公益", "慈善"))
    )

    /** 收入关键词表。 */
    private val INCOME = listOf(
        Rule("收入", "工资薪水", listOf("工资", "薪资", "代发工资", "薪金")),
        Rule("收入", "退款返款", listOf("退款", "返款", "退回", "退货")),
        Rule("收入", "报销款", listOf("报销")),
        Rule("收入", "红包", listOf("红包", "压岁")),
        Rule("收入", "利息", listOf("利息", "余额宝收益", "理财收益")),
        Rule("收入", "奖金", listOf("奖金", "年终奖", "绩效")),
        Rule("收入", "兼职外快", listOf("兼职", "外快", "稿费")),
        Rule("收入", "礼金", listOf("礼金"))
    )

    /**
     * 按交易描述匹配内置分类。
     *
     * @param detailType 0 支出 / 1 收入；转账、借贷由引擎的业务规则处理，不走这里
     * @param texts 分类线索（渠道分类名、商品/商品说明、交易对方、备注），按优先级传入
     */
    fun classify(detailType: Int, vararg texts: String): Match? {
        val rules = when (detailType) {
            DetailEntity.TYPE_INCOME -> INCOME
            DetailEntity.TYPE_SPEEDING -> EXPENSE
            else -> return null
        }
        val blob = texts.filter { it.isNotBlank() }.joinToString(" ")
        if (blob.isBlank()) return null
        rules.forEach { rule ->
            if (rule.keywords.any { blob.contains(it, ignoreCase = true) }) {
                return Match(rule.categoryName, rule.itemName)
            }
        }
        return null
    }
}
