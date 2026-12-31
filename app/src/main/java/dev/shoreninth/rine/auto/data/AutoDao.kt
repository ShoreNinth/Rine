package dev.shoreninth.rine.auto.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.shoreninth.rine.data.entity.AutoAccountMapEntity
import dev.shoreninth.rine.data.entity.AutoBookMapEntity
import dev.shoreninth.rine.data.entity.AutoDraftEntity
import dev.shoreninth.rine.data.entity.AutoMemberMapEntity
import dev.shoreninth.rine.data.entity.AutoRemarkMapEntity
import dev.shoreninth.rine.data.entity.AutoShopMapEntity
import dev.shoreninth.rine.data.entity.AutoTagMapEntity
import dev.shoreninth.rine.data.entity.AutoTypeMapEntity
import dev.shoreninth.rine.data.entity.DetailEntity

/**
 * 自动记账数据访问（原版走 ObjectBox 的 c3.h.n(...) 泛型查询）。
 *
 * 放在 auto 包内，AppDatabase 只需要加一行 `abstract fun autoDao(): AutoDao`。
 * 所有映射表都以「文本」为唯一键（原版同样按 text 精确查询）。
 */
@Dao
interface AutoDao {

    // ---- 文本 → 二级分类 ----

    @Query("SELECT * FROM auto_type_map WHERE text = :text LIMIT 1")
    suspend fun typeMap(text: String): AutoTypeMapEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTypeMap(entity: AutoTypeMapEntity): Long

    @Query("DELETE FROM auto_type_map WHERE text = :text")
    suspend fun deleteTypeMap(text: String)

    @Query("SELECT * FROM auto_type_map ORDER BY id")
    suspend fun allTypeMaps(): List<AutoTypeMapEntity>

    // ---- 文本 → 账户 ----

    @Query("SELECT * FROM auto_account_map WHERE text = :text LIMIT 1")
    suspend fun accountMap(text: String): AutoAccountMapEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAccountMap(entity: AutoAccountMapEntity): Long

    @Query("DELETE FROM auto_account_map WHERE text = :text")
    suspend fun deleteAccountMap(text: String)

    @Query("SELECT * FROM auto_account_map ORDER BY id")
    suspend fun allAccountMaps(): List<AutoAccountMapEntity>

    // ---- 文本 → 账本 ----

    @Query("SELECT * FROM auto_book_map WHERE text = :text LIMIT 1")
    suspend fun bookMap(text: String): AutoBookMapEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveBookMap(entity: AutoBookMapEntity): Long

    @Query("DELETE FROM auto_book_map WHERE text = :text")
    suspend fun deleteBookMap(text: String)

    @Query("SELECT * FROM auto_book_map ORDER BY id")
    suspend fun allBookMaps(): List<AutoBookMapEntity>

    // ---- 文本 → 角色 ----

    @Query("SELECT * FROM auto_member_map WHERE text = :text LIMIT 1")
    suspend fun memberMap(text: String): AutoMemberMapEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMemberMap(entity: AutoMemberMapEntity): Long

    @Query("DELETE FROM auto_member_map WHERE text = :text")
    suspend fun deleteMemberMap(text: String)

    @Query("SELECT * FROM auto_member_map ORDER BY id")
    suspend fun allMemberMaps(): List<AutoMemberMapEntity>

    // ---- 文本 → 备注 ----

    @Query("SELECT * FROM auto_remark_map WHERE text = :text ORDER BY useTime DESC LIMIT :limit")
    suspend fun remarkMaps(text: String, limit: Int): List<AutoRemarkMapEntity>

    @Query("SELECT * FROM auto_remark_map WHERE text = :text AND remark = :remark LIMIT 1")
    suspend fun remarkMap(text: String, remark: String): AutoRemarkMapEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveRemarkMap(entity: AutoRemarkMapEntity): Long

    @Query("DELETE FROM auto_remark_map WHERE id = :id")
    suspend fun deleteRemarkMap(id: Long)

