package dev.shoreninth.rine.chart

import android.content.Context
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.DetailEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * 报表聚合维度，对应原版报表页两个卡片里的 6 个 tab：
 * 二级分类 / 一级分类 / 标签 / 角色 / 商家 / 账户。
 */
enum class ChartDimension(val speedingTitleRes: Int, val incomeTitleRes: Int) {
    ITEM_TYPE(R.string.chart_type_speeding_item, R.string.chart_type_income_item),
    TYPE(R.string.chart_type_speeding, R.string.chart_type_income_big),
    TAG(R.string.chart_type_speeding_tag, R.string.chart_type_income_tag),
    MEMBER(R.string.chart_type_speeding_member, R.string.chart_type_income_member),
    SHOP(R.string.chart_type_speeding_shop, R.string.chart_type_income_shop),
    ACCOUNT(R.string.chart_type_speeding_account, R.string.chart_type_income_account);

    /** 明细列表页标题（支出/收入各自一套文案）。 */
    fun titleRes(detailType: Int): Int =
        if (detailType == DetailEntity.TYPE_INCOME) incomeTitleRes else speedingTitleRes

    companion object {
        /** 报表分组维度的默认顺序。 */
        val TAB_ORDER: List<ChartDimension> = listOf(ITEM_TYPE, TYPE, TAG, MEMBER, SHOP, ACCOUNT)

        fun of(index: Int): ChartDimension = TAB_ORDER.getOrElse(index) { ITEM_TYPE }

        fun ofName(name: String?): ChartDimension? =
            name?.let { value -> TAB_ORDER.firstOrNull { it.name == value } }
    }
}

/**
 * 报表类型，对应原版 y2.l.chart_type_* 与 ChartTypePickerDialog 的一组按钮：
 * 一个类型 = 收支方向 + 环图聚合维度，标题就是该类型的文案（「小类支出」「账户收入」…）。
 *
 * 收支差（chart_type_balance/balance_year/balance_day）见 [isBalance]：图表明细页按日/月/年
 * 归桶画结余折线；逐月支出/收入（chart_type_speeding_month/income_month）见 [isEveryMonth]：
 * 按月归桶画收支折线，列表每行是一个月并带环比文案。
 */
