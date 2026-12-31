package dev.shoreninth.rine.sms

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dev.shoreninth.rine.auto.parser.ParserModel
import dev.shoreninth.rine.auto.parser.SmsParser
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.ConfigEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 一条已接收的短信（原版 entity/SmsEntity，额外带一份解析快照，供列表直接展示解析结果）。
 */
data class SmsRecord(
    var id: Long = 0,
    /** 短信正文（已去掉换行） */
    var content: String = "",
    /** 短信时间（毫秒时间戳） */
    var time: Long = 0,
    /** 是否已读/已处理（原版 SmsEntity.read） */
    var read: Boolean = false,
    /** 解析出的金额（0 表示没识别出来） */
    var amount: Double = 0.0,
    /** 0 支出 / 1 收入 / 2 转账（与 DetailEntity.detailType 对齐） */
    var detailType: Int = 0,
    /** 解析出的渠道（银行名 / 渠道名） */
    var channel: String? = null,
    /** 发送方号码（原版 SmsEntity 没存，用于「号码过滤」与列表展示） */
    var address: String? = null,
    /** 解析状态，见 [SmsStore.PARSE_NONE] / [SmsStore.PARSE_OK] / [SmsStore.PARSE_FAIL] */
    var parseState: Int = SmsStore.PARSE_NONE
)

/**
 * 短信记录存储（原版 ObjectBox 的 SmsEntity 表 + SmsViewModel 的读写）。
 *
 * 新工程不新增表：记录整体序列化成 JSON 存进 app_config（key = sms_list），
 * 单机短信量有限（最多保留 [MAX_COUNT] 条），读写串行化，避免广播与页面同时改同一条记录。
 *
 * 记录以 JSON 存于 app_config，读写逻辑封装在本对象内，对外接口不变。
 */
object SmsStore {

    /** 未解析（理论上不会出现：add 时就会解析一次） */
    const val PARSE_NONE = 0

    /** 解析成功 */
    const val PARSE_OK = 1

    /** 解析失败（不支持的银行 / 非账单短信） */
    const val PARSE_FAIL = 2

    /** 最多保留的短信条数（超出的丢弃最旧的） */
    private const val MAX_COUNT = 300

    private const val KEY_SMS_LIST = "sms_list"

    private val gson = Gson()

    private val mutex = Mutex()

    private val listType = object : TypeToken<List<SmsRecord>>() {}.type

    // ---- 记录读写 ----

    /** 全部记录，最新在前。 */
    suspend fun list(context: Context): List<SmsRecord> = mutex.withLock { read(context) }

    suspend fun unreadCount(context: Context): Int = list(context).count { !it.read }

    /**
     * 追加一条短信并解析一次（原版 SmsBroadcastReceiver.a + SmsActivity.f0.f）。
     *
     * @param applyFilter 是否套用「短信过滤」名单（广播需要，页面里手动添加不需要）
     * @param address     发送方号码（可为空）
     * @return 正文为空 / 命中过滤时返回 null
     */
    suspend fun add(
        context: Context,
        content: String,
        time: Long,
        applyFilter: Boolean = true,
        address: String? = null
    ): SmsRecord? {
        val body = content.replace("\r", "").replace("\n", "").trim()
        if (body.isEmpty()) return null
        if (applyFilter && isFiltered(context, body, address)) return null
        val record = SmsRecord(
            content = body,
            time = if (time > 0L) time else System.currentTimeMillis(),
            address = address?.trim()?.ifEmpty { null }
        )
        fillParseState(record)
        if (applyFilter && record.parseState != PARSE_OK) return null
        mutex.withLock {
            val rows = read(context).toMutableList()
            record.id = (rows.maxOfOrNull { it.id } ?: 0L) + 1L
            rows.add(0, record)
            write(context, rows.take(MAX_COUNT))
        }
        return record
    }

