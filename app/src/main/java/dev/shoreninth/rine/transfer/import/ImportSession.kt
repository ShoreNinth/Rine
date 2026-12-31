package dev.shoreninth.rine.transfer.import

import android.content.Context
import java.io.File

/** 解析完待确认的导入任务（预览页从内存里取，避免 Intent 传大列表）。 */
object ImportSession {

    @Volatile
    private var pendingImport: PendingImport? = null

    fun put(value: PendingImport) {
        pendingImport = value
    }

    fun get(): PendingImport? = pendingImport

    fun clear() {
        pendingImport = null
    }

    /** 外部分享/打开进来的文件（原版 ExportImportHomeActivity.handleUri）。 */
    @Volatile
    var externalUri: android.net.Uri? = null

    @Volatile
    var externalName: String? = null

    fun clearExternal() {
        externalUri = null
        externalName = null
    }

    data class PendingImport(
        val result: ParseResult,
        val options: ImportOptions
    )
}

/** 通用模板文件生成（原版「获取模板文件」，复制 assets/import.csv 模板）。 */
object ImportTemplates {

    /**
     * 生成模板 CSV（原版 c5.a case 5：把 assets/import.csv 原样复制到「模板文件/模板_时间戳.csv」）。
     *
     * 模板内容与原版完全一致：14 列（类型,日期,大类,小类,金额,账户,账户2,报销,备注,图片,角色,标签,币种,商家）
     * + 填写说明 + 示例数据，GBK 编码。
     */
    fun write(context: Context): File {
        val dir = ImportBatchStore.templateDir(context)
        val file = File(dir, "模板_" + System.currentTimeMillis() + ".csv")
        context.assets.open("import_template.csv").use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        return file
    }
}