enum class ChartType(
    val titleRes: Int,
    val detailType: Int,
    val dimension: ChartDimension
) {
    SPEEDING_ITEM(R.string.chart_type_speeding_item, DetailEntity.TYPE_SPEEDING, ChartDimension.ITEM_TYPE),
    SPEEDING_TYPE(R.string.chart_type_speeding, DetailEntity.TYPE_SPEEDING, ChartDimension.TYPE),
    SPEEDING_TAG(R.string.chart_type_speeding_tag, DetailEntity.TYPE_SPEEDING, ChartDimension.TAG),
    SPEEDING_MEMBER(R.string.chart_type_speeding_member, DetailEntity.TYPE_SPEEDING, ChartDimension.MEMBER),
    SPEEDING_SHOP(R.string.chart_type_speeding_shop, DetailEntity.TYPE_SPEEDING, ChartDimension.SHOP),
    SPEEDING_ACCOUNT(R.string.chart_type_speeding_account, DetailEntity.TYPE_SPEEDING, ChartDimension.ACCOUNT),
    INCOME_ITEM(R.string.chart_type_income, DetailEntity.TYPE_INCOME, ChartDimension.ITEM_TYPE),
    INCOME_TYPE(R.string.chart_type_income_big, DetailEntity.TYPE_INCOME, ChartDimension.TYPE),
    INCOME_TAG(R.string.chart_type_income_tag, DetailEntity.TYPE_INCOME, ChartDimension.TAG),
    INCOME_MEMBER(R.string.chart_type_income_member, DetailEntity.TYPE_INCOME, ChartDimension.MEMBER),
    INCOME_SHOP(R.string.chart_type_income_shop, DetailEntity.TYPE_INCOME, ChartDimension.SHOP),
    INCOME_ACCOUNT(R.string.chart_type_income_account, DetailEntity.TYPE_INCOME, ChartDimension.ACCOUNT),

    /**
     * 逐月支出 / 逐月收入（原版 chart_type_speeding_month / chart_type_income_month）。
     *
     * 不做环图聚合：按「账单月」归桶画一条折线，列表每行是一个月（月份 + 金额 + 环比）。
     * 因此 dimension 只是占位（切到逐月后饼图不显示），detailType 仍然决定收支方向。
     */
    SPEEDING_MONTH(R.string.chart_type_speeding_month, DetailEntity.TYPE_SPEEDING, ChartDimension.ITEM_TYPE),
    INCOME_MONTH(R.string.chart_type_income_month, DetailEntity.TYPE_INCOME, ChartDimension.ITEM_TYPE),

    /**
     * 收支差三种粒度（原版 chart_type_balance_day / chart_type_balance / chart_type_balance_year）。
     *
     * 它们不看收支方向、也不做环图聚合：图表明细页会把明细按日/月/年归桶，画结余（或收入+支出）
     * 折线并显示收入/支出/结余三栏汇总。因此 detailType 取「全部」（[dev.shoreninth.rine.chart.ChartFragment.TYPE_ALL]），
     * dimension 只是占位（切到收支差后饼图不显示）。
     */
    BALANCE_DAY(R.string.chart_type_balance_day, -1, ChartDimension.ITEM_TYPE),
    BALANCE(R.string.chart_type_balance, -1, ChartDimension.ITEM_TYPE),
    BALANCE_YEAR(R.string.chart_type_balance_year, -1, ChartDimension.ITEM_TYPE);

    /**
     * 标题其实取决于「收入大类」开关：原版 ChartTypePickerDialog.java:108-110 在开关打开时
     * 把收入第一个按钮文案改成 chart_type_income_item（「小类收入」），关闭时是
     * chart_type_income（「类别收入」）。收入卡 tab0 同理（小类 / 类别）。
     */
    fun titleResFor(context: Context): Int =
        if (this == INCOME_ITEM && dev.shoreninth.rine.core.Settings.get(context).showIncomeBig) {
            R.string.chart_type_income_item
        } else {
            titleRes
        }

    fun titleOf(context: Context): String = context.getString(titleResFor(context))

    /** 收支差类型：图表明细页走三栏 + 折线和余额行列表（原版 ChartListViewModel.isBalanceType）。 */
    val isBalance: Boolean
        get() = this == BALANCE_DAY || this == BALANCE || this == BALANCE_YEAR

    /** 逐月类型：按月归桶画折线、列表每行一个月（原版 ChartListViewModel.isEveryMonthType）。 */
    val isEveryMonth: Boolean
        get() = this == SPEEDING_MONTH || this == INCOME_MONTH

    /** 用折线代替环图的类型（原版 ChartListViewModel.isShowLineChart）。 */
    val isLineChart: Boolean
        get() = isBalance || isEveryMonth

    /**
     * 聚合维度同样跟「收入大类」开关走：原版 chart_type_income 在开关关闭时按一级分类
     * （「类别」）聚合，开启时按二级分类（「小类」）聚合，两者是同一个类型 id。
     */
    fun dimensionFor(context: Context): ChartDimension =
        if (this == INCOME_ITEM && !dev.shoreninth.rine.core.Settings.get(context).showIncomeBig) {
            ChartDimension.TYPE
        } else {
            dimension
        }

    companion object {
        /** 按标题文案找类型（页面标题就是类型名，比维度推导更可靠）。 */
        fun ofTitle(context: Context, title: CharSequence?): ChartType? {
            val text = title?.toString()?.trim().orEmpty()
            if (text.isEmpty()) return null
            return entries.firstOrNull { it.titleOf(context) == text || context.getString(it.titleRes) == text }
        }
    }
}

/**
 * 报表下钻条件的编解码（多维度按 AND 叠加）。
 *
 * 原版 ChartListActivity / ChartDetailListActivity 通过 Params 携带多个维度条件，
 * 新工程用「维度:名称」列表表示，走 Intent 时用 URI 编码避免名称里的分隔符破坏结构。
 */
object ChartConditions {

    private const val SEPARATOR = "|"

    fun encode(conditions: List<Pair<ChartDimension, String>>): String =
        conditions.joinToString(SEPARATOR) { (dimension, name) ->
            dimension.name + ":" + android.net.Uri.encode(name)
        }

    fun decode(raw: String?): List<Pair<ChartDimension, String>> {
        if (raw.isNullOrEmpty()) return emptyList()
        return raw.split(SEPARATOR).mapNotNull { part ->
            val index = part.indexOf(':')
            if (index <= 0) return@mapNotNull null
            val dimension = ChartDimension.ofName(part.substring(0, index)) ?: return@mapNotNull null
            val name = android.net.Uri.decode(part.substring(index + 1)).orEmpty()
            if (name.isEmpty()) null else dimension to name
        }
    }
}