    suspend fun markRead(context: Context, id: Long) {
        mutex.withLock {
            val rows = read(context).toMutableList()
            val index = rows.indexOfFirst { it.id == id }
            if (index < 0) return@withLock
            val item = rows[index]
            if (item.read) return@withLock
            rows[index] = item.copy(read = true)
            write(context, rows)
        }
    }

    suspend fun markAllRead(context: Context) {
        mutex.withLock {
            val rows = read(context)
            if (rows.none { !it.read }) return@withLock
            write(context, rows.map { if (it.read) it else it.copy(read = true) })
        }
    }

    suspend fun delete(context: Context, id: Long) {
        mutex.withLock {
            write(context, read(context).filterNot { it.id == id })
        }
    }

    suspend fun clear(context: Context) {
        mutex.withLock { write(context, emptyList()) }
    }

    // ---- 解析 ----

    /** 解析短信正文（复用自动记账模块的短信规则），识别不了返回 null。 */
    fun parse(record: SmsRecord): ParserModel? = SmsParser.parse(record.content, time = record.time)

    /** 把解析结果写进记录快照。 */
    fun fillParseState(record: SmsRecord) {
        val model = parse(record)
        if (model == null || !model.isValid()) {
            record.parseState = PARSE_FAIL
            record.amount = 0.0
            return
        }
        record.parseState = PARSE_OK
        record.amount = model.entity.amount
        record.detailType = model.entity.detailType
        record.channel = model.channel
    }

    // ---- 短信过滤（原版 ConfigEntity.smsFilter，设置页 setting/auto/SmsFilterActivity）----

    /** 过滤关键字原文（每行一个）。 */
    suspend fun filterText(context: Context): String =
        AppDatabase.get(context).configDao().get()?.smsFilter.orEmpty()

    /**
     * 保存过滤关键字。
     *
     * 原版按行拆分后逐行 trim、丢弃空行再拼回去；全部为空时写 null。
     */
    suspend fun saveFilter(context: Context, raw: String) {
        val normalized = normalizeFilter(raw)
        val db = AppDatabase.get(context)
        val config = db.configDao().get() ?: ConfigEntity(id = 1L)
        db.configDao().save(config.copy(smsFilter = normalized.ifEmpty { null }))
    }

    /** 归一化过滤名单：逐行 trim、去空行、用换行连接。 */
    fun normalizeFilter(raw: String): String =
        raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

    /**
     * 命中过滤名单（原版 SmsBroadcastReceiver.a 里的 str.contains(str2)）。
     *
     * 名单里两种写法：
     * - 纯数字（含 + / - / 空格，5 位以上）→ 按发送方号码匹配（如 95588、1069xxxx）；
     * - 其它 → 按短信正文关键字包含匹配（原版行为）。
     */
    suspend fun isFiltered(context: Context, content: String, address: String?): Boolean {
        val text = filterText(context)
        if (text.isEmpty()) return false
        val number = address?.replace(" ", "")?.replace("-", "").orEmpty()
        return text.split("\n").any { line ->
            if (line.isEmpty()) {
                false
            } else if (isPhoneLike(line)) {
                number.isNotEmpty() && number.contains(line.replace(" ", "").replace("-", ""))
            } else {
                content.contains(line)
            }
        }
    }

    /** 过滤名单里的一行像不像号码（纯数字 / 带 + 前缀，长度 ≥ 5）。 */
    fun isPhoneLike(line: String): Boolean {
        val compact = line.replace(" ", "").replace("-", "")
        if (compact.length < 5) return false
        return compact.all { it.isDigit() || it == '+' }
    }

    // ---- JSON 存取 ----

    private suspend fun read(context: Context): List<SmsRecord> {
        val raw = AppDatabase.get(context).appConfigDao().get(KEY_SMS_LIST) ?: return emptyList()
        return try {
            gson.fromJson<List<SmsRecord>?>(raw, listType) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun write(context: Context, rows: List<SmsRecord>) {
        AppDatabase.get(context).appConfigDao().put(
            AppConfigEntity(key = KEY_SMS_LIST, value = gson.toJson(rows, listType))
        )
    }
}
