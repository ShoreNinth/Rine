package dev.shoreninth.rine.auto.parser

/** 支付结果和账单详情中的标签、金额和时间。字段的优先级与页面排列顺序无关。 */
internal class BillFields(val lines: List<String>) {
    private val values = mutableMapOf<String, String>()
    private val consumed = mutableSetOf<Int>()

    init {
        for ((index, text) in lines.withIndex()) {
            val separator = text.indexOfAny(charArrayOf('：', ':'))
            val key = normalize(if (separator < 0) text else text.take(separator))
            if (key !in labels) continue
            consumed.add(index)
            var value = if (separator < 0) "" else text.substring(separator + 1).trim()
            if (value.isEmpty()) {
                val next = lines.getOrNull(index + 1) ?: continue
                val accountName = key in accountLabels && next in accountValues
                if (!accountName && normalize(next.substringBefore('：').substringBefore(':')) in labels) continue
                consumed.add(index + 1)
                value = next
            }
            if (value.isNotBlank() && !value.startsWith("已选择")) values[key] = value
        }
    }

    fun value(vararg keys: String): String? = keys.firstNotNullOfOrNull { values[it] }

    fun amount(vararg keys: String): Double? = keys.firstNotNullOfOrNull { money(values[it]) }

    fun paid(): Double? = amount("实付金额", "实付款", "实际支付", "实付", "订单实付", "实际付款", "支出金额")

    fun total(): Double? = amount("订单金额", "商品金额", "原价", "合计")

    fun discount(paid: Double): Double {
        val original = total()
        if (original != null && original > paid) return PageText.round2(original - paid)
        return amount("优惠金额", "优惠抵扣", "优惠", "立减", "共优惠") ?: 0.0
    }

    fun displayedAmount(): String? = lines.withIndex().firstOrNull { (i, text) ->
        i !in consumed && (text.contains('.') || text.contains('¥') || text.contains('￥') || text.endsWith("元")) &&
            money(text) != null
    }?.value

    fun merchant(): String? {
        value("商户名称", "商家", "商户", "商户全称", "商户简称", "店铺名称", "门店名称", "门店", "收款方名称",
            "收款方", "收款人", "商品说明", "商品名称", "商品", "交易说明", "订单信息", "订单描述", "关联商品",
            "商品详情", "退款商品", "转账说明", "付款备注", "备注", "账单备注")?.let { return it }
        val index = lines.indexOf(displayedAmount() ?: return null)
        if (index <= 0) return null
        val previous = lines[index - 1]
        return previous.takeIf {
            index - 1 !in consumed && it.length in 2..40 && it !in labels && it !in skipNames &&
                !it.endsWith("详情") && !it.endsWith("成功") && !it.endsWith("完成") &&
                !it.startsWith("已") && !it.contains("退款") && !it.contains("还款") &&
                !it.contains('：') && !it.contains(':') && money(it) == null
        }
    }

    fun time(): Long {
        val stamp = value("交易时间", "支付时间", "付款时间", "转账时间", "收款时间", "到账时间", "还款时间",
            "完成时间", "账单时间", "记账时间", "时间", "创建时间", "下单时间")
            ?: lines.firstOrNull { date.matches(it) }
        return AutoDateParser.parse(stamp).takeIf { it > 0L } ?: System.currentTimeMillis()
    }

    fun paymentAccount(): String? = value("付款方式", "支付方式", "付款账户", "付款账号", "付款机构",
        "转出账户", "资金来源", "支付卡", "付款渠道", "支付渠道", "充值方式", "交易方式")

    fun receiver(): String? = value("到账银行卡", "到账银行", "提现银行", "提现到", "还款到", "还款信用卡",
        "转入账户", "收款账户", "收款账号", "收款帐号", "收款机构", "到账账户", "对方账户", "对方卡号", "充钱到", "转账给", "转出到")

