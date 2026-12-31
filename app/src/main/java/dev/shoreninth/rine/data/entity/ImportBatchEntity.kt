package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 导入批次记录（原版 `ImportBillEntity`，见 orig entity/ImportBillEntity.java）。
 *
 * 原版把每次导入的文件名、时间、来源、笔数、账本与明细 id 集合落到对象库，
 * 「导入管理」据此按批次回溯/重命名/删除。本工程原先存在 SharedPreferences
 * （transfer.md #20：清缓存或迁移后批次列表消失，但已导入明细还在，列表与数据不一致），
 * 0.0.63 起改为入库。
 *
 * [detailIds] 仍用逗号分隔的字符串：批次明细数量可能上百，Room 没有原生数组列，
 * 与 export 侧格式保持一致即可。
 */
@Entity(tableName = "import_batch")
data class ImportBatchEntity(
    @PrimaryKey var id: String = "",
    /** 文件名（也是「导入管理」里显示的标题，可重命名）。 */
    var title: String = "",
    /** 导入来源（[dev.shoreninth.rine.transfer.import.ImportSource] 的枚举名）。 */
    var sourceName: String = "",
    /** 导入时间（毫秒）。 */
    var time: Long = 0,
    /** 本批成功导入的笔数。 */
    var count: Int = 0,
    var bookId: Long = 0,
    /** 本批落库的明细 id，逗号分隔（原版 ImportBillEntity.ids）。 */
    var detailIds: String = ""
)
