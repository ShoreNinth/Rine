package dev.shoreninth.rine.auto.parser

/** 微信的通知标题是服务名称，不能把标题中的“支付”当成收支方向。 */
internal object WechatNotificationParser {
    private val senders = setOf("微信支付", "微信收款助手", "微信支付商家助手", "微信收款商业版", "微信支付商家版", "微信支付凭证")
    private val amount = """([+\-]?[¥￥]?\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\s*元?)(?=$|[\s，。；,！!（(])"""
    private val receipt = Regex("""(?:微信支付收款(?:到账)?|微信收款(?:到账)?|收款到账|已收款|成功收款|向你付款|向您付款|收款金额)[:：\s]*""" + amount)
    private val payment = Regex("""(?:已支付|已付款|支付成功|付款成功|成功支付|支付金额|付款金额|实际支付|实付金额)[:：\s]*""" + amount)
    private val refund = Regex("""(?:退款到账|退款成功|退款金额|已退款)[:：\s]*""" + amount)
    private val rejected = Regex("""失败|未成功|待支付|待付款|未支付|支付中|退款中|待收款|待确认|已取消|已撤销|验证码|支付密码|交易关闭|申请退款|退款申请|\d+笔|\d+条|累计|合计|汇总|待入账|付款请求|收款请求""")

    fun parse(title: String?, content: String?): ParserModel? {
        var body = content?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        var sender = title?.trim()
        if (sender == "微信" && body.startsWith("微信支付收款到账")) {
            sender = "微信支付"
        } else if (sender !in senders) {
            if (sender != "微信" && sender != "服务通知") return null
            val prefix = senders.firstOrNull { body.startsWith(it + "：") || body.startsWith(it + ":") } ?: return null
            body = body.drop(prefix.length + 1).trim()
            sender = prefix
        }
        if (body.length > 2048 || rejected.containsMatchIn(body)) return null
        val matches = listOf(receipt to "收款金额", payment to "支付金额", refund to "退款金额")
            .flatMap { (regex, label) -> regex.findAll(body).map { label to it.groupValues[1].trim() } }
        val (label, money) = matches.singleOrNull() ?: return null
        if (label != "退款金额" && body.contains("退款")) return null
        if ((label == "支付金额" && money.startsWith('+')) || (label != "支付金额" && money.startsWith('-'))) return null
        val texts = WechatFields.normalize(listOf(body))
        val fields = mutableListOf(label, money.replace('￥', '¥').replace(" ", ""))
        // 仅保留交易字段，通知正文中的累计金额、卡号和其他文字不参与金额判断。
        for (keys in listOf(WechatFields.merchants, WechatFields.payMethods, WechatFields.timestamps)) {
            val key = texts.firstOrNull { it in keys } ?: continue
            val value = WechatFields.value(texts, setOf(key)) ?: continue
            fields.add(key)
            fields.add(value)
        }
        val kind = if (label == "收款金额" && sender == "微信支付商家助手") PageKind.WX_RECEIVE else PageKind.WX_PAY
        return WechatParser.parsePage(fields, kind)?.apply { pageKind = kind }
    }
}
