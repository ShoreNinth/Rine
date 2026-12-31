package dev.shoreninth.rine.auto.parser

import dev.shoreninth.rine.auto.data.AutoSourceConfig

object PageDetector {

    /** 微信支付页常见的 Activity（原版 i_r.z 的硬编码列表，只保留仍然有效的）。 */
    private val WX_PAY_CLASSES = setOf(
        "com.tencent.mm.plugin.remittance.ui.RemittanceBusiUI",
        "com.tencent.mm.plugin.remittance.ui.RemittanceUI",
        "com.tencent.mm.plugin.offline.ui.WalletOfflineCoinPurseUI",
        "com.tencent.mm.plugin.wallet_index.ui.WalletBrandUI",
        "com.tencent.mm.plugin.wallet.pay.ui.WalletOrderInfoUI",
        "com.tencent.mm.plugin.wallet.pay.ui.WalletOrderInfoNewUI",
        "com.tencent.mm.plugin.luckymoney.ui.LuckyMoneyDetailUI",
        "com.tencent.mm.plugin.luckymoney.ui.LuckyMoneyNewReceiveUI",
        "com.tencent.mm.plugin.luckymoney.ui.LuckyMoneyNotHookReceiveUI",
        "com.tencent.mm.plugin.luckymoney.ui.LuckyMoneyBeforeDetailUI",
        "com.tencent.mm.plugin.wallet_index.ui.OrderHandlerUI",
        "com.tencent.mm.plugin.remittance.ui.RemittanceDetailUI",
        "com.tencent.mm.plugin.luckymoney.ui.LuckyMoneyBusiReceiveUI",
        "com.tencent.mm.plugin.luckymoney.ui.LuckyMoneyBusiDetailUI",
        "com.tencent.mm.plugin.aa.ui.PaylistAAUI",
        "com.tencent.mm.plugin.wallet.balance.ui.WalletBalanceResultUI"
    )

    private val WX_LQT_FINISH_UI =
        "com.tencent.mm.plugin.wallet.balance.ui.lqt.WalletLqtSaveFetchFinishUI"
    private val WX_LQT_PROGRESS_UI =
        "com.tencent.mm.plugin.wallet.balance.ui.lqt.WalletLqtSaveFetchFinishProgressNewUI"
    private val WX_LQT_TRANSFER_UI =
        "com.tencent.mm.plugin.wallet.balance.ui.lqt.WalletLqtSaveFetchUI"

    /** 支付宝支付结果/收银台页面。 */
    private val ALI_PAY_CLASSES = setOf(
        "com.alipay.android.msp.ui.views.MspContainerActivity",
        "com.alipay.android.msp.ui.views.MspUniRenderActivity",
        "com.alipay.android.phone.discovery.envelope.get.SnsCouponDetailActivity"
    )

    /** 支付宝碰一下（原版 a4.a.z）。 */
    private val ALI_NFC_CLASSES = setOf(
        "com.alipay.android.phone.businesscommon.ucdp.nfc.activity.NResPageActivity",
        "com.alipay.android.phone.nfcpay.ui.NfcPayActivity"
    )

    private val UNION_PAY_CLASSES = setOf(
        "com.unionpay.activity.payment.UPActivityScan",
        "com.unionpay.activity.payment.UPActivityPaymentQrCodeOut"
    )

    /**
     * 识别页面类型。
     *
     * @param pkg 前台包名
     * @param cls 事件的 Activity 类名（可能为空）
     * @param texts 当前窗口的叶子节点文本
     */
    fun detect(pkg: String, cls: String?, texts: List<String>, config: AutoSourceConfig): Int {
        if (texts.isEmpty()) return PageKind.NONE
        if (config.isWechat(pkg)) return detectWechat(cls, texts)
        if (texts.any { rejectedState.containsMatchIn(it) }) return PageKind.NONE
        if (pkg == AutoSourceConfig.PKG_ALI || pkg == AutoSourceConfig.PKG_WSBANK) return detectAlipay(cls, texts)
        if (pkg == AutoSourceConfig.PKG_YSF) return detectUnionPay(cls, texts)
        return detectOrder(pkg, texts)
    }

    // ---- 微信 ----

