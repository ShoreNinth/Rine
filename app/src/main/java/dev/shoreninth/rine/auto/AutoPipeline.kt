package dev.shoreninth.rine.auto

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.room.withTransaction
import com.google.gson.Gson
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.auto.parser.AutoDraftModel
import dev.shoreninth.rine.auto.parser.PageText
import dev.shoreninth.rine.auto.parser.ParserModel
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AutoDraftEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 自动记账落库管线：解析结果 → 确认面板（原版 AutoWidget）/ 直接入账 / 草稿箱。
 *
 * 原版是「无障碍服务识别 → 悬浮面板（AutoWidget）让用户确认 → 保存」，
 * 这里的默认链路与之对齐：
 * - 确认面板（settings.confirmPanel，默认开）：AutoMapper 先组装好明细预填面板，
 *   有悬浮窗权限走 WindowManager 悬浮面板，没有则用透明 Activity / 通知兜底，
 *   用户点「保存」才落库，点「忽略」不产生明细；
 * - 直接入账（关掉确认面板才走）：LedgerRepository.save + recomputeAccountBalance；
 * - 待确认草稿（directSave=false）：整包解析结果写入 auto_draft，用户在草稿箱里确认。
 *
 * 去重：对齐原版 c3.q.Q——只看最新一条来源=自动记账的未删明细，金额相等且时间差 ≤ 60 秒即视为
 * 同一笔账单；此时 showRepeat 开就弹「该账单已添加」面板，关就只提示不入账（不再静默丢弃）。
 */
object AutoPipeline {

    private const val TAG = "XxAuto"
    /** 原版 c3.q.Q 的重复时间窗：60 秒。 */
    private const val DUPLICATE_TIME_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val submissionLock = Mutex()
    private val gson = Gson()
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 页面、通知、短信共用一次提交顺序，查重与直接写入之间不允许插入另一来源。 */
    suspend fun <T> serializeSubmission(block: suspend () -> T): T =
        submissionLock.withLock { block() }

    /**
     * 提交一次识别结果（无障碍 / 通知 / 草稿确认后都可复用）。
     *
     * @param packageName 来源包名，用于草稿箱展示与渠道名
     */
    fun submit(context: Context, model: ParserModel, packageName: String) {
        val app = context.applicationContext
        if (model.entity.amount <= 0.0) return
        scope.launch {
            try {
                // 同一笔支付可能同时由页面与通知触发，查重和写入按顺序执行。
                submissionLock.withLock { handle(app, model, packageName) }
            } catch (e: Exception) {
                Log.w(TAG, "自动记账处理失败", e)
            }
        }
    }

    private suspend fun handle(context: Context, model: ParserModel, packageName: String) {
        val settings = AutoSettings.get(context)
        if (!settings.enabled) return
        val db = AppDatabase.get(context)

        val duplicateId = detectDuplicateId(db, model)
        if (duplicateId > 0L) {
            // 原版 AutoService.n：命中重复账单时
            // - showRepeat（auto_show_repeat）开 → 弹面板「该账单已添加」模式（AutoWidget.initViewOnEdit），
            //   用户可「打开明细 / 继续识别 / 删除重记」；
            // - 关 → 只 toast 提示，不入账。
            if (settings.showRepeat) {
                AutoConfirmHost.show(context, model, packageName, duplicateId)
            } else {
                toast(context, context.getString(R.string.auto_tip_already_add))
            }
            return
        }

        if (settings.confirmPanel) {
            // 原版 AutoService.n → AutoWidget.show：识别成功先让用户确认，绝不静默落库
            AutoConfirmHost.show(context, model, packageName)
            return
        }

        if (!settings.directSave) {
            saveDraft(context, model, packageName)
            return
        }

        val mapper = AutoMapper(context, db, settings)
        val entity = mapper.buildEntity(model)
        if (!mapper.isReadyToSave(entity, model)) {
            // 没有类别或账户时不能直接入账，转草稿等用户补
            saveDraft(context, model, packageName)
            return
        }
        val id = saveDetail(context, entity)
        if (id > 0L) {
            mapper.saveMappings(model, entity.copy(id = id))
            toast(context, buildSavedText(context, entity))
        }
    }

    /** 直接保存一笔明细并重算账户余额，返回明细 id（失败返回 0）。 */
    suspend fun saveDetail(context: Context, entity: DetailEntity): Long {
        val db = AppDatabase.get(context)
        val repository = LedgerRepository(db)
        val id = repository.save(entity)
        repository.recomputeAccountBalance(entity.accountId)
        if (entity.account2Id > 0L) repository.recomputeAccountBalance(entity.account2Id)
        db.accountDao().find(entity.accountId)?.let {
            db.accountDao().update(it.copy(recentUseData = System.currentTimeMillis()))
        }
        return id
    }

