package dev.shoreninth.rine.transfer.import

import dev.shoreninth.rine.ui.showLedgerMessage
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.ui.ledgerContent
import dev.shoreninth.rine.transfer.lch.LchImportActivity
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.base.XxFragment
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.databinding.SettingImportFragmentBinding
import dev.shoreninth.rine.transfer.ExportImportActivity
import dev.shoreninth.rine.transfer.TransferPrefs
import dev.shoreninth.rine.transfer.TransferUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 表格导入目标账本，.lch 备份按原账本分别导入。 */
class ImportFragment : XxFragment<SettingImportFragmentBinding>() {

    private lateinit var prefs: TransferPrefs
    private lateinit var db: AppDatabase

    private var source by mutableStateOf(ImportSource.WECHAT)
    private var onlyIncomeExpense by mutableStateOf(true)
    private var externalName by mutableStateOf<String?>(null)

    /** 原版 ImportViewModel.type：0 自定义模板、1 微信、2 支付宝、80..84 其他产品、83 小星账单。 */
    private var importType: Int = TYPE_WECHAT

    private var books by mutableStateOf(emptyList<AccountBookEntity>())
    private var bookId by mutableStateOf(0L)
    private var parsing by mutableStateOf(false)

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && isAdded) {
            startParse(uri, "")
        }
    }

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): SettingImportFragmentBinding =
        SettingImportFragmentBinding.inflate(inflater, container, false)

    override fun initView(savedInstanceState: Bundle?) {
        prefs = TransferPrefs.get(requireContext())
        db = AppDatabase.get(requireContext())

        val saved = savedInstanceState?.getString("source")
        source = ImportSource.entries.firstOrNull { it.name == saved } ?: ImportSource.WECHAT
        onlyIncomeExpense = prefs.importOnlySpeedingIncome
        bookId = savedInstanceState?.getLong("bookId") ?: 0L
        importType = savedInstanceState?.getInt("importType") ?: TYPE_WECHAT
        binding.importContent.ledgerContent {
            ImportContent(
                source = source,
                onSource = {
                    source = it
                    prefs.lastImportSource = it.ordinal
                },
                bookName = books.firstOrNull { it.id == bookId }?.name.orEmpty(),
                onlyIncomeExpense = onlyIncomeExpense,
                onFilter = {
                    onlyIncomeExpense = it
                    prefs.importOnlySpeedingIncome = it
                },
                externalName = externalName,
                parsing = parsing,
                onBook = ::pickBook,
                onImport = ::onImportClick,
                onTemplate = ::createTemplate,
                onManage = { ImportManageActivity.start(requireContext()) }
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("source", source.name)
        outState.putLong("bookId", bookId)
        outState.putInt("importType", importType)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        val launch = requireActivity().intent
        if (launch.getBooleanExtra(ExportImportActivity.EXTRA_XLS, false)) {
            launch.removeExtra(ExportImportActivity.EXTRA_XLS)
            source = ImportSource.XXJZ
            importType = TYPE_XXJZ
        }
        externalName = ImportSession.externalName.takeIf { ImportSession.externalUri != null }
        viewLifecycleOwner.lifecycleScope.launch { loadBooks() }
    }

    // ---------------- 账本 ----------------

    private suspend fun loadBooks() {
        books = db.accountBookDao().all()
        val current = Settings.get(requireContext()).currentBookId
        if (books.none { it.id == bookId }) {
            bookId = if (books.any { it.id == current }) current else (books.firstOrNull()?.id ?: 0L)
        }
    }

    private fun pickBook() {
        if (books.isEmpty()) {
            TransferUi.toast(context, getString(R.string.setting_import_book_error))
            return
        }
        val names = books.map { it.name }
        TransferUi.singleChoice(
            requireContext(),
            getString(R.string.import_book),
            names.toTypedArray<CharSequence>(),
            books.indexOfFirst { it.id == bookId }.coerceAtLeast(0)
        ) { which ->
            bookId = books[which].id
        }
    }

    private fun onImportClick() {
        if (parsing) return
        when (source) {
            ImportSource.LCH -> openPicker()
            ImportSource.OTHER -> showOtherProducts()
            ImportSource.WECHAT -> startSelectFile(TYPE_WECHAT)
            ImportSource.ALIPAY -> startSelectFile(TYPE_ALIPAY)
            ImportSource.XXJZ -> startSelectFile(TYPE_XXJZ)
            ImportSource.CUSTOM -> startSelectFile(TYPE_CUSTOM)
        }
    }

    /**
     * 其他记账产品：先选具体产品（原版 dialog.d.k(c.import_other)）。
     * 类型映射对齐原版 setting/auto/s.java case 16：挖财 80、一木 81、钱迹 3、薄荷 4、微记账 82。
     */
    private fun showOtherProducts() {
        val products = resources.getStringArray(R.array.import_other)
        TransferUi.listPick(requireContext(), products.toList()) { which ->
            importType = OTHER_TYPES.getOrElse(which) { TYPE_OTHER_BASE }
            startSelectFile(importType)
        }
    }

    private fun startSelectFile(type: Int) {
        importType = type
        val external = ImportSession.externalUri
        if (external != null) {
            startParse(external, ImportSession.externalName ?: "")
            return
        }
        if (bookId <= 0L) {
            TransferUi.toast(context, getString(R.string.setting_import_book_error))
            return
        }
        openPicker()
    }

    private fun openPicker() {
        try {
            pickFile.launch(arrayOf("*/*"))
        } catch (e: Exception) {
            TransferUi.toast(context, getString(R.string.setting_import_path_error))
        }
    }

    private fun startParse(uri: Uri, fileName: String) {
        if (parsing) return
        if (TableReader.displayName(requireContext(), uri, fileName).endsWith(".lch", true)) {
            source = ImportSource.LCH
            LchImportActivity.start(requireContext(), uri)
            return
        }
        if (source == ImportSource.LCH) {
            TransferUi.toast(context, "请选择小星记账的 .lch 备份文件")
            return
        }
        if (bookId <= 0L) {
            TransferUi.toast(context, getString(R.string.setting_import_book_error))
            return
        }
        parsing = true
        val activity = activity as? BaseActivity
        val appContext = requireContext().applicationContext
        activity?.showLoadingDialog(R.string.setting_importing)
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = try {
                withContext(Dispatchers.IO) {
                    val name = if (fileName.isNotEmpty()) fileName else {
                        TableReader.displayName(appContext, uri, "账单文件")
                    }
                    name to TableReader.read(appContext, uri, name)
                }
            } catch (e: Exception) {
                null
            }
            parsing = false
            activity?.dismissLoadingDialog()
            if (!isAdded) return@launch
            if (loaded == null) {
                TransferUi.toast(context, parseErrorMessage())
                return@launch
            }
            val (name, tables) = loaded
            val error = validateFile(name)
            if (error != null) {
                TransferUi.toast(context, error)
                return@launch
            }
            val parsed = try {
                withContext(Dispatchers.IO) {
                    val raw = BillParser.parse(source, name, tables, null)
                    ImportEngine(AppDatabase.get(appContext)).filterResolvable(raw)
                }
            } catch (e: Exception) {
                null
            }
            if (!isAdded) return@launch
            if (parsed == null || parsed.rows.isEmpty()) {
                TransferUi.toast(context, parsed?.warning ?: parseErrorMessage())
                return@launch
            }
            onParsed(parsed)
        }
    }

    private fun parseErrorMessage(): String =
        if (source == ImportSource.XXJZ) {
            getString(R.string.setting_import_data_error_xxjz)
        } else {
            getString(R.string.setting_import_data_error, getString(source.titleRes))
        }

    /** 原版 runImportData 的扩展名校验：先全局 csv/xls/xlsx，再按类型（type<80 且非微信要求 csv，type>80 要求 xls）。 */
    private fun validateFile(name: String): String? {
        val lower = name.lowercase()
        // 原版 ImportFragment.java:123-126 -> s4.d.c(String)：全局只允许 csv/xlsx/xls。
        val globalOk = lower.endsWith(".csv") || lower.endsWith(".xls") || lower.endsWith(".xlsx")
        if (!globalOk) {
            return getString(R.string.setting_import_file_error)
        }
        if (importType > TYPE_OTHER_BASE && !lower.endsWith(".xls")) {
            return getString(R.string.setting_import_file_error_csv, getString(source.titleRes), "xls")
        }
        if (importType < 80 && importType != TYPE_WECHAT && !lower.endsWith(".csv")) {
            return getString(R.string.setting_import_file_error_csv, getString(source.titleRes), "csv")
        }
        return null
    }

    /** 解析成功：小星账单先弹「多账本提示」，然后进入关联账户 / 预览。 */
    private suspend fun onParsed(parsed: ParseResult) {
        if (source == ImportSource.XXJZ) {
            val bookName = books.firstOrNull { it.id == bookId }?.name.orEmpty()
            requireContext().showLedgerMessage(requireContext().getText(R.string.import_xxjz_tip),
                getString(R.string.import_xxjz_tip_content, bookName),
                requireContext().getText(R.string.import_xxjz_tip_btn)) {
                viewLifecycleOwner.lifecycleScope.launch { continueImport(parsed) }
            }
            return
        }
        continueImport(parsed)
    }

    private suspend fun continueImport(parsed: ParseResult) {
        val onlySi = (source == ImportSource.WECHAT || source == ImportSource.ALIPAY) &&
            prefs.importOnlySpeedingIncome
        val options = ImportOptions(
            bookId = bookId,
            bookName = books.firstOrNull { it.id == bookId }?.name.orEmpty(),
            onlySpeedingIncome = onlySi,
            checkDuplicate = prefs.importCheckDuplicate
        )
        ImportSession.put(ImportSession.PendingImport(result = parsed, options = options))
        if (ImportEngine(db).needsAccountMapping(parsed, bookId)) {
            ImportAccountActivity.start(requireContext())
        } else {
            ImportPreviewActivity.start(requireContext())
        }
    }

    // ---------------- 模板文件 ----------------

    private fun createTemplate() {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val file = try {
                withContext(Dispatchers.IO) { ImportTemplates.write(appContext) }
            } catch (e: Exception) {
                null
            }
            if (!isAdded) return@launch
            if (file == null) {
                TransferUi.toast(context, getString(R.string.import_get_file_failure))
            } else {
                showTemplateSuccess(file)
            }
        }
    }

    /**
     * 模板生成成功的弹窗。
     *
     * 原版 c5/a.java:134-144：只用 toast 不行——成功后弹「获取成功！」+ 文件路径 +「分享文件」按钮，
     * 部分机型用户找不到导出目录，这里照原版给同一颗按钮（分享走 FileProvider）。
     */
    private fun showTemplateSuccess(file: java.io.File) {
        val ctx = context ?: return
        ctx.showLedgerMessage(ctx.getText(R.string.setting_get_template_success),
            getString(R.string.import_get_file_success, file.absolutePath),
            ctx.getText(R.string.setting_export_success_btn)) { shareTemplate(file) }
    }

    /** 分享模板文件；FileProvider 未覆盖该目录时退化为提示路径（与 Exporter.share 同口径）。 */
    private fun shareTemplate(file: java.io.File) {
        val ctx = context ?: return
        val uri = try {
            androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
        } catch (e: Exception) {
            null
        }
        if (uri == null) {
            TransferUi.toast(ctx, getString(R.string.import_get_file_success, file.absolutePath))
            return
        }
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(android.content.Intent.createChooser(send, getString(R.string.setting_export_success_btn)))
        } catch (e: Exception) {
            TransferUi.toast(ctx, getString(R.string.import_get_file_success, file.absolutePath))
        }
    }

    companion object {
        const val TYPE_CUSTOM = 0
        const val TYPE_WECHAT = 1
        const val TYPE_ALIPAY = 2
        const val TYPE_OTHER_BASE = 80
        const val TYPE_XXJZ = 83

        /** 「其他记账产品」5 个产品对应的原版 type（见 setting/auto/s.java case 16）。 */
        private val OTHER_TYPES = intArrayOf(80, 81, 3, 4, 82)
    }
}
