package dev.shoreninth.rine.main.home

import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import org.json.JSONObject

/**
 * 账本级的首页封面配置（原版 entity/ConfigEntity.DataConfig）。
 *
 * 原版把三栏口径 h1/h2/h3、封面配色等存在 AccountBookEntity.dataConfig（JSON 字符串）里，
 * 每个账本独立；我方此前用的是全局 Settings.homeColumn1/2/3。这里补齐 dataConfig 的解析/落库，
 * 首次读取时用全局设置迁移（原版 ConfigEntity.f() 的默认 h1=5/h2=4/h3=3）。
 */
data class BookDataConfig(
    var h1: Int = DEFAULT_H1,
    var h2: Int = DEFAULT_H2,
    var h3: Int = DEFAULT_H3,
    var color: Boolean = false,
    var alpha: Int = 90,
    var style: Int = 0,
) {

    fun toJson(): String = JSONObject().apply {
        put("h1", h1)
        put("h2", h2)
        put("h3", h3)
        put("color", color)
        put("alpha", alpha)
        put("style", style)
    }.toString()

    companion object {
        const val DEFAULT_H1 = 5
        const val DEFAULT_H2 = 4
        const val DEFAULT_H3 = 3

        /** 解析账本 dataConfig；空串/坏 JSON 返回 null，由调用方按默认值新建。 */
        fun parse(raw: String?): BookDataConfig? {
            if (raw.isNullOrBlank()) return null
            return try {
                val json = JSONObject(raw)
                BookDataConfig(
                    h1 = json.optInt("h1", DEFAULT_H1).takeIf { it in 0..99 } ?: DEFAULT_H1,
                    h2 = json.optInt("h2", DEFAULT_H2).takeIf { it in 0..99 } ?: DEFAULT_H2,
                    h3 = json.optInt("h3", DEFAULT_H3).takeIf { it in 0..99 } ?: DEFAULT_H3,
                    color = json.optBoolean("color", false),
                    alpha = json.optInt("alpha", 90),
                    style = json.optInt("style", 0),
                )
            } catch (t: Throwable) {
                null
            }
        }

        /** 读账本配置；dataConfig 为空时用全局 Settings 三栏值迁移并落库（原版 b() 的懒创建）。 */
        suspend fun load(db: AppDatabase, bookId: Long, settings: Settings): BookDataConfig {
            val book = db.accountBookDao().find(bookId)
            return load(db, book, settings)
        }

        suspend fun load(db: AppDatabase, book: AccountBookEntity?, settings: Settings): BookDataConfig {
            parse(book?.dataConfig)?.let { return it }
            val created = BookDataConfig(
                h1 = settings.homeColumn1,
                h2 = settings.homeColumn2,
                h3 = settings.homeColumn3,
            )
            if (book != null) {
                // 首次迁移：把旧的全局三栏值写回当前账本，之后切账本各自独立
                db.accountBookDao().update(book.copy(dataConfig = created.toJson()))
            }
            return created
        }

        suspend fun save(db: AppDatabase, bookId: Long, config: BookDataConfig) {
            val book = db.accountBookDao().find(bookId) ?: return
            db.accountBookDao().update(book.copy(dataConfig = config.toJson()))
        }
    }
}