    /**
     * 确认面板点「保存」后落库（等价原版 AutoWidget.save → a4.d 保存任务）。
     *
     * 复用 [saveDetail]（LedgerRepository.save + 余额重算 + 最近使用），
     * 再把用户改过的类别/账户等映射回写，最后 toast 与原版一致的「已自动记账」。
     *
     * @return 明细 id，失败返回 0
     */
    suspend fun saveConfirmed(context: Context, model: ParserModel, entity: DetailEntity): Long {
        val db = AppDatabase.get(context)
        val id = saveDetail(context, entity)
        if (id <= 0L) return 0L
        try {
            AutoMapper(context, db, AutoSettings.get(context)).saveMappings(model, entity.copy(id = id))
        } catch (e: Exception) {
            Log.w(TAG, "确认保存后回写映射失败", e)
        }
        toast(context, buildSavedText(context, entity))
        return id
    }

    /**
     * 确认面板保存「组合账户」：明细已由 ComboSplitter 按账户拆行落库，
     * 这里只回写识别映射并给出与单账户路径一致的保存提示。
     */
    suspend fun saveComboConfirmed(context: Context, model: ParserModel, entity: DetailEntity) {
        val db = AppDatabase.get(context)
        try {
            AutoMapper(context, db, AutoSettings.get(context)).saveMappings(model, entity)
        } catch (e: Exception) {
            Log.w(TAG, "组合明细保存后回写映射失败", e)
        }
        toast(context, buildSavedText(context, entity))
    }

    /** 识别结果 → JSON（确认面板传给悬浮窗 / 兜底页）。 */
    fun encodeModel(model: ParserModel): String = try {
        gson.toJson(model)
    } catch (e: Exception) {
        Log.w(TAG, "识别结果序列化失败", e)
        ""
    }

    /** JSON → 识别结果（异常/空数据返回 null，调用方走兜底）。 */
    fun decodeModel(json: String?): ParserModel? {
        if (json.isNullOrEmpty()) return null
        return try {
            val model = gson.fromJson(json, ParserModel::class.java)
            if (model == null || model.entity.amount <= 0.0) null else model
        } catch (e: Exception) {
            Log.w(TAG, "识别结果解析失败", e)
            null
        }
    }

    /** 存入草稿箱（原版 AutoDraftViewModel.saveDraft）。 */
    suspend fun saveDraft(
        context: Context,
        model: ParserModel,
        packageName: String,
        selection: DetailEntity? = null,
        notify: Boolean = true
    ) {
        val db = AppDatabase.get(context)
        val parsed = model.entity
        val draftModel = AutoDraftModel(
            amount = PageText.round2(Math.abs(parsed.amount)),
            detailType = parsed.detailType,
            time = if (parsed.time > 0L) parsed.time else System.currentTimeMillis(),
            remark = parsed.remark,
            preferentialAmount = parsed.preferentialAmount,
            data = model,
            selection = selection
        )
        val draft = AutoDraftEntity(
            read = false,
            time = draftModel.time,
            model = gson.toJson(draftModel),
            packageName = packageName
        )
        db.autoDao().insertDraft(draft)
        if (notify) toast(context, context.getString(R.string.auto_draft_save_success))
    }

    /**
     * 确认草稿时优先还原面板选择。读取、入账、删除放在同一事务，防止重复点击入账两次。
     *
     * @return true 表示入账成功（草稿已删除）；false 表示缺少类别/账户等，草稿保留
     */
    suspend fun confirmDraft(context: Context, draft: AutoDraftEntity): Boolean {
        val db = AppDatabase.get(context)
        val mapper = AutoMapper(context, db, AutoSettings.get(context))
        return db.withTransaction {
            val current = db.autoDao().draft(draft.id) ?: return@withTransaction false
            val saved = decodeDraft(current) ?: return@withTransaction false
            val model = saved.data ?: return@withTransaction false
            val selection = saved.selection
            val entity = if (selection == null) mapper.buildEntity(model)
                else mapper.restoreSelection(selection, model) ?: return@withTransaction false
            if (!mapper.isReadyToSave(entity, model)) return@withTransaction false
            val id = saveDetail(context, entity)
            if (id <= 0L) return@withTransaction false
            mapper.saveMappings(model, entity.copy(id = id))
            db.autoDao().deleteDraft(current.id)
            true
        }
    }

    /** 解析草稿 JSON（坏数据返回 null，不影响列表）。 */
    fun decodeDraft(draft: AutoDraftEntity): AutoDraftModel? {
        val json = draft.model ?: return null
        return try {
            val model = gson.fromJson(json, AutoDraftModel::class.java) ?: return null
            val parser = model.data ?: return null
            if (parser.entity.amount <= 0.0) parser.entity.amount = model.amount
            if (parser.entity.time <= 0L) {
                parser.entity.time = if (model.time > 0L) model.time else draft.time
            }
            if (parser.entity.remark.isNullOrEmpty()) parser.entity.remark = model.remark
            if (parser.entity.preferentialAmount <= 0.0) {
                parser.entity.preferentialAmount = model.preferentialAmount
            }
            model
        } catch (e: Exception) {
            Log.w(TAG, "草稿数据解析失败", e)
            null
        }
    }

