package dev.shoreninth.rine.transfer.import

import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.extra.ExtraAccountIcons
import dev.shoreninth.rine.extra.ExtraBanks
import org.junit.Assert.*
import org.junit.Test

class ImportAccountTest {
    @Test fun matchesTheAccountPickerForBanksWalletsAndCreditProducts() {
        for (type in listOf(AccountEntity.TYPE_DEBIT, AccountEntity.TYPE_CREDIT, AccountEntity.TYPE_NET)) {
            for (item in ExtraBanks.listOf(type).filterNot { it.name == "自定义" }) {
                val created = BillAccount(item.name, false).suggestAccount()
                assertEquals(item.name, type, created.type)
                assertEquals(item.name, ExtraAccountIcons.bankDrawable(type, item.id),
                    ExtraAccountIcons.drawableOfKey(created.icon))
            }
        }
    }

    @Test fun preservesNamesAndRecognizesSpecificProductsBeforeTheirPlatforms() {
        fun check(name: String, type: Int, icon: String) {
            val account = BillAccount(name, false).suggestAccount()
            assertEquals(name, account.name)
            assertEquals(name, type, account.type)
            assertEquals(name, icon, account.icon)
            assertNotEquals(0, ExtraAccountIcons.drawableOfKey(account.icon))
        }
        check("支付宝小荷包（旅行）", AccountEntity.TYPE_NET, "小荷包")
        check("支付宝小荷包（生活）", AccountEntity.TYPE_NET, "小荷包")
        check("抖音月付", AccountEntity.TYPE_CREDIT, "Dou分期")
        check("微信 零钱通", AccountEntity.TYPE_NET, "零钱通")
        check("中国建设银行信用卡 (1234)", AccountEntity.TYPE_CREDIT, "建设银行")
        check("中国银行储蓄卡（外币）", AccountEntity.TYPE_DEBIT, "中国银行")
        check("万事达储蓄卡", AccountEntity.TYPE_DEBIT, "万事达卡")
        check("示例银行储蓄卡", AccountEntity.TYPE_DEBIT, "储蓄卡")
        check("家庭备用金", AccountEntity.TYPE_CASH, "现金")
    }

    @Test fun onlyOverridesFundingTypesAndKeepsTheBankIcon() {
        val account = BillAccount("招商银行", false).suggestAccount(AccountEntity.TYPE_CREDIT)
        assertEquals(AccountEntity.TYPE_CREDIT, account.type)
        assertEquals("招商银行", account.icon)
        val borrower = BillAccount("招商银行", true).suggestAccount(AccountEntity.TYPE_NET)
        assertEquals(AccountEntity.TYPE_BORROW, borrower.type)
        assertEquals("债务", borrower.icon)
    }

    @Test fun xlsUsesBothTransferSidesAndKeepsBorrowersSeparate() {
        val transfer = RawTable("转账", listOf(
            listOf("转账日期", "转账类别", "金额", "转出账户", "转入账户"),
            listOf("2025-04-30", "账户互转", "15", " 钱包 ", "银行卡")
        ))
        val loans = RawTable("借贷", listOf(
            listOf("借贷日期", "借贷类别", "金额", "借贷对象", "账户"),
            listOf("2025-05-01", "借入", "30", "钱包", "银行卡"),
            listOf("2025-05-02", "还款", "20", "钱包", "银行卡")
        ))
        val result = BillParser.parse(ImportSource.XXJZ, "books.XLS", listOf(transfer, loans))
        val wallet = BillAccount("钱包", false)
        val bank = BillAccount("银行卡", false)
        val borrower = BillAccount("钱包", true)
        assertTrue(result.autoCreateAccounts)
        assertEquals(setOf(wallet, bank, borrower), result.accounts)
        assertEquals(borrower, result.rows[1].account)
        assertEquals(borrower, result.rows[2].secondAccount)
        assertEquals(setOf(wallet, bank), result.copy(rows = result.rows.take(1)).accounts)
        assertFalse(result.copy(fileName = "books.csv").autoCreateAccounts)
    }

    @Test fun accountSelectionChecksBookAndRole() {
        val key = BillAccount("钱包", false)
        val account = AccountEntity(name = "钱包", books = listOf(2L))
        assertTrue(key.accepts(account, 2L))
        assertTrue(key.accepts(account.copy(books = emptyList()), 1L))
        assertFalse(key.accepts(account, 1L))
        assertFalse(key.accepts(account.copy(isDelete = true), 2L))
        assertFalse(key.accepts(account.copy(type = AccountEntity.TYPE_BORROW), 2L))
    }
}
