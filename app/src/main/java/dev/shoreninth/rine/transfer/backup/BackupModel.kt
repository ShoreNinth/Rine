package dev.shoreninth.rine.transfer.backup

import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.ChartSummaryEntity
import dev.shoreninth.rine.data.entity.ConfigEntity
import dev.shoreninth.rine.data.entity.CurrencyEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.data.entity.ImportTypeMapEntity
import dev.shoreninth.rine.data.entity.ImportBatchEntity
import dev.shoreninth.rine.data.entity.LocationEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.ShopGroupEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.data.entity.TagGroupEntity

/**
 * 备份文件结构（JSON）。
 *
 * 与原版的差异：原版备份是 ObjectBox 数据文件 + 「我的密钥」+ 账单图片的 AES-256 加密压缩包
 * （.lch，依赖会员密钥体系，导出后连原版自己换设备都要用同一把「我的密钥」才能解）；
 * 本工程用「ZIP（data.json + photo/ 图片目录）+ 明文结构」的备份，恢复即可用，不做密钥激活。
 * 仍然不备份：回收站以外的软删除分类/账户（原版同样是全量 db，这部分随 db 一起）。
 */
data class BackupSnapshot(
    /** 固定标识，防止误读其它 JSON。 */
    val format: String = FORMAT,
    /** 备份格式版本，恢复时校验。 */
    val version: Int = VERSION,
    val appVersion: String = "",
    val createdAt: Long = 0L,
    val deviceName: String = "",
    val books: List<AccountBookEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val subCategories: List<SubCategoryEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val tagGroups: List<TagGroupEntity> = emptyList(),
    val shops: List<ShopEntity> = emptyList(),
    val shopGroups: List<ShopGroupEntity> = emptyList(),
    val members: List<MemberEntity> = emptyList(),
    val details: List<DetailEntity> = emptyList(),
    /** 回收站里的明细（isDelete = true）。 */
    val deletedDetails: List<DetailEntity> = emptyList(),
    val budgets: List<BudgetItemEntity> = emptyList(),
    val currencies: List<CurrencyEntity> = emptyList(),
    val config: ConfigEntity? = null,
    val appConfig: List<AppConfigEntity> = emptyList(),
    /** 记账定位（明细的 locationId 指向它）。 */
    val locations: List<LocationEntity> = emptyList(),
    /** 关联组（明细的 linkId 指向它）。 */
    val linkGroups: List<DetailLinkEntity> = emptyList(),
    /** 报表小结（v4 起；原版 ChartSummaryEntity，按 key + bookId 存）。 */
    val summaries: List<ChartSummaryEntity> = emptyList(),
    /** 导入账单「交易描述 → 分类」规则（v5 起；原版 ImportTypeMapEntity）。 */
    val importTypeMaps: List<ImportTypeMapEntity> = emptyList(),
    /** 导入批次历史（v7 起；原版 ImportBillEntity，整库备份时天然带上）。 */
    val importBatches: List<ImportBatchEntity> = emptyList(),
    /** 周期记账任务（v6 起；原版 CycleEntity，含分期任务）。 */
    val cycles: List<dev.shoreninth.rine.data.entity.CycleEntity> = emptyList(),
    /** 类别 → 上次使用的账户/角色（v6 起；原版 ItemTypeAccountMap/ItemTypeMemberMap）。 */
    val typeMaps: List<dev.shoreninth.rine.data.entity.TypeMapEntity> = emptyList(),
    /** 自动记账文本映射（v6 起；原版 c3 的 TypeMap/AccountMap/... 六张表）。 */
    val autoTypeMaps: List<dev.shoreninth.rine.data.entity.AutoTypeMapEntity> = emptyList(),
    val autoAccountMaps: List<dev.shoreninth.rine.data.entity.AutoAccountMapEntity> = emptyList(),
    val autoBookMaps: List<dev.shoreninth.rine.data.entity.AutoBookMapEntity> = emptyList(),
    val autoMemberMaps: List<dev.shoreninth.rine.data.entity.AutoMemberMapEntity> = emptyList(),
    val autoRemarkMaps: List<dev.shoreninth.rine.data.entity.AutoRemarkMapEntity> = emptyList(),
    val autoShopMaps: List<dev.shoreninth.rine.data.entity.AutoShopMapEntity> = emptyList(),
    val autoTagMaps: List<dev.shoreninth.rine.data.entity.AutoTagMapEntity> = emptyList(),
    /** 自动记账待确认草稿（v6 起；原版 auto_draft）。 */
    val autoDrafts: List<dev.shoreninth.rine.data.entity.AutoDraftEntity> = emptyList()
) {
    val detailCount: Int get() = details.size + deletedDetails.size

    companion object {
        const val FORMAT = "oentap-backup"
        const val PREVIOUS_FORMAT = "xxjz-beta-backup"

        /**
         * v7：快照新增导入批次历史（import_batch）。原版整库文件备份天然包含
         * `ImportBillEntity`，恢复后「导入管理」列表不丢；Beta 早前只备份明细，批次历史会丢。
         * v6：快照新增周期任务（cycle）、自动记账六张文本映射表与待确认草稿（auto_*）。
         * v5：快照新增导入分类规则（import_type_map）。
         * v4：快照新增报表小结（chart_summary）。
         * v3：备份容器从「纯 JSON」改为 ZIP（data.json + photo/ 账单图片），
         * 内容补上 app_config 全量键值。v1/v2 的旧 JSON 备份仍可直接恢复。
         */
        const val VERSION = 7

        /**
         * 恢复时需要清空的表（本快照备份的这部分数据）。
         *
         * `app_config` 从 v3 起纳入（快照里带全量键值）；恢复 v1/v2 旧备份时**不清空**它，
         * 否则旧备份会把用户设置一起抹掉。
         *
         * `chart_summary` 从 v4 起纳入；恢复 v1~v3 旧备份时**不清空**它（旧快照里没有小结）。
         *
         * `type_map` 从 v6 起纳入（类别→上次账户/角色）；恢复旧备份时不清空，保留现有记忆。
         * `cycle` / `auto_*` 同样从 v6 起纳入，旧备份不动它们。
         *
         * v2 起 `location` / `detail_link` 会被真正备份与回写；v1 旧备份没有这两段数据，
         * 恢复时仍会清空它们（与旧行为一致）。
         */
        val TABLES = listOf(
            "detail",
            "account",
            "category",
            "sub_category",
            "account_book",
            "tag",
            "tag_group",
            "shop",
            "shop_group",
            "member",
            "location",
            "detail_link",
            "budget_item",
            "config",
            "currency",
            "app_config",
            "chart_summary",
            "import_type_map",
            "import_batch",
            "cycle",
            "type_map",
            "auto_type_map",
            "auto_account_map",
            "auto_book_map",
            "auto_member_map",
            "auto_remark_map",
            "auto_shop_map",
            "auto_tag_map",
            "auto_draft"
        )
    }
}

/** 备份文件条目（本地备份列表 / 云盘列表）。 */
data class BackupFileItem(
    val name: String,
    val path: String?,
    val size: Long,
    val time: Long,
    /** WebDAV 上的远端路径（本地备份为 null）。 */
    val remotePath: String? = null,
    val local: Boolean = true
) {
    fun sizeText(): String = dev.shoreninth.rine.core.util.AmountUtils.fileSize(size)

}
