package dev.shoreninth.rine.extra

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.account.AccountTypes
import dev.shoreninth.rine.bx.BxFormat
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SwitchPreference
import dev.shoreninth.rine.ui.WindowDropdownPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal data class BalancePoint(val date: String, val sum: Double, val change: Double)
internal data class AccountShare(val name: String, val type: String, val amount: Double)

private data class AccountReport(
    val assets: List<AccountShare>,
    val debts: List<AccountShare>,
    val monthly: List<BalancePoint>,
    val yearly: List<BalancePoint>
)

class AccountChartActivity : LedgerPage() {
    private val database by lazy { AppDatabase.get(this) }
    private var report by mutableStateOf<AccountReport?>(null)
    private var showAssets by mutableStateOf(true)
    private var showDebt by mutableStateOf(true)
    private var assetsByType by mutableStateOf(false)
    private var debtByType by mutableStateOf(false)
    private var yearMode by mutableStateOf(false)
    private var pieCount by mutableIntStateOf(6)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            showAssets = ExtraConfig.getBoolean(database, ExtraKeys.CHART_SHOW_ASSETS, true)
            showDebt = ExtraConfig.getBoolean(database, ExtraKeys.CHART_SHOW_DEBT, true)
            assetsByType = ExtraConfig.getBoolean(database, ExtraKeys.CHART_ASSETS_BY_TYPE, false)
            debtByType = ExtraConfig.getBoolean(database, ExtraKeys.CHART_DEBT_BY_TYPE, false)
            yearMode = ExtraConfig.getBoolean(database, ExtraKeys.CHART_YEAR_DATA, false)
            pieCount = ExtraConfig.getInt(database, ExtraKeys.CHART_PIE_COUNT, 6).coerceIn(5, 10)
            report = withContext(Dispatchers.IO) { loadReport() }
        }
    }

    private fun saveOption(key: String, enabled: Boolean) {
        lifecycleScope.launch { ExtraConfig.putBoolean(database, key, enabled) }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val data = report
        var settingsOpen by rememberSaveable { mutableStateOf(false) }
        val hidden = Settings.get(this).hideAmount
        Page(getString(R.string.account_chart_label), actions = {
            IconButton(onClick = { if (data != null) settingsOpen = true }) {
                Icon(painterResource(R.drawable.ic_ui_tune), "报表设置", Modifier.size(24.dp))
            }
        }) {
            if (data == null) return@Page
            if (showAssets) item("assets") {
                CompositionCard(data.assets, debt = false, assetsByType, pieCount, hidden) {
                    assetsByType = it
                    saveOption(ExtraKeys.CHART_ASSETS_BY_TYPE, it)
                }
            }
            if (showDebt) item("debts") {
                CompositionCard(data.debts, debt = true, debtByType, pieCount, hidden) {
                    debtByType = it
                    saveOption(ExtraKeys.CHART_DEBT_BY_TYPE, it)
                }
            }
            item("trend") {
                NetAssetCard(if (yearMode) data.yearly else data.monthly, yearMode, hidden) {
                    yearMode = it
                    saveOption(ExtraKeys.CHART_YEAR_DATA, it)
                }
            }
        }
        if (settingsOpen && data != null) {
            val sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
            )
            ModalBottomSheet(onDismissRequest = { settingsOpen = false }, sheetState = sheetState) {
                Text("报表设置", Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                    color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                LedgerCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    SwitchPreference(title = "资产构成", checked = showAssets, onCheckedChange = {
                        showAssets = it
                        saveOption(ExtraKeys.CHART_SHOW_ASSETS, it)
                    })
                    SwitchPreference(title = "负债构成", checked = showDebt, onCheckedChange = {
                        showDebt = it
                        saveOption(ExtraKeys.CHART_SHOW_DEBT, it)
                    })
                    WindowDropdownPreference(title = "环图最多显示", items = (5..10).map { "$it 项" },
                        selectedIndex = pieCount - 5, onSelectedIndexChange = { index ->
                            val count = index + 5
                            pieCount = count
                            lifecycleScope.launch { ExtraConfig.putInt(database, ExtraKeys.CHART_PIE_COUNT, count) }
                        })
                }
                FilledTonalButton(onClick = { settingsOpen = false },
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("完成", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    /** 从同一份账单快照计算月、年趋势。切换维度仅更改展示，避免反复读取余额。 */
    private suspend fun loadReport(): AccountReport {
        val store = ExtraAccountStore(database)
        val typeNames = ExtraAccountTypes.names(this, database)
        val accounts = store.accounts().filter { it.isRecordNetAssets }
        val netIds = accounts.mapTo(HashSet()) { it.id }
        val details = store.details().filter {
            !it.isDelete && !it.isPre && (it.accountId in netIds || it.account2Id in netIds)
        }
        val assets = mutableListOf<AccountShare>()
        val debts = mutableListOf<AccountShare>()
        for ((account, balance) in store.rows(accounts, details)) {
            val type = typeNames[account.type] ?: account.name
            if (balance < 0 && (AccountTypes.isCredit(account.type) || AccountTypes.isBorrow(account.type))) {
                debts.add(AccountShare(account.name, type, -balance))
            } else {
                assets.add(AccountShare(account.name, type, balance))
            }
        }
        if (Settings.get(this).bxInclude) {
            val pending = details.filter {
                it.detailType == DetailEntity.TYPE_SPEEDING && it.bx == DetailEntity.BX_WAIT && it.accountId in netIds
            }
            if (pending.isNotEmpty()) {
                val title = getString(R.string.bx_wait)
                assets.add(AccountShare(title, title, AccountRepository.round(pending.sumOf { BxFormat.bxRemain(it) })))
            }
        }
        val now = System.currentTimeMillis()
        val sorted = details.filter { it.time <= now }.sortedBy { it.time }
        return AccountReport(assets, debts,
            buildPoints(sorted, netIds, now, yearMode = false),
            buildPoints(sorted, netIds, now, yearMode = true))
    }

    private fun buildPoints(
        sorted: List<DetailEntity>, netIds: Set<Long>, now: Long, yearMode: Boolean
    ): List<BalancePoint> {
        if (sorted.isEmpty()) return emptyList()
        val period = if (yearMode) Calendar.YEAR else Calendar.MONTH
        val format = SimpleDateFormat(if (yearMode) "yyyy年" else "yyyy年M月", Locale.CHINA)
        val calendar = Calendar.getInstance().apply {
            timeInMillis = now
            if (yearMode) set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // 以当期为终点截取最近 240 期。更早的交易仍然参与期初余额计算。
        val ends = mutableListOf(now)
        while (calendar.timeInMillis > sorted.first().time && ends.size < MAX_PERIODS) {
            ends.add(calendar.timeInMillis - 1L)
            calendar.add(period, -1)
        }
        val balances = HashMap<Long, Double>()
        var index = 0
        fun balanceAt(end: Long): Double {
            while (index < sorted.size && sorted[index].time <= end) {
                applyNetAsset(balances, sorted[index++], netIds)
            }
            return AccountRepository.round(balances.values.sum())
        }
        var previous = balanceAt(calendar.timeInMillis - 1L)
        return ends.asReversed().map { end ->
            val sum = balanceAt(end)
            val change = AccountRepository.round(sum - previous)
            previous = sum
            BalancePoint(format.format(Date(end)), sum, change)
        }
    }

    private fun applyNetAsset(
        balances: MutableMap<Long, Double>,
        detail: DetailEntity,
        netIds: Set<Long>
    ) {
        val amount = if (detail.accountAmount != 0.0) detail.accountAmount else detail.amount
        val amount2 = if (detail.accountAmount2 != 0.0) detail.accountAmount2 else detail.amount
        when (detail.detailType) {
            DetailEntity.TYPE_INCOME -> if (detail.accountId in netIds) {
                addTo(balances, detail.accountId, amount)
            }
            DetailEntity.TYPE_SPEEDING -> if (detail.accountId in netIds) {
                addTo(balances, detail.accountId, -amount)
            }
            DetailEntity.TYPE_TRANSFER, DetailEntity.TYPE_BORROW -> {
                if (detail.accountId in netIds) addTo(balances, detail.accountId, -amount)
                if (detail.account2Id in netIds) addTo(balances, detail.account2Id, amount2)
            }
            DetailEntity.TYPE_SYSTEM -> if (detail.accountId in netIds) {
                addTo(balances, detail.accountId, amount)
            }
        }
    }

    private fun addTo(balances: MutableMap<Long, Double>, key: Long, value: Double) {
        balances[key] = (balances[key] ?: 0.0) + value
    }

    companion object {
        private const val MAX_PERIODS = 240

        fun start(context: Context) {
            context.startActivity(Intent(context, AccountChartActivity::class.java))
        }
    }
}
