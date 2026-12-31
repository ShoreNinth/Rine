package dev.shoreninth.rine.budget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import dev.shoreninth.rine.ui.ledgerFormActions
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.databinding.BudgetCreateActivityBinding
import dev.shoreninth.rine.extra.SearchFilterSelectActivity
import dev.shoreninth.rine.extra.TypeIconActivity
import dev.shoreninth.rine.widget.keyboard.KeyboardDialog
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/** 创建或编辑预算和收支目标，设置关联范围与结转规则。 */
class BudgetEditActivity : XxSettingActivity() {

    private lateinit var binding: BudgetCreateActivityBinding
    private lateinit var db: AppDatabase

    private var item: BudgetItemEntity = BudgetItemEntity()
    private var editMode: Boolean = false
    private var loaded: Boolean = false

    override fun initContentView() {
        binding = BudgetCreateActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        db = AppDatabase.get(this)
        val id = intent.getLongExtra(EXTRA_ID, 0L)
        val detailType = intent.getIntExtra(EXTRA_TYPE, 0)
        editMode = id > 0L

        ledgerFormActions(if (editMode) "保存" else if (detailType == 0) "创建预算项目" else "创建目标", save = ::save)
        setupRowClicks()

        lifecycleScope.launch {
            val repository = BudgetRepository.get(this@BudgetEditActivity)
            val bookId = Settings.get(this@BudgetEditActivity).currentBookId
            val exist = if (editMode) db.budgetDao().find(id) else null
            item = exist ?: repository.defaultItem(bookId, detailType)
            loaded = true
            bindAll()
        }
    }

    // ---------------- 渲染 ----------------

    private fun bindAll() {
        applyTypeUi()
        binding.edtName.setText(item.name)
        binding.imgIcon.setImageResource(BudgetListAdapter.budgetIcon(item.icon))
        binding.imgBg.setBackgroundResource(R.drawable.bg_circle)

        val repeatArray = resources.getStringArray(R.array.budget_create_repeat)
        binding.tvRepeat.setText(repeatArray[repeatIndexOf(item)])
        binding.tvRepeat.visibility = if (item.isDefault) View.GONE else View.VISIBLE
        if (item.isDefault) binding.tvRepeat.setOnClickListener(null)
        val custom = !item.isRepeat
        binding.tvStartDate.visibility = if (custom) View.VISIBLE else View.GONE
        binding.tvEndDate.visibility = if (custom) View.VISIBLE else View.GONE
        binding.tvStartDate.setText(formatDate(item.startDate))
        binding.tvEndDate.setText(formatDate(item.endDate))

        binding.tvAmount.setText(AmountUtils.plain(item.amount))
        binding.ckbCarryOver.setCheckedWithoutAnim(item.isCarryOver)
        binding.ckbCarryOver.visibility = if (item.isRepeat) View.VISIBLE else View.GONE
        updateCarryOver()
        updateAmountInfo()

        binding.ckbHome.setCheckedWithoutAnim(item.showHome)
        binding.ckbHide.setCheckedWithoutAnim(item.isHide)
        loadScopeLabels()
    }

    /** 标题、金额行标题与结转副标题按 detailType 区分（原版 BudgetEditActivity.initView）。 */
    private fun applyTypeUi() {
        when (item.detailType) {
            2 -> {
                setActionBarTitle(getString(R.string.budget_balance))
                binding.tvAmount.setTitle(R.string.budget_create_amount_income)
                binding.ckbCarryOver.setSubTitle(R.string.budget_create_carry_over_income)
            }
            1 -> {
                setActionBarTitle(getString(R.string.budget_income))
                binding.tvAmount.setTitle(R.string.budget_create_amount_income)
                binding.tvAmount.setSubTitle("")
                binding.ckbCarryOver.setSubTitle(R.string.budget_create_carry_over_income)
            }
            else -> {
                setActionBarTitle(getString(R.string.budget_speeding))
                binding.tvAmount.setTitle(R.string.budget_create_amount)
                binding.tvAmount.setSubTitle("")
            }
        }
    }

    private fun updateCarryOver() {
        // 原版 q2.d.z：按两位小数取整后 abs 差 >= 0.01
        val visible = item.isCarryOver || BudgetCalc.round(Math.abs(item.carryOverAmount)) >= 0.01
        binding.tvAmountOver.visibility = if (visible) View.VISIBLE else View.GONE
        binding.tvAmountOver.setText(AmountUtils.plain(item.carryOverAmount))
    }

