package dev.shoreninth.rine.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import dev.shoreninth.rine.data.dao.AccountBookDao
import dev.shoreninth.rine.data.dao.AccountDao
import dev.shoreninth.rine.data.dao.AppConfigDao
import dev.shoreninth.rine.data.dao.BudgetDao
import dev.shoreninth.rine.data.dao.CategoryDao
import dev.shoreninth.rine.data.dao.ConfigDao
import dev.shoreninth.rine.auto.data.AutoDao
import dev.shoreninth.rine.data.dao.ChartSummaryDao
import dev.shoreninth.rine.data.dao.CurrencyDao
import dev.shoreninth.rine.data.dao.ImportBatchDao
import dev.shoreninth.rine.data.dao.ImportTypeMapDao
import dev.shoreninth.rine.data.dao.CycleDao
import dev.shoreninth.rine.data.dao.DetailDao
import dev.shoreninth.rine.data.dao.DetailLinkDao
import dev.shoreninth.rine.data.dao.LocationDao
import dev.shoreninth.rine.data.dao.MemberDao
import dev.shoreninth.rine.data.dao.ShopDao
import dev.shoreninth.rine.data.dao.ShopGroupDao
import dev.shoreninth.rine.data.dao.SubCategoryDao
import dev.shoreninth.rine.data.dao.TagDao
import dev.shoreninth.rine.data.dao.TagGroupDao
import dev.shoreninth.rine.data.dao.TypeMapDao
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.data.entity.AutoAccountMapEntity
import dev.shoreninth.rine.data.entity.AutoBookMapEntity
import dev.shoreninth.rine.data.entity.AutoDraftEntity
import dev.shoreninth.rine.data.entity.AutoMemberMapEntity
import dev.shoreninth.rine.data.entity.AutoRemarkMapEntity
import dev.shoreninth.rine.data.entity.AutoShopMapEntity
import dev.shoreninth.rine.data.entity.AutoTagMapEntity
import dev.shoreninth.rine.data.entity.AutoTypeMapEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.ChartSummaryEntity
import dev.shoreninth.rine.data.entity.ConfigEntity
import dev.shoreninth.rine.data.entity.CurrencyEntity
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.data.entity.ImportBatchEntity
import dev.shoreninth.rine.data.entity.ImportTypeMapEntity
import dev.shoreninth.rine.data.entity.LocationEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.ShopGroupEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.data.entity.TagGroupEntity
import dev.shoreninth.rine.data.entity.TypeMapEntity

@Database(
    entities = [
        DetailEntity::class,
        AccountEntity::class,
        CategoryEntity::class,
        SubCategoryEntity::class,
        AccountBookEntity::class,
        TagEntity::class,
        TagGroupEntity::class,
        ShopEntity::class,
        ShopGroupEntity::class,
        MemberEntity::class,
        LocationEntity::class,
        DetailLinkEntity::class,
        BudgetItemEntity::class,
        ChartSummaryEntity::class,
        ConfigEntity::class,
        AppConfigEntity::class,
        CurrencyEntity::class,
        CycleEntity::class,
        AutoDraftEntity::class,
        AutoTypeMapEntity::class,
        AutoAccountMapEntity::class,
        AutoBookMapEntity::class,
        AutoMemberMapEntity::class,
        AutoRemarkMapEntity::class,
        AutoShopMapEntity::class,
        AutoTagMapEntity::class,
        TypeMapEntity::class,
        ImportTypeMapEntity::class,
        ImportBatchEntity::class
    ],
    version = 6,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun detailDao(): DetailDao
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun subCategoryDao(): SubCategoryDao
    abstract fun accountBookDao(): AccountBookDao
    abstract fun tagDao(): TagDao
    abstract fun tagGroupDao(): TagGroupDao
    abstract fun shopDao(): ShopDao
    abstract fun shopGroupDao(): ShopGroupDao
    abstract fun memberDao(): MemberDao
    abstract fun locationDao(): LocationDao
    abstract fun detailLinkDao(): DetailLinkDao
    abstract fun typeMapDao(): TypeMapDao
    abstract fun importTypeMapDao(): ImportTypeMapDao
    abstract fun importBatchDao(): ImportBatchDao
    abstract fun budgetDao(): BudgetDao
    abstract fun configDao(): ConfigDao
    abstract fun appConfigDao(): AppConfigDao
    abstract fun currencyDao(): CurrencyDao
    abstract fun chartSummaryDao(): ChartSummaryDao
    abstract fun cycleDao(): CycleDao
    abstract fun autoDao(): AutoDao

    companion object {
        private const val DB_NAME = "xxjz.db"

        /** v2 -> v3：新增「类别 → 上次账户/角色」映射表。 */
        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `type_map` (" +
                        "`itemTypeId` INTEGER NOT NULL, " +
                        "`typeId` INTEGER NOT NULL, " +
                        "`accountId` INTEGER NOT NULL, " +
                        "`memberIds` TEXT, " +
                        "PRIMARY KEY(`itemTypeId`))"
                )
            }
        }

        /** v3 -> v4：新增「报表小结」表（原版 ChartSummaryEntity，按 key + bookId 一条）。 */
        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chart_summary` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`key` TEXT, " +
                        "`value` TEXT, " +
                        "`time` INTEGER NOT NULL, " +
                        "`bookId` INTEGER NOT NULL)"
                )
            }
        }

        /** v4 -> v5：新增「导入交易描述 → 分类」映射表（原版 ImportTypeMapEntity）。 */
        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `import_type_map` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`bookId` INTEGER NOT NULL, " +
                        "`detailType` INTEGER NOT NULL, " +
                        "`itemTypeId` INTEGER NOT NULL, " +
                        "`typeId` INTEGER NOT NULL, " +
                        "`typeName` TEXT, " +
                        "`itemTypeName` TEXT, " +
                        "`updateTime` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_import_type_map_text_bookId_detailType` " +
                        "ON `import_type_map` (`text`, `bookId`, `detailType`)"
                )
            }
        }

        /** v5 -> v6：新增「导入批次」表（原版 ImportBillEntity，此前存 SharedPreferences）。 */
        private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `import_batch` (" +
                        "`id` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`sourceName` TEXT NOT NULL, " +
                        "`time` INTEGER NOT NULL, " +
                        "`count` INTEGER NOT NULL, " +
                        "`bookId` INTEGER NOT NULL, " +
                        "`detailIds` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            // v1 的 schema 已不可考（早期开发版），只对它保留破坏性升级；
            // v2 -> v3 是新增 type_map，走真实迁移，不丢用户数据。
            .fallbackToDestructiveMigrationFrom(1)
            .build().also { instance = it }
            }
        }
    }
}