    private fun detectWechat(cls: String?, texts: List<String>): Int {
        if (cls?.contains("ChattingUI") == true ||
            PageText.hasAny(texts, "按住 说话", "按住说话", "切换到按住说话", "切换到键盘", "全部账单", "全部交易类型", "支付中") ||
            PageText.hasAll(texts, "通讯录", "发现", "我") || PageText.hasAll(texts, "账单", "常见问题") ||
            PageText.containsAny(texts, "支付密码", "验证码", "使用指纹", "支付失败", "付款失败", "退款失败", "交易失败",
                "支付中…", "支付中...", "待支付", "待付款", "等待付款", "支付取消", "已取消", "交易关闭", "未支付", "支付未成功", "未付款",
                "确认支付", "确认付款", "待收款", "你已退还", "已被退还", "退款中", "你无需支付", "交易已关闭", "转账失败",
                "收款失败", "交易处理中", "退款处理中", "等待支付", "等待收款", "待对方确认", "支付已撤销")
        ) return PageKind.NONE

        val paid = texts.any { it in WechatFields.payments }
        if (!paid && PageText.contains(texts, "等待对方收款")) return PageKind.NONE
        val received = texts.any { it in WechatFields.receipts }
        val refunded = texts.any { it in WechatFields.refunds }
        val complete = paid || received || refunded || PageText.hasAny(texts, "到账成功", "还款成功", "充值成功", "已转入", "已转出")
        val hasDetails = texts.any { it in WechatFields.timestamps || it in WechatFields.payMethods || it.endsWith("单号") }
        val bill = PageText.hasAny(texts, "账单详情", "交易详情", "支付详情", "退款详情", "微信支付凭证", "订单支付成功通知")
        if (texts.count { it == "交易单号" } > 1 || texts.count { it == "订单支付成功通知" } > 1) return PageKind.NONE
        if (PageText.has(texts, "收款详情") && !PageText.contains(texts, "群收款") &&
            (complete || hasDetails || PageText.hasAny(texts, "支付金额", "收款金额"))
        ) return PageKind.WX_RECEIVE
        if (PageText.hasAll(texts, "零钱提现", "到账成功")) return PageKind.WX_BILL
        if (bill && (complete || hasDetails || PageText.hasAny(texts, "支付金额", "付款金额", "收款金额", "退款金额"))) {
            return PageKind.WX_NEW_BILL
        }
        if (hasDetails && (PageText.hasAny(texts, "当前状态", "交易状态", "账单服务", "本服务由财付通提供") ||
                PageText.contains(texts, "单号") && PageText.hasAny(texts, "余额", "零钱余额", "零钱通余额", "还款金额"))
        ) return PageKind.WX_NEW_BILL

        if (cls == WX_LQT_FINISH_UI || cls == WX_LQT_PROGRESS_UI || cls == WX_LQT_TRANSFER_UI && complete) {
            return if (cls == WX_LQT_PROGRESS_UI) PageKind.WX_NEW_BILL else PageKind.WX_PAY
        }
        if (PageText.endsWith(texts, "的红包") && (PageText.startsWith(texts, "已存入零钱") ||
                PageText.containsAny(texts, "未领取的红包", "个红包共"))
        ) return PageKind.WX_PAY
        if (PageText.endsWith(texts, "发起的群收款") && (paid || PageText.contains(texts, "已收齐"))) return PageKind.WX_PAY

        // 类名也会出现在付款码和收银台上，只把它用作已完成交易的辅助信号。
        val resultPage = cls in WX_PAY_CLASSES || hasDetails || texts.any { it in WechatFields.merchants } ||
            PageText.hasAny(texts, "完成", "返回商家", "查看账单详情", "查看账单", "微信支付", "返回商户", "转账说明",
                "支付金额", "付款金额", "收款金额", "退款金额", "转入方式", "已转入零钱", "收款到账", "你已收款", "微信支付收款到账")
        return if (complete && resultPage) PageKind.WX_PAY else PageKind.NONE
    }

    private val rejectedState = Regex(
        "待付款|待支付|等待付款|等待支付|等待买家付款|未付款|未支付|未完成支付|支付中|计算中|支付失败|付款失败|交易失败|" +
            "还款失败|转账失败|退款失败|提现失败|充值失败|已取消|交易取消|交易关闭|订单关闭|已关闭|已撤销|已作废|" +
            "确认付款|确认支付|确认交易|立即支付|立即付款|退款中|退款申请中|退款处理中|支付密码|验证码|待收款"
    )

    // ---- 支付宝 ----

    private fun detectAlipay(cls: String?, texts: List<String>): Int {
        if (PageText.hasAny(texts, "转账成功", "还款成功", "收款成功", "退款成功", "转入成功", "转出成功")) {
            return if (isAlipayBill(texts)) PageKind.ALI_BILL else PageKind.ALI_PAY
        }
        if (isAlipayNfc(cls, texts)) return PageKind.ALI_PAY
        if (isAlipayPay(cls, texts)) return PageKind.ALI_PAY
        if (isAlipayBill(texts)) return PageKind.ALI_BILL
        return PageKind.NONE
    }

