package dev.shoreninth.rine.data

import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.ConfigEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopGroupEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagGroupEntity
import kotlinx.coroutines.sync.withLock

/**
 * 新装/新建账本的默认数据，内容对齐原版 4.0.8（详见 docs/spec/data-model.md §7）。
 * 注意：分类与二级分类的「名字」被业务逻辑按字符串引用（如「退款」「账单分期」「借入」「收款」），不可改名。
 */
object DefaultData {

    // ---------------- 支出分类 ----------------

    private val EXPENSE = listOf(
        CategoryDef("餐饮", "Food", listOf(
            "早餐" to 4000, "午餐" to 3999, "晚餐" to 3998, "夜宵" to 3997, "买菜原料" to 2,
            "饮料" to 1, "水果" to 1, "下午茶" to 0, "零食" to 0, "油盐酱醋" to 0,
            "餐卡充值" to 0, "伙食费" to 0, "外卖会员" to 0, "小吃" to 0, "酒水" to 0,
            "餐饮其它" to 0
        )),
        CategoryDef("交通", "Car", listOf(
            "公交" to 1, "打车" to 1, "加油" to 0, "充电" to 0, "停车费" to 0, "地铁" to 0,
            "火车" to 0, "长途汽车" to 0, "飞机" to 0, "自行车" to 0, "船舶" to 0,
            "保养维修" to 0, "过路过桥" to 0, "罚款赔偿" to 0, "车款车贷" to 0, "车险" to 0,
            "洗车" to 0, "公交卡充值" to 0, "交通其它" to 0
        )),
        CategoryDef("购物", "Shopping", listOf(
            "服饰鞋包" to 0, "家居百货" to 0, "电器" to 0, "生活用品" to 1, "宝宝用品" to 0,
            "化妆护肤" to 0, "烟酒" to 0, "电子数码" to 0, "软件会员" to 0, "虚拟充值" to 0,
            "文具玩具" to 0, "报刊书籍" to 0, "珠宝首饰" to 0, "家具家纺" to 0, "保健用品" to 0,
            "摄影文印" to 0, "配眼镜" to 0, "购物其它" to 0
        )),
        CategoryDef("娱乐", "Play", listOf(
            "电影" to 0, "旅游度假" to 0, "网游电玩" to 0, "影视会员" to 0, "麻将棋牌" to 0,
            "洗浴足浴" to 0, "运动健身" to 0, "花鸟宠物" to 0, "聚会玩乐" to 0, "茶酒咖啡" to 0,
            "KTV" to 0, "歌舞演出" to 0, "亲子活动" to 0, "娱乐其它" to 0
        )),
        CategoryDef("居家", "Home", listOf(
            "水电燃气" to 1, "住宿房租" to 1, "话费" to 1, "美发美容" to 0, "材料建材" to 0,
            "房款房贷" to 0, "快递邮政" to 0, "电脑宽带" to 0, "家政服务" to 0, "物业费" to 0,
            "婚纱摄影" to 0, "运货搬家" to 0, "手续费" to 0, "漏记款" to 0, "居家其它" to 0
        )),
        CategoryDef("医疗", "Medical", listOf(
            "医疗药品" to 0, "挂号门诊" to 0, "养身保健" to 0, "疫苗费" to 0, "住院费" to 0,
            "体检费" to 0, "产检费" to 0, "养老院" to 0, "洗牙补牙" to 0, "医疗其它" to 0
        )),
        CategoryDef("教育", "School", listOf(
            "学杂教材" to 0, "学费" to 0, "培训考试" to 0, "幼儿教育" to 0, "家教补习" to 0,
            "出国留学" to 0, "助学贷款" to 0, "教育其它" to 0
        )),
        CategoryDef("投资", "Investment", listOf(
            "利息支出" to 0, "保险" to 0, "出资" to 0, "基金" to 0, "股票" to 0, "P2P" to 0,
            "数字货币" to 0, "不动产" to 0, "理财产品" to 0, "投资贷款" to 0, "银行存款" to 0,
            "证券期货" to 0, "外汇" to 0, "贵金属" to 0, "收藏品" to 0, "投资其它" to 0
        )),
        CategoryDef("人情", "Money", listOf(
            "礼金红包" to 0, "物品" to 0, "孝敬" to 0, "请客" to 0, "给予" to 0,
            "代付款" to 0, "慈善捐款" to 0, "人情其它" to 0
        )),
        CategoryDef("生意", "Store", listOf(
            "进货采购" to 0, "人工支出" to 0, "材料辅助" to 0, "办公费用" to 0, "交通运输" to 0,
            "工程付款" to 0, "运营费" to 0, "会务费" to 0, "营销广告" to 0, "店面租金" to 0,
            "注册登记" to 0, "生意其它" to 0
        ))
    )

    // ---------------- 收入 / 转账 / 借贷 / 系统 ----------------

    private val INCOME = CategoryDef("收入", "Income", detailType = 1, subs = listOf(
        "工资薪水" to 10, "兼职外快" to 0, "营业收入" to 0, "红包" to 2, "利息" to 2,
        "销售款" to 0, "退款返款" to 2, "报销款" to 2, "福利补贴" to 1, "应收款" to 0,
        "生活费" to 1, "奖金" to 1, "基金" to 1, "礼金" to 0, "租金" to 1, "股票" to 1,
        "保险" to 0, "工程款" to 0, "赔付款" to 0, "漏记款" to 1, "其它" to 0
    ))

