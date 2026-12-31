package dev.shoreninth.rine.scheme

import android.content.Context
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.CycleEntity.Companion.isEnded
import dev.shoreninth.rine.data.entity.DetailEntity

/**
 * 快捷入口磁贴的动态数量（原版 t3/d.java:89-128、t3/i.java:33-46、t3/j.java:33-46）。
 *
 * 原版磁贴名不是固定文案：还有待办时会变成
 * - 报销管理 → 「%d笔待报」([R.string.home_bx])
 * - 应收款 → 「%d笔应收」([R.string.home_pre_income])
 * - 应付款 → 「%d笔应付」([R.string.home_pre_speeding])
 * - 周期记账 → 「N个任务」（原版直接拼字符串，没有资源）
 * 数量为 0 时回落到原本的固定名称。
 */
object QuickEntryCounts {

    /** 一次查全首页可能用到的计数，避免逐个入口查库（首页/快捷入口页共用）。 */
    data class Counts(
        val bxWait: Long = 0,
        val preIncome: Long = 0,
        val preSpeeding: Long = 0,
        val cycleTasks: Int = 0
    )

    suspend fun load(context: Context): Counts {
        val db = AppDatabase.get(context)
        val bookId = Settings.get(context).currentBookId.takeIf { it > 0L }
            ?: db.accountBookDao().all().firstOrNull()?.id
            ?: return Counts()
        val bx = runCatching { db.detailDao().countBxWait(bookId) }.getOrDefault(0L)
        val income = runCatching { db.detailDao().countPre(bookId, DetailEntity.TYPE_INCOME) }.getOrDefault(0L)
        val speeding = runCatching { db.detailDao().countPre(bookId, DetailEntity.TYPE_SPEEDING) }.getOrDefault(0L)
        val cycles = runCatching {
            db.cycleDao().listActive(bookId).count { !it.isEnded() }
        }.getOrDefault(0)
        return Counts(bx, income, speeding, cycles)
    }

    /**
     * 磁贴显示名：有计数时用带数量的文案，否则用 [QuickEntryDefs] 里的固定名。
     * 模板等没有动态计数的入口直接返回固定名。
     */
    fun title(context: Context, id: Int, counts: Counts): String = when (id) {
        7 -> if (counts.bxWait > 0) {
            context.getString(R.string.home_bx, counts.bxWait)
        } else {
            QuickEntryDefs.name(context, id)
        }

        6 -> if (counts.preIncome > 0) {
            context.getString(R.string.home_pre_income, counts.preIncome)
        } else {
            QuickEntryDefs.name(context, id)
        }

        5 -> if (counts.preSpeeding > 0) {
            context.getString(R.string.home_pre_speeding, counts.preSpeeding)
        } else {
            QuickEntryDefs.name(context, id)
        }

        4 -> if (counts.cycleTasks > 0) {
            // 原版 t3/d.java:123 直接拼 "个任务"，没有走资源
            counts.cycleTasks.toString() + "个任务"
        } else {
            QuickEntryDefs.name(context, id)
        }

        else -> QuickEntryDefs.name(context, id)
    }
}
