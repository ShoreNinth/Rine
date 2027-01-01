package dev.shoreninth.rine.detail

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.pickLedgerDate
import dev.shoreninth.rine.ui.DatePart
import android.content.Context
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.ui.LedgerAction
import dev.shoreninth.rine.ui.showLedgerActions
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.CycleEditActivity
import dev.shoreninth.rine.bx.BxActivity
import dev.shoreninth.rine.bx.PreActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.detail.extra.ExtraDetail
import dev.shoreninth.rine.detail.extra.ExtraDb
import dev.shoreninth.rine.detail.extra.ExtraEntries
import dev.shoreninth.rine.detail.extra.RefundParams
import dev.shoreninth.rine.detail.extra.RefundSearchActivity
import dev.shoreninth.rine.budget.cycle.CycleSchedule
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import dev.shoreninth.rine.scheme.DetailTemplateCreateActivity
import kotlinx.coroutines.launch

/**
 * 明细长按菜单，对齐原版 `account/vm/b.java:532-568 u(activity, detail, z4, callback)`。
 *
 * 原版菜单按明细状态动态拼装，顺序固定：
 * 批量操作 → 复制 /（系统明细）修改日期与时间(+转为收支明细) → 拆分 → 退款 → 分期
 * → 取消关联 → 更多操作 → 删除（删除永远最后）；只有一项时直接执行，
 * 多项时在底部面板显示所选明细和可用操作。
 */
object DetailActions {

    /** 原版 `AppConfigEntity.a("not_show_relink_dialog", false)`：勾选「不再提示」后不再弹改记确认框。 */
    private const val PREF_RELINK = "detail_actions"
    private const val KEY_NOT_SHOW_RELINK = "not_show_relink_dialog"

    /** 系统明细的两种类型名（原版直接比较中文字符串，见 account/vm/b.java:536-544）。 */
    private const val ITEM_TYPE_BALANCE_CHANGE = "余额变更"
    private const val ITEM_TYPE_INSTALLMENT = "账单分期"

    /**
     * @param onBatch 长按入口才有「批量操作」（原版 z4=true）；传 null 表示不显示该项。
     * @param onChanged 明细被修改/删除后刷新列表。
     */
    fun show(
        activity: AppCompatActivity,
        detail: DetailEntity,
        onBatch: (() -> Unit)? = null,
        onChanged: () -> Unit
    ) {
        activity.lifecycleScope.launch {
            val db = AppDatabase.get(activity)
            // 原版 account/vm/b.java:540：account.type == 2（信用卡）才提供「分期」
            val accountType = db.accountDao().find(detail.accountId)?.type ?: 0
            // 原版 DetailLinkEntity.c()：组里至少 2 笔明细才算「已关联」
            val linkCount = if (detail.linkId > 0L) db.detailDao().countByLink(detail.linkId) else 0L
            val isExpenseOrIncome = detail.detailType == DetailEntity.TYPE_SPEEDING ||
                detail.detailType == DetailEntity.TYPE_INCOME
            val isSystem = detail.detailType == DetailEntity.TYPE_SYSTEM
            // 原版 DetailEntity.h()：明细币种等于账本本位币取 amount，否则取 currencyAmount。
            val bookCurrency = ExtraDb.bookCurrency(db, ExtraDb.bookId(activity, db))
            val ownAmount = detailAmount(detail, bookCurrency)
            val canEnterCycle = detail.from == DetailEntity.FROM_CYCLE &&
                detail.cycleId > 0L &&
                detail.installment == 0 &&
                db.cycleDao().find(detail.cycleId)?.let { !CycleSchedule.isInstallment(it) } == true

            val entries = mutableListOf<LedgerAction>()
            if (onBatch != null) {
                entries.add(LedgerAction(activity.getString(R.string.batch), R.drawable.ic_ui_grid, run = onBatch))
            }
            if (!isSystem) {
                entries.add(LedgerAction(activity.getString(R.string.action_copy), R.drawable.ic_action_copy) {
                    DetailCreateActivity.startCopy(activity, detail.id)
                })
            } else if (detail.itemTypeName == ITEM_TYPE_BALANCE_CHANGE ||
                detail.itemTypeName == ITEM_TYPE_INSTALLMENT
            ) {
                entries.add(LedgerAction(activity.getString(R.string.action_change_date), R.drawable.ic_ui_calendar) {
                    changeDateTime(activity, detail, onChanged)
                })
                if (detail.itemTypeName == ITEM_TYPE_BALANCE_CHANGE) {
                    entries.add(LedgerAction(activity.getString(R.string.action_change_type), R.drawable.ic_ui_edit) {
                        DetailCreateActivity.startEdit(activity, detail.id)
                    })
                }
            }
            if (isExpenseOrIncome) {
                entries.add(LedgerAction(activity.getString(R.string.detail_split), R.drawable.ic_split) {
                    ExtraEntries.split(activity, detail.id)
                })
            }
            // 原版条件：x() && !isPre && h() > Utils.DOUBLE_EPSILON（h() 是原币金额）
            if (isExpenseOrIncome && !detail.isPre && ownAmount > 1e-10) {
                entries.add(LedgerAction(activity.getString(R.string.detail_refund), R.drawable.ic_ui_swap) {
                    ExtraEntries.refund(activity, detail)
                })
            }
            if (detail.detailType == DetailEntity.TYPE_SPEEDING && !detail.isPre && accountType == 2) {
                entries.add(LedgerAction(activity.getString(R.string.cycle_menu_installment), R.drawable.ic_ui_credit) {
                    ExtraEntries.installment(activity, detail)
                })
            }
            if (detail.linkId > 0L && linkCount >= 2L) {
                entries.add(LedgerAction(activity.getString(R.string.detail_cancel_link), R.drawable.ic_link_off) {
                    confirmUnlink(activity, detail, onChanged)
                })
            }
            // 原版：detailType != 4 && bx != 2 才有「更多操作」
            if (!isSystem && detail.bx != DetailEntity.BX_FINISH) {
                entries.add(LedgerAction(activity.getString(R.string.detail_option_more), R.drawable.ic_ui_more) {
                    showMoreMenu(activity, detail, ownAmount, canEnterCycle, onChanged)
                })
            }
            entries.add(LedgerAction(activity.getString(R.string.action_delete), R.drawable.ic_ui_trash, destructive = true) {
                confirmDelete(activity, detail, onChanged)
            })

            if (entries.size == 1) {
                entries[0].run()
            } else {
                showActions(activity, detail, entries)
            }
        }
    }

