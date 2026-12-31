package dev.shoreninth.rine.auto.parser

import dev.shoreninth.rine.auto.data.AutoSourceConfig

/** 识别支付来源和页面类型，再用对应的支付字段解析账单。 */
object AutoPageParser {

    fun parse(
        pkg: String,
        cls: String?,
        texts: List<String>,
        config: AutoSourceConfig,
        channel: String
    ): ParserModel? {
        if (!config.isEnabled(pkg)) return null
        val fields = if (config.isWechat(pkg)) WechatFields.normalize(texts) else BillFields.normalizeLines(texts)
        val kind = PageDetector.detect(pkg, cls, fields, config)
        if (kind == PageKind.NONE) return null

        val model = when (kind) {
            PageKind.WX_PAY, PageKind.WX_BILL, PageKind.WX_NEW_BILL, PageKind.WX_RECEIVE ->
                WechatParser.parsePage(fields, kind)
            PageKind.ALI_PAY, PageKind.ALI_BILL -> AlipayParser.parse(
                fields, bill = kind == PageKind.ALI_BILL, bank = pkg == AutoSourceConfig.PKG_WSBANK
            )
            PageKind.UNION_PAY, PageKind.UNION_BILL -> UnionPayParser.parse(fields, pay = kind == PageKind.UNION_PAY)
            else -> CommonAppParser.parse(fields, channel, kind)
        } ?: return null

        model.pageKind = kind
        model.channel = model.channel ?: channel
        if (!config.isWechat(pkg)) model.rawText = texts.joinToString("#")
        if (model.entity.amount <= 0.0) return null
        return model
    }
}
