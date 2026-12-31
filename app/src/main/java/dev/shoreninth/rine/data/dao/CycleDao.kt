package dev.shoreninth.rine.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import dev.shoreninth.rine.data.entity.CycleEntity
import kotlinx.coroutines.flow.Flow

/** 周期记账任务（原版 CycleEntity 的 Box）。 */
@Dao
interface CycleDao {

    @Insert
    suspend fun insert(entity: CycleEntity): Long

    @Update
    suspend fun update(entity: CycleEntity)

    @Query("SELECT * FROM cycle WHERE id = :id")
    suspend fun find(id: Long): CycleEntity?

    @Query("SELECT * FROM cycle WHERE bookId = :bookId ORDER BY \"order\", id")
    suspend fun list(bookId: Long): List<CycleEntity>

    @Query("SELECT * FROM cycle WHERE bookId = :bookId ORDER BY \"order\", id")
    fun observe(bookId: Long): Flow<List<CycleEntity>>

    @Query("SELECT * FROM cycle WHERE accountId = :accountId ORDER BY \"order\", id")
    suspend fun listByAccount(accountId: Long): List<CycleEntity>

    /** 到期任务：未暂停、已到首笔入账时间、且下次生成时间 <= 当前时间。 */
    @Query("SELECT * FROM cycle WHERE isPause = 0 AND startTime <= :now AND nextCreateTime <= :now ORDER BY nextCreateTime")
    suspend fun listDue(now: Long): List<CycleEntity>

    @Query("UPDATE cycle SET isPause = :pause WHERE id = :id")
    suspend fun setPause(id: Long, pause: Boolean)

    /**
     * 未暂停的周期任务（原版 t3/d.java:110-121 的计数口径）：
     * 只看 isPause，是否结束由调用方按 [CycleEntity.isEnded] 过滤。
     */
    @Query("SELECT * FROM cycle WHERE isPause = 0 AND bookId = :bookId")
    suspend fun listActive(bookId: Long): List<CycleEntity>

    @Query("SELECT * FROM cycle")
    suspend fun all(): List<CycleEntity>

    @Query("DELETE FROM cycle WHERE id = :id")
    suspend fun delete(id: Long)
}