    /** 原版 a4.a.z：碰一下支付。 */
    private fun isAlipayNfc(cls: String?, texts: List<String>): Boolean {
        if (cls != null && ALI_NFC_CLASSES.contains(cls)) return true
        if (PageText.contains(texts, "碰一下") && PageText.contains(texts, "安全支付中")) return true
        return PageText.has(texts, "支付成功") && PageText.has(texts, "计算中")
    }

    /** 原版 a4.a.A：支付宝支付界面。 */
    private fun isAlipayPay(cls: String?, texts: List<String>): Boolean {
        if (cls == "com.alipay.android.msp.ui.views.MspContainerActivity" &&
            PageText.has(texts, "计算中")
        ) {
            return false
        }
        if (cls != null && ALI_PAY_CLASSES.contains(cls)) return true
        if (PageText.has(texts, "支付成功") &&
            (PageText.hasAny(texts, "交易方式", "付款方式", "碰一下立减")) &&
            PageText.has(texts, "完成")
        ) {
            return true
        }
        if (PageText.has(texts, "完成") &&
            (PageText.has(texts, "提现成功") || PageText.contains(texts, "转出中，提现申请已提交")) &&
            PageText.contains(texts, "提现金额")
        ) {
            return true
        }
        if ((PageText.has(texts, "向商家付钱") || PageText.has(texts, "向商家付款")) &&
            (PageText.has(texts, "点击可查看付款码数字") || PageText.has(texts, "二维码收款"))
        ) {
            return true
        }
        return PageText.has(texts, "还款信用卡") && PageText.has(texts, "还款金额") &&
            PageText.contains(texts, "银行处理中")
    }

    /** 原版 a4.a.w：支付宝/网商银行账单详情。 */
    private fun isAlipayBill(texts: List<String>): Boolean {
        if (PageText.has(texts, "账单详情") ||
            isFundDetail(texts) ||
            PageText.has(texts, "网商银行·账单详情") ||
            PageText.has(texts, "余额明细详情")
        ) {
            return true
        }
        if (PageText.has(texts, "收款详情") && PageText.has(texts, "当前状态")) return true
        if (PageText.has(texts, "账单管理") && PageText.has(texts, "对此订单有疑问")) return true
        return PageText.has(texts, "收支详情") && PageText.contains(texts, "流水号")
    }

    private fun isFundDetail(texts: List<String>): Boolean =
        PageText.has(texts, "转入详情") && PageText.startsWith(texts, "转入到") ||
            PageText.has(texts, "转出详情") && PageText.startsWith(texts, "从哪转出") ||
            PageText.has(texts, "收益详情") && PageText.startsWith(texts, "收益发放")

    // ---- 云闪付 ----

    private fun detectUnionPay(cls: String?, texts: List<String>): Int {
        if (isUnionBill(texts)) return PageKind.UNION_BILL
        if (isUnionPay(cls, texts)) return PageKind.UNION_PAY
        return PageKind.NONE
    }

    /** 原版 a4.f.H：云闪付支付界面。 */
    private fun isUnionPay(cls: String?, texts: List<String>): Boolean {
        if (cls != null && UNION_PAY_CLASSES.contains(cls)) return true
        if (PageText.has(texts, "支付成功") && PageText.has(texts, "付款方式")) return true
        return PageText.has(texts, "订单信息") && PageText.has(texts, "付款方式") &&
            PageText.containsAny(texts, "¥", "￥")
    }

    /** 原版 a4.f.C：云闪付账单详情。 */
    private fun isUnionBill(texts: List<String>): Boolean {
        if (PageText.hasAny(texts, "订单详情", "交易详情", "账单详情", "云闪付交易详情", "银联交易详情")) {
            return true
        }
        if (PageText.has(texts, "当前状态") && PageText.contains(texts, "金额") &&
            PageText.contains(texts, "时间")
        ) {
            return true
        }
        if (PageText.has(texts, "卡号") && PageText.contains(texts, "交易时间") &&
            PageText.contains(texts, "交易类别")
        ) {
            return true
        }
        if (PageText.has(texts, "商户名称") && PageText.has(texts, "卡号") &&
            PageText.has(texts, "时间")
        ) {
            return true
        }
        return PageText.has(texts, "转出成功") && PageText.has(texts, "创建时间")
    }

