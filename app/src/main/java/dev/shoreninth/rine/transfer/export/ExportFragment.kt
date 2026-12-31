package dev.shoreninth.rine.transfer.export

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.setting.SettingNav
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.base.XxFragment
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.databinding.SettingExportFragmentBinding
import dev.shoreninth.rine.databinding.SettingExportFragmentSettingBinding
import dev.shoreninth.rine.transfer.TransferPrefs
import dev.shoreninth.rine.transfer.TransferUi
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 账单导出页（原版 `setting/export/ExportFragment`，布局 setting_export_fragment.xml）。
 *
 * 页面结构与选项逐项对齐原版：
 * - 「导出账本」：默认「全部账本」，点开账本列表（含「全部账本」）
 * - 时间范围：本月 / 本年 / 全部 / 自定义（默认「全部」；自定义时出现起止日期 Chip）
 * - 「导出为Excel」：导出成功后弹「导出成功！」+ 保存路径 + 「分享文件 / 取消」
 * - 「高级设置」：原版底部弹窗（tip + 导出的字段 + 账单图片 + 图片提示）
 */
class ExportFragment : XxFragment<SettingExportFragmentBinding>() {

    private lateinit var prefs: TransferPrefs
    private lateinit var db: AppDatabase

    private var books: List<AccountBookEntity> = emptyList()

    /** 导出账本，0 = 全部账本（原版默认 `chart_all_book`）。 */
    private var bookId: Long = 0L

    /** 是否导出全部时间（原版 mAll，默认 true）。 */
    private var allTime: Boolean = true

    private var startDay: Long = 0L
    private var endDay: Long = 0L
    private var exporting: Boolean = false

    private var settingDialog: BottomSheetDialog? = null

