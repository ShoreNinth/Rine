package dev.shoreninth.rine.auto.parser

import dev.shoreninth.rine.data.entity.DetailEntity

/** 各版本微信支付结果和账单详情共用相同的金额、收支方向和账户规则。 */
object WechatParser {
    const val CHANNEL = "微信"
    private const val WX_WALLET = "微信钱包"
    private val productFields = setOf("商品", "商品名称", "商品说明", "转账说明", "付款备注", "付款方留言")
    private val incomeAccounts = setOf("收款帐号", "收款账号", "收款账户", "入账账户", "到账账户")
    private val refundAccounts = setOf("退款方式", "退款去向", "退回账户")
    private val headings = WechatFields.fields + incomeAccounts + refundAccounts + setOf(
        "微信", "微信支付", "微信支付凭证", "订单支付成功通知", "账单详情", "支付详情", "交易详情", "收款详情", "退款详情",
        "返回", "完成", "返回商家", "查看账单详情", "查看账单", "账单服务", "支付场景", "零钱", "零钱通", "按钮", "浮窗"
    )

    internal fun parsePage(texts: List<String>, kind: Int): ParserModel? {
        val amount = WechatFields.mainAmount(texts) ?: return null
        val merchantReceipt = kind == PageKind.WX_RECEIVE
        val refund = amount.label == "退款金额" || texts.any { it in WechatFields.refunds || it.startsWith("已退款到") }
        val gift = texts.firstOrNull { it.endsWith("的红包") }
        val group = texts.firstOrNull { it.endsWith("发起的群收款") }
        if (refund && amount.sign == '-' && amount.label != "退款金额") return null
        val received = when {
            merchantReceipt || refund || amount.sign == '+' || amount.label == "收入" -> true
            amount.sign == '-' || amount.label == "支出" -> false
            group != null -> PageText.contains(texts, "已收齐")
            else -> amount.label == "收款金额" || texts.any { it in WechatFields.receipts } ||
                PageText.hasAny(texts, "收款帐号", "收款账号") || PageText.startsWith(texts, "已存入零钱")
        }

        val model = ParserModel(CHANNEL)
        val detail = model.entity
        detail.amount = amount.value
        detail.detailType = if (received) DetailEntity.TYPE_INCOME else DetailEntity.TYPE_SPEEDING
        val timestamp = when {
            refund -> PageText.valueAfter(texts, "退款时间")
            received -> PageText.valueAfter(texts, "收款时间")
            else -> null
        } ?: WechatFields.value(texts, WechatFields.timestamps)
        detail.time = AutoDateParser.parse(timestamp).takeIf { it > 0L } ?: System.currentTimeMillis()

        val product = WechatFields.value(texts, productFields)
        val merchant = WechatFields.value(texts, WechatFields.merchants) ?: adjacentShop(texts, amount.index)
        val transfer = PageText.hasAny(texts, "转账时间", "转账说明", "转账成功", "已转账")
        model.shop = when {
            group != null -> if (received) "微信群收款" else group
            gift != null -> gift
            merchantReceipt -> product?.let { "微信收款-" + it } ?: "微信收款"
            merchant?.startsWith("二维码收款-来自") == true || PageText.has(texts, "已收钱") -> "二维码收款"
            merchant?.startsWith("经营收款-来自") == true -> "经营收款"
            transfer && received -> "微信收款"
            transfer -> "微信转账"
            merchant != null -> merchant
            refund -> "微信退款"
            received -> "微信收款"
            else -> product ?: PageText.valueAfter(texts, "支付场景")
        }
        detail.remark = when {
            merchantReceipt -> model.shop
            product.isNullOrBlank() || product == model.shop -> model.shop
            transfer -> model.shop + "-" + product
            model.shop == null -> product
            else -> product + "-" + model.shop
        }
        model.account = when {
            merchantReceipt -> "微信商家账户"
            refund -> WechatFields.value(texts, refundAccounts) ?: texts.firstOrNull { it.startsWith("已退款到") }
                ?.removePrefix("已退款到")?.removeSuffix("详情")?.trim()
            received -> WechatFields.value(texts, incomeAccounts) ?: texts.firstOrNull { it.startsWith("资金将存入") }
                ?.removePrefix("资金将存入")?.trim()
            else -> findPayAccount(texts)
        }
        if (received && model.account.isNullOrEmpty()) model.account = WX_WALLET
        if (!refund && !merchantReceipt) applyTransfer(texts, model, merchant)
        if (model.account == "零钱") model.account = WX_WALLET
        if (model.account2 == "零钱") model.account2 = WX_WALLET
        val original = WechatFields.number(PageText.valueAfter(texts, "原价"))
        if (detail.detailType == DetailEntity.TYPE_SPEEDING && original != null && original > detail.amount) {
            detail.preferentialAmount = PageText.round2(original - detail.amount)
        }
        return model
    }

