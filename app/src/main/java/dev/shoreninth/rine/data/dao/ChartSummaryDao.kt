package dev.shoreninth.rine.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import dev.shoreninth.rine.data.entity.ChartSummaryEntity

/** 报表小结（原版 chart/vm/ChartSummaryViewModel：按 key + bookId 取一条，保存即覆盖）。 */
@Dao
interface ChartSummaryDao {

    /** 取某个账本某个月的小结（key 是报表标题，一个月一条）。 */
    @Query("SELECT * FROM chart_summary WHERE \"key\" = :key AND bookId = :bookId LIMIT 1")
    suspend fun findByKey(key: String, bookId: Long): ChartSummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: ChartSummaryEntity): Long

    @Query("SELECT * FROM chart_summary")
    suspend fun all(): List<ChartSummaryEntity>

    @Query("DELETE FROM chart_summary")
    suspend fun clear()
}