    /** Android 9 及以下导出到公共 Documents 目录前请求写权限；拒绝时回落到应用目录。 */
    private var storagePermissionAsked: Boolean = false
    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { doExport() }

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): SettingExportFragmentBinding =
        SettingExportFragmentBinding.inflate(inflater, container, false)

    override fun initView(savedInstanceState: Bundle?) {
        prefs = TransferPrefs.get(requireContext())
        db = AppDatabase.get(requireContext())
        startDay = firstDayOfYear()
        endDay = System.currentTimeMillis()

        setupBook()
        setupDateRange()
        setupSetting()
        bindDates()
        binding.btnExport.setOnClickListener { doExport() }

        viewLifecycleOwner.lifecycleScope.launch { loadBooks() }
    }

    // ---------------- 账本 ----------------

    private suspend fun loadBooks() {
        books = db.accountBookDao().all()
        refreshBookText()
    }

    private fun setupBook() {
        refreshBookText()
        binding.tvBook.setOnClickListener { pickBook() }
    }

    private fun pickBook() {
        val labels = ArrayList<CharSequence>()
        val ids = ArrayList<Long>()
        labels.add(getString(R.string.chart_all_book))
        ids.add(0L)
        books.forEach {
            labels.add(it.name)
            ids.add(it.id)
        }
        TransferUi.singleChoice(
            requireContext(),
            getString(R.string.setting_export_book),
            labels.toTypedArray(),
            ids.indexOf(bookId).coerceAtLeast(0)
        ) { which ->
            bookId = ids[which]
            refreshBookText()
        }
    }

    private fun refreshBookText() {
        val name = books.firstOrNull { it.id == bookId }?.name
        binding.tvBook.setText(name ?: getString(R.string.chart_all_book))
    }

    // ---------------- 时间范围 ----------------

    private fun setupDateRange() {
        binding.rgDate.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            when (checkedId) {
                R.id.current_month -> {
                    allTime = false
                    startDay = firstDayOfMonth()
                    endDay = System.currentTimeMillis()
                    TransferUi.show(binding.layoutDate, false)
                }

                R.id.current_year -> {
                    allTime = false
                    startDay = firstDayOfYear()
                    endDay = System.currentTimeMillis()
                    TransferUi.show(binding.layoutDate, false)
                }

                R.id.custom -> {
                    allTime = false
                    TransferUi.show(binding.layoutDate, true)
                }

                else -> {
                    allTime = true
                    TransferUi.show(binding.layoutDate, false)
                }
            }
            bindDates()
        }
        // 原版默认勾选「全部」（rgDate.n(all, true)），会触发上面的监听
        TransferUi.show(binding.layoutDate, false)
        binding.rgDate.check(R.id.all)
    }

    private fun bindDates() {
        binding.tvStartDate.text = TransferUi.dateText(startDay)
        binding.tvEndDate.text = TransferUi.dateText(endDay)
        binding.tvStartDate.setOnClickListener {
            TransferUi.pickDay(
                requireContext(),
                getString(R.string.date_picker_date_start),
                startDay
            ) { picked ->
                startDay = picked
                if (endDay < startDay) endDay = TransferUi.dayEnd(startDay) - 1
                bindDates()
            }
        }
        binding.tvEndDate.setOnClickListener {
            TransferUi.pickDay(
                requireContext(),
                getString(R.string.date_picker_date_end),
                endDay
            ) { picked ->
                endDay = TransferUi.dayEnd(picked) - 1
                if (endDay < startDay) startDay = picked
                bindDates()
            }
        }
    }

    private fun firstDayOfMonth(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return DateUtils.dayStart(cal.timeInMillis)
    }

    private fun firstDayOfYear(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_YEAR, 1)
        return DateUtils.dayStart(cal.timeInMillis)
    }

    // ---------------- 高级设置（原版 SettingDialog） ----------------

    private fun setupSetting() {
        binding.tvSetting.setOnClickListener { showSettingDialog() }
    }

    private fun showSettingDialog() {
        val context = context ?: return
        val dialog = BottomSheetDialog(context)
        val sheet = SettingExportFragmentSettingBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)

        fun refreshElement() {
            val all = ExportConfig.load(requireContext()).values().all { it }
            sheet.tvElement.setText(
                if (all) ALL_TEXT else PART_TEXT
            )
        }

        fun refreshImage() {
            val names = resources.getStringArray(R.array.export_image)
            val mode = prefs.exportImageMode.coerceIn(0, names.size - 1)
            sheet.tvExportImg.setText(names[mode])
            if (mode == 0) {
                sheet.tvExportImgTip.visibility = View.GONE
            } else {
                sheet.tvExportImgTip.visibility = View.VISIBLE
                sheet.tvExportImgTip.error = mode != 1
                sheet.tvExportImgTip.setText(if (mode == 1) R.string.setting_export_image_tip else R.string.setting_export_image_tip2)
            }
        }

        refreshElement()
        refreshImage()

        sheet.tvElement.setOnClickListener {
            showElementDialog { refreshElement() }
        }
        sheet.tvExportImg.setOnClickListener {
            val choices = resources.getStringArray(R.array.export_image2)
            TransferUi.listPick(requireContext(), choices.toList()) { which ->
                prefs.exportImageMode = which
                refreshImage()
            }
        }

        dialog.setOnDismissListener { settingDialog = null }
        settingDialog = dialog
        dialog.show()
    }

    private fun showElementDialog(onChanged: () -> Unit) {
        val context = context ?: return
        val config = ExportConfig.load(context)
        val labels = resources.getStringArray(R.array.export_config)
        val checked = config.values().copyOf(labels.size)
        SettingNav.multiChoice(context, getString(R.string.setting_export_element_dialog), labels, checked) { which, selected ->
            config.set(which, selected)
            ExportConfig.save(context, config)
            onChanged()
        }
    }

    // ---------------- 导出 ----------------

    private fun doExport() {
        if (exporting) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !storagePermissionAsked &&
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            storagePermissionAsked = true
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        val activity = activity as? BaseActivity
        if (!allTime && endDay < startDay) {
            TransferUi.toast(context, "结束日期不能早于开始日期")
            return
        }
        val config = ExportConfig.load(requireContext())
        if (!config.isValid()) {
            TransferUi.toast(context, "请至少选择一个导出字段")
            return
        }
        val bookName = books.firstOrNull { it.id == bookId }?.name
            ?: getString(R.string.chart_all_book)
        val ids = if (bookId <= 0L) emptyList() else listOf(bookId)
        exporting = true
        activity?.showLoadingDialog(R.string.setting_exporting)
        viewLifecycleOwner.lifecycleScope.launch {
            val result = try {
                Exporter.export(
                    context = requireContext(),
                    bookIds = ids,
                    bookName = bookName,
                    start = if (allTime) 0L else startDay,
                    end = if (allTime) Long.MAX_VALUE else TransferUi.dayEnd(endDay),
                    all = allTime
                )
            } catch (e: NoExportableDetailException) {
                // 原版 verifyValidCount：没有任何有效明细时提示 setting_export_failure_count。
                activity?.dismissLoadingDialog()
                exporting = false
                if (isAdded) TransferUi.toast(context, getString(R.string.setting_export_failure_count))
                return@launch
            } catch (e: Exception) {
                null
            }
            exporting = false
            activity?.dismissLoadingDialog()
            if (!isAdded) return@launch
            if (result == null) {
                TransferUi.toast(context, getString(R.string.setting_export_failure))
            } else {
                showSuccess(result)
            }
        }
    }

    /** 原版 ExportFragment.showExportSuccessDialog：标题 + 保存路径 + 「分享文件 / 取消」。 */
    private fun showSuccess(result: ExportResult) {
        requireContext().showLedgerMessage(requireContext().getText(R.string.setting_export_success_title),
            getString(R.string.setting_export_success, result.file.displayPath),
            requireContext().getText(R.string.setting_export_success_btn)) {
            Exporter.share(requireContext(), result)
        }
    }

    override fun onDestroyView() {
        settingDialog?.dismiss()
        settingDialog = null
        super.onDestroyView()
    }

    companion object {
        private const val ALL_TEXT = "全部"
        private const val PART_TEXT = "部分"
    }
}
