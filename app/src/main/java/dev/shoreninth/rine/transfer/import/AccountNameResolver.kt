package dev.shoreninth.rine.transfer.import

/**
 * 渠道账单里的「账户名 → 转出/转入账户」推导（原版 r4/a.java、r4/b.java 的账户列处理）。
 *
 * 微信/支付宝导出的账户文本常带业务后缀，原版先做清洗再匹配账户；常见形态：
 * - `招商银行储蓄卡(1234)` → 去掉卡号尾号后按名称匹配；
 * - `招商银行信用卡还款` → 去掉「还款」后缀，账户是信用卡；
 * - `余额宝-转账收款` / `余额宝-转入` → 转入账户是余额宝；
 * - `零钱-转出` / `零钱提现` → 转出账户是零钱；
 * - `备用金取出至余额` / `备用金归还` → 借贷方向由业务词决定。
 *
 * 这里只做「文本 → (转出名, 转入名)」的纯函数推导，具体 id 由 [ImportEngine] 的 Resolver 解析。
 */
object AccountNameResolver {

    /** 「还款」类业务词：该行的对方账户是信用卡，需要把「还款」从账户名里去掉。 */
    private val REPAY_WORDS = listOf("还款", "自动还款", "信用卡还款")

    /** 表示「转入」的后缀/标记：出现时该账户是转入方。 */
    private val IN_WORDS = listOf("转账收款", "转入", "收款", "提现至", "取出至", "存入")

    /** 表示「转出」的后缀/标记。 */
    private val OUT_WORDS = listOf("转出", "转账付款", "提现", "取出")

    /** 推导结果。 */
    data class Derived(
        /** 清洗后的转出账户名（空 = 保持原值）。 */
        val accountName: String = "",
        /** 清洗后的转入账户名（空 = 没有可推导的转入方）。 */
        val account2Name: String = ""
    )

    /** 去掉「账户名(尾号)」里的括号部分（原版按账户名称匹配，不要求带尾号）。 */
    fun stripTail(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return ""
        val cut = listOf(text.indexOf('('), text.indexOf('（')).filter { it > 0 }.minOrNull()
        return if (cut != null) text.substring(0, cut).trim() else text
    }

    /** 是否是「信用卡还款」这类需要把「还款」从对方账户名里去掉的行。 */
    fun isRepayment(text: String): Boolean = REPAY_WORDS.any { text.contains(it) }

    /**
     * 由一行的账户文本 + 业务描述推导转出/转入账户。
     *
     * @param accountCell 账单里的账户/支付方式列
     * @param blob 该行全部文本（用于识别「转账收款」「还款」这类业务词）
     * @param isTransfer 是否转账/借贷行（支出收入行不需要转入账户）
     */
    fun derive(
        accountCell: String,
        blob: String,
        isTransfer: Boolean,
        /** 交易对方/商家列：还款类业务的对方账户（信用卡）通常写在这里。 */
        counterparty: String = ""
    ): Derived {
        val base = stripTail(accountCell)
        if (!isTransfer) return Derived(accountName = base)
        // 「余额宝-转账收款」「零钱转出」这类：后半段是方向词，前半段是账户
        val dashIndex = base.indexOf('-').let { if (it < 0) base.indexOf('－') else it }
        if (dashIndex > 0) {
            val head = base.substring(0, dashIndex).trim()
            val tail = base.substring(dashIndex + 1)
            return when {
                OUT_WORDS.any { tail.contains(it) } -> Derived(accountName = head)
                IN_WORDS.any { tail.contains(it) } -> Derived(account2Name = head)
                else -> Derived(accountName = head)
            }
        }
        // 还款类：对方账户是「交易对方」列里的信用卡名（原版把「还款」从该名称里去掉），
        // 付款账户仍是「支付方式」列，不能拿付款账户去当对方账户。
        if (isRepayment(blob)) {
            var name = stripTail(counterparty.ifEmpty { base })
            REPAY_WORDS.forEach { word -> name = name.replace(word, "") }
            name = name.trim()
            return if (name.isEmpty()) {
                Derived(accountName = base)
            } else {
                Derived(accountName = base, account2Name = name)
            }
        }
        // 「备用金取出至余额」这类：取出至 X，转入方是 X 的后半段
        IN_WORDS.forEach { word ->
            val index = base.indexOf(word)
            if (index >= 0) {
                val target = base.substring(index + word.length).trim()
                return if (target.isNotEmpty()) {
                    Derived(accountName = base.substring(0, index).trim(), account2Name = target)
                } else {
                    Derived(accountName = stripTail(base.substring(0, index)))
                }
            }
        }
        return Derived(accountName = base)
    }
}