    private fun showActions(activity: AppCompatActivity, detail: DetailEntity, entries: List<LedgerAction>) {
        val settings = Settings.get(activity)
        activity.showLedgerActions(
            title = DetailFormat.itemTitle(detail, activity),
            subtitle = DetailFormat.dayText(detail.time) + "  " + DetailFormat.clockText(detail.time),
            amount = DetailFormat.amount(DetailGrouping.sumAmount(detail), detail.detailType,
                settings.itemShowMicrometer, settings.hideAmount),
            amountColor = Color(DetailFormat.amountColor(activity, detail.detailType, detail.bx, detail.isNotInclude)),
            actions = entries
        )
    }

    /**
     * 「更多操作」子菜单，对齐原版 `account/vm/b.java:369-387` + `account/p.java:131-180 case 5`。
     *
     * 选中「删除并改记为…」后走原版改记流程（`account/vm/b.java:570-582 v()` 确认框 +
     * `detail/widget/q.java` 软删 + 提示）：退款分支先带 RefundParams 打开退款原单搜索
     * （`RefundSearchActivity` 按原明细类型搜相反类型的原账单，账本限定原明细账本），
     * 预收预付 / 报销分支启动对应记账页，随后软删原明细并提示 delete_success；
     * 模板、周期任务分支只打开目标页，不软删。
     */
    private fun showMoreMenu(
        activity: AppCompatActivity,
        detail: DetailEntity,
        ownAmount: Double,
        canEnterCycle: Boolean,
        onChanged: () -> Unit
    ) {
        val entries = mutableListOf<LedgerAction>()
        when (detail.detailType) {
            DetailEntity.TYPE_SPEEDING -> if (!detail.isPre) {
                entries.add(LedgerAction(activity.getString(R.string.detail_option_create_refund_speeding), R.drawable.ic_ui_swap) {
                    confirmRelink(activity, activity.getString(R.string.detail_relink_refund)) {
                        // 原版 detail/widget/q.java case 4：软删当前明细后，去搜索原收入账单
                        // （RefundSearchActivity INIT_DETAIL_TYPE=1）并按其生成退款。
                        relinkRefund(activity, detail, ownAmount, DetailEntity.TYPE_INCOME, onChanged)
                    }
                })
                entries.add(LedgerAction(activity.getString(R.string.detail_option_create_pre_speeding), R.drawable.ic_ui_loan) {
                    confirmRelink(
                        activity,
                        activity.getString(R.string.detail_relink_pre, "应付结算", "应付款")
                    ) {
                        // 原版 detail/widget/q.java case 5：带 BxParams 打开 PreActivity（单「应付款」Tab），
                        // 金额/账户/日期/账本取自源明细，确认页按参数预填。
                        PreActivity.startRelink(activity, detail, ownAmount)
                        softDeleteAfterRelink(activity, detail, onChanged)
                    }
                })
            }
            DetailEntity.TYPE_INCOME -> if (!detail.isPre) {
                entries.add(LedgerAction(activity.getString(R.string.detail_option_create_refund_income), R.drawable.ic_ui_swap) {
                    confirmRelink(activity, activity.getString(R.string.detail_relink_refund)) {
                        // 原版 detail/widget/q.java default（case 6）：搜索原支出账单并按其生成退款。
                        relinkRefund(activity, detail, ownAmount, DetailEntity.TYPE_SPEEDING, onChanged)
                    }
                })
                entries.add(LedgerAction(activity.getString(R.string.detail_option_create_bx), R.drawable.ic_ui_receipt) {
                    confirmRelink(activity, activity.getString(R.string.detail_relink_bx)) {
                        // 原版 detail/widget/q.java case 0：带 BxParams 打开 BxActivity（账本取明细账本），
                        // 选中待报销明细后确认页用参数的日期/账户/初始金额。
                        BxActivity.startRelink(activity, detail, ownAmount)
                        softDeleteAfterRelink(activity, detail, onChanged)
                    }
                })
                entries.add(LedgerAction(activity.getString(R.string.detail_option_create_pre_income), R.drawable.ic_ui_loan) {
                    confirmRelink(
                        activity,
                        activity.getString(R.string.detail_relink_pre, "应收结算", "应收款")
                    ) {
                        // 原版 detail/widget/q.java case 1：带 BxParams 打开 PreActivity（单「应收款」Tab），
                        // 确认页按参数的金额/账户/日期预填。
                        PreActivity.startRelink(activity, detail, ownAmount)
                        softDeleteAfterRelink(activity, detail, onChanged)
                    }
                })
            }
        }
        entries.add(LedgerAction(activity.getString(R.string.detail_option_create_template), R.drawable.ic_ui_template) {
            DetailTemplateCreateActivity.startFromDetail(activity, detail.id)
        })
        entries.add(LedgerAction(activity.getString(R.string.detail_option_create_cycle), R.drawable.ic_ui_cycle) {
            // 原版 CycleEditActivity.create(context, detailEntity)：以该明细预填周期模板
            CycleEditActivity.startCreateFromDetail(activity, detail.id)
        })
        // 原版：周期任务生成的明细可以跳到「编辑周期任务」；
        // 条件含任务存在且 !CycleEntity.f()（cycleType 非消费/账单分期）。
        if (canEnterCycle) {
            entries.add(LedgerAction(activity.getString(R.string.detail_option_enter_cycle), R.drawable.ic_ui_edit) {
                CycleEditActivity.start(activity, detail.cycleId)
            })
        }
        showActions(activity, detail, entries)
    }

