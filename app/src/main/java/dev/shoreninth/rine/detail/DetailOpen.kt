package dev.shoreninth.rine.detail

import android.content.Context
import android.widget.Toast
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.CycleListActivity
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.detail.extra.InstallmentDetailActivity
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 明细点击的统一入口，复刻原版 `DetailCreateStarter`：
 *
 * - 「优先查看关联明细」（原版 `click_detail_to_link`，我们叫 `linkPriority`）开启，
 *   且该笔所属关联组**未删除的笔数 ≥ 2** → 进关联组页；
 * - 否则进编辑页。
 *
 * 注意：原版判定的是「组内有效笔数 ≥ 2」而不是「link 存在」，组里只剩 1 笔时要回落编辑页。
 */
object DetailOpen {

    fun open(context: Context, detail: DetailEntity) {
        // 原版 DetailCreateStarter.startToEdit：系统明细（detailType==4）不允许直接进编辑页。
        if (detail.detailType == DetailEntity.TYPE_SYSTEM) {
            when {
                detail.from == DetailEntity.FROM_REFUND -> {
                    // 退款原单：提示「进入原账单明细」，并用 cycleId 打开原账单
                    Toast.makeText(context, R.string.detail_refund_raw, Toast.LENGTH_SHORT).show()
                    if (detail.cycleId > 0L) DetailCreateActivity.startEdit(context, detail.cycleId)
                    return
                }
                detail.from == DetailEntity.FROM_CYCLE && detail.cycleId > 0L &&
                    detail.itemTypeName == "账单分期" && context !is CycleListActivity -> {
                    // 账单分期生成的系统明细：在周期列表之外点开时进分期详情
                    InstallmentDetailActivity.start(context, detail.cycleId)
                    return
                }
                else -> {
                    Toast.makeText(context, R.string.detail_system_tip, Toast.LENGTH_SHORT).show()
                    return
                }
            }
        }
        val app = context.applicationContext
        val settings = Settings.get(app)
        if (!settings.linkPriority || detail.linkId <= 0L) {
            DetailCreateActivity.startEdit(context, detail.id)
            return
        }
        CoroutineScope(Dispatchers.Main).launch {
            val linkId = detail.linkId
            val count = try {
                AppDatabase.get(app).detailDao().countByLink(linkId)
            } catch (e: Exception) {
                0L
            }
            if (count >= 2L) {
                DetailListActivity.startLink(context, linkId, detail.id)
            } else {
                DetailCreateActivity.startEdit(context, detail.id)
            }
        }
    }
}
