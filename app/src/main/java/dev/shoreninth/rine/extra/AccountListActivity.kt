package dev.shoreninth.rine.extra

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.widget.Toast
import androidx.appcompat.widget.SearchView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountDetailActivity
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.AccountManageActivityBinding
import kotlinx.coroutines.launch

/**
 * 账户列表 / 隐藏账户（原版 AccountListActivity + account_manage_activity.xml +
 * account_list_activity_header.xml）。
 *
 * - `start(context, true)`：只列隐藏账户，点击即取消隐藏；
 * - `start(context, false)`：全部账户（同类账户分组 + 分组合计），点击进账户详情；
 * - 顶部 SearchView 按名称过滤；长按切换隐藏状态。
 */
class AccountListActivity : XxActivity() {

    private lateinit var binding: AccountManageActivityBinding
    private lateinit var adapter: ExtraAccountListAdapter

    private var onlyHidden = true
    private var searchView: SearchView? = null
    private var rows: List<ExtraAccountRow> = emptyList()
    private var typeNames: Map<Int, String> = emptyMap()
    /** 分组顺序（原版 AccountGroupEntity.order，存在 app_config 的 GROUP_ORDER）。 */
    private var groupOrder: List<Int> = emptyList()
    private var hideAmount = false
    private val collapsed = mutableSetOf<Int>()
    private var query: String = ""
    private var resumedOnce = false

    private val database: AppDatabase get() = AppDatabase.get(this)
    private val store: ExtraAccountStore get() = ExtraAccountStore(database)

    override fun initContentView() {
        binding = AccountManageActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        onlyHidden = intent.getBooleanExtra(EXTRA_ONLY_HIDDEN, true)
        supportActionBar?.title =
            getString(if (onlyHidden) R.string.account_hidden else R.string.menu_account)
        binding.emptyView.setText(
            if (onlyHidden) R.string.account_hide_empty_tip else R.string.account_empty_tip
        )
        binding.rvList.layoutManager = LinearLayoutManager(this)
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        // 列表常驻 1 个表头项，所以空态阈值是 1
        binding.rvList.setEmptyView(binding.emptyView, 1)
        adapter = ExtraAccountListAdapter(
            onClick = ::onAccountClick,
            onGroupClick = if (onlyHidden) null else ::onGroupClick
        )
        binding.rvList.adapter = adapter
        hideAmount = Settings.get(this).flag(KEY_HIDE_AMOUNT)
        lifecycleScope.launch { load() }
    }

    override fun onResume() {
        super.onResume()
        // 首次 onResume 紧跟着 onCreate 的加载，跳过以免重复查询
        if (!resumedOnce) {
            resumedOnce = true
            return
        }
        if (this::binding.isInitialized) lifecycleScope.launch { load() }
    }

