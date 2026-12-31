package dev.shoreninth.rine.scheme

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 记账模板 / 方案（原版 entity/TemplateEntity 的常用字段子集）。
 *
 * 原版模板用 ObjectBox 的 ToOne/ToMany 关联类别、账户、商家、标签、角色；
 * 这里直接存 id + 冗余名称，既不需要连表查询，也能在关联对象被删掉时照常展示。
 *
 * 本工程按任务约定用 AppConfigEntity 里的 JSON（key = `scheme_list`）保存，
 * 不改 AppDatabase（避免 DB 版本升级触发 fallbackToDestructiveMigration 清库）。
 */
data class SchemeModel(
    var id: Long = 0,
    /** 模板名称（原版 TemplateEntity.name） */
    var name: String = "",
    /** 0 支出 / 1 收入 / 2 转账 / 3 借贷（原版 detailType） */
    var detailType: Int = 0,
    var typeId: Long = 0,
    var itemTypeId: Long = 0,
    var typeName: String = "",
    var itemTypeName: String = "",
    /** 二级分类图标 key（列表图标用，见 CategoryIcon） */
    var icon: String? = null,
    var accountId: Long = 0,
    var account2Id: Long = 0,
    /** 币种 id（0 = 基础币种） */
    var currency: Int = 0,
    /** 金额（默认金额，0 表示使用时再填） */
    var amount: Double = 0.0,
    /**
     * 原币金额（原版 TemplateEntity.currencyAmount，由明细 h() 复制）。
     * 0 表示沿用 [amount]（旧版本 JSON 没有这个字段，Gson 取默认 0）。
     */
    var currencyAmount: Double = 0.0,
    var preferentialAmount: Double = 0.0,
    var handlingFee: Double = 0.0,
    var interest: Double = 0.0,
    var remark: String = "",
    var shopId: Long = 0,
    var shopName: String = "",
    var tagIds: List<Long> = emptyList(),
    var tagName: String = "",
    var memberIds: List<Long> = emptyList(),
    var memberName: String = "",
    /** 快速保存（原版 isAuto）：有金额的模板点击后直接入账 */
    var isAuto: Boolean = false,
    /** 不计入支出（原版 isNotInclude，对应布局 detail_not_include_speeding） */
    var isNotInclude: Boolean = false,
    /** 不计入预算（原版 TemplateEntity.isReimbursement，对应布局 budget_not_include） */
    var budgetExclude: Boolean = false,
    /** 报销（原版 bx == 1） */
    var bx: Boolean = false,
    /** 预收 / 预支（原版 isPre） */
    var isPre: Boolean = false,
    /** 排序用的创建时间（原版 order） */
    var order: Long = 0,
    /**
     * 所属账本（原版 TemplateEntity.bookId）。
     * 0 表示「所有账本可见」：旧版本保存的模板 JSON 里没有这个字段，Gson 会取默认 0，
     * 这样升级后依然能在每个账本下看到自己的老模板，不会突然「全部消失」。
     */
    var bookId: Long = 0
)

/** 模板信息是否足够直接入账（金额、类别、账户齐全；转账/借贷还要有第二个账户）。 */
fun SchemeModel.isComplete(): Boolean {
    if (amount <= 0.0) return false
    if (typeId == 0L || accountId == 0L) return false
    if (detailType >= 2 && account2Id == 0L) return false
    if (detailType >= 2 && account2Id == accountId) return false
    return true
}

/**
 * 模板存储 + 一键记账（原版 DetailTemplateViewModel / DetailTemplateCreateViewModel + TemplateEntity 的读写）。
 *
 * 当前以 JSON 存于 app_config，接口封装在 [SchemeStore] 内。
 */
object SchemeStore {

    private const val KEY_SCHEME_LIST = "scheme_list"

    private val gson = Gson()

    private val mutex = Mutex()

    private val listType = object : TypeToken<List<SchemeModel>>() {}.type

    // ---- 读写 ----

    /** 全部模板，按创建时间升序（原版按 order 排序）。 */
    suspend fun list(context: Context): List<SchemeModel> =
        mutex.withLock { read(context) }.sortedBy { it.order }

