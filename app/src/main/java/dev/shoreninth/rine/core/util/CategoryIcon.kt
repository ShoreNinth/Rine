package dev.shoreninth.rine.core.util

import dev.shoreninth.rine.R

/**
 * 分类图标映射：
 * icon 字段存的是分类/图标「键」字符串（枚举名或图标 key），统一映射到 Material Symbols Rounded 填充 drawable（ic_cat_*）。
 */
object CategoryIcon {

    fun of(icon: String?): Int = ofOrNull(icon) ?: R.drawable.ic_cat_receipt

    /** 已知图标返回 drawable，未知返回 null（用于回退到按分类名匹配）。 */
    fun ofOrNull(icon: String?): Int? {
        if (icon.isNullOrEmpty()) return null
        // TypeIconActivity 保存 drawable 资源名（如 ic_cat_meal），按名查表
        drawableMap[icon]?.let { return it }
        return when (icon) {
            "Food" -> R.drawable.ic_cat_meal
            "Car" -> R.drawable.ic_cat_car
            "Home" -> R.drawable.ic_cat_home
            "Investment" -> R.drawable.ic_cat_stats
            "Medical" -> R.drawable.ic_cat_med
            "Money" -> R.drawable.ic_cat_gift
            "Play" -> R.drawable.ic_cat_play
            "Shopping" -> R.drawable.ic_cat_bag
            "Baby" -> R.drawable.ic_cat_heart
            "Store" -> R.drawable.ic_cat_store
            "Borrow", "Transfer" -> R.drawable.ic_cat_swap
            "Income" -> R.drawable.ic_cat_pay
            "School" -> R.drawable.ic_cat_learn
            else -> subMap[icon]
        }
    }

    /** 二级分类图标：按分类名映射到 Rounded 填充图标。 */
    fun ofSubItem(name: String?): Int {
        if (name.isNullOrEmpty()) return R.drawable.ic_cat_receipt
        return of(name)
    }

    /** drawable 资源名 -> id，供 TypeIconActivity 选中的图标 key 解析。 */
    private val drawableMap: Map<String, Int> by lazy {
        R.drawable::class.java.fields.associate { field ->
            field.name to (runCatching { field.getInt(null) }.getOrDefault(0))
        }
    }

    private val subMap = buildMap {
        fun group(icon: Int, vararg names: String) {
            names.forEach { put(it, icon) }
        }
        group(R.drawable.ic_cat_meal, "餐饮", "午餐", "小吃", "伙食费", "外卖会员", "零食", "油盐酱醋", "餐饮其它")
        group(R.drawable.ic_cat_toast, "早餐")
        group(R.drawable.ic_cat_dinner, "晚餐")
        group(R.drawable.ic_cat_moon, "夜宵")
        group(R.drawable.ic_cat_cafe, "下午茶", "饮料", "咖啡", "酒水", "茶酒咖啡", "烟酒")
        group(R.drawable.ic_cat_fruit, "水果", "买菜原料", "买菜")
        group(R.drawable.ic_cat_train, "地铁", "公交", "火车", "交通", "火车票", "高铁")
        group(R.drawable.ic_cat_car, "打车", "加油", "修车", "保养维修", "汽车", "停车费", "过路过桥", "租车", "车险", "洗车", "长途汽车", "交通其它")
        group(R.drawable.ic_cat_travel, "旅游", "旅行", "飞机", "机票", "出差", "旅游度假", "出国留学", "船舶")
        group(R.drawable.ic_cat_bag, "购物", "衣服", "日用品", "生活用品", "服饰", "鞋帽", "数码", "美妆", "化妆品", "服饰鞋包", "家居百货", "化妆护肤", "珠宝首饰", "购物其它", "配眼镜")
        group(R.drawable.ic_cat_pay, "工资薪水", "工资", "薪水", "兼职", "兼职外快", "收入")
        group(R.drawable.ic_cat_bonus, "奖金")
        group(R.drawable.ic_cat_receipt, "报销", "报销款")
        group(R.drawable.ic_cat_coin, "利息", "收款", "利息支出", "手续费", "数字货币", "贵金属")
        group(R.drawable.ic_cat_wallet, "生活费", "福利补贴", "余额变更")
        group(R.drawable.ic_cat_card, "餐卡充值", "还款", "信用卡", "信用还款", "充值", "公交卡充值", "虚拟充值", "银行存款")
        group(R.drawable.ic_cat_swap, "转账", "账户互转", "退款", "退款返款")
        group(R.drawable.ic_cat_loan, "借贷", "车款车贷", "助学贷款", "投资贷款", "账单分期")
        group(R.drawable.ic_cat_income, "借入", "理财赎回", "营业收入", "销售款", "应收款", "工程款", "赔付款")
        group(R.drawable.ic_cat_expense, "借出", "理财买入")
        group(R.drawable.ic_cat_home, "房租", "居家", "住宿", "住宿房租", "物业费", "房贷", "租房", "租金", "房款房贷", "材料建材", "家政服务", "家具家纺", "居家其它", "不动产", "店面租金")
        group(R.drawable.ic_cat_gift, "人情", "红包", "礼物", "礼金", "礼品", "礼金红包", "给予", "请客", "物品", "人情其它")
        group(R.drawable.ic_cat_bolt, "水电费", "电费", "水费", "燃气费", "水电燃气", "充电", "电器")
        group(R.drawable.ic_cat_phone, "话费", "电子数码", "软件会员", "电脑宽带")
        group(R.drawable.ic_cat_edit, "漏记款")
        group(R.drawable.ic_cat_learn, "学习", "教育", "学费", "书籍", "培训", "培训考试", "幼儿教育", "家教补习", "教育其它")
        group(R.drawable.ic_cat_med, "医疗", "药品", "买药", "看病", "挂号费", "医疗药品", "挂号门诊",
            "疫苗费", "住院费", "体检费", "洗牙补牙", "医疗其它")
        group(R.drawable.ic_cat_heart, "养身保健", "保健用品", "产检费", "养老院", "宝宝用品", "孝敬",
            "慈善捐款", "花鸟宠物", "亲子活动", "运动健身", "美发美容", "洗浴足浴")
        group(R.drawable.ic_cat_book, "报刊书籍", "学杂教材", "文具玩具", "办公费用")
        group(R.drawable.ic_cat_camera, "摄影文印", "婚纱摄影")
        group(R.drawable.ic_cat_cycle, "自行车")
        group(R.drawable.ic_cat_store, "生意", "进货采购", "材料辅助", "运营费", "会务费", "营销广告", "生意其它")
        group(R.drawable.ic_cat_archive, "快递邮政", "运货搬家", "交通运输", "收藏品")
        group(R.drawable.ic_cat_expense, "罚款赔偿", "代付款", "工程付款", "人工支出")
        group(R.drawable.ic_cat_pass, "保险", "注册登记")
        group(R.drawable.ic_cat_globe, "外汇")
        group(R.drawable.ic_cat_play, "娱乐", "电影", "游戏", "休闲娱乐", "网游电玩", "影视会员", "麻将棋牌", "聚会玩乐", "KTV", "歌舞演出", "娱乐其它")
        group(R.drawable.ic_cat_stats, "投资", "理财", "股票", "理财产品", "P2P", "出资", "证券期货", "投资其它")
        group(R.drawable.ic_cat_pie, "基金")
    }
}
