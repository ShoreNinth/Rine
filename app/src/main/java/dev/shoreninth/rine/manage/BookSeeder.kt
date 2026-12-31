package dev.shoreninth.rine.manage

import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.DefaultData
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopGroupEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagGroupEntity
import java.util.Calendar

/**
 * 新建账本时的默认数据（原版 f1.b.n(bookId) / BookEditViewModel.save 的模板分支）。
 *
 * 原版规则：
 * - 模板 0（日常）：系统 + 餐饮 + 收入 + 转账 + 借贷，6 个内置成员（自己/孩子/父母/亲戚/朋友/家庭公共）；
 * - 模板 1（空白）：系统 + 转账 + 借贷 + 收入，只有成员「自己」；
 * - 模板 2~6（生意/旅行/人情/宝宝/汽车）：系统 + 转账 + 借贷 + 专属支出分类 + 收入；
 *   宝宝模板额外插入成员「孩子」；
 * - 所有模板都建标签分组、商家分组，以及一条首页显示的「本月预算」。
 */
internal object BookSeeder {

    /** 默认账本 id（原版 ConfigEntity 里固定取 get(1L)）。 */
    const val DEFAULT_BOOK_ID = 1L

    /** 原版 f1.b.n 的创建顺序。 */
    private val SYSTEM_TYPES = listOf("系统", "转账", "借贷")

    /** 原版 a4.b default + c3.h.D/A/G/y 的创建顺序。 */
    private val DAILY_TYPES = listOf("系统", "餐饮", "收入", "转账", "借贷")

    private val MEMBER_ICONS = mapOf(
        "自己" to "m3",
        "孩子" to "m2",
        "父母" to "m8",
        "亲戚" to "m7",
        "朋友" to "m1",
        "家庭公共" to "m6"
    )

    /** 原版 BookEditViewModel.save：新建账本按模板播种分类。 */
    suspend fun seedNewBook(db: AppDatabase, newBookId: Long, template: Int) {
        if (template == 0) {
            addDefs(db, newBookId, DefaultData.categoryDefs(DAILY_TYPES))
        } else {
            addDefs(db, newBookId, DefaultData.categoryDefs(SYSTEM_TYPES))
            when (template) {
                1 -> addIncomeType(db, newBookId)
                2 -> addBusinessType(db, newBookId)
                3 -> addTravelType(db, newBookId)
                4 -> addFavorType(db, newBookId)
                5 -> addBabyType(db, newBookId)
                6 -> addCarType(db, newBookId)
            }
        }
        createDefaultGroups(db, newBookId, allMembers = template == 0)
        if (template == 5) {
            db.memberDao().insert(
                MemberEntity(bookId = newBookId, name = "孩子", icon = "m2", order = 1)
            )
        }
        addDefaultBudget(db, newBookId)
    }

