package dev.shoreninth.rine.sms

import android.content.Context
import android.util.Log
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.AutoConfirmHost
import dev.shoreninth.rine.auto.AutoMapper
import dev.shoreninth.rine.auto.AutoPipeline
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.auto.parser.ParserModel
import dev.shoreninth.rine.data.AppDatabase

/**
 * 短信 → 账目（原版 setting/auto/SmsActivity.j0 + AutoWidget 面板的落库部分）。
 *
 * 与原版一致：解析成功后弹「自动记账」确认面板（[AutoConfirmHost]，悬浮窗 / 透明页 / 通知三形态），
 * 用户点保存才落库；关掉确认面板（[AutoSettings.confirmPanel]）时沿用自动记账模块的两种策略：
 * - 直接入账：AutoMapper 组装明细 → AutoPipeline.saveDetail；
 * - 待确认：整包解析结果写进草稿箱（AutoPipeline.saveDraft），用户在草稿箱确认。
 *
 * 与 AutoPipeline.submit 的区别：这里不检查「无障碍服务」总开关，只看短信开关
 * （用户可能只开短信识别、不开无障碍），并且与 AutoPipeline 共用同一套映射与落库代码。
 */
object SmsAuto {

    /** 入账失败（缺类别/账户、金额非法等） */
    const val RESULT_FAILED = 0

    /** 已直接入账 */
    const val RESULT_SAVED = 1

    /** 已存入草稿箱 */
    const val RESULT_DRAFT = 2

    /** 短时间内的重复短信，忽略 */
    const val RESULT_DUPLICATE = 3

    /** 已弹确认面板（原版 setting/auto/j0.java → AutoWidget），等用户点保存 */
    const val RESULT_PANEL = 4

    /** 草稿箱里记录来源用的包名（原版 SmsEntity 没有来源字段，这里给个可读值） */
    const val SOURCE = "短信"

    private const val TAG = "XxSms"

    /**
     * 手动点开某条短信时直接弹确认面板（原版 SmsActivity.parse → j0 → AutoWidget）。
     *
     * 面板关闭（保存/忽略）前不会重复弹，与自动记账走同一套 [AutoConfirmHost]。
     */
    fun showPanel(context: Context, model: ParserModel, existingDetailId: Long = 0L) {
        if (model.entity.amount <= 0.0) return
        AutoConfirmHost.show(context.applicationContext, model, SOURCE, existingDetailId)
    }

    /**
     * 提交一条解析结果。
     *
     * @return [RESULT_SAVED] / [RESULT_DRAFT] / [RESULT_PANEL] / [RESULT_FAILED] / [RESULT_DUPLICATE]
     */
    suspend fun submit(context: Context, model: ParserModel): Int {
        val app = context.applicationContext
        if (model.entity.amount <= 0.0) return RESULT_FAILED
        return AutoPipeline.serializeSubmission {
            try {
                val duplicateId = AutoPipeline.findDuplicateId(app, model)
                handle(app, model, duplicateId)
            } catch (e: Exception) {
                Log.w(TAG, "短信入账失败", e)
                RESULT_FAILED
            }
        }
    }

    /** 从解析结果找到刚写入的短信记录并发通知（找不到就安静跳过）。 */
    private suspend fun notifyRecord(context: Context, model: ParserModel) {
        val now = System.currentTimeMillis()
        val records = SmsStore.list(context)
        val record = records.firstOrNull {
            it.amount == model.entity.amount && kotlin.math.abs(now - it.time) < 60_000L
        } ?: records.firstOrNull()
        if (record != null) SmsNotifier.notify(context, record)
    }
    private suspend fun handle(context: Context, model: ParserModel, duplicateId: Long): Int {
        val settings = AutoSettings.get(context)
        if (duplicateId > 0L) {
            // 原版 setting/auto/j0.java：命中重复账单时
            // showRepeat（auto_show_repeat）开 → 弹「该账单已添加」面板；关 → 只提示，不入账。
            if (!settings.showRepeat) {
                AutoPipeline.toast(context, context.getString(R.string.auto_tip_already_add))
                return RESULT_DUPLICATE
            }
            AutoConfirmHost.show(context, model, SOURCE, duplicateId)
            return RESULT_PANEL
        }
        if (settings.confirmPanel) {
            // 原版 setting/auto/j0.java：解析成功 → 弹 AutoWidget 面板，保存才落库
            AutoConfirmHost.show(context, model, SOURCE)
            return RESULT_PANEL
        }
        if (!settings.directSave) {
            AutoPipeline.saveDraft(context, model, SOURCE)
            // 草稿路径没有面板也没有 toast（面板关掉时用户看不到任何提示），
            // 补一条通知兜底：原版 SmsDialogReceiver 的通知入口，点通知进短信列表/打开该条。
            runCatching { notifyRecord(context, model) }
            return RESULT_DRAFT
        }
        val db = AppDatabase.get(context)
        val mapper = AutoMapper(context, db, settings)
        val entity = mapper.buildEntity(model)
        if (!mapper.isReadyToSave(entity, model)) {
            // 没有类别或账户时不能直接入账，转草稿等用户补（与 AutoPipeline 一致）
            AutoPipeline.saveDraft(context, model, SOURCE)
            return RESULT_DRAFT
        }
        val id = AutoPipeline.saveDetail(context, entity)
        if (id <= 0L) return RESULT_FAILED
        mapper.saveMappings(model, entity.copy(id = id))
        return RESULT_SAVED
    }

}
