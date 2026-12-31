package dev.shoreninth.rine.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.ConfigEntity
import dev.shoreninth.rine.data.entity.CurrencyEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.data.entity.ImportBatchEntity
import dev.shoreninth.rine.data.entity.ImportTypeMapEntity
import dev.shoreninth.rine.data.entity.LocationEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.TypeMapEntity
import dev.shoreninth.rine.data.entity.ShopGroupEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.data.entity.TagGroupEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Insert
    suspend fun insert(entity: CategoryEntity): Long

    @Update
    suspend fun update(entity: CategoryEntity)

    @Query("SELECT * FROM category WHERE isDelete = 0 AND detailType = :detailType ORDER BY \"order\", id")
    fun observe(detailType: Int): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category WHERE isDelete = 0 ORDER BY \"order\", id")
    suspend fun all(): List<CategoryEntity>

    @Query("SELECT * FROM category WHERE isDelete = 0 AND detailType = :detailType ORDER BY \"order\", id")
    suspend fun list(detailType: Int): List<CategoryEntity>

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun find(id: Long): CategoryEntity?

    @Query("UPDATE category SET isDelete = 1 WHERE id = :id")
    suspend fun softDelete(id: Long)
}

@Dao
interface SubCategoryDao {
    @Insert
    suspend fun insert(entity: SubCategoryEntity): Long

    @Update
    suspend fun update(entity: SubCategoryEntity)

    @Query("SELECT * FROM sub_category WHERE isDelete = 0 AND categoryId = :categoryId ORDER BY \"order\", id")
    fun observeByCategory(categoryId: Long): Flow<List<SubCategoryEntity>>

    @Query("SELECT * FROM sub_category WHERE isDelete = 0 AND categoryId = :categoryId ORDER BY \"order\", id")
    suspend fun listByCategory(categoryId: Long): List<SubCategoryEntity>

    @Query("SELECT * FROM sub_category WHERE isDelete = 0 ORDER BY \"order\", id")
    suspend fun all(): List<SubCategoryEntity>

    @Query("SELECT * FROM sub_category WHERE id = :id")
    suspend fun find(id: Long): SubCategoryEntity?

    @Query("UPDATE sub_category SET isDelete = 1 WHERE id = :id")
    suspend fun softDelete(id: Long)
}

@Dao
interface AccountBookDao {
    @Insert
    suspend fun insert(entity: AccountBookEntity): Long

    @Update
    suspend fun update(entity: AccountBookEntity)

    @Query("SELECT * FROM account_book WHERE isDelete = 0 ORDER BY \"order\", id")
    fun observe(): Flow<List<AccountBookEntity>>

    @Query("SELECT * FROM account_book WHERE isDelete = 0 AND id = :id")
    suspend fun find(id: Long): AccountBookEntity?

    @Query("SELECT * FROM account_book WHERE isDelete = 0 ORDER BY \"order\", id")
    suspend fun all(): List<AccountBookEntity>

    @Query("UPDATE account_book SET isDelete = 1 WHERE id = :id")
    suspend fun softDelete(id: Long)
}

@Dao
interface TagDao {
    @Insert
    suspend fun insert(entity: TagEntity): Long

    @Update
    suspend fun update(entity: TagEntity)

    @Query("SELECT * FROM tag WHERE isDelete = 0 ORDER BY \"order\", id")
    suspend fun all(): List<TagEntity>

    @Query("SELECT * FROM tag WHERE id = :id")
    suspend fun find(id: Long): TagEntity?

    @Query("UPDATE tag SET isDelete = 1 WHERE id = :id")
    suspend fun softDelete(id: Long)
}

@Dao
interface TagGroupDao {
    @Insert
    suspend fun insert(entity: TagGroupEntity): Long

    @Update
    suspend fun update(entity: TagGroupEntity)

    @Query("SELECT * FROM tag_group WHERE isDelete = 0 ORDER BY \"order\", id")
    suspend fun all(): List<TagGroupEntity>
}

@Dao
interface ShopDao {
    @Insert
    suspend fun insert(entity: ShopEntity): Long

    @Update
    suspend fun update(entity: ShopEntity)

    @Query("SELECT * FROM shop WHERE isDelete = 0 ORDER BY \"order\", id")
    suspend fun all(): List<ShopEntity>

    @Query("SELECT * FROM shop WHERE id = :id")
    suspend fun find(id: Long): ShopEntity?

    @Query("UPDATE shop SET isDelete = 1 WHERE id = :id")
    suspend fun softDelete(id: Long)
}

@Dao
interface ShopGroupDao {
    @Insert
    suspend fun insert(entity: ShopGroupEntity): Long

