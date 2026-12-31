package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 报表小结（原版 entity/ChartSummaryEntity，ObjectBox 实体）。
 *
 * 原版字段：key = 报表标题（如「2026年11月」，由 ChartViewModel.getTitle() 生成）、
 * value = 小结正文、time = 保存时间（毫秒）、bookId = 所属账本。
 * 一个账本一个月只存一条（原版 ChartViewModel.loadChartSummary 按 key + bookId 查），
 * 弹窗里「当前日期 / 编辑于」就用这里的 time 渲染（chart_summary_subtitle*）。
 */
@Entity(tableName = "chart_summary")
data class ChartSummaryEntity(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0L,
    var key: String? = null,
    var value: String? = null,
    var time: Long = 0L,
    var bookId: Long = 0L
)
