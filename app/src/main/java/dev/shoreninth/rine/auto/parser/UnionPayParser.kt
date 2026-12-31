package dev.shoreninth.rine.auto.parser

import dev.shoreninth.rine.data.entity.DetailEntity

object UnionPayParser {
    const val CHANNEL = "云闪付"
    private val titles = setOf("云闪付交易详情", "银联交易详情", "账单详情", "交易详情")

    fun parse(texts: List<String>, pay: Boolean): ParserModel? {
        val start = if (pay) 0 else texts.indexOfFirst { it in titles }.coerceAtLeast(0)
        val lines = texts.drop(start)
        val kind = if (pay) PageKind.UNION_PAY else PageKind.UNION_BILL
        val model = CommonAppParser.parse(lines, CHANNEL, kind) ?: return null
        val detail = model.entity
        val title = lines.getOrNull(1).orEmpty()
        if (!pay && lines.firstOrNull() in titles &&
            (title.startsWith("转账") || title.startsWith("还款") || title.startsWith("收到转账") || title == "转给本人")
        ) {
            detail.detailType = DetailEntity.TYPE_TRANSFER
            detail.preferentialAmount = 0.0
            model.shop = when {
                title.startsWith("还款") -> "信用还款"
                title == "转给本人" -> "云闪付转账"
                else -> title
            }
            detail.remark = model.shop
        }
        if (model.multiAccount == null) {
            val fields = BillFields(lines)
            val card = fields.value("卡号") ?: model.account
            model.account = card?.let { completeCard(lines, it) }
            model.account2 = model.account2?.removePrefix("尾号")
        }
        if (pay && detail.detailType == DetailEntity.TYPE_SPEEDING && detail.preferentialAmount == 0.0) {
            val discount = lines.dropWhile { BillFields.money(it) != detail.amount }.drop(1)
                .firstOrNull { it.startsWith("-¥") || it.startsWith("-￥") }
            detail.preferentialAmount = BillFields.money(discount) ?: 0.0
        }
        return model
    }

    /** 卡号有时拆成银行名、掩码和尾号三段。 */
    private fun completeCard(lines: List<String>, name: String): String {
        val start = lines.indexOf(name)
        val suffix = if (start < 0) emptyList() else lines.drop(start + 1).take(2)
        val extra = when {
            suffix.firstOrNull()?.let { it.contains("****") || it.endsWith(']') } == true -> suffix.first()
            suffix.getOrNull(1)?.endsWith(']') == true -> suffix.joinToString("")
            else -> ""
        }
        return (name + extra).removePrefix("尾号").trim()
    }
}