    private fun detectOrder(pkg: String, texts: List<String>): Int {
        val paid = PageText.containsAny(texts, "支付成功", "付款成功", "交易成功", "购买成功", "还款成功",
            "退款成功", "退款到账", "已付款", "已支付", "交易完成", "实付金额", "实付款", "订单实付")
        val bill = PageText.hasAny(texts, "交易详情", "账单详情", "账单信息", "支付详情", "还款详情")
        val order = PageText.has(texts, "订单详情")
        if (order && !paid && !bill) return PageKind.NONE
        return when (pkg) {
            AutoSourceConfig.PKG_MT, AutoSourceConfig.PKG_MTWM,
            AutoSourceConfig.PKG_MTYX, AutoSourceConfig.PKG_DZDP -> when {
                PageText.hasAny(texts, "订单跟踪", "美团钱包") || PageText.contains(texts, "钱包小秘书") -> PageKind.NONE
                bill || paid || (PageText.has(texts, "交易类型") && PageText.containsAll(texts, "单号", "时间")) -> PageKind.MT_BILL
                else -> PageKind.NONE
            }
            AutoSourceConfig.PKG_JD, AutoSourceConfig.PKG_JDJR, AutoSourceConfig.PKG_JDWM -> when {
                bill || PageText.hasAll(texts, "创建时间", "订单编号") -> PageKind.JD_BILL
                paid -> PageKind.JD_PAY
                else -> PageKind.NONE
            }
            AutoSourceConfig.PKG_PDD -> if (bill || paid || PageText.hasAny(texts, "充值成功", "提现发起成功", "提现成功")) {
                PageKind.PDD_BILL
            } else PageKind.NONE
            AutoSourceConfig.PKG_DY, AutoSourceConfig.PKG_DYJS, AutoSourceConfig.PKG_DYHS,
            AutoSourceConfig.PKG_DYSC, AutoSourceConfig.PKG_DSS -> when {
                PageText.contains(texts, "收益兑换") -> PageKind.NONE
                bill || PageText.hasAny(texts, "消费详情", "赔付详情", "充值详情", "申请电子交易凭证") -> PageKind.DY_BILL
                paid -> PageKind.DY_PAY
                else -> PageKind.NONE
            }
            AutoSourceConfig.PKG_DCEP -> when {
                bill -> PageKind.DCEP_BILL
                paid || PageText.hasAny(texts, "充钱包成功", "存银行成功", "转钱成功") -> PageKind.DCEP_PAY
                else -> PageKind.NONE
            }
            AutoSourceConfig.PKG_TB, AutoSourceConfig.PKG_TM -> if (paid) PageKind.TB_PAY else PageKind.NONE
            else -> PageKind.NONE
        }
    }

    /**
     * 是否已经离开可识别的页面（原版 a4.e.h）。
     *
     * 用于清空「上一页解析结果」的去重缓存，避免回到主页后再次进入同一账单被误判为重复。
     */
    fun isExitPage(pkg: String, cls: String?, texts: List<String>): Boolean {
        if (cls != null) {
            if (cls == "com.unionpay.activity.UPActivityMain") return true
            if (cls == "com.alipay.mobile.bill.list.ui.BillMainListActivity") return true
            if (cls == "com.tencent.mm.ui.LauncherUI") return true
            if (cls == "com.eg.android.AlipayGphone.AlipayLogin") return true
            if (cls == "com.jd.jrapp.bm.mainbox.main.MainActivity") return true
            if (cls == "com.sankuai.waimai.business.page.homepage.MainActivity") return true
            if (cls == "com.meituan.android.pt.homepage.activity.MainActivity") return true
            if (cls == "com.xunmeng.pinduoduo.ui.activity.HomeActivity") return true
            if (cls == "com.ss.android.ugc.aweme.wallet.ui.WalletActivity") return true
            if (cls == "com.ss.android.ugc.aweme.main.MainActivity") return true
            if (cls == "com.ss.android.ugc.live.main.MainActivity") return true
            if (cls == "com.ss.android.ugc.live.wallet.ui.WalletAndDiamondActivity") return true
            if (cls == "com.taobao.tao.TBMainActivity") return true
            if (cls == "cn.gov.pbc.dcep.main.activity.MainActivity") return true
            if (cls == "com.alipay.mobile.quinox.LauncherActivity") return true
            if (cls == "com.ss.android.ugc.aweme.splash.SplashActivity") return true
        }
        if (pkg == AutoSourceConfig.PKG_YSF && texts.size > 2 &&
            texts[0] == "账单" && texts[1] == "全部"
        ) {
            return true
        }
        if (pkg == AutoSourceConfig.PKG_WX &&
            PageText.contains(texts, "浮窗") && PageText.contains(texts, "搜索")
        ) {
            return true
        }
        if (pkg == AutoSourceConfig.PKG_ALI &&
            PageText.has(texts, "扫一扫") && PageText.has(texts, "收付款")
        ) {
            return true
        }
        return pkg == AutoSourceConfig.PKG_ALI &&
            PageText.has(texts, "发红包") && PageText.has(texts, "向TA转账")
    }
}
