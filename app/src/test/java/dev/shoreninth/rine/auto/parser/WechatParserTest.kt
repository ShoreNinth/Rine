package dev.shoreninth.rine.auto.parser

import dev.shoreninth.rine.auto.data.AutoSourceConfig
import dev.shoreninth.rine.data.entity.DetailEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WechatParserTest {
    private fun page(vararg fields: String, cls: String? = null, pkg: String = AutoSourceConfig.PKG_WX,
                     config: AutoSourceConfig = AutoSourceConfig()): ParserModel? =
        AutoPageParser.parse(pkg, cls, fields.toList(), config, "微信")

    private fun assertBill(model: ParserModel?, amount: Double, type: Int): ParserModel {
        val result = requireNotNull(model)
        assertEquals("微信", result.channel)
        assertEquals(type, result.entity.detailType)
        assertEquals(amount, result.entity.amount, 0.00001)
        return result
    }

    @Test fun successWithSplitAmountAndDiscount() {
        val result = assertBill(page("浮窗", "微信支付", "支付成功", "湖畔小店", "￥", "12", ".34", "元",
            "原价", "¥15.00", "优惠", "-¥2.66", "付款方式，零钱，按钮", "查看账单详情", "完成"),
            12.34, DetailEntity.TYPE_SPEEDING)
        assertEquals("湖畔小店", result.shop)
        assertEquals("微信钱包", result.account)
        assertEquals(2.66, result.entity.preferentialAmount, 0.001)
    }

    @Test fun mergedAccessibilityDescriptionPrioritizesRealPayment() {
        val result = assertBill(page("付款成功，商户名称：便利店，原价：30.00元，实付金额：￥ 26 元，付款方式：招商银行(1234)，完成"),
            26.0, DetailEntity.TYPE_SPEEDING)
        assertEquals("便利店", result.shop)
        assertEquals("招商银行(1234)", result.account)
        assertEquals(4.0, result.entity.preferentialAmount, 0.001)
    }

    @Test fun billPreservesSignThousandsAndPaymentTime() {
        val time = "2025年11月03日 12:34:56"
        val result = assertBill(page("账单详情", "青禾便利店", "−￥1,234.56", "当前状态", "支付成功", "支付时间", time,
            "商品", "日用品", "支付方式", "零钱", "交易单号", "4200000000001", "零钱余额", "¥3200.00"),
            1234.56, DetailEntity.TYPE_SPEEDING)
        assertEquals("青禾便利店", result.shop)
        assertEquals("微信钱包", result.account)
        assertEquals(AutoDateParser.parse(time), result.entity.time)
        assertEquals("日用品-青禾便利店", result.entity.remark)
    }

    @Test fun paymentReceiptAndClassicBill() {
        val result = assertBill(page("订单支付成功通知\n支付金额：￥19.99元\n收款方：花店\n付款方式：零钱"),
            19.99, DetailEntity.TYPE_SPEEDING)
        assertEquals("花店", result.shop)
        assertBill(page("便利店,支出¥18.88", "当前状态", "支付成功", "交易单号", "1234567890", "账单服务"),
            18.88, DetailEntity.TYPE_SPEEDING)
    }

    @Test fun incomeAndTransferReceipt() {
        val income = assertBill(page("交易详情", "二维码收款-来自朋友", "＋", "￥", "30", ".", "80", "当前状态", "已收钱"),
            30.80, DetailEntity.TYPE_INCOME)
        assertEquals("二维码收款", income.shop)
        assertEquals("微信钱包", income.account)
        assertBill(page("你已收款，资金将存入零钱", "¥88.00"), 88.0, DetailEntity.TYPE_INCOME)
        assertBill(page("已收款", "￥20.00", "转账时间", "12:30", "转账说明", "午饭"), 20.0, DetailEntity.TYPE_INCOME)
        assertBill(page("支付成功", "转账说明", "午饭", "¥10.00", "完成"), 10.0, DetailEntity.TYPE_SPEEDING)
    }

    @Test fun merchantAndRefund() {
        val merchant = assertBill(page("收款详情", "支付金额", "19元", "商品名称", "午饭"), 19.0, DetailEntity.TYPE_INCOME)
        assertEquals("微信商家账户", merchant.account)
        val refund = assertBill(page("退款详情", "退款成功", "支付金额", "￥100.00", "退款金额", "￥23.00", "退款方式", "零钱"),
            23.0, DetailEntity.TYPE_INCOME)
        assertEquals("微信钱包", refund.account)
    }

    @Test fun withdrawalAndBalanceTransfer() {
        val withdrawal = assertBill(page("零钱提现", "到账成功", "提现金额", "¥100.00", "手续费", "¥0.10",
            "到账银行卡", "储蓄卡"), 100.0, DetailEntity.TYPE_TRANSFER)
        assertEquals("微信钱包", withdrawal.account)
        assertEquals("储蓄卡", withdrawal.account2)
        assertEquals(0.10, withdrawal.handlingFee, 0.001)
        val transfer = assertBill(page("已转入", "¥20.00", "转入方式", "零钱"), 20.0, DetailEntity.TYPE_TRANSFER)
        assertEquals("微信钱包", transfer.account)
        assertEquals("零钱通", transfer.account2)
    }

    @Test fun honorsSourceSwitchIncludingClones() {
        val clone = "com.example.clone"
        val config = AutoSourceConfig(wxPkgs = listOf(clone))
        val fields = arrayOf("支付成功", "￥ 5.00", "完成")
        assertBill(page(*fields, pkg = clone, config = config), 5.0, DetailEntity.TYPE_SPEEDING)
        config.wx = false
        assertNull(page(*fields, pkg = clone, config = config))
        assertNull(page(*fields, config = config))
    }

    @Test fun singleAmountGroupReceiptsAndRedPackets() {
        assertBill(page("微信支付中心", "支付成功", "52", "完成"), 52.0, DetailEntity.TYPE_SPEEDING)
        assertBill(page("小李发起的群收款", "已收齐", "收到¥28.00"), 28.0, DetailEntity.TYPE_INCOME)
        assertBill(page("小李发起的群收款", "已支付￥20.5元"), 20.5, DetailEntity.TYPE_SPEEDING)
        assertBill(page("返回", "小李的红包", "8.88元", "已存入零钱"), 8.88, DetailEntity.TYPE_INCOME)
        assertBill(page("微信支付收款到账9.50元"), 9.5, DetailEntity.TYPE_INCOME)
    }

    @Test fun ignoresIncompletePaymentsChatAndLists() {
        val cls = "com.tencent.mm.plugin.remittance.ui.RemittanceUI"
        assertNull(page("付款方式", "零钱", "￥18.00", "请输入支付密码", cls = cls))
        assertNull(page("收付款", "付款码", "向商家付款", "¥1.00", cls = cls))
        assertNull(page("账单详情", "支付失败", "支付金额", "12.30元"))
        assertNull(page("账单详情", "当前状态", "待付款", "-18.00", "付款方式", "零钱"))
        assertNull(page("聊天", "午饭", "¥12.34", "按住 说话"))
        assertNull(page("全部账单", "已支付", "¥18.00", "已支付", "¥6.00"))
        assertNull(page("订单支付成功通知", "支付金额", "¥18.00", "订单支付成功通知", "支付金额", "¥18.00"))
        assertNull(page("微信支付", "支付成功", "¥12.34", "通讯录", "发现", "我"))
        assertNull(page("支付成功", "¥16.00", "¥18.00", "完成"))
        assertNull(page("支付成功", "¥18.00", "完成", cls = "com.tencent.mm.ui.chatting.ChattingUI"))
    }

    @Test fun rejectsBalanceOrderNumberCardAndInvalidAmounts() {
        assertNull(page("支付成功", "原价", "¥48.00", "零钱余额", "¥12.34", "完成"))
        assertNull(page("支付成功", "尾号", "4321", "交易单号", "20251219", "完成"))
        for (amount in listOf("0.00", "10000000", "19.234", "1e3", "NaN", "-")) {
            assertNull(amount, page("支付成功", "支付金额", amount, "完成"))
        }
    }

    @Test fun notificationDirectionComesFromTransaction() {
        val notify = WechatNotificationParser
        assertBill(notify.parse("微信支付", "微信支付收款到账25.50元"), 25.50, DetailEntity.TYPE_INCOME)
        assertBill(notify.parse("微信", "微信支付收款到账10元（备注：早餐）"), 10.0, DetailEntity.TYPE_INCOME)
        assertBill(notify.parse("微信收款助手", "顾客通过扫码向你付款18元"), 18.0, DetailEntity.TYPE_INCOME)
        assertBill(notify.parse("微信", "微信支付：退款到账￥12.00"), 12.0, DetailEntity.TYPE_INCOME)
        val payment = assertBill(notify.parse("微信支付", "订单支付成功通知\n支付金额：￥1,099.00\n收款方：小店\n支付方式：零钱"),
            1099.0, DetailEntity.TYPE_SPEEDING)
        assertEquals("小店", payment.shop)
        assertEquals("微信钱包", payment.account)
    }

    @Test fun ignoresUnrelatedNotificationsAndSummaries() {
        val notify = WechatNotificationParser
        assertNull(notify.parse("朋友", "我已支付￥38.50"))
        assertNull(notify.parse("微信", "朋友：微信支付收款到账7.80元"))
        assertNull(notify.parse("微信支付", "订单支付成功通知"))
        assertNull(notify.parse("微信支付", "支付失败，支付金额：￥200.00"))
        assertNull(notify.parse("微信支付", "退款申请，退款金额：￥33.30"))
        assertNull(notify.parse("微信收款助手", "今日收款累计8笔，合计￥20.00"))
        assertNull(notify.parse("微信支付", "收款到账10元，收款到账20元"))
    }
}
