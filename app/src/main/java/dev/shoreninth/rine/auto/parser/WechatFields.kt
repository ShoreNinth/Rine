package dev.shoreninth.rine.auto.parser

/** 微信可能把整行放在无障碍描述里，也可能把正负号、币种、整数和小数分别放在不同节点。 */
internal object WechatFields {
    val payments = setOf("支付成功", "付款成功", "已支付", "已付款", "交易成功", "转账成功", "已转账")
    val receipts = setOf("你已收款", "已收款", "收款成功", "收款到账", "微信支付收款到账", "已收钱", "已到账", "已存入经营账户")
    val refunds = setOf("退款成功", "已退款", "退款到账", "已全额退款")
    val payMethods = setOf("支付方式", "付款方式", "资金渠道", "支付工具", "扣款方式")
    val merchants = setOf("商户简称", "商户名称", "商家名称", "商家", "商户", "收款方", "收款商户", "交易对方", "收款人", "付款方")
    val timestamps = setOf("支付时间", "付款时间", "交易时间", "收款时间", "转账时间", "到账时间", "退款时间", "创建时间")
    private val netAmounts = setOf("实付金额", "实际支付", "实际付款", "实际支付金额", "实付")
    val amounts = netAmounts + setOf("支付金额", "付款金额", "收款金额", "到账金额", "退款金额", "交易金额",
        "转账金额", "提现金额", "还款金额", "金额", "支出", "收入", "收到")
    private val otherAmounts = setOf("原价", "原金额", "原支付金额", "订单金额", "总金额", "优惠", "优惠金额", "已优惠",
        "余额", "零钱余额", "零钱通余额", "手续费", "服务费", "红包抵扣", "优惠券", "立减", "折扣", "已减", "立减金")
    private val nonPaymentFields = otherAmounts + payMethods + timestamps + merchants + setOf("尾号", "卡号", "订单号")
    val fields = amounts + nonPaymentFields + payments + receipts + refunds +
        setOf("当前状态", "交易状态", "商品", "商品名称", "商品说明", "付款备注", "转账说明", "付款方留言", "收款账户",
            "收款帐号", "收款账号", "退款方式", "退款去向", "交易单号", "商户单号", "转入方式", "转出方式", "到账银行卡")
    private val separator = Regex("""[，。；;\r\n\t]|(?<![0-9])[:：,]|,(?![0-9]{3}(?:\D|$))""")
    private val beforeField = Regex("""\s+(?=(?:""" + fields.joinToString("|") + """|查看账单详情|完成|[+\-]?¥))""")
    private val pairedField = Regex("""^(""" + fields.sortedByDescending { it.length }.joinToString("|") + """)(?:\s+|(?=[+\-¥0-9]))(.+)$""")
    private val integer = Regex("""[+\-]?¥?[0-9,]+""")
    private val fraction = Regex("""\.[0-9]{1,2}元?""")
    private val price = Regex("""[+\-]?¥?(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3}){1,2})(?:\.[0-9]{1,2})?元?""")
    private val hidden = Regex("""[\u200b-\u200f\u2060\ufeff]""")

    fun normalize(texts: List<String>): List<String> {
        val parts = mutableListOf<String>()
        for (node in texts) {
            if (node.length > 1024) continue
            val text = node.replace(hidden, "").replace('￥', '¥').replace('−', '-').replace('－', '-')
                .replace('＋', '+').replace('\u00a0', ' ').replace('\u3000', ' ').replace("人民币", "¥")
            for (row in text.split(separator)) {
                for (piece in row.trim().split(beforeField)) {
                    val value = piece.trim()
                    if (value.isEmpty() || value == "按钮") continue
                    val pair = pairedField.matchEntire(value)
                    if (pair != null) {
                        parts.add(pair.groupValues[1])
                        parts.add(pair.groupValues[2].trim())
                    } else parts.add(value)
                }
            }
        }
        return joinMoney(parts)
    }

    private fun joinMoney(parts: List<String>): List<String> = buildList {
        var i = 0
        while (i < parts.size) {
            var value = parts[i++]
            if (value.first() in "+-¥0123456789") {
                value = value.replace(" ", "")
                if (value == "+" || value == "-") {
                    if (i < parts.size && parts[i].first() in "¥0123456789") value += parts[i++]
                }
                if (value.endsWith('¥') && i < parts.size && parts[i].first().isDigit()) value += parts[i++]
                if (i < parts.size && integer.matches(value)) {
                    if (fraction.matches(parts[i])) value += parts[i++]
                    else if (parts[i] == "." && i + 1 < parts.size && fraction.matches("." + parts[i + 1])) {
                        value += parts[i++] + parts[i++]
                    }
                }
                if (i < parts.size && parts[i] == "元") value += parts[i++]
                value = value.replace("¥-", "-¥").replace("¥+", "+¥")
            }
            add(value)
        }
    }

    fun value(texts: List<String>, labels: Set<String>): String? {
        for (label in labels) {
            val value = PageText.valueAfter(texts, label) ?: continue
            if (value !in fields && !price.matches(value)) return value
        }
        return null
    }

    fun number(text: String?): Double? {
        val match = price.matchEntire(text ?: return null) ?: return null
        return PageText.money(match.value).removePrefix("-").removePrefix("+").toDoubleOrNull()
    }

    data class Amount(val index: Int, val value: Double, val sign: Char?, val label: String?)

    /** 只比较交易金额。余额、尾号和优惠都是单独的字段，不能当成另一笔交易。 */
    fun mainAmount(texts: List<String>): Amount? {
        val candidates = mutableListOf<Amount>()
        var best = 0
        for ((index, text) in texts.withIndex()) {
            val amount = number(text) ?: continue
            val label = texts.getOrNull(index - 1)
            if (label in nonPaymentFields || label?.endsWith("余额") == true || label?.endsWith("单号") == true) continue
            val sign = text.first().takeIf { it == '+' || it == '-' }
            val priority = when {
                label == "退款金额" -> 6
                label in netAmounts -> 5
                label == "收款金额" || label == "到账金额" -> 4
                label in amounts || sign != null -> 3
                '¥' in text || text.endsWith('元') -> 2
                '.' in text || label in payments || label in receipts || label in refunds -> 1
                else -> continue
            }
            if (priority < best) continue
            if (priority > best) candidates.clear()
            best = priority
            candidates.add(Amount(index, amount, sign, label))
        }
        val first = candidates.firstOrNull() ?: return null
        if (first.value <= 0 || first.value >= ParserModel.MAX_AMOUNT) return null
        if (candidates.any { it.value != first.value } || candidates.mapNotNull { it.sign }.distinct().size > 1) return null
        return candidates.firstOrNull { it.sign != null } ?: first
    }
}
