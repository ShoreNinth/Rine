package dev.shoreninth.rine.auto

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.widget.CommonLinearLayoutManager
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.core.util.CategoryIconBinder
import dev.shoreninth.rine.data.repo.bookIdMatches
import dev.shoreninth.rine.main.entry.EntryCategoryPicker
import dev.shoreninth.rine.core.widget.WidgetUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.extra.ExtraBookCover
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.databinding.AutoDefaultTypeActivityBinding
import dev.shoreninth.rine.databinding.AutoDefaultTypeItemBinding
import kotlinx.coroutines.launch

/** 自动记账按账本单独设置默认支出、收入小类，未选择时用 0 表示。 */
class AutoDefaultTypeActivity : XxActivity() {

    private lateinit var binding: AutoDefaultTypeActivityBinding
    private lateinit var adapter: BookAdapter

    override fun initContentView() {
        binding = AutoDefaultTypeActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.auto_type_setting)
        binding.tipView.autoVisibility("auto_default_type_tip")
        adapter = BookAdapter(onSpeeding = { book -> showTypeDialog(book, 0) },
            onIncome = { book -> showTypeDialog(book, 1) })
        binding.rvList.layoutManager = CommonLinearLayoutManager(this)
        binding.rvList.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@AutoDefaultTypeActivity)
            val books = db.accountBookDao().all()
            val subs = db.subCategoryDao().all()
            val subById = subs.associateBy { it.id }
            val rows = books.map { book ->
                BookRow(
                    book = book,
                    speeding = subById[book.defSpeeding]?.takeIf { it.detailType == 0 && bookIdMatches(it.bookId, book.id) && !it.isDelete },
                    income = subById[book.defIncome]?.takeIf { it.detailType == 1 && bookIdMatches(it.bookId, book.id) && !it.isDelete }
                )
            }
            adapter.submit(rows)
        }
    }

    private fun showTypeDialog(book: AccountBookEntity, detailType: Int) {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@AutoDefaultTypeActivity)
            val categories = db.categoryDao().all()
                .filter { bookIdMatches(it.bookId, book.id) && it.detailType == detailType && !it.isDelete }
            val subs = db.subCategoryDao().all()
                .filter { bookIdMatches(it.bookId, book.id) && it.detailType == detailType && !it.isDelete }
            val currentId = if (detailType == 0) book.defSpeeding else book.defIncome
            val parent = subs.find { it.id == currentId }?.categoryId ?: 0L
            fun save(selected: Long) {
                lifecycleScope.launch {
                    val target = db.accountBookDao().find(book.id) ?: return@launch
                    val updated = if (detailType == 0) target.copy(defSpeeding = selected)
                    else target.copy(defIncome = selected)
                    db.accountBookDao().update(updated)
                    load()
                }
            }
            if (isFinishing || isDestroyed) return@launch
            EntryCategoryPicker(this@AutoDefaultTypeActivity, detailType, categories, subs, parent, currentId,
                onPick = { _, sub -> sub?.let { save(it.id) } },
                clearDefault = { save(0L) }
            ).show()
        }
    }

    private data class BookRow(
        val book: AccountBookEntity,
        val speeding: SubCategoryEntity?,
        val income: SubCategoryEntity?
    )

    private class BookAdapter(
        private val onSpeeding: (AccountBookEntity) -> Unit,
        private val onIncome: (AccountBookEntity) -> Unit
    ) : RecyclerView.Adapter<BookAdapter.Holder>() {

        private val items = mutableListOf<BookRow>()

        fun submit(rows: List<BookRow>) {
            items.clear()
            items.addAll(rows)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(AutoDefaultTypeItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = items[position]
            holder.bind(row, onSpeeding, onIncome)
        }

        class Holder(private val binding: AutoDefaultTypeItemBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(
                row: BookRow,
                onSpeeding: (AccountBookEntity) -> Unit,
                onIncome: (AccountBookEntity) -> Unit
            ) {
                val context = binding.root.context
                // 原版：封面行保持显示，封面走 utils.b.m（这里用同口径的 ExtraBookCover）
                ExtraBookCover.load(context, row.book.icon, binding.imgCover)
                binding.tvName.text = row.book.name

                val speeding = row.speeding
                if (speeding == null) {
                    binding.tvNameSpeeding.setText(R.string.auto_default_type_speeding_none)
                    binding.tvNameSpeeding.setTextColor(WidgetUtils.colorOnSurfaceVariant(context))
                    binding.imgIconSpeeding.visibility = View.GONE
                } else {
                    binding.tvNameSpeeding.text = speeding.name
                    binding.tvNameSpeeding.setTextColor(WidgetUtils.colorPrimary(context))
                    binding.imgIconSpeeding.visibility = View.VISIBLE
                    CategoryIconBinder.bind(binding.imgIconSpeeding, speeding.icon,
                        CategoryIcon.ofOrNull(speeding.icon) ?: CategoryIcon.ofSubItem(speeding.name))
                }

                val income = row.income
                if (income == null) {
                    binding.tvNameIncome.setText(R.string.auto_default_type_income_none)
                    binding.tvNameIncome.setTextColor(WidgetUtils.colorOnSurfaceVariant(context))
                    binding.imgIconIncome.visibility = View.GONE
                } else {
                    binding.tvNameIncome.text = income.name
                    binding.tvNameIncome.setTextColor(WidgetUtils.colorPrimary(context))
                    binding.imgIconIncome.visibility = View.VISIBLE
                    CategoryIconBinder.bind(binding.imgIconIncome, income.icon,
                        CategoryIcon.ofOrNull(income.icon) ?: CategoryIcon.ofSubItem(income.name))
                }

                binding.layoutSpeeding.setOnClickListener { onSpeeding(row.book) }
                binding.layoutIncome.setOnClickListener { onIncome(row.book) }
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, AutoDefaultTypeActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