/**
 * 预算报表过滤条件（原版 BudgetDetailActivity → chart/c.java 构造的 DetailFilterModel）：
 * 预算条目上配置的小类 / 账户 / 角色 / 标签 / 商家范围（维度内 OR、维度间 AND）。
 * 原版由报表页的 createSearchModel 透传给钻取明细页，钻取时同样生效。
 */
data class ChartBudgetFilter(
    val itemTypeIds: List<Long> = emptyList(),
    val accountIds: List<Long> = emptyList(),
    val memberIds: List<Long> = emptyList(),
    val tagIds: List<Long> = emptyList(),
    val shopIds: List<Long> = emptyList()
) {
    val isEmpty: Boolean
        get() = itemTypeIds.isEmpty() && accountIds.isEmpty() && memberIds.isEmpty() &&
            tagIds.isEmpty() && shopIds.isEmpty()

    fun matches(detail: DetailEntity): Boolean {
        if (itemTypeIds.isNotEmpty() && detail.itemTypeId !in itemTypeIds) return false
        if (accountIds.isNotEmpty() &&
            detail.accountId !in accountIds && detail.account2Id !in accountIds
        ) return false
        if (tagIds.isNotEmpty() && detail.tagIds.none { it in tagIds }) return false
        if (memberIds.isNotEmpty() && detail.memberIds.none { it in memberIds }) return false
        if (shopIds.isNotEmpty() && detail.shopId !in shopIds) return false
        return true
    }

    fun encode(): String {
        val root = JSONObject()
        root.put("itemTypeIds", JSONArray(itemTypeIds))
        root.put("accountIds", JSONArray(accountIds))
        root.put("memberIds", JSONArray(memberIds))
        root.put("tagIds", JSONArray(tagIds))
        root.put("shopIds", JSONArray(shopIds))
        return root.toString()
    }

    companion object {
        fun decode(raw: String?): ChartBudgetFilter? {
            if (raw.isNullOrBlank()) return null
            return try {
                val root = JSONObject(raw)
                fun ids(key: String): List<Long> {
                    val array = root.optJSONArray(key) ?: return emptyList()
                    return (0 until array.length()).map { array.optLong(it) }.filter { it > 0L }
                }
                ChartBudgetFilter(
                    itemTypeIds = ids("itemTypeIds"),
                    accountIds = ids("accountIds"),
                    memberIds = ids("memberIds"),
                    tagIds = ids("tagIds"),
                    shopIds = ids("shopIds")
                ).takeIf { !it.isEmpty }
            } catch (e: Exception) {
                null
            }
        }
    }
}

/** 饼图 / 排行的一项。 */
data class PieSlice(val name: String, val amount: Double)

/**
 * 报表统计列表的一行（原版 ChartListAdapter 的行对象 i3.a）：
 * 名称、金额、笔数，以及一条样本明细（用来按维度取图标）。
 */
data class ChartGroup(
    val name: String,
    val amount: Double,
    val count: Int,
    val sample: DetailEntity?
)

/** 逐月趋势里的一个月。 */
data class TrendPoint(
    val year: Int,
    val month: Int,
    val expense: Double,
    val income: Double
) {
    val balance: Double get() = income - expense
}

/**
 * 报表聚合（复刻原版 ChartViewModel.updateData 的口径）：
 * - 只统计未删除、非预记账、计入收支的明细；
 * - 金额取「分摊后金额」：memberSumAmount >= 0 用它，否则 amount - refundAmount
 *   （原版 ChartListViewModel.getSum）；
 * - 角色维度按 memberAmount 里的分摊额展开，没有分摊数据时才按人数平摊；
 * - hideTagNone / hideShopNone 为真时，无标签 / 无商家的明细不参与统计
 *   （原版 updateDataByTag / updateDataByShop 的跳过逻辑）。
 */