    /**
     * 「删除并改记为退款/收入退款」，对齐原版 `account/vm/b.java` case 5 + `detail/widget/q.java`
     * case 4/default：确认后先打开退款原单搜索（按明细类型搜相反类型的原账单），
     * 再软删当前明细并提示 delete_success。
     */
    private fun relinkRefund(
        activity: AppCompatActivity,
        detail: DetailEntity,
        ownAmount: Double,
        searchDetailType: Int,
        onChanged: () -> Unit
    ) {
        val params = RefundParams(
            time = detail.time,
            amount = ownAmount,
            remark = detail.remark,
            accountId = detail.accountId,
            bookId = detail.bookId
        )
        RefundSearchActivity.start(activity, params, searchDetailType)
        softDeleteAfterRelink(activity, detail, onChanged)
    }

    /** 原版 DetailEntity.h()：原币金额（明细币种等于账本本位币取 amount，否则 currencyAmount）。 */
    private fun detailAmount(detail: DetailEntity, bookCurrency: Int): Double =
        if (detail.currency == bookCurrency) detail.amount else detail.currencyAmount

    /**
     * 「删除并改记」启动目标页后的软删，对齐原版 `detail/widget/q.java` case 0/1/4/5/default：
     * 先 startActivity，再 `c3.m.g(detail, true)`（`c3/m.java:149-179` 置 `isDelete = true`）
     * 并 `Toaster.show(delete_success)`；模板、周期任务分支不软删。
     */
    private fun softDeleteAfterRelink(
        activity: AppCompatActivity,
        detail: DetailEntity,
        onChanged: () -> Unit
    ) {
        activity.lifecycleScope.launch {
            val repository = LedgerRepository(AppDatabase.get(activity))
            repository.delete(detail.id)
            if (detail.accountId > 0L) repository.recomputeAccountBalance(detail.accountId)
            if (detail.account2Id > 0L) repository.recomputeAccountBalance(detail.account2Id)
            Toast.makeText(activity, R.string.delete_success, Toast.LENGTH_SHORT).show()
            onChanged()
        }
    }