    @Query("SELECT * FROM auto_remark_map WHERE text = :text ORDER BY useTime DESC")
    suspend fun allRemarkMaps(text: String): List<AutoRemarkMapEntity>

    @Query("SELECT * FROM auto_remark_map ORDER BY id")
    suspend fun allRemarkMapsAll(): List<AutoRemarkMapEntity>

    // ---- 文本 → 商家 ----

    @Query("SELECT * FROM auto_shop_map WHERE text = :text LIMIT 1")
    suspend fun shopMap(text: String): AutoShopMapEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveShopMap(entity: AutoShopMapEntity): Long

    @Query("DELETE FROM auto_shop_map WHERE text = :text")
    suspend fun deleteShopMap(text: String)

    @Query("SELECT * FROM auto_shop_map ORDER BY id")
    suspend fun allShopMaps(): List<AutoShopMapEntity>

    // ---- 文本 → 标签 ----

    @Query("SELECT * FROM auto_tag_map WHERE text = :text LIMIT 1")
    suspend fun tagMap(text: String): AutoTagMapEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTagMap(entity: AutoTagMapEntity): Long

    @Query("DELETE FROM auto_tag_map WHERE text = :text")
    suspend fun deleteTagMap(text: String)

    @Query("SELECT * FROM auto_tag_map ORDER BY id")
    suspend fun allTagMaps(): List<AutoTagMapEntity>

    // ---- 重复账单判断（原版 c3.q.Q：最新一条自动记账明细 + 金额相等 + 时间差 ≤ 60s）----

    @Query("SELECT * FROM detail WHERE \"from\" = 2 AND isDelete = 0 ORDER BY id DESC LIMIT 1")
    suspend fun latestAutoDetail(): DetailEntity?

    @Query("SELECT * FROM detail WHERE \"from\" = 2 AND isDelete = 0 AND time >= :start AND time <= :end ORDER BY id DESC LIMIT 80")
    suspend fun autoDetailsInWindow(start: Long, end: Long): List<DetailEntity>

    // ---- 草稿 ----

    @Insert
    suspend fun insertDraft(draft: AutoDraftEntity): Long

    @Update
    suspend fun updateDraft(draft: AutoDraftEntity)

    @Query("DELETE FROM auto_draft WHERE id = :id")
    suspend fun deleteDraft(id: Long)

    @Query("SELECT * FROM auto_draft ORDER BY id DESC")
    suspend fun drafts(): List<AutoDraftEntity>

    @Query("SELECT * FROM auto_draft WHERE id = :id")
    suspend fun draft(id: Long): AutoDraftEntity?

    @Query("SELECT * FROM auto_draft WHERE \"read\" = 0 ORDER BY id DESC")
    suspend fun unreadDrafts(): List<AutoDraftEntity>

    @Query("SELECT COUNT(*) FROM auto_draft WHERE \"read\" = 0")
    suspend fun unreadCount(): Int

    @Query("SELECT COUNT(*) FROM auto_draft")
    suspend fun draftCount(): Int

    @Query("UPDATE auto_draft SET \"read\" = 1 WHERE id = :id")
    suspend fun markDraftRead(id: Long)

    @Query("UPDATE auto_draft SET \"read\" = 1")
    suspend fun markAllDraftsRead()

    @Query("DELETE FROM auto_draft")
    suspend fun clearDrafts()

    // ---- 备份/恢复用的显式 id 回写（0.0.94 起；REPLACE 保证重复恢复幂等）----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTypeMap(entity: AutoTypeMapEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAccountMap(entity: AutoAccountMapEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putBookMap(entity: AutoBookMapEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMemberMap(entity: AutoMemberMapEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putRemarkMapForRestore(entity: AutoRemarkMapEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putShopMap(entity: AutoShopMapEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTagMap(entity: AutoTagMapEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDraft(draft: AutoDraftEntity)
}
