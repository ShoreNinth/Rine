package dev.shoreninth.rine.auto.parser

import dev.shoreninth.rine.data.entity.DetailEntity

object NotificationParser {
    fun parse(
        channel: String,
        title: String?,
        content: String?,
        time: Long = System.currentTimeMillis()
    ): ParserModel? {
        val body = content?.takeIf { it.isNotBlank() } ?: title ?: return null
        return BankTextParser.parse(body, channel, time, title)
    }
}

object SmsParser {
    fun parse(
        content: String?,
        channel: String? = null,
        time: Long = System.currentTimeMillis()
    ): ParserModel? {
        if (content.isNullOrBlank()) return null
        val bank = channel ?: BankTextParser.extractBankName(content) ?: "银行短信"
        return BankTextParser.parse(content, bank, time)
    }
}

private object BankTextParser {
    private val rejected = Regex(
        "验证码|校验码|动态码|动态密码|支付密码|失败|未成功|撤销|冲正|已退回|待支付|待付款|未支付|未付款|" +
            "交易关闭|取消交易|已取消|退款中|申请退款|预计到账|待入账|待收款|待确认|待领取|满减券|优惠券待|" +
            "还款提醒|应还款|最低还款|可用额度提醒|账单日提醒|累计消费|消费满|支付满|满[0-9]+减|[0-9]+笔"
    )
    private const val NUMBER = """([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:[.]([0-9]{1,2}))?(?![0-9.]|,[0-9])"""
    private const val CURRENCY = "(?:人民币|RMB|CNY|[¥￥])"
    private const val DEBIT = "消费|支出|已支付|支付|付款|转出|取款|扣款|交易金额|支取|转账支出"
    private const val CREDIT = "工资入账|收入|存入|转入|入账|收款到账|收款|到账|转账收入|转账到账|结息"
    private const val REFUND = "消费退款|退款到账|退货入账|退款|退货|退款入账"
    private val transaction = Regex(
        "($REFUND|$CREDIT|$DEBIT)(?:人民币账户)?(?:成功|金额|到账|入账|人民币金额)?" +
            """[：:\s]*($CURRENCY)?\s*([+\-]?)$NUMBER\s*(元)?""", RegexOption.IGNORE_CASE
    )
    private val credits = Regex("$REFUND|$CREDIT")
    private val merchant = Regex("""(?:商户名称|商户|商家|收款方|收款人|对方户名|交易对方)[:：\s]*([^，,。；;\s]{1,30})""")
    private val card = Regex("""(?:账户|账号|卡号|尾号)[:：\s]*[0-9*]*([0-9]{4})(?![0-9])""")
    private val bank = Regex("【([^【】]{2,20})】")

    fun extractBankName(text: String): String? = bank.find(text)?.groupValues?.get(1)?.trim()

    fun parse(raw: String, channel: String, time: Long, title: String? = null): ParserModel? {
        if (raw.length > 4096 || rejected.containsMatchIn(raw) || title?.let(rejected::containsMatchIn) == true) return null
        val text = raw.replace('\n', ' ').replace('\r', ' ').trim()
        // 只用明确的交易标题补全“金额单独放在正文”的通知，避免从应用名推断收支。
        val message = when (title?.trim()) {
            "支付成功", "付款成功", "收款到账", "退款到账", "扣款成功" -> title.trim() + " " + text
            else -> text
        }
        val match = transaction.findAll(message).filter { result ->
            val parts = result.groupValues
            parts[2].isNotEmpty() || parts[6].isNotEmpty() || parts[5].isNotEmpty()
        }.singleOrNull() ?: return null
        val (operation, _, sign, whole, fraction) = match.destructured
        val income = credits.matches(operation)
        if ((income && sign == "-") || (!income && sign == "+")) return null
        val amount = PageText.parseDouble(whole.replace(",", "") + "." + fraction.ifEmpty { "00" })
        val name = merchant.find(text)?.groupValues?.get(1)
        val accountBank = extractBankName(text) ?: channel
        val tail = card.find(text)?.groupValues?.get(1)
        val model = ParserModel(accountBank)
        model.account = if (tail == null) accountBank else "$accountBank($tail)"
        model.shop = name ?: operation.takeIf { it.contains("退款") || it.contains("工资") || it == "结息" }
        model.entity = ParsedDetail(
            amount = amount,
            time = time.takeIf { it > 0 } ?: System.currentTimeMillis(),
            remark = name ?: model.shop,
            detailType = if (income) DetailEntity.TYPE_INCOME else DetailEntity.TYPE_SPEEDING
        )
        return model.takeIf { it.isValid() }
    }
}