class ChartAggregator(
    private val context: Context,
    private val memberNames: Map<Long, String> = emptyMap(),
    private val accountNames: Map<Long, String> = emptyMap(),
    private val hideTagNone: Boolean = false,
    private val hideShopNone: Boolean = false,
    /** 预算报表（原版 from=1）不过滤「不计入收支」明细（ChartListViewModel.query:1512-1517）。 */
    private val includeNotInclude: Boolean = false
) {

    /** 按维度聚合，返回按金额降序的分组。 */
    fun slices(
        details: List<DetailEntity>,
        detailType: Int?,
        dimension: ChartDimension
    ): List<PieSlice> =
        groups(details, detailType, dimension).map { PieSlice(it.name, it.amount) }

    /**
     * 报表列表的聚合行（原版 ChartListAdapter 的 itemViewType 0/3）：
     * 每个分组带金额、笔数和一条样本明细（用来取图标）。
     */
    fun groups(
        details: List<DetailEntity>,
        detailType: Int?,
        dimension: ChartDimension
    ): List<ChartGroup> {
        val sums = LinkedHashMap<String, Double>()
        val counts = LinkedHashMap<String, Int>()
        val samples = LinkedHashMap<String, DetailEntity>()
        details.forEach { detail ->
            if (!isCounted(detail, detailType)) return@forEach
            if (dimension == ChartDimension.TAG && hideTagNone && detail.tagName.isNullOrBlank()) return@forEach
            if (dimension == ChartDimension.SHOP && hideShopNone && detail.shopName.isNullOrBlank()) return@forEach
            val amount = countedAmount(detail)
            if (amount <= 0.0) return@forEach
            entriesOf(detail, dimension, amount).forEach { (name, value) ->
                merge(sums, name, value)
                counts[name] = (counts[name] ?: 0) + 1
                samples.putIfAbsent(name, detail)
            }
        }
        return sums.map { (name, amount) ->
            ChartGroup(name, amount, counts[name] ?: 0, samples[name])
        }.sortedByDescending { it.amount }
    }

    /** 一条明细在某个维度下落到哪些分组（角色会按分摊额拆成多条）。 */
    private fun entriesOf(
        detail: DetailEntity,
        dimension: ChartDimension,
        amount: Double
    ): List<Pair<String, Double>> = when (dimension) {
        ChartDimension.ITEM_TYPE -> listOf(itemTypeName(detail) to amount)
        ChartDimension.TYPE -> listOf(typeName(detail) to amount)
        ChartDimension.TAG -> listOf(tagName(detail) to amount)
        ChartDimension.SHOP -> listOf(shopName(detail) to amount)
        ChartDimension.ACCOUNT -> listOf(accountName(detail) to amount)
        ChartDimension.MEMBER -> {
            val ids = memberIds(detail)
            if (ids.isEmpty()) {
                listOf(NO_MEMBER to amount)
            } else {
                val shares = memberShares(detail, ids)
                if (shares.isEmpty()) {
                    val share = amount / ids.size
                    ids.map { id -> (memberNames[id] ?: unknown()) to share }
                } else {
                    shares.filter { it.value > 0.0 }
                        .map { (id, share) -> (memberNames[id] ?: unknown()) to share }
                }
            }
        }
    }

    /**
     * 单条明细的统计金额（本位币）：复刻原版 ChartListViewModel.getSum。
     * memberSumAmount 是保存时算好的角色分摊合计；没有时用「金额 - 退款」。
     */
    fun countedAmount(detail: DetailEntity): Double =
        if (detail.memberSumAmount >= 0.0) detail.memberSumAmount
        else detail.amount - detail.refundAmount

    /**
     * 角色分摊额（复刻原版 f1.b.t(detail, true)）：优先 memberAmount 里的
     * {"Data":[{"memberId","amount"}]}（原币 × 汇率），没有才把「金额 - 退款」平均分摊。
     */
    private fun memberShares(detail: DetailEntity, ids: List<Long>): Map<Long, Double> {
        val parsed = parseMemberAmount(detail.memberAmount)
        if (parsed.isNotEmpty()) {
            val rate = if (detail.currency != 0 && detail.currencyRate > 0f) detail.currencyRate.toDouble() else 1.0
            val result = LinkedHashMap<Long, Double>()
            parsed.forEach { (id, amount) ->
                if (id in ids) result[id] = amount * rate
            }
            if (result.isNotEmpty()) return result
        }
        val count = ids.size
        if (count <= 0) return emptyMap()
        val base = detail.amount - detail.refundAmount
        val average = round2(base / count)
        val result = LinkedHashMap<Long, Double>()
        ids.forEachIndexed { index, id ->
            result[id] = if (index == 0) round2(base - average * (count - 1)) else average
        }
        return result
    }

    private fun parseMemberAmount(json: String?): List<Pair<Long, Double>> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val root = JSONObject(json)
            val array = root.optJSONArray("Data") ?: root.optJSONArray("data") ?: return emptyList()
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val memberId = item.optLong("memberId", 0L)
                if (memberId <= 0L) null else memberId to item.optDouble("amount", 0.0)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun round2(value: Double): Double = Math.round(value * 100.0) / 100.0

    /** 明细是否命中某个维度的分组名（明细列表页的筛选条件）。 */
    fun matches(detail: DetailEntity, dimension: ChartDimension, name: String): Boolean =
        when (dimension) {
            ChartDimension.ITEM_TYPE -> itemTypeName(detail) == name
            ChartDimension.TYPE -> typeName(detail) == name
            ChartDimension.TAG -> tagName(detail) == name
            ChartDimension.SHOP -> shopName(detail) == name
            ChartDimension.ACCOUNT -> accountName(detail) == name
            ChartDimension.MEMBER -> {
                val ids = memberIds(detail)
                if (ids.isEmpty()) {
                    name == NO_MEMBER
                } else {
                    ids.any { (memberNames[it] ?: unknown()) == name }
                }
            }
        }

    private fun isCounted(detail: DetailEntity, detailType: Int?): Boolean {
        if (detail.isDelete || detail.isPre) return false
        if (detail.isNotInclude && !includeNotInclude) return false
        return detailType == null || detail.detailType == detailType
    }

    private fun merge(sums: LinkedHashMap<String, Double>, key: String, amount: Double) {
        val safeKey = key.ifEmpty { unknown() }
        sums[safeKey] = (sums[safeKey] ?: 0.0) + amount
    }

    private fun itemTypeName(detail: DetailEntity): String = itemTypeNameOf(detail)

    private fun typeName(detail: DetailEntity): String =
        detail.typeName?.takeIf { it.isNotBlank() } ?: unknown()

    private fun tagName(detail: DetailEntity): String =
        detail.tagName?.takeIf { it.isNotBlank() } ?: context.getString(R.string.detail_tag_none)

    private fun shopName(detail: DetailEntity): String =
        detail.shopName?.takeIf { it.isNotBlank() } ?: context.getString(R.string.detail_shop_none)

    private fun accountName(detail: DetailEntity): String =
        accountNames[detail.accountId] ?: unknown()

    private fun memberIds(detail: DetailEntity): List<Long> =
        detail.memberIds.filter { it > 0L }

    private fun unknown(): String = context.getString(R.string.other)

    companion object {
        const val NO_MEMBER = "无角色"

        /** 统计口径：未删除 + 非预记账 + 计入收支。 */
        fun included(details: List<DetailEntity>, detailType: Int): List<DetailEntity> =
            details.filter {
                !it.isDelete && !it.isPre && !it.isNotInclude && it.detailType == detailType
            }

        /** 二级分类名，缺省回落到一级分类名。 */
        fun itemTypeNameOf(detail: DetailEntity): String =
            detail.itemTypeName?.takeIf { it.isNotBlank() }
                ?: detail.typeName?.takeIf { it.isNotBlank() }
                ?: ""

        /**
         * 取金额最高的 max 项，其余合并为「其他」（复刻原版 getAmountTopList）。
         * 原版特例：剩下正好一项（list.size - 1 == max）时保留它自己的名字，不合并成「其他」。
         */
        fun topSlices(slices: List<PieSlice>, max: Int, otherLabel: String): List<PieSlice> {
            if (max <= 0 || slices.size <= max) return slices
            if (slices.size - 1 == max) return slices
            val rest = slices.drop(max).sumOf { it.amount }
            if (rest <= 0.0) return slices.take(max)
            return slices.take(max) + PieSlice(otherLabel, rest)
        }
    }
}