    // ---------------- 菜单（搜索） ----------------

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_search_view, menu)
        val view = menu.findItem(R.id.action_search)?.actionView as? SearchView ?: return true
        searchView = view
        view.queryHint = getString(R.string.account_sort_search)
        view.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false
            override fun onQueryTextChange(newText: String?): Boolean {
                this@AccountListActivity.query = newText?.trim().orEmpty()
                render()
                return true
            }
        })
        // 只有「隐藏账户」页才默认收起搜索框（与原版一致）
        if (!onlyHidden) view.isIconified = false
        return true
    }

    // ---------------- 数据 ----------------

    private suspend fun load() {
        val db = database
        typeNames = ExtraAccountTypes.names(this, db)
        // 分组顺序与原版一致：取 app_config 的 GROUP_ORDER（原版 AccountGroupEntity.order），首页同样口径
        groupOrder = ExtraAccountTypes.loadGroupOrder(db)
        rows = store.sortRows(store.rows(), store.sortMode())
        render()
    }

    private fun render() {
        val groups = buildGroups()
        val visible = groups.flatMap { it.rows }
        val sum = AccountRepositorySum.of(visible)
        val headerText = getString(
            R.string.account_list_info,
            visible.size,
            if (hideAmount) getString(R.string.account_hide_amount)
            else AmountUtils.grouped(sum)
        )
        adapter.submit(groups, headerText, hideAmount)
    }

    private fun buildGroups(): List<ExtraAccountGroup> {
        if (query.isNotEmpty()) {
            val matched = rows.filter { it.account.name.contains(query, ignoreCase = true) }
            if (matched.isEmpty()) return emptyList()
            return listOf(ExtraAccountGroup(-2, "搜索结果", matched))
        }
        if (onlyHidden) {
            // 原版 AccountManageViewModel.mShowType=3 只查 isHide=true，随后仍按 account.type 建组
            // （AccountManageViewModel.java:87-101、113-151），组名用类型名，隐藏组没有特殊合并。
            val hidden = rows.filter { it.account.isHide }
            if (hidden.isEmpty()) return emptyList()
            val map = LinkedHashMap<Int, MutableList<ExtraAccountRow>>()
            hidden.forEach { row -> map.getOrPut(row.account.type) { mutableListOf() }.add(row) }
            return ExtraAccountTypes.sortGroups(map.keys.toList(), groupOrder).map { type ->
                ExtraAccountGroup(
                    type = type,
                    name = typeNames[type] ?: getString(R.string.account_type_custom),
                    rows = map.getValue(type),
                    expanded = !collapsed.contains(type)
                )
            }
        }
        val normal = rows.filterNot { it.account.isHide }
        val map = LinkedHashMap<Int, MutableList<ExtraAccountRow>>()
        normal.forEach { row -> map.getOrPut(row.account.type) { mutableListOf() }.add(row) }
        val result = ArrayList<ExtraAccountGroup>(map.size + 1)
        ExtraAccountTypes.sortGroups(map.keys.toList(), groupOrder).forEach { type ->
            val list = map[type] ?: return@forEach
            result.add(
                ExtraAccountGroup(
                    type = type,
                    name = typeNames[type] ?: getString(R.string.account_type_custom),
                    rows = list,
                    expanded = !collapsed.contains(type)
                )
            )
        }
        val hidden = rows.filter { it.account.isHide }
        if (hidden.isNotEmpty()) {
            result.add(
                ExtraAccountGroup(
                    -1,
                    getString(R.string.account_hidden),
                    hidden,
                    !collapsed.contains(-1)
                )
            )
        }
        return result
    }

    // ---------------- 交互 ----------------

    private fun onGroupClick(group: ExtraAccountGroup) {
        if (group.type < 0) return
        if (!collapsed.remove(group.type)) collapsed.add(group.type)
        render()
    }

    private fun onAccountClick(row: ExtraAccountRow) {
        if (onlyHidden) {
            toggleHide(row)
            return
        }
        AccountDetailActivity.start(this, row.account)
    }

    /** 长按：隐藏 / 显示（对应原版 account_hidden_menu / account_hidden_cancel）。 */
    private fun toggleHide(row: ExtraAccountRow) {
        lifecycleScope.launch {
            val target = !row.account.isHide
            store.setHide(row.account, target)
            toast(
                if (target) getString(R.string.account_hidden_tip_hide)
                else getString(R.string.account_hidden_tip_show)
            )
            load()
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val EXTRA_ONLY_HIDDEN = "init"

        /** 金额隐身开关（与 AccountFragment 共用同一个 flag）。 */
        private const val KEY_HIDE_AMOUNT = "hide_account_amount"

        /** 隐藏账户列表。 */
        fun start(context: Context, onlyHidden: Boolean) {
            context.startActivity(createIntent(context, onlyHidden))
        }

        fun createIntent(context: Context, onlyHidden: Boolean): Intent =
            Intent(context, AccountListActivity::class.java)
                .putExtra(EXTRA_ONLY_HIDDEN, onlyHidden)
    }
}