    /**
     * 当前账本可见的模板（原版 detail/vm/d.java:50-55 的 `l7.j(TemplateEntity_.bookId, mBookId)`）。
     * bookId = 0 的老数据对所有账本可见，避免升级后模板「凭空消失」。
     */
    suspend fun listOfBook(context: Context, bookId: Long): List<SchemeModel> {
        val all = list(context)
        if (bookId <= 0L) return all
        return all.filter { it.bookId == 0L || it.bookId == bookId }
    }

    suspend fun count(context: Context): Int = list(context).size

    suspend fun find(context: Context, id: Long): SchemeModel? =
        list(context).firstOrNull { it.id == id }

    /** 新增或更新，返回模板 id。 */
    suspend fun save(context: Context, model: SchemeModel): Long = mutex.withLock {
        val rows = read(context).toMutableList()
        if (model.order <= 0L) model.order = System.currentTimeMillis()
        // 新建时落到当前账本（原版 TemplateEntity(DetailEntity) 构造里 bookId = 明细账本）
        if (model.bookId <= 0L) model.bookId = Settings.get(context).currentBookId
        val index = rows.indexOfFirst { it.id == model.id && it.id != 0L }
        if (index >= 0) {
            rows[index] = model
        } else {
            model.id = (rows.maxOfOrNull { it.id } ?: 0L) + 1L
            rows.add(model)
        }
        write(context, rows)
        model.id
    }

    /**
     * 模板拖拽排序后重写 order（原版 detail/x1.java 交换 order + y1.java 落库）。
     * 按传入的 id 顺序把 order 依次设为 1..N，列表 [listOfBook] 仍按 order 升序读。
     */
    suspend fun saveOrder(context: Context, orderedIds: List<Long>) {
        if (orderedIds.isEmpty()) return
        mutex.withLock {
            val rows = read(context)
            val orderMap = orderedIds.withIndex().associate { (index, id) -> id to (index + 1).toLong() }
            var changed = false
            val updated = rows.map { row ->
                val next = orderMap[row.id]
                if (next != null && next != row.order) {
                    changed = true
                    row.copy(order = next)
                } else {
                    row
                }
            }
            if (changed) write(context, updated)
        }
    }

    suspend fun delete(context: Context, id: Long) {
        mutex.withLock {
            write(context, read(context).filterNot { it.id == id })
        }
    }

    // ---- 一键记账（原版模板点击 → 记一笔 → 保存）----

    /**
     * 用模板直接记一笔（原版 DetailCreateFragment 里用模板填充后保存）。
     *
     * @return false 表示模板信息不完整（缺金额/类别/账户），调用方应引导用户去编辑
     */
    suspend fun apply(context: Context, model: SchemeModel): Boolean {
        if (!model.isComplete()) return false

        val db = AppDatabase.get(context)
        val settings = Settings.get(context)
        val bookId = settings.currentBookId.takeIf { it > 0L }
            ?: db.accountBookDao().all().firstOrNull()?.id
            ?: return false
        val now = System.currentTimeMillis()
        val detail = DetailEntity(
            bookId = bookId,
            detailType = model.detailType,
            typeId = model.typeId,
            itemTypeId = model.itemTypeId,
            typeName = model.typeName.ifEmpty { null },
            itemTypeName = model.itemTypeName.ifEmpty { null },
            accountId = model.accountId,
            account2Id = model.account2Id,
            time = now,
            amount = model.amount,
            accountAmount = model.amount,
            accountAmount2 = model.amount,
            currency = model.currency,
            currencyAmount = if (model.currencyAmount > 0.0) model.currencyAmount else model.amount,
            remark = model.remark.ifEmpty { null },
            tagIds = model.tagIds,
            tagName = model.tagName.ifEmpty { null },
            memberIds = model.memberIds,
            memberSumAmount = -1.0,
            shopId = model.shopId,
            shopName = model.shopName.ifEmpty { null },
            bx = if (model.bx) DetailEntity.BX_WAIT else DetailEntity.BX_NONE,
            isNotInclude = model.isNotInclude,
            // 原版 TemplateEntity → DetailEntity 复制清单里有 isReimbursement（不计入预算）
            isReimbursement = model.budgetExclude,
            isPre = model.isPre,
            preferentialAmount = model.preferentialAmount,
            from = DetailEntity.FROM_TEMPLATE,
            lastUpdateTime = now
        )
        val repository = LedgerRepository(db)
        val id = repository.save(detail)
        if (id <= 0L) return false
        repository.recomputeAccountBalance(model.accountId)
        if (model.account2Id > 0L) repository.recomputeAccountBalance(model.account2Id)
        db.accountDao().find(model.accountId)?.let { account ->
            db.accountDao().update(account.copy(recentUseData = now))
        }
        runCatching { dev.shoreninth.rine.appwidget.AppWidget.refresh(context) }
        return true
    }