    /**
     * 改记确认框，对齐原版 `account/vm/b.java:570-582 v()`：
     * 标题「删除并改记」+ 说明 + 确定/取消/不再提示。
     */
    private fun confirmRelink(activity: AppCompatActivity, message: String, action: () -> Unit) {
        val sp = activity.getSharedPreferences(PREF_RELINK, Context.MODE_PRIVATE)
        if (sp.getBoolean(KEY_NOT_SHOW_RELINK, false)) {
            action()
            return
        }
        activity.showLedgerMessage(activity.getText(R.string.detail_relink), message,
            other = activity.getText(R.string.not_tip), onOther = {
                sp.edit().putBoolean(KEY_NOT_SHOW_RELINK, true).apply()
                action()
            }) { action() }
    }

    /**
     * 系统明细的「修改日期与时间」，对齐原版 `k0/a.java:97-104 G(context, date, false, cb)`：
     * 先选日期再选时间（mode 2），直接改明细自身时间，不进入记账页。
     */
    private fun changeDateTime(activity: AppCompatActivity, detail: DetailEntity, onChanged: () -> Unit) {
        activity.pickLedgerDate(detail.time, DatePart.BOTH) { picked ->
            detail.time = picked
            detail.lastUpdateTime = System.currentTimeMillis()
            activity.lifecycleScope.launch {
                AppDatabase.get(activity).detailDao().update(detail)
                onChanged()
            }
        }
    }

    /** 「取消关联」确认，对齐原版 `widget/dialog/d.java:125-133 g()`。 */
    private fun confirmUnlink(activity: AppCompatActivity, detail: DetailEntity, onChanged: () -> Unit) {
        activity.showLedgerMessage(activity.getText(R.string.detail_cancel_link),
            activity.getText(R.string.detail_cancel_link_tip)) { unlink(activity, detail, onChanged) }
    }

    /**
     * 取消关联，对齐原版 `detail/v1.java case 9`：把该明细的 link 置空并落库；
     * 组里已经没有有效明细时，顺手把 `DetailLinkEntity` 记录删掉，避免残留空组。
     */
    private fun unlink(activity: AppCompatActivity, detail: DetailEntity, onChanged: () -> Unit) {
        activity.lifecycleScope.launch {
            val db = AppDatabase.get(activity)
            val linkId = detail.linkId
            detail.linkId = 0L
            detail.lastUpdateTime = System.currentTimeMillis()
            db.detailDao().update(detail)
            if (linkId > 0L && db.detailDao().countByLink(linkId) == 0L) {
                db.detailLinkDao().deleteById(linkId)
            }
            Toast.makeText(activity, R.string.detail_link_off_success, Toast.LENGTH_SHORT).show()
            onChanged()
        }
    }

    /**
     * 删除确认，对齐原版 `account/vm/b.java:344-349 m() action_delete`：
     * 标题「删除」，消息 = `getString(home_delete_msg(_pre), detail.toString())`，
     * 而 `DetailEntity.toString()` 是「【分类】金额」（entity/DetailEntity.java:494-499）。
     */
    fun confirmDelete(activity: AppCompatActivity, detail: DetailEntity, onChanged: () -> Unit) {
        activity.lifecycleScope.launch {
            val db = AppDatabase.get(activity)
            val label = deleteLabel(activity, db, detail)
            val messageRes = if (detail.isPre) R.string.home_delete_msg_pre else R.string.home_delete_msg
            activity.showLedgerMessage(activity.getText(R.string.action_delete),
                activity.getString(messageRes, label)) { delete(activity, detail, onChanged) }
        }
    }

    /**
     * 原版 DetailEntity.toString() + utils.b.b(currencyAmount, currency)：
     * 有 itemTypeName 时加「【分类】」前缀（为 null 时不加、也不回退一级分类），
     * 金额为两位小数原币金额，非本位币追加「 币种code」。
     */
    private suspend fun deleteLabel(activity: AppCompatActivity, db: AppDatabase, detail: DetailEntity): String {
        val bookCurrency = ExtraDb.bookCurrency(db, ExtraDb.bookId(activity, db))
        val value = ExtraDetail.currencyAmount(detail)
        var text = AmountUtils.plain(value)
        if (detail.currency != bookCurrency) {
            val code = if (detail.currency == 0) {
                "CNY"
            } else {
                db.currencyDao().find(detail.currency.toLong())?.code?.takeIf { it.isNotEmpty() } ?: "CNY"
            }
            text += " " + code
        }
        val name = detail.itemTypeName
        return if (name == null) text else "【" + name + "】" + text
    }

    /** 逻辑删除并重算账户余额（原版 c3.m.g(entity, true)）。 */
    fun delete(activity: AppCompatActivity, detail: DetailEntity, onChanged: () -> Unit) {
        activity.lifecycleScope.launch {
            val repository = LedgerRepository(AppDatabase.get(activity))
            repository.delete(detail.id)
            if (detail.accountId > 0L) repository.recomputeAccountBalance(detail.accountId)
            if (detail.account2Id > 0L) repository.recomputeAccountBalance(detail.account2Id)
            onChanged()
        }
    }
}
