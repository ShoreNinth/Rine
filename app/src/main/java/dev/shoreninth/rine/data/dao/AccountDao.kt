package dev.shoreninth.rine.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import dev.shoreninth.rine.data.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    @Insert
    suspend fun insert(entity: AccountEntity): Long

    @Update
    suspend fun update(entity: AccountEntity)

    @Query("SELECT * FROM account WHERE isDelete = 0 ORDER BY \"order\", id")
    fun observe(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM account WHERE isDelete = 0 ORDER BY \"order\", id")
    suspend fun all(): List<AccountEntity>

    // 旧版 XLS 的 order 是建户时间，明细的 lastUpdateTime 与批次 time 相同。
    @Query("""
        SELECT a.* FROM account a
        WHERE a.isDelete = 0 AND a.icon IS NULL AND a.iconRes = 0 AND a.type IN (0, 7)
          AND EXISTS (
            SELECT 1 FROM import_batch b JOIN detail d
              ON d.bookId = b.bookId AND d.lastUpdateTime = b.time AND d.[from] = 4
            WHERE b.bookId = a.bookId AND b.sourceName = 'XXJZ'
              AND a.[order] BETWEEN b.time AND b.time + 300000
              AND (d.accountId = a.id OR d.account2Id = a.id)
              AND instr(',' || b.detailIds || ',', ',' || d.id || ',') > 0
          )
    """)
    suspend fun legacyXlsAccounts(): List<AccountEntity>

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun find(id: Long): AccountEntity?

    @Query("SELECT * FROM account WHERE id = :id")
    fun observeById(id: Long): Flow<AccountEntity?>

    @Query("SELECT * FROM account WHERE type = :type AND isDelete = 0 ORDER BY \"order\", id")
    suspend fun byType(type: Int): List<AccountEntity>

    @Query("UPDATE account SET balance = :balance WHERE id = :id")
    suspend fun updateBalance(id: Long, balance: Double)

    @Query("UPDATE account SET isDelete = 1, deleteState = :state WHERE id = :id")
    suspend fun softDelete(id: Long, state: Int)

    @Query("SELECT COUNT(*) FROM account WHERE isDelete = 0")
    suspend fun count(): Long
}