    private suspend fun addDefs(db: AppDatabase, bookId: Long, defs: List<DefaultData.CategoryDef>) {
        defs.forEach { def ->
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
                        // 原版 ItemTypeEntity 三参构造：icon 默认等于名称
                        icon = subName,
                        order = index.toLong(),
                        useCount = useCount
                    )
                )
            }
        }
    }

    private suspend fun addIncomeType(db: AppDatabase, bookId: Long) {
        addType(db, bookId, "收入", "Income", 1, emptyList())
    }

    private suspend fun addBusinessType(db: AppDatabase, bookId: Long) {
        addType(
            db, bookId, "生意", "Store", 0,
            listOf(
                "进货采购", "人工支出", "材料辅助", "办公费用", "交通运输", "工程付款", "运营费",
                "会务费", "营销广告", "店面租金", "注册登记", "纳税" to "助学贷款", "生意其它"
            )
        )
        addType(
            db, bookId, "收入", "Income", 1,
            listOf("营业收入", "销售款", "报销款", "应收款", "赔付款", "工程款", "漏记款", "退款返款", "其它")
        )
    }

    private suspend fun addTravelType(db: AppDatabase, bookId: Long) {
        addType(
            db, bookId, "旅行", "旅游度假", 0,
            listOf(
                "吃喝" to "午餐", "旅游团费" to "iw7c_19", "酒店住宿" to "iw7c_59",
                "交通出行" to "公交", "娱乐项目" to "娱乐其它", "门票" to "麻将棋牌",
                "旅游购物" to "购物其它", "租车费" to "打车", "加油充电" to "加油",
                "过路费" to "过路过桥", "旅行其它" to "旅游度假"
            )
        )
        addType(db, bookId, "收入", "Income", 1, listOf("漏记款", "其它"))
    }

    private suspend fun addFavorType(db: AppDatabase, bookId: Long) {
        addType(
            db, bookId, "人情", "Money", 0,
            listOf("礼金红包", "物品", "孝敬", "请客", "给予", "代付款", "慈善捐款", "人情其它")
        )
        addType(db, bookId, "收入", "Income", 1, listOf("礼金", "红包", "漏记款", "其它"))
    }

    private suspend fun addBabyType(db: AppDatabase, bookId: Long) {
        addType(
            db, bookId, "宝宝", "Baby", 0,
            listOf(
                "宝宝生活" to "宝宝用品", "宝宝服饰" to "服饰鞋包", "宝宝玩具" to "iw7c_137",
                "奶粉" to "iw7c_14", "宝宝用品" to "iw7c_15", "月子用品" to "保健用品",
                "保姆费" to "午餐", "医疗费" to "住院费", "早教费" to "报刊书籍",
                "亲子娱乐" to "娱乐其它", "宝宝其它" to "宝宝用品"
            )
        )
        addType(
            db, bookId, "收入", "Income", 1,
            listOf("礼金红包" to "红包", "漏记款", "其它")
        )
    }

    private suspend fun addCarType(db: AppDatabase, bookId: Long) {
        addType(
            db, bookId, "汽车", "车款车贷", 0,
            listOf(
                "加油", "充电", "停车费", "洗车", "过路费" to "过路过桥", "保养维修",
                "配件" to "娱乐其它", "玻璃水" to "家居百货", "改装" to "营业收入",
                "车饰" to "漏记款", "车检" to "iw7c_121", "车险",
                "车款车贷" to "利息支出", "汽车其它" to "车款车贷"
            )
        )
        addType(db, bookId, "收入", "Income", 1, listOf("退款返款", "漏记款", "其它"))
    }

    /** 支持 "名称" 或 "名称" to "图标" 两种写法；未指定图标时按原版三参构造取名称。 */
    private suspend fun addType(
        db: AppDatabase,
        bookId: Long,
        name: String,
        icon: String,
        detailType: Int,
        subNames: List<Any>
    ) {
        val categoryId = db.categoryDao().insert(
            CategoryEntity(
                bookId = bookId,
                detailType = detailType,
                name = name,
                icon = icon,
                order = 0
            )
        )
        subNames.forEachIndexed { index, raw ->
            val (subName, subIcon) = when (raw) {
                is Pair<*, *> -> raw.first.toString() to (raw.second?.toString() ?: raw.first.toString())
                else -> raw.toString() to raw.toString()
            }
            db.subCategoryDao().insert(
                SubCategoryEntity(
                    categoryId = categoryId,
                    bookId = bookId,
                    detailType = detailType,
                    name = subName,
                    icon = subIcon,
                    order = index.toLong()
                )
            )
        }
    }

    /** 新账本的分组、默认角色与首页预算。 */
    suspend fun createDefaultGroups(db: AppDatabase, newBookId: Long, allMembers: Boolean = false) {
        val groupName = "默认分组"
        if (db.tagGroupDao().all().none { it.bookId == newBookId }) {
            db.tagGroupDao().insert(TagGroupEntity(bookId = newBookId, name = groupName, order = 0))
        }
        if (db.shopGroupDao().all().none { it.bookId == newBookId }) {
            db.shopGroupDao().insert(ShopGroupEntity(bookId = newBookId, name = groupName, order = 0))
        }
        if (db.memberDao().all().none { it.bookId == newBookId }) {
            if (allMembers) {
                listOf("自己", "孩子", "父母", "亲戚", "朋友", "家庭公共").forEachIndexed { index, name ->
                    db.memberDao().insert(
                        MemberEntity(
                            bookId = newBookId,
                            name = name,
                            icon = MEMBER_ICONS[name] ?: "m1",
                            order = index.toLong(),
                            isDefault = index == 0
                        )
                    )
                }
            } else {
                db.memberDao().insert(
                    MemberEntity(bookId = newBookId, name = "自己", icon = "m3", order = 0, isDefault = true)
                )
            }
        }
    }

    /** 原版 c3.h.z(bookId)：BudgetGroupEntity + BudgetItemEntity.c(bookId,true)。 */
    suspend fun addDefaultBudget(db: AppDatabase, bookId: Long) {
        if (db.budgetDao().list(bookId).isNotEmpty()) return
        val now = Calendar.getInstance()
        val (start, next) = DateUtils.monthRange(now.get(Calendar.YEAR), now.get(Calendar.MONTH), 1)
        db.budgetDao().insert(
            BudgetItemEntity(
                bookId = bookId,
                name = "本月预算",
                icon = "iw7c_155",
                amount = 2000.0,
                type = BudgetItemEntity.TYPE_MONTH,
                startDate = start,
                endDate = next,
                isRepeat = true,
                detailType = 0,
                isDefault = true,
                showHome = true,
                order = -1
            )
        )
    }
}