    /** 由一笔明细生成模板（原版 TemplateEntity(DetailEntity) 构造 + DetailTemplateCreateActivity.start(ctx, detail)）。 */
    suspend fun fromDetail(context: Context, detailId: Long): SchemeModel? {
        val detail = AppDatabase.get(context).detailDao().findById(detailId) ?: return null
        return SchemeModel(
            name = detail.itemTypeName ?: detail.typeName.orEmpty(),
            bookId = detail.bookId,
            detailType = detail.detailType.coerceIn(0, 3),
            typeId = detail.typeId,
            itemTypeId = detail.itemTypeId,
            typeName = detail.typeName.orEmpty(),
            itemTypeName = detail.itemTypeName.orEmpty(),
            accountId = detail.accountId,
            account2Id = detail.account2Id,
            currency = detail.currency,
            amount = detail.amount,
            currencyAmount = detail.currencyAmount,
            preferentialAmount = detail.preferentialAmount,
            budgetExclude = detail.isReimbursement,
            remark = detail.remark.orEmpty(),
            shopId = detail.shopId,
            shopName = detail.shopName.orEmpty(),
            tagIds = detail.tagIds,
            tagName = detail.tagName.orEmpty(),
            memberIds = detail.memberIds,
            isNotInclude = detail.isNotInclude,
            bx = detail.bx == DetailEntity.BX_WAIT,
            isPre = detail.isPre,
            order = System.currentTimeMillis()
        )
    }

    // ---- 展示 ----

    /**
     * 列表副标题（原版 TemplateEntity.info）：「支出 · ¥12.00 · 午餐 · 招商银行」。
     *
     * @param accountNames 账户 id → 名称（页面一次性查好，避免逐行查库）
     */
    fun describe(
        context: Context,
        model: SchemeModel,
        accountNames: Map<Long, String>
    ): String {
        val type = when (model.detailType) {
            1 -> context.getString(R.string.income)
            2 -> context.getString(R.string.transfer)
            3 -> context.getString(R.string.borrow)
            else -> context.getString(R.string.speeding)
        }
        val amount = if (model.amount > 0.0) {
            "¥" + AmountUtils.plain(model.amount)
        } else {
            context.getString(R.string.no_set)
        }
        val parts = ArrayList<String>(4)
        parts.add(type)
        parts.add(amount)
        val category = model.itemTypeName.ifEmpty { model.typeName }
        if (category.isNotEmpty()) parts.add(category)
        val account = accountNames[model.accountId] ?: ""
        if (model.detailType >= 2) {
            val account2 = accountNames[model.account2Id] ?: ""
            if (account.isNotEmpty() || account2.isNotEmpty()) {
                parts.add(account + " → " + account2)
            }
        } else if (account.isNotEmpty()) {
            parts.add(account)
        }
        if (model.remark.isNotEmpty()) parts.add(model.remark)
        return parts.joinToString(" · ")
    }

    // ---- JSON 存取 ----

    private suspend fun read(context: Context): List<SchemeModel> {
        val raw = AppDatabase.get(context).appConfigDao().get(KEY_SCHEME_LIST) ?: return emptyList()
        return try {
            gson.fromJson<List<SchemeModel>?>(raw, listType) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun write(context: Context, rows: List<SchemeModel>) {
        AppDatabase.get(context).appConfigDao().put(
            AppConfigEntity(key = KEY_SCHEME_LIST, value = gson.toJson(rows, listType))
        )
    }
}