    fun multiAccount(): List<MultiAccountItem>? {
        val start = lines.indexOfFirst { it == "组合支付" || it == "组合付款" || it == "组合支付明细" }
        if (start < 0) return null
        val items = mutableListOf<MultiAccountItem>()
        var index = start + 1
        while (index < lines.size) {
            val line = lines[index]
            if (normalize(line) in labels && line !in accountValues) break
            val part = splitPayment.matchEntire(line)
            val name = part?.groupValues?.get(1)?.trim() ?: line
            val amount = money(part?.groupValues?.get(2) ?: lines.getOrNull(index + 1)) ?: break
            if (name.isBlank() || amount <= 0) break
            items.add(MultiAccountItem(name, amount))
            index += if (part == null) 2 else 1
        }
        return items
    }

    companion object {
        private val accountValues = setOf("余额", "账户余额", "银行卡")
        private val accountLabels = setOf(
            "付款方式", "支付方式", "交易方式", "付款账户", "付款账号", "付款机构", "转出账户", "资金来源", "支付卡",
            "付款渠道", "支付渠道", "充值方式", "到账银行卡", "到账银行", "提现银行", "提现到", "还款到",
            "还款信用卡", "转入账户", "收款账户", "收款账号", "收款帐号", "收款机构", "到账账户", "对方账户", "对方卡号",
            "充钱到", "退款方式", "退款到", "收款方式", "转账给", "转出到", "转入到", "从哪转出", "收益发放", "卡号"
        )
        private val labels = accountLabels + accountValues + setOf(
            "付款金额", "支付金额", "实付金额", "实付款", "实际支付", "实付", "实际付款", "订单实付", "支出金额",
            "交易金额", "金额", "提现金额", "转账金额", "退款金额", "退款总额", "实际退款", "退款到账金额",
            "退回金额", "收款金额", "收入金额", "实收金额", "还款金额", "充值金额", "到账金额", "转入金额",
            "转出金额", "订单金额", "商品金额", "原价", "合计", "应付金额", "需付款", "优惠", "优惠金额",
            "优惠抵扣", "优惠信息", "共优惠", "立减", "积分", "可用余额", "手续费", "服务费", "提现手续费",
            "商户名称", "商家", "商户", "商户全称", "商户简称", "店铺名称", "门店名称", "门店", "收款方名称",
            "收款方", "收款人", "商品说明", "商品名称", "商品", "交易说明", "订单信息", "订单描述", "关联商品",
            "商品详情", "退款商品", "转账说明", "付款备注", "备注", "账单备注", "收支类型", "交易类型", "资金方向", "类型",
            "交易时间", "支付时间", "付款时间", "转账时间", "收款时间",
            "到账时间", "还款时间", "完成时间", "账单时间", "记账时间", "时间", "创建时间", "下单时间", "退款时间"
        )
        private val skipNames = setOf("完成", "返回", "当前状态", "订单跟踪", "查看订单", "收入", "支出", "icon", "收款到账")
        private val date = Regex("""(?:\d{4}[-./年])?\d{1,2}[-./月]\d{1,2}日?(?:\s+\d{1,2}:\d{2}(?::\d{2})?)?""")
        private val splitPayment = Regex("""(.+?)[：:，,\s]*([¥￥]\s*[\d,]+(?:\.\d{1,2})?元?)""")
        private val price = Regex("""[+-]?[¥￥]?[+-]?(?:\d+|\d{1,3}(?:,\d{3})+)(?:[.]\d{1,2})?元?""")
        private fun normalize(text: String) = text.trim().removeSuffix("（元）").removeSuffix("(元)")

        fun money(text: String?): Double? {
            val value = text?.replace(" ", "") ?: return null
            if (!price.matches(value)) return null
            return PageText.money(value).trimStart('-', '+').toDoubleOrNull()?.takeIf { it < ParserModel.MAX_AMOUNT }
        }

        fun normalizeLines(texts: List<String>): List<String> {
            val lines = mutableListOf<String>()
            for (raw in texts) {
                val value = PageText.clean(raw)
                if (value.isEmpty()) continue
                val last = lines.lastOrNull()
                if (last in setOf("¥", "￥", "-¥", "+¥", "-￥", "+￥") && money(value) != null) {
                    lines[lines.lastIndex] = last + value
                } else {
                    lines.add(value)
                }
            }
            return lines
        }
    }
}
