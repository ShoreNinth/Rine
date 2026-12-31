package dev.shoreninth.rine.auto.parser

import dev.shoreninth.rine.data.entity.DetailEntity

/** 支付宝和网商银行使用同一组金额字段，账户别名按实际渠道归一。 */
object AlipayParser {
    const val CHANNEL = "支付宝"

    fun parse(texts: List<String>, bill: Boolean, bank: Boolean = false): ParserModel? {
        val channel = if (bank || "网商银行·账单详情" in texts) "网商银行" else CHANNEL
        val kind = if (bill) PageKind.ALI_BILL else PageKind.ALI_PAY
        val model = CommonAppParser.parse(texts, channel, kind) ?: return null
        model.account = normalizeAccount(model.account, channel)
        model.account2 = normalizeAccount(model.account2, channel)
        model.multiAccount = model.multiAccount?.map { it.copy(name = normalizeAccount(it.name, channel)) }
        if (model.account == null && model.multiAccount == null &&
            (bank || model.entity.detailType == DetailEntity.TYPE_TRANSFER && model.account2 != channel)
        ) {
            model.account = channel
        }
        if (model.shop == null && model.entity.detailType == DetailEntity.TYPE_INCOME) {
            model.shop = model.entity.remark ?: channel + "收款"
            model.entity.remark = model.shop
        }
        return model
    }

    private fun normalizeAccount(name: String?, channel: String): String? = when {
        name.isNullOrBlank() -> null
        name == "账户余额" || name == "余额" -> channel
        name.contains("邮储银行信用购") -> "花呗"
        else -> name
    }
}