    /** 总额 = 额度 + 自动结转 + 有效预算转移（原版 BudgetEditActivity.updateAmountInfo）。 */
    private fun updateAmountInfo() {
        // 原版 q2.d.A 保留符号、BudgetItemEntity.d() 两位小数汇总
        val transfer = if (!item.isRepeat || System.currentTimeMillis() <= item.transferValidTime) {
            BudgetCalc.round(item.transferAmount)
        } else {
            0.0
        }
        val total = BudgetCalc.totalOf(item)
        if (BudgetCalc.round(Math.abs(total - item.amount)) < 0.01) {
            binding.tvAmountInfo.visibility = View.GONE
            return
        }
        val sb = StringBuilder("总额 ").append(AmountUtils.grouped(total))
        if (BudgetCalc.round(Math.abs(item.carryOverAmount)) >= 0.01) {
            sb.append("  结转 ")
            if (item.carryOverAmount > 0.0) sb.append("+")
            sb.append(AmountUtils.grouped(item.carryOverAmount))
        }
        if (BudgetCalc.round(Math.abs(transfer)) >= 0.01) {
            sb.append("  预算转移 ")
            if (transfer > 0.0) sb.append("+")
            sb.append(transfer)
        }
        binding.tvAmountInfo.visibility = View.VISIBLE
        binding.tvAmountInfo.text = sb.toString()
    }

    private fun loadScopeLabels() {
        lifecycleScope.launch {
            val typeNames = loadSubTypeNames(item.detailType)
            binding.tvType.setText(namesLabel(item.itemTypes, typeNames))
            val accounts = db.accountDao().all().map { it.id to it.name }
            binding.tvAccount.setText(namesLabel(item.accounts, accounts))
            val members = db.memberDao().all().map { it.id to it.name }
            binding.tvMember.setText(namesLabel(item.members, members))
            val shops = db.shopDao().all().map { it.id to it.name }
            binding.tvShop.setText(namesLabel(item.shops, shops))
            val tags = db.tagDao().all().map { it.id to it.name }
            binding.tvTag.setText(namesLabel(item.tags, tags))
        }
    }

    /** 原版 SearchFilterViewModel.getName：逗号拼接，超过 3 项追加「等 N 个」。 */
    private fun namesLabel(ids: List<Long>, names: List<Pair<Long, String>>): String {
        if (ids.isEmpty()) return getString(R.string.detail_type_all)
        // 原版 SearchFilterViewModel.getName：查询只取前 3 个名称，再追加「等N个」
        val picked = ids.take(3).mapNotNull { id -> names.firstOrNull { it.first == id }?.second }
        if (picked.isEmpty()) return ""
        val sb = StringBuilder(picked.joinToString("，"))
        if (ids.size > 3) sb.append("等").append(ids.size).append("个")
        return sb.toString()
    }

    private fun parseAmount(text: String?): Double =
        text.orEmpty().replace(",", "").toDoubleOrNull() ?: 0.0