/**
 * 收支差视图的一行（原版 i3.a：标题 + 支出 + 收入 + 结余）。
 *
 * @param title 行标题（月收支差「2026-11」、日收支差「11-05」、年收支差「2026」）
 * @param start 该桶的起始时间（含），点击行按这个范围下钻明细
 * @param end 该桶的结束时间（不含）
 */
data class ChartBalanceRow(
    val title: String,
    val income: Double,
    val speeding: Double,
    val start: Long,
    val end: Long
) {
    /** 原版 i3.a 的 f6820k：结余 = 收入 - 支出。 */
    val balance: Double get() = income - speeding
}

/**
 * 逐月报表的一行（原版 i3.a 在 ChartListAdapter 里的 TYPE_NORMAL_MONTH=4 分支）。
 *
 * @param start 该账单月的起始时间（含），点击行按这个范围下钻明细
 * @param end   该账单月的结束时间（不含）
 */
data class ChartMonthRow(
    val title: String,
    val amount: Double,
    /** 该月笔数（原版 a.f6815e）。 */
    val count: Int,
    /** 环比文案（原版 a.f6821l）：空串表示不显示；含「↑」红、含「↓」绿。 */
    val ring: String,
    val start: Long,
    val end: Long,
    /** 该行的收支方向（0 支出 / 1 收入），决定金额与进度条颜色。 */
    val detailType: Int,
    /** 月份数字（圆底里的文字，原版就是 calendar.get(2)+1）。 */
    val monthLabel: String
)
