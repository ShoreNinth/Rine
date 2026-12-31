package dev.shoreninth.rine.extra

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.shoreninth.rine.data.AppDatabase

/**
 * extra 包需要、但现有 DAO 还没有封装的读写。
 *
 * 覆盖两处：
 * 1. 回收站的「已删除账本 / 已删除账户」（AccountBookDao / AccountDao 只暴露 isDelete=0 的查询）；
 * 2. 记一笔定位的批量地址修改（LocationDao 只有 find / insert）。
 *
 * 直接走 Room 的底层 SQLiteDatabase，表名/列名与 data/entity 中的 Room 实体一致。
 * 这些查询涉及「带 isDelete 过滤」与「批量 IN 更新」，写在 DAO 里会与现有 isDelete=0 的接口混淆，
 * 故集中在本文件；若后续 DAO 增补对应 @Query，可整体迁走。
 */
internal object ExtraRaw {

    data class DeletedBook(val id: Long, val name: String)

    data class DeletedAccount(
        val id: Long,
        val name: String,
        val remark: String,
        val type: Int
    )

    private fun db(context: Context): SupportSQLiteDatabase? = try {
        AppDatabase.get(context).openHelper.writableDatabase
    } catch (e: Exception) {
        null
    }

    // ---------------- 回收站：账本 ----------------

    fun deletedBooks(context: Context): List<DeletedBook> {
        val database = db(context) ?: return emptyList()
        val result = mutableListOf<DeletedBook>()
        try {
            database.query("SELECT id, name FROM account_book WHERE isDelete = 1 ORDER BY id").use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(DeletedBook(cursor.getLong(0), cursor.getString(1) ?: ""))
                }
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return result
    }

    fun restoreBook(context: Context, id: Long) {
        exec(context, "UPDATE account_book SET isDelete = 0 WHERE id = ?", arrayOf<Any?>(id))
    }

    fun deleteBookForever(context: Context, id: Long) {
        exec(context, "DELETE FROM account_book WHERE id = ?", arrayOf<Any?>(id))
    }

    // ---------------- 回收站：账户 ----------------

    /** 已删除账户：isDelete=1 且 deleteState != 2（2 = 彻底删除后不再显示）。 */
    fun deletedAccounts(context: Context): List<DeletedAccount> {
        val database = db(context) ?: return emptyList()
        val result = mutableListOf<DeletedAccount>()
        try {
            database.query(
                "SELECT id, name, remark, type FROM account WHERE isDelete = 1 AND deleteState <> 2 ORDER BY id"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(
                        DeletedAccount(
                            id = cursor.getLong(0),
                            name = cursor.getString(1) ?: "",
                            remark = cursor.getString(2) ?: "",
                            type = cursor.getInt(3)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return result
    }

    fun restoreAccount(context: Context, id: Long) {
        exec(
            context,
            "UPDATE account SET isDelete = 0, deleteState = 0 WHERE id = ?",
            arrayOf<Any?>(id)
        )
    }

    fun deleteAccountForever(context: Context, id: Long) {
        exec(context, "DELETE FROM account WHERE id = ?", arrayOf<Any?>(id))
    }

    // ---------------- 回收站：数量统计 ----------------

    /** 返回 [账户数, 明细数, 账本数]（与 RecycleTypeViewModel 的三个角标一致）。 */
    fun deletedCounts(context: Context): LongArray {
        val database = db(context) ?: return longArrayOf(0, 0, 0)
        val account = count(
            database,
            "SELECT COUNT(*) FROM account WHERE isDelete = 1 AND deleteState <> 2"
        )
        val detail = count(database, "SELECT COUNT(*) FROM detail WHERE isDelete = 1")
        val book = count(database, "SELECT COUNT(*) FROM account_book WHERE isDelete = 1")
        return longArrayOf(account, detail, book)
    }

    // ---------------- 定位地址 ----------------

    fun updateLocation(context: Context, id: Long, address: String?, detail: String?) {
        exec(
            context,
            "UPDATE location SET address = ?, addressDetail = ? WHERE id = ?",
            arrayOf<Any?>(address, detail, id)
        )
    }

    /** 批量修改相同坐标（1e-5 容差）的地址，对应原版「批量修改相同定位的地址信息」。 */
    fun updateLocationsByCoordinate(
        context: Context,
        latitude: Double,
        longitude: Double,
        address: String?,
        detail: String?
    ) {
        exec(
            context,
            "UPDATE location SET address = ?, addressDetail = ? " +
                "WHERE ABS(latitude - ?) < 0.00001 AND ABS(longitude - ?) < 0.00001",
            arrayOf<Any?>(address, detail, latitude, longitude)
        )
    }

    private fun count(database: SupportSQLiteDatabase, sql: String): Long {
        return try {
            database.query(sql).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            }
        } catch (e: Exception) {
            0L
        }
    }

    private fun exec(context: Context, sql: String, args: Array<Any?>) {
        val database = db(context) ?: return
        try {
            database.execSQL(sql, args)
        } catch (e: Exception) {
            // 写失败时保持原数据，交给页面提示
        }
    }
}