    private fun formatDate(time: Long): String {
        if (time <= 0L) return getString(R.string.budget_transfer_hint)
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        return String.format(
            Locale.getDefault(), "%d-%02d-%02d",
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    // ---------------- 交互 ----------------

    private fun setupRowClicks() {
        binding.layoutIcon.setOnClickListener {
            if (!loaded) return@setOnClickListener
            TypeIconActivity.startForResult(this, item.icon, REQ_ICON)
        }

        binding.tvRepeat.setOnClickListener {
            if (!loaded || item.isDefault) return@setOnClickListener
            val items = resources.getStringArray(R.array.budget_create_repeat).map { it as CharSequence }
            SimpleDialogs.singleChoice(this, getString(R.string.budget_create_repeat), items, repeatIndexOf(item)) { which ->
                applyRepeat(which)
                bindAll()
            }
        }

        binding.tvStartDate.setOnClickListener {
            if (!loaded) return@setOnClickListener
            SimpleDialogs.pickDate(this, item.startDate) { time ->
                item.startDate = time
                if (item.endDate < time) item.endDate = time
                bindAll()
            }
        }

        binding.tvEndDate.setOnClickListener {
            if (!loaded) return@setOnClickListener
            SimpleDialogs.pickDate(this, item.endDate) { time ->
                item.endDate = time
                bindAll()
            }
        }

        binding.tvAmount.setOnClickListener {
            if (!loaded) return@setOnClickListener
            val dialog = KeyboardDialog(this)
            dialog.setInitValue(AmountUtils.plain(item.amount))
            dialog.setSupportNegative(editMode || item.detailType == 2)
            dialog.setKbOnTextChangeListener { value ->
                binding.tvAmount.setText(value)
                item.amount = parseAmount(value)
                updateAmountInfo()
            }
            dialog.setKbOnConfirmListener { _, _ ->
                item.amount = parseAmount(dialog.getValue())
                binding.tvAmount.setText(AmountUtils.plain(item.amount))
                updateAmountInfo()
            }
            dialog.show()
        }

        binding.tvAmountOver.setOnClickListener {
            if (!loaded) return@setOnClickListener
            val dialog = KeyboardDialog(this)
            dialog.setInitValue(AmountUtils.plain(item.carryOverAmount))
            dialog.setSupportNegative(true)
            dialog.setKbOnTextChangeListener { value ->
                binding.tvAmountOver.setText(value)
                item.carryOverAmount = parseAmount(value)
                updateAmountInfo()
            }
            dialog.setKbOnConfirmListener { _, _ ->
                item.carryOverAmount = parseAmount(dialog.getValue())
                binding.tvAmountOver.setText(AmountUtils.plain(item.carryOverAmount))
                updateAmountInfo()
            }
            dialog.show()
        }

        binding.ckbCarryOver.setOnCheckedChangeListener { _, checked ->
            if (!loaded) return@setOnCheckedChangeListener
            item.isCarryOver = checked
            updateCarryOver()
            updateAmountInfo()
        }
        binding.ckbHome.setOnCheckedChangeListener { _, checked ->
            if (!loaded) return@setOnCheckedChangeListener
            item.showHome = checked
        }
        binding.ckbHide.setOnCheckedChangeListener { _, checked ->
            if (!loaded) return@setOnCheckedChangeListener
            item.isHide = checked
        }

        binding.tvType.setOnClickListener {
            if (!loaded) return@setOnClickListener
            val mode = when (item.detailType) {
                2 -> 3
                1 -> 2
                else -> 1
            }
            SearchFilterSelectActivity.startForResult(
                this, SearchFilterSelectActivity.KIND_TYPE, item.itemTypes.toLongArray(), mode, REQ_TYPE
            )
        }
        binding.tvAccount.setOnClickListener {
            if (!loaded) return@setOnClickListener
            SearchFilterSelectActivity.startForResult(
                this, SearchFilterSelectActivity.KIND_ACCOUNT, item.accounts.toLongArray(), 0, REQ_ACCOUNT
            )
        }
        binding.tvMember.setOnClickListener {
            if (!loaded) return@setOnClickListener
            SearchFilterSelectActivity.startForResult(
                this, SearchFilterSelectActivity.KIND_MEMBER, item.members.toLongArray(), 0, REQ_MEMBER
            )
        }
        binding.tvShop.setOnClickListener {
            if (!loaded) return@setOnClickListener
            SearchFilterSelectActivity.startForResult(
                this, SearchFilterSelectActivity.KIND_SHOP, item.shops.toLongArray(), 0, REQ_SHOP
            )
        }
        binding.tvTag.setOnClickListener {
            if (!loaded) return@setOnClickListener
            SearchFilterSelectActivity.startForResult(
                this, SearchFilterSelectActivity.KIND_TAG, item.tags.toLongArray(), 0, REQ_TAG
            )
        }
    }

    private fun repeatIndexOf(entity: BudgetItemEntity): Int {
        if (!entity.isRepeat) return REPEAT_CUSTOM
        return when (entity.type) {
            BudgetItemEntity.TYPE_YEAR -> 1
            BudgetItemEntity.TYPE_WEEK -> 2
            else -> 0
        }
    }

    private fun applyRepeat(which: Int) {
        when (which) {
            0 -> {
                item.isRepeat = true
                item.type = BudgetItemEntity.TYPE_MONTH
            }
            1 -> {
                item.isRepeat = true
                item.type = BudgetItemEntity.TYPE_YEAR
            }
            2 -> {
                item.isRepeat = true
                item.type = BudgetItemEntity.TYPE_WEEK
            }
            else -> {
                item.isRepeat = false
                item.type = BudgetItemEntity.TYPE_MONTH
                val cal = Calendar.getInstance()
                val year = cal.get(Calendar.YEAR)
                val month = cal.get(Calendar.MONTH)
                val (start, next) = DateUtils.monthRange(year, month, 1)
                if (item.startDate <= 0L) item.startDate = start
                if (item.endDate <= item.startDate) item.endDate = next - 1
            }
        }
    }

    // ---------------- 关联范围 ----------------

    private suspend fun loadSubTypeNames(detailType: Int): List<Pair<Long, String>> {
        val categories = db.categoryDao().all()
        val categoryNames = categories.associate { it.id to (it.name) }
        val subs = db.subCategoryDao().all().filter { sub ->
            when (detailType) {
                0 -> sub.detailType == 0
                1 -> sub.detailType == 1
                else -> true
            }
        }
        return subs.map { sub ->
            val parent = categoryNames[sub.categoryId] ?: ""
            sub.id to (if (parent.isEmpty()) sub.name else parent + "/" + sub.name)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        when (requestCode) {
            REQ_TYPE -> {
                item.itemTypes = data?.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)?.toList() ?: emptyList()
                loadScopeLabels()
            }
            REQ_ACCOUNT -> {
                item.accounts = data?.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)?.toList() ?: emptyList()
                loadScopeLabels()
            }
            REQ_MEMBER -> {
                item.members = data?.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)?.toList() ?: emptyList()
                loadScopeLabels()
            }
            REQ_SHOP -> {
                item.shops = data?.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)?.toList() ?: emptyList()
                loadScopeLabels()
            }
            REQ_TAG -> {
                item.tags = data?.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)?.toList() ?: emptyList()
                loadScopeLabels()
            }
            REQ_ICON -> {
                data?.getStringExtra(TypeIconActivity.RESULT_ICON)?.let { icon ->
                    item.icon = icon
                    binding.imgIcon.setImageResource(BudgetListAdapter.budgetIcon(icon))
                }
            }
        }
    }

    // ---------------- 保存 ----------------

    private var saving = false

    private fun save() {
        if (saving) return
        if (!loaded) return
        val name = binding.edtName.text?.toString()?.trim() ?: ""
        if (name.isEmpty()) {
            toast(getString(R.string.budget_create_tip_name))
            return
        }
        item.name = name

        saving = true
        lifecycleScope.launch {
            val repository = BudgetRepository.get(this@BudgetEditActivity)
            val bookId = Settings.get(this@BudgetEditActivity).currentBookId
            item.bookId = bookId
            if (item.order == 0L) item.order = System.currentTimeMillis()
            val all = repository.all(bookId)

            if (all.any { it.id != item.id && it.detailType == item.detailType && it.name == name }) {
                toast(getString(R.string.budget_create_tip_name2))
                return@launch
            }
            if (item.itemTypes.isEmpty() && item.accounts.isEmpty() && item.members.isEmpty() &&
                item.shops.isEmpty() && item.tags.isEmpty()
            ) {
                toast(getString(R.string.budget_create_tip_type))
                return@launch
            }
            if (item.icon.isNullOrEmpty()) {
                toast(getString(R.string.budget_create_tip_icon))
                return@launch
            }
            if (!item.isRepeat) {
                if (item.startDate <= 0L) {
                    toast(getString(R.string.budget_create_tip_start))
                    return@launch
                }
                if (item.endDate <= 0L) {
                    toast(getString(R.string.budget_create_tip_end))
                    return@launch
                }
                if (item.startDate >= item.endDate) {
                    toast(getString(R.string.budget_create_tip_date))
                    return@launch
                }
            }
            if (item.showHome) {
                // 原版查询只按书 + showHome，不分预算类型
                val shown = all.count { it.showHome }
                if (shown >= BudgetItemEntity.MAX_SHOW_HOME_COUNT) {
                    toast(getString(R.string.budget_show_home_tip, BudgetItemEntity.MAX_SHOW_HOME_COUNT))
                    return@launch
                }
            }
            if (!editMode && item.detailType != 2 && item.amount <= 0.0) {
                toast(getString(R.string.budget_create_tip_amount))
                return@launch
            }
            repository.save(item)
            finish()
        }.invokeOnCompletion { saving = false }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val EXTRA_ID = "init"
        private const val EXTRA_TYPE = "init2"
        private const val REPEAT_CUSTOM = 3
        private const val REQ_TYPE = 0
        private const val REQ_ICON = 1
        private const val REQ_ACCOUNT = 2
        private const val REQ_MEMBER = 3
        private const val REQ_SHOP = 4
        private const val REQ_TAG = 5

        /** 编辑已有预算。 */
        fun start(context: Context, id: Long) {
            val intent = Intent(context, BudgetEditActivity::class.java)
            intent.putExtra(EXTRA_ID, id)
            context.startActivity(intent)
        }

        /** 新建预算（detailType：0 支出预算 / 1 收入目标 / 2 结余目标）。 */
        fun startCreate(context: Context, detailType: Int) {
            val intent = Intent(context, BudgetEditActivity::class.java)
            intent.putExtra(EXTRA_ID, 0L)
            intent.putExtra(EXTRA_TYPE, detailType)
            context.startActivity(intent)
        }
    }
}
