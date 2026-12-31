package dev.shoreninth.rine.transfer.export

import jxl.Workbook
import jxl.write.Label
import jxl.write.Number
import jxl.write.NumberFormat
import jxl.write.WritableCellFormat
import jxl.write.WritableFont
import jxl.write.WritableImage
import jxl.write.WritableSheet
import jxl.write.WritableWorkbook
import java.io.File
import java.io.Writer

/**
 * 表格写出。xls 走 jxl（与原版 `setting/export/vm/ExportViewModel` 同一套库），
 * CSV 为本工程新增的轻量格式（原版只能导出 xls）。
 */
object SheetWriters {

    private const val MAX_SHEET_NAME = 31
    private const val IMAGE_COLUMN_TITLE = "图片"

    /**
     * 写 xls：每张非空表一个 Sheet，名称与顺序对齐原版（支出/收入/转账/借贷/应付款/应收款）。
     *
     * @param embedImage 「图片」模式 = 嵌入 Excel 时，在最后一列插入「图片」列并粘贴本地图片
     * @param zipImages  「图片」模式 = 导出至 Zip 时，额外生成 `<文件名>_图片.zip`
     */
    fun writeXls(file: File, sheets: List<ExportSheet>, embedImage: Boolean, zipImages: Boolean): List<File> {
        // 原版始终建 6 张 sheet 并写表头（空表也保留），ExportViewModel.java:1197-1224。
        val valid = sheets
        val extra = ArrayList<File>()
        val collectedImages = LinkedHashMap<String, File>()
        val workbook: WritableWorkbook = Workbook.createWorkbook(file)
        try {
            val headerFormat = WritableCellFormat(WritableFont(WritableFont.ARIAL, 10, WritableFont.BOLD))
            val textFormat = WritableCellFormat()
            val numberFormat = WritableCellFormat(NumberFormat("#,##0.00"))
            val imageColumn = if (embedImage) valid.firstOrNull()?.titles?.indexOf(IMAGE_COLUMN_TITLE) ?: -1 else -1

            valid.forEachIndexed { index, sheet ->
                val ws: WritableSheet = workbook.createSheet(sheet.name.take(MAX_SHEET_NAME), index)
                writeHeader(ws, sheet, headerFormat)
                sheet.rows.forEachIndexed { rowIndex, cells ->
                    val row = rowIndex + 1
                    cells.forEachIndexed { col, cell ->
                        val value = cell.number
                        if (value != null) {
                            ws.addCell(Number(col, row, value, numberFormat))
                        } else {
                            ws.addCell(Label(col, row, cell.text, textFormat))
                        }
                    }
                    val detail = sheet.details.getOrNull(rowIndex)
                    if (detail != null && !detail.img.isNullOrBlank()) {
                        val paths = ExportColumns.imagePaths(detail).filter { !it.startsWith("http") }
                        if (zipImages) {
                            paths.map { File(it) }.filter { it.isFile }.forEach { collectedImages[it.absolutePath] = it }
                        }
                        if (embedImage && imageColumn >= 0) {
                            val image = paths.map { File(it) }.firstOrNull { it.isFile && isSupportedImage(it) }
                            if (image != null) {
                                ws.setColumnView(imageColumn, 20)
                                ws.setRowView(row, 4000)
                                try {
                                    ws.addImage(WritableImage(imageColumn.toDouble(), row.toDouble(), 1.0, 1.0, image))
                                } catch (e: Exception) {
                                    // 单张图片失败不影响导出
                                }
                            }
                        }
                    }
                }
            }
            workbook.write()
        } finally {
            try {
                workbook.close()
            } catch (ignored: Exception) {
                // 忽略关闭异常
            }
        }
        if (zipImages && collectedImages.isNotEmpty()) {
            val zip = File(file.parentFile, file.name.substringBeforeLast(".") + "_图片.zip")
            zipFiles(collectedImages.values.toList(), zip)
            extra.add(zip)
        }
        return extra
    }

    /** 写 CSV 到文件：单文件，多张表用 `# 表名` 分段（本应用可再导入）。 */
    fun writeCsv(file: File, sheets: List<ExportSheet>) {
        file.bufferedWriter(Charsets.UTF_8).use { writer -> writeCsvTo(writer, sheets) }
    }

    private fun writeCsvTo(writer: Writer, sheets: List<ExportSheet>) {
        val valid = sheets
        // UTF-8 BOM，保证 Excel 打开中文不乱码
        writer.write("\uFEFF")
        valid.forEachIndexed { index, sheet ->
            if (index > 0) writer.write("\r\n")
            writer.write("# ")
            writer.write(sheet.name)
            writer.write("\r\n")
            writer.write(sheet.titles.joinToString(",") { escape(it) })
            writer.write("\r\n")
            sheet.rows.forEach { cells ->
                writer.write(cells.joinToString(",") { escape(it.text) })
                writer.write("\r\n")
            }
        }
        writer.flush()
    }

    private fun writeHeader(ws: WritableSheet, sheet: ExportSheet, format: WritableCellFormat) {
        sheet.titles.forEachIndexed { col, title ->
            ws.setColumnView(col, if (title.startsWith("图片名")) 36 else 18)
            ws.addCell(Label(col, 0, title, format))
        }
    }

    fun escape(text: String): String {
        if (text.isEmpty()) return ""
        val needQuote = text.contains(',') || text.contains('"') ||
            text.contains('\n') || text.contains('\r')
        if (!needQuote) return text
        return "\"" + text.replace("\"", "\"\"") + "\""
    }

    private fun isSupportedImage(file: File): Boolean {
        val name = file.name.lowercase()
        return name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png")
    }

    private fun zipFiles(files: List<File>, zip: File) {
        java.util.zip.ZipOutputStream(zip.outputStream()).use { out ->
            files.distinctBy { it.absolutePath }.forEach { file ->
                try {
                    out.putNextEntry(java.util.zip.ZipEntry(file.name))
                    file.inputStream().use { input -> input.copyTo(out) }
                    out.closeEntry()
                } catch (e: Exception) {
                    // 单张图片失败不影响整体
                }
            }
        }
    }
}
