package dev.shoreninth.rine.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {

    @Insert
    suspend fun insert(entity: BudgetItemEntity): Long

    @Update
    suspend fun update(entity: BudgetItemEntity)

    @Query("SELECT * FROM budget_item WHERE bookId = :bookId ORDER BY \"order\", id")
    suspend fun list(bookId: Long): List<BudgetItemEntity>

    @Query("SELECT * FROM budget_item WHERE bookId = :bookId ORDER BY \"order\", id")
    fun observe(bookId: Long): Flow<List<BudgetItemEntity>>

    @Query("SELECT * FROM budget_item WHERE id = :id")
    suspend fun find(id: Long): BudgetItemEntity?

    @Query("DELETE FROM budget_item WHERE id = :id")
    suspend fun delete(id: Long)
}