    /** 账单标题通常紧邻金额。避免把界面按钮、余额、交易时间或单号保存为商家。 */
    private fun adjacentShop(texts: List<String>, index: Int): String? {
        val before = if (texts.getOrNull(index - 1) in WechatFields.amounts) index - 2 else index - 1
        for (i in listOf(before, index + 1)) {
            val text = texts.getOrNull(i) ?: continue
            if (text in headings || text.length > 80 || text.none { it.isLetter() }) continue
            if (text.endsWith("时间") || text.endsWith("单号") || text.endsWith("银行") || text.endsWith("金额") ||
                text.startsWith("资金将存入") || text.startsWith("已存入") || text.startsWith("已退款到") ||
                text.contains('¥') || text.contains(':') || text.contains("优惠")) continue
            if (texts.getOrNull(i - 1) in WechatFields.payMethods) continue
            if (text.startsWith("待") && text.endsWith("确认收款")) return "微信转账给" + text.drop(1).removeSuffix("确认收款")
            return text
        }
        return null
    }

    private fun findPayAccount(texts: List<String>): String? {
        val method = WechatFields.value(texts, WechatFields.payMethods)
        if (method != null) return method.replace("已选择", "").replace(" ", "").ifEmpty { null }
        val prefer = texts.indexOfFirst { it == "优先使用此支付方式付款" || it == "优先使用此付款方式" }
        return texts.getOrNull(prefer - 1)?.replace(" ", "") ?: PageText.valueAfter(texts, "更改")
    }

    /** 零钱、零钱通、理财通和还款在自己的两个账户间转账。 */
    private fun applyTransfer(texts: List<String>, model: ParserModel, merchant: String?) {
        val detail = model.entity
        val bank = WechatFields.value(texts, setOf("提现银行", "到账银行卡"))
        val heading = merchant.orEmpty()
        when {
            bank != null || heading.startsWith("零钱提现") || PageText.hasAny(texts, "提现金额", "零钱提现") -> {
                model.account = PageText.valueAfter(texts, "提现账户") ?: WX_WALLET
                model.account2 = bank ?: heading.substringAfter("提现-到", "").ifBlank { null }
                detail.remark = "微信零钱提现"
                model.outIncludeHandlingFee = true
            }
            heading.startsWith("零钱充值") || PageText.has(texts, "充值成功") -> {
                model.account2 = WX_WALLET
                detail.remark = "微信零钱充值"
            }
            PageText.has(texts, "已转出") && PageText.contains(texts, "零钱通") -> {
                model.account = "零钱通"
                model.account2 = PageText.valueAfter(texts, "收款账户")
                detail.remark = "零钱通转出"
            }
            PageText.has(texts, "转入方式") || PageText.hasAll(texts, "零钱通", "已转入") -> {
                model.account = model.account ?: PageText.valueAfter(texts, "转入方式")
                model.account2 = "零钱通"
                detail.remark = "转入零钱通"
            }
            heading.contains("购买理财通") -> model.account2 = "理财通"
            heading.startsWith("转入") || heading.contains("转出-") || heading.contains("还款") ||
                PageText.hasAny(texts, "还款到", "还款成功", "信用卡还款") -> {
                splitTransferAccounts(model, heading)
                model.account2 = PageText.valueAfter(texts, "还款到") ?: PageText.valueAfter(texts, "收款账户") ?: model.account2
            }
            else -> return
        }
        detail.detailType = DetailEntity.TYPE_TRANSFER
        val fee = PageText.valueAfter(texts, "服务费") ?: PageText.valueAfter(texts, "手续费")
        val original = WechatFields.number(PageText.valueAfter(texts, "原价"))
        model.handlingFee = WechatFields.number(fee) ?: original?.let { PageText.round2(detail.amount - it) } ?: 0.0
        if (model.handlingFee > 0 && PageText.has(texts, "零钱余额")) model.outIncludeHandlingFee = true
    }

    /** 「转入A-B」「A转出-B」「还款X」等文本拆两个账户（原版 i_r.F 的字符串切分）。 */
    private fun splitTransferAccounts(model: ParserModel, head: String) {
        val dash = head.indexOf("-")
        when {
            head.startsWith("转入") && dash > 0 -> {
                model.account2 = head.substring(2, dash)
                model.account = head.substring(minOf(dash + 3, head.length)).takeIf { it.isNotEmpty() }
            }
            head.contains("转出") && dash > 0 -> {
                model.account = head.substring(0, head.indexOf("转出"))
                model.account2 = head.substring(minOf(dash + 2, head.length)).takeIf { it.isNotEmpty() }
            }
            head.contains("还款") -> {
                val parts = head.split("还款")
                if (parts.size >= 2) {
                    model.account2 = parts[1].trimStart('-', '+', ' ').takeIf { it.isNotEmpty() }
                }
            }
        }
    }
}