    @Update
    suspend fun update(entity: ShopGroupEntity)

    @Query("SELECT * FROM shop_group WHERE isDelete = 0 ORDER BY \"order\", id")
    suspend fun all(): List<ShopGroupEntity>
}

@Dao
interface MemberDao {
    @Insert
    suspend fun insert(entity: MemberEntity): Long

    @Update
    suspend fun update(entity: MemberEntity)

    @Query("SELECT * FROM member WHERE isDelete = 0 ORDER BY \"order\", id")
    suspend fun all(): List<MemberEntity>

    @Query("SELECT * FROM member WHERE id = :id")
    suspend fun find(id: Long): MemberEntity?

    @Query("UPDATE member SET isDelete = 1 WHERE id = :id")
    suspend fun softDelete(id: Long)
}

@Dao
interface LocationDao {
    @Insert
    suspend fun insert(entity: LocationEntity): Long

    @Query("SELECT * FROM location WHERE id = :id")
    suspend fun find(id: Long): LocationEntity?

    @Query("SELECT * FROM location")
    suspend fun all(): List<LocationEntity>
}

@Dao
interface DetailLinkDao {
    @Insert
    suspend fun insert(entity: DetailLinkEntity): Long

    @Update
    suspend fun update(entity: DetailLinkEntity)

    @Query("SELECT * FROM detail_link WHERE id = :id")
    suspend fun find(id: Long): DetailLinkEntity?

    @Query("SELECT * FROM detail_link")
    suspend fun all(): List<DetailLinkEntity>

    @Query("DELETE FROM detail_link WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CurrencyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CurrencyEntity): Long

    @Update
    suspend fun update(entity: CurrencyEntity)

    @Query("SELECT * FROM currency WHERE isDelete = 0 ORDER BY \"order\", id")
    suspend fun all(): List<CurrencyEntity>

    @Query("SELECT * FROM currency WHERE isDelete = 0 ORDER BY \"order\", id")
    fun observe(): Flow<List<CurrencyEntity>>

    @Query("SELECT * FROM currency WHERE id = :id")
    suspend fun find(id: Long): CurrencyEntity?
}

@Dao
interface ConfigDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(entity: ConfigEntity)

    @Query("SELECT * FROM config WHERE id = 1")
    suspend fun get(): ConfigEntity?

    @Query("SELECT * FROM config WHERE id = 1")
    fun observe(): Flow<ConfigEntity?>
}

@Dao
interface AppConfigDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: AppConfigEntity)

    @Query("SELECT value FROM app_config WHERE \"key\" = :key")
    suspend fun get(key: String): String?

    @Query("SELECT value FROM app_config WHERE \"key\" = :key")
    fun observe(key: String): Flow<String?>

    /** 全量键值（备份用）。 */
    @Query("SELECT * FROM app_config")
    suspend fun all(): List<AppConfigEntity>
}

/** 导入批次记录（原版 ImportBillEntity）。 */
@Dao
interface ImportBatchDao {
    @Query("SELECT * FROM import_batch ORDER BY time DESC")
    suspend fun all(): List<ImportBatchEntity>

    @Query("SELECT * FROM import_batch WHERE id = :id")
    suspend fun find(id: String): ImportBatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: ImportBatchEntity)

    @Query("DELETE FROM import_batch WHERE id = :id")
    suspend fun deleteById(id: String)
}

/**
 * 导入账单：交易描述 → 二级分类（原版 ImportTypeMapEntity）。
 *
 * 导入预览页勾「记住此规则」时写入，导入/解析时按「账本 + 收支类型 + 描述」命中直接使用。
 */
@Dao
interface ImportTypeMapDao {
    @Query("SELECT * FROM import_type_map WHERE bookId = :bookId AND detailType = :detailType")
    suspend fun list(bookId: Long, detailType: Int): List<ImportTypeMapEntity>

    @Query("SELECT * FROM import_type_map WHERE bookId = :bookId AND detailType = :detailType AND text = :text")
    suspend fun find(bookId: Long, detailType: Int, text: String): ImportTypeMapEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: ImportTypeMapEntity): Long

    @Query("DELETE FROM import_type_map WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM import_type_map")
    suspend fun all(): List<ImportTypeMapEntity>
}

/** 类别 → 上次账户/角色（「自动记忆账户」「自动记忆角色」）。 */
@Dao
interface TypeMapDao {
    @Query("SELECT * FROM type_map WHERE itemTypeId = :itemTypeId")
    suspend fun find(itemTypeId: Long): TypeMapEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: TypeMapEntity)

    @Query("SELECT * FROM type_map")
    suspend fun all(): List<TypeMapEntity>
}