    /** 同一笔账从多个来源到达时相容；两个来源都给出了不同商户时不能合并。 */
    fun isSameTransaction(first: ParserModel, second: ParserModel): Boolean {
        val left = first.entity
        val right = second.entity
        if (left.detailType != right.detailType || parseMoneyCents(left.amount) != parseMoneyCents(right.amount)) return false
        if (kotlin.math.abs(left.time - right.time) > DUPLICATE_TIME_MS) return false
        val firstShop = first.shop.normalizedParty()
        val secondShop = second.shop.normalizedParty()
        return firstShop.isEmpty() || secondShop.isEmpty() || firstShop == secondShop
    }

    /** 确认面板占用时，后续另一笔账单进入草稿队列，不能再直接丢弃。 */
    fun archiveWhilePanelOpen(context: Context, model: ParserModel, packageName: String) {
        val app = context.applicationContext
        scope.launch {
            try {
                serializeSubmission {
                    val db = AppDatabase.get(app)
                    if (detectDuplicateId(db, model) > 0L) return@serializeSubmission
                    val alreadyQueued = db.autoDao().drafts().any { draft ->
                        val saved = decodeDraft(draft)?.data ?: return@any false
                        isSameTransaction(saved, model)
                    }
                    if (!alreadyQueued) saveDraft(app, model, packageName, notify = false)
                }
            } catch (e: Exception) {
                Log.w(TAG, "待确认账单存入草稿失败", e)
            }
        }
    }

    /** 供短信链路（[dev.shoreninth.rine.sms.SmsAuto] 与 [dev.shoreninth.rine.sms.SmsActivity]）复用的重复账单判定。 */
    suspend fun findDuplicateId(context: Context, model: ParserModel): Long =
        detectDuplicateId(AppDatabase.get(context), model)

    /**
     * 重复账单判定（逐行对齐原版 c3.q.Q(DetailEntity, ParserModel)）：
     * 在交易时间的 60 秒窗口内查候选，方向、金额、商户和已知账户都要相容。
     * 不同商户同价、或先后两笔同价交易不能因为只比较最新一条而被合并。
     */
    private suspend fun detectDuplicateId(db: AppDatabase, model: ParserModel): Long {
        val parsed = model.entity
        if (parsed.amount <= 0.0) return 0L
        val time = if (parsed.time > 0L) parsed.time else System.currentTimeMillis()
        val candidates = db.autoDao().autoDetailsInWindow(
            time - DUPLICATE_TIME_MS, time + DUPLICATE_TIME_MS
        )
        for (existing in candidates) {
            if (existing.detailType != parsed.detailType) continue
            if (!sameNamedParty(existing, model)) continue
            if (existing.accountId > 0L && !sameAccount(db, existing.accountId, model.account)) continue
            if (existing.account2Id > 0L && !sameAccount(db, existing.account2Id, model.account2)) continue
            if (existing.linkId > 0L) {
                val linked = db.detailDao().listByLink(existing.linkId)
                val principals = linked.filter {
                    it.from == DetailEntity.FROM_AUTO && it.detailType == parsed.detailType &&
                        it.currencyRate >= 0f
                }
                if (principals.size > 1) {
                    val total = principals.sumOf { it.amount }
                    if (parseMoneyCents(total) == parseMoneyCents(parsed.amount)) return existing.id
                }
                continue
            }
            if (sameAmount(existing.amount, model)) return existing.id
        }
        return 0L
    }

    private fun sameNamedParty(existing: DetailEntity, model: ParserModel): Boolean {
        val saved = (existing.shopName ?: existing.remark).normalizedParty()
        val incoming = model.shop.normalizedParty()
        return saved.isEmpty() || incoming.isEmpty() || saved == incoming
    }

    private fun String?.normalizedParty(): String = this.orEmpty().trim()
        .replace(" ", "").replace("（", "(").replace("）", ")")

    private suspend fun sameAccount(db: AppDatabase, accountId: Long, text: String?): Boolean {
        if (text.isNullOrBlank()) return true
        val account = db.accountDao().find(accountId) ?: return false
        val key = text.normalizedParty()
        val name = account.name.normalizedParty()
        return key == name || key.contains(name) || account.cardNum?.trim()?.let { key.contains(it.takeLast(4)) } == true
    }

    private fun sameAmount(saved: Double, model: ParserModel): Boolean {
        val incoming = parseMoneyCents(model.entity.amount)
        val existing = parseMoneyCents(saved)
        if (incoming == existing) return true
        val fee = parseMoneyCents(model.handlingFee)
        if (model.entity.detailType != DetailEntity.TYPE_TRANSFER || fee == 0L) return false
        return incoming + fee == existing || incoming - fee == existing
    }

    private fun parseMoneyCents(value: Double): Long = Math.round(value * 100.0)

    private fun buildSavedText(context: Context, entity: DetailEntity): String {
        val shop = entity.shopName ?: entity.remark ?: context.getString(R.string.auto_detail_list_title)
        val amount = PageText.round2(entity.amount)
        return "已自动记账：" + shop + "  " + amount
    }

    /** 主线程 toast（服务里调用也不会崩）。 */
    fun toast(context: Context, message: CharSequence?) {
        if (message.isNullOrEmpty()) return
        mainHandler.post {
            try {
                Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.w(TAG, "toast 失败", e)
            }
        }
    }
}