    private val TRANSFER = CategoryDef("转账", "Transfer", listOf(
        "账户互转" to 4000, "信用还款" to 3999, "理财买入" to 3998, "理财赎回" to 3997
    ), detailType = 2)

    private val BORROW = CategoryDef("借贷", "Borrow", listOf(
        "借入" to 4000, "借出" to 3999, "还款" to 3998, "收款" to 3997
    ), detailType = 3)

    private val SYSTEM = CategoryDef("系统", "Borrow", listOf(
        "余额变更" to 0, "退款" to 0, "账单分期" to 0
    ), detailType = 4)

    private val MEMBERS = listOf("自己", "孩子", "父母", "亲戚", "朋友", "家庭公共")

    /** 原版 c3.h.s(name)：内置成员的固定头像 key。 */
    private val MEMBER_ICONS = mapOf(
        "自己" to "m3",
        "孩子" to "m2",
        "父母" to "m8",
        "亲戚" to "m7",
        "朋友" to "m1",
        "家庭公共" to "m6"
    )

    data class CategoryDef(
        val name: String,
        val icon: String,
        val subs: List<Pair<String, Long>>,
        val detailType: Int = 0
    )

    /** 分类管理「重置类别」用：按维度取内置分类定义（原版 c3.h.D 支出 / c3.h.A 收入重建默认）。 */
    internal fun defsOf(detailType: Int): List<CategoryDef> = when (detailType) {
        0 -> EXPENSE
        1 -> listOf(INCOME)
        else -> emptyList()
    }

    /** 原版模板播种用：按给定顺序取出内置分类定义（名称/图标/二级分类/使用次数）。 */
    internal fun categoryDefs(names: List<String>): List<CategoryDef> {
        val all = EXPENSE + listOf(INCOME, TRANSFER, BORROW, SYSTEM)
        return names.mapNotNull { name -> all.find { it.name == name } }
    }

    private val initLock = kotlinx.coroutines.sync.Mutex()

    @Volatile
    private var initialized = false

    /** 执行首装初始化（幂等 + 并发安全）：账本、分类、成员、分组、默认预算、配置。 */
    suspend fun initIfNeeded(db: AppDatabase) {
        if (initialized) return
        initLock.withLock {
            if (initialized || db.configDao().get() != null) {
                initialized = true
                return
            }
            // 已有分类/账本说明初始化其实已经跑过（旧版本升级或上次被取消），只补 config
            if (db.categoryDao().all().isNotEmpty() || db.accountBookDao().all().isNotEmpty()) {
                db.configDao().save(
                    dev.shoreninth.rine.data.entity.ConfigEntity(
                        id = 1,
                        monthStart = 1,
                        firstStart = System.currentTimeMillis()
                    )
                )
                initialized = true
                return
            }
            initInternal(db)
            initialized = true
        }
    }

    private suspend fun initInternal(db: AppDatabase) {
        val now = System.currentTimeMillis()

        // 1. 默认账本 id=1
        val book = AccountBookEntity(
            name = "日常账本",
            icon = "home0",
            currency = 0,
            monthStart = 1,
            order = now,
            useCount = 1
        )
        val bookId = db.accountBookDao().insert(book)

        // 2. 分类
        (EXPENSE + listOf(INCOME, TRANSFER, BORROW, SYSTEM)).forEach { def ->
            val categoryId = db.categoryDao().insert(
                CategoryEntity(
                    bookId = bookId,
                    detailType = def.detailType,
                    name = def.name,
                    icon = def.icon,
                    order = 0
                )
            )
            def.subs.forEachIndexed { index, (subName, useCount) ->
                db.subCategoryDao().insert(
                    SubCategoryEntity(
                        categoryId = categoryId,
                        bookId = bookId,
                        detailType = def.detailType,
                        name = subName,
                        // 原版：二级分类 icon 默认等于名称
                        icon = subName,
                        order = index.toLong(),
                        useCount = useCount
                    )
                )
            }
        }

        // 2.5 默认现金账户（原版不预置，这里给一个可用的默认账户）
        db.accountDao().insert(
            dev.shoreninth.rine.data.entity.AccountEntity(
                name = "现金",
                type = dev.shoreninth.rine.data.entity.AccountEntity.TYPE_CASH,
                icon = "Money",
                balance = 0.0,
                order = 0,
                isRecordNetAssets = true,
                isInclude = true
            )
        )

        // 3. 成员
        MEMBERS.forEachIndexed { index, name ->
            db.memberDao().insert(
                MemberEntity(
                    bookId = bookId,
                    name = name,
                    icon = MEMBER_ICONS[name] ?: "m1",
                    order = index.toLong(),
                    isDefault = index == 0
                )
            )
        }

        // 4. 分组
        db.tagGroupDao().insert(TagGroupEntity(bookId = bookId, name = "默认分组", order = 0))
        db.shopGroupDao().insert(ShopGroupEntity(bookId = bookId, name = "默认分组", order = 0))

        // 5. 默认预算
        db.budgetDao().insert(
            BudgetItemEntity(
                bookId = bookId,
                name = "本月预算",
                icon = "iw7c_155",
                // 原版首次启动会建一条 2000 元的「本月预算」（首页显示 剩余 2,000.00）
                amount = 2000.0,
                isDefault = true,
                detailType = 0,
                type = BudgetItemEntity.TYPE_MONTH,
                isRepeat = true,
                order = -1,
                showHome = true
            )
        )

        // 6. 全局配置（初始化锚点）
        db.configDao().save(ConfigEntity(id = 1, monthStart = 1, firstStart = now))
        db.appConfigDao().put(AppConfigEntity("init_version", "1"))
    }
}