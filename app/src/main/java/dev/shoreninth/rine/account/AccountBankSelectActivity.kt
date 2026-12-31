package dev.shoreninth.rine.account

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.SearchView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.databinding.AccountTypeListItemBinding
import dev.shoreninth.rine.databinding.AccountTypeSelectActivityBinding

/**
 * 新增账户 - 选择银行 / 机构（原版 account/AccountBankSelectActivity）。
 *
 * 原版流程：添加账户 -> 选账户类型 -> 选银行/机构 -> 账户表单。
 * 表单里的「账户图标」也复用本页（iconOnly 模式）挑选银行图标。
 */
class AccountBankSelectActivity : XxActivity() {

    private lateinit var binding: AccountTypeSelectActivityBinding
    private lateinit var adapter: BankAdapter
    private var type: Int = 0
    private var typeName: String = ""
    private var iconOnly: Boolean = false
    private var all: List<AccountBankItem> = emptyList()
    private var query: String = ""

    override fun initContentView() {
        binding = AccountTypeSelectActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        type = intent.getIntExtra(EXTRA_TYPE, 0)
        typeName = intent.getStringExtra(EXTRA_TYPE_NAME).orEmpty()
        if (typeName.isEmpty()) typeName = AccountTypes.nameOf(this, type)
        iconOnly = intent.getBooleanExtra(EXTRA_ICON_ONLY, false)
        val title = if (iconOnly) {
            getString(R.string.account_icon)
        } else {
            getString(R.string.account_create_title, typeName)
        }
        toolbar.title = title
        setActionBarTitle(title)

        // 图标模式：原版 AccountIconActivity 的分组（通用 + 互联网 + 银行）
        all = if (iconOnly) AccountBanks.iconItems(this) else AccountBanks.items(this, type)
        adapter = BankAdapter(ArrayList(all)) { item -> onPicked(item) }
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.addItemDecoration(
            AccountItemSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        binding.rvList.setHasFixedSize(true)
        binding.rvList.adapter = adapter
    }

    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_search_view, menu)
        for (i in 0 until menu.size()) {
            val view = menu.getItem(i).actionView as? SearchView ?: continue
            view.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String?): Boolean = false
                override fun onQueryTextChange(newText: String?): Boolean {
                    filter(newText.orEmpty())
                    return true
                }
            })
        }
        return true
    }

    private fun filter(keyword: String) {
        query = keyword.trim()
        // 原版过滤保留末尾「自定义」行，点它时用搜索词作为账户名
        val list = if (query.isEmpty()) all else all.filter {
            it.name.contains(query) || it.name == "自定义"
        }
        adapter.update(list)
    }

    private fun onPicked(item: AccountBankItem) {
        if (iconOnly) {
            val data = Intent()
                .putExtra(EXTRA_RESULT_ICON, item.iconRes)
                .putExtra(EXTRA_RESULT_NAME, item.name)
            setResult(Activity.RESULT_OK, data)
            finish()
            return
        }
        val custom = item.name == "自定义"
        val name = if (custom) query else item.name
        AccountEditActivity.start(this, type, item.iconRes, name, typeName)
        finish()
    }

    private class BankAdapter(
        private val items: MutableList<AccountBankItem>,
        private val onClick: (AccountBankItem) -> Unit
    ) : RecyclerView.Adapter<BankAdapter.Holder>() {

        class Holder(val binding: AccountTypeListItemBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(AccountTypeListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.binding.tvName.text = item.name
            holder.binding.imgIcon.setImageResource(item.iconRes)
            holder.binding.tvSubName.visibility = View.GONE
            holder.binding.root.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size

        fun update(list: List<AccountBankItem>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }
    }

    companion object {
        private const val EXTRA_TYPE = "init"
        private const val EXTRA_TYPE_NAME = "init2"
        private const val EXTRA_ICON_ONLY = "icon_only"
        const val EXTRA_RESULT_ICON = "icon"
        const val EXTRA_RESULT_NAME = "name"

        fun start(context: Context, type: Int, typeName: String) {
            val intent = Intent(context, AccountBankSelectActivity::class.java)
                .putExtra(EXTRA_TYPE, type)
                .putExtra(EXTRA_TYPE_NAME, typeName)
            context.startActivity(intent)
        }

        fun iconPicker(context: Context, type: Int): Intent =
            Intent(context, AccountBankSelectActivity::class.java)
                .putExtra(EXTRA_TYPE, type)
                .putExtra(EXTRA_ICON_ONLY, true)
    }
}
