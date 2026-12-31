package dev.shoreninth.rine.transfer.import

import androidx.room.withTransaction
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.AccountEntity.Companion.TYPE_BORROW
import dev.shoreninth.rine.data.entity.AccountEntity.Companion.TYPE_CASH
import dev.shoreninth.rine.data.entity.AccountEntity.Companion.TYPE_CREDIT
import dev.shoreninth.rine.data.entity.AccountEntity.Companion.TYPE_DEBIT
import dev.shoreninth.rine.data.entity.AccountEntity.Companion.TYPE_INVEST
import dev.shoreninth.rine.data.entity.AccountEntity.Companion.TYPE_NET
import dev.shoreninth.rine.data.entity.AccountEntity.Companion.TYPE_STORED
import dev.shoreninth.rine.data.entity.AccountEntity.Companion.TYPE_VIRTUAL
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.extra.ExtraAccountIcons
import dev.shoreninth.rine.extra.ExtraBanks

private data class Institution(val name: String, val type: Int, val icon: String)

// 复用开户页的机构和银行编号。先匹配具体产品，例如「支付宝小荷包」优先于「支付宝」。
private val institutions = buildList {
    for ((type, items) in listOf(TYPE_CREDIT to ExtraBanks.credits, TYPE_DEBIT to ExtraBanks.deposits,
        TYPE_NET to ExtraBanks.wallets)) {
        for (item in items) {
            val icon = ExtraAccountIcons.bankKey(item.id) ?: continue
            add(Institution(item.name, type, icon))
            if (item.name != icon) add(Institution(icon, type, icon))
        }
    }
    add(Institution("万事达", TYPE_DEBIT, "万事达卡"))
    add(Institution("Mastercard", TYPE_DEBIT, "万事达卡"))
    add(Institution("VISA", TYPE_DEBIT, "VISA"))
    add(Institution("JCB", TYPE_DEBIT, "JCB"))
    add(Institution("美国运通", TYPE_CREDIT, "美国运通"))
    add(Institution("微信", TYPE_NET, "微信钱包"))
    add(Institution("零钱", TYPE_NET, "微信钱包"))
    add(Institution("白条", TYPE_CREDIT, "京东白条"))
    add(Institution("借呗", TYPE_CREDIT, "借呗"))
    add(Institution("微粒贷", TYPE_CREDIT, "微粒贷"))
    add(Institution("理财通", TYPE_INVEST, "理财通"))
}.sortedByDescending { it.name.length }

private val cardCredit = Regex("信用卡|信用账户|贷记卡|月付|先用后付")
private val cardDebit = Regex("储蓄卡|借记卡|银行卡")
private val stored = Regex("储值|预付卡|公交卡|交通卡|饭卡|校园卡|购物卡|加油卡")
private val investment = Regex("证券|股票|基金|投资|理财")
private val spaces = Regex("[\\s　]+")

/** 只对识别文本去掉后缀，名称与关联键保留用途、地区和卡尾号。 */
internal fun BillAccount.suggestAccount(selectedType: Int? = null): AccountEntity {
    val text = AccountNameResolver.stripTail(name).replace(spaces, "")
    val institution = if (borrowTarget) null else institutions.firstOrNull { text.contains(it.name, ignoreCase = true) }
    val type = when {
        borrowTarget -> TYPE_BORROW
        selectedType != null && selectedType in TYPE_CASH..TYPE_VIRTUAL -> selectedType
        cardCredit.containsMatchIn(text) -> TYPE_CREDIT
        cardDebit.containsMatchIn(text) -> TYPE_DEBIT
        stored.containsMatchIn(text) -> TYPE_STORED
        text.contains("虚拟") -> TYPE_VIRTUAL
        investment.containsMatchIn(text) -> TYPE_INVEST
        institution != null -> institution.type
        text.endsWith("银行") || text.endsWith("信用社") -> TYPE_DEBIT
        text.contains("钱包") || text.contains("网络账户") -> TYPE_NET
        else -> TYPE_CASH
    }
    val icon = institution?.icon ?: ExtraAccountIcons.defaultKey(type)
    // 表格没有提供信用额度、账单日或还款提醒设置。
    return AccountEntity(name = name, type = type, icon = icon, limit = 0.0, notifyType = AccountEntity.NOTIFY_NONE)
}

/** 只修复仍符合 0.0.16 自动创建模板的账户，保留原 ID、交易及余额。 */
@Suppress("DEPRECATION")
internal suspend fun repairImportedAccounts(db: AppDatabase) {
    val marker = "xls_account_icons_v1"
    if (db.appConfigDao().get(marker) != null) return
    db.withTransaction {
        val dao = db.accountDao()
        for (account in dao.legacyXlsAccounts()) {
            val original = AccountEntity(
                id = account.id, name = account.name, type = account.type,
                bookId = account.bookId, books = listOf(account.bookId), order = account.order,
                balance = account.balance, recentUseData = account.recentUseData
            )
            if (account != original) continue
            val key = BillAccount(account.name, account.type == TYPE_BORROW)
            val suggested = key.suggestAccount()
            dao.update(account.copy(type = suggested.type, icon = suggested.icon,
                limit = suggested.limit, notifyType = suggested.notifyType))
        }
        db.appConfigDao().put(AppConfigEntity(marker, "1"))
    }
}
