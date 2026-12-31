package dev.shoreninth.rine.transfer.import

import android.util.Xml
import jxl.Workbook
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/** xls（BIFF，走 jxl，与原版导出同一套库）读取。 */
internal object XlsReader {

    fun read(file: File): List<RawTable> {
        val workbook = Workbook.getWorkbook(file)
        try {
            val tables = ArrayList<RawTable>()
            for (index in 0 until workbook.numberOfSheets) {
                val sheet = workbook.getSheet(index)
                val rows = ArrayList<List<String>>()
                for (r in 0 until sheet.rows) {
                    val cells = ArrayList<String>(sheet.columns)
                    for (c in 0 until sheet.columns) {
                        cells.add(sheet.getCell(c, r)?.contents ?: "")
                    }
                    if (cells.any { it.isNotEmpty() }) rows.add(cells)
                }
                tables.add(RawTable(sheet.name ?: ("Sheet" + (index + 1)), rows))
            }
            return tables
        } finally {
            try {
                workbook.close()
            } catch (ignored: Exception) {
                // 忽略
            }
        }
    }
}

/**
 * xlsx（OOXML）读取：直接解压 + XmlPullParser 解析，不引入额外依赖
 * （原版用 simple-xml 写了 `setting/export/importer/base/XlsxReader`，语义相同）。
 */
internal object XlsxReader {

    fun read(file: File): List<RawTable> {
        ZipFile(file).use { zip ->
            val shared = readSharedStrings(zip)
            val sheets = readSheetList(zip)
            if (sheets.isEmpty()) return emptyList()
            return sheets.map { (name, entryName) ->
                val rows = ArrayList<List<String>>()
                zip.getEntry(entryName)?.let { entry ->
                    zip.getInputStream(entry).use { input -> rows.addAll(parseSheet(input, shared)) }
                }
                RawTable(name, rows)
            }
        }
    }

    /** `xl/sharedStrings.xml` -> 字符串数组。 */
    private fun readSharedStrings(zip: ZipFile): List<String> {
        val entry = zip.getEntry("xl/sharedStrings.xml") ?: return emptyList()
        val result = ArrayList<String>()
        zip.getInputStream(entry).use { input ->
            val parser = newParser(input)
            var event = parser.eventType
            val builder = StringBuilder()
            var inItem = false
            var inText = false
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "si" -> {
                            inItem = true
                            builder.setLength(0)
                        }
                        "t" -> inText = true
                    }
                    XmlPullParser.TEXT -> if (inItem && inText) builder.append(parser.text ?: "")
                    XmlPullParser.END_TAG -> when (parser.name) {
                        "t" -> inText = false
                        "si" -> {
                            inItem = false
                            result.add(builder.toString())
                        }
                    }
                }
                event = parser.next()
            }
        }
        return result
    }

    /** Sheet 名称与对应 xml 路径（按 workbook.xml 的顺序配对 xl/worksheets 下的 xml 文件）。 */
    private fun readSheetList(zip: ZipFile): List<Pair<String, String>> {
        val names = ArrayList<String>()
        zip.getEntry("xl/workbook.xml")?.let { entry ->
            zip.getInputStream(entry).use { input ->
                val parser = newParser(input)
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                        val name = parser.getAttributeValue(null, "name")
                        if (!name.isNullOrEmpty()) names.add(name)
                    }
                    event = parser.next()
                }
            }
        }
        val entries = zip.entries().toList()
            .map { it.name }
            .filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
            .sortedBy { sheetOrder(it) }
        if (names.isEmpty()) {
            return entries.mapIndexed { index, path -> ("Sheet" + (index + 1)) to path }
        }
        return names.mapIndexed { index, name ->
            name to (entries.getOrNull(index) ?: "")
        }.filter { it.second.isNotEmpty() }
    }

    private fun sheetOrder(path: String): Int {
        val digits = path.filter { it.isDigit() }
        return digits.toIntOrNull() ?: 0
    }

    /** 解析一张 worksheet 的 `<sheetData>`。 */
    private fun parseSheet(input: InputStream, shared: List<String>): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val parser = newParser(input)
        var event = parser.eventType
        var row: ArrayList<String>? = null
        var cellColumn = -1
        var cellType = ""
        var lastColumn = -1
        val cellText = StringBuilder()
        var inValue = false

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> {
                        row = ArrayList()
                        lastColumn = -1
                    }
                    "c" -> {
                        val ref = parser.getAttributeValue(null, "r")
                        cellColumn = columnIndex(ref, lastColumn)
                        cellType = parser.getAttributeValue(null, "t") ?: ""
                        cellText.setLength(0)
                    }
                    "v", "t" -> inValue = true
                }
                XmlPullParser.TEXT -> if (inValue) cellText.append(parser.text ?: "")
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v", "t" -> inValue = false
                    "c" -> {
                        val target = row ?: ArrayList<String>().also { row = it }
                        while (target.size <= cellColumn) target.add("")
                        target[cellColumn] = resolveCell(cellType, cellText.toString(), shared)
                        lastColumn = cellColumn
                    }
                    "row" -> {
                        val current = row
                        if (current != null && current.any { it.isNotEmpty() }) {
                            rows.add(ArrayList(current))
                        }
                        row = null
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun resolveCell(type: String, raw: String, shared: List<String>): String {
        return when (type) {
            "s" -> {
                val index = raw.trim().toIntOrNull() ?: -1
                if (index in shared.indices) shared[index] else ""
            }
            "b" -> if (raw.trim() == "1") "TRUE" else "FALSE"
            else -> raw
        }
    }

    /** `B12` -> 1（0 起）；没有 r 属性时取上一列 + 1。 */
    private fun columnIndex(ref: String?, lastColumn: Int): Int {
        if (ref.isNullOrEmpty()) return lastColumn + 1
        var value = 0
        var found = false
        for (ch in ref) {
            val upper = ch.uppercaseChar()
            if (upper in 'A'..'Z') {
                value = value * 26 + (upper - 'A' + 1)
                found = true
            } else {
                break
            }
        }
        return if (found) value - 1 else lastColumn + 1
    }

    private fun newParser(input: InputStream): XmlPullParser {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)
        return parser
    }
}
