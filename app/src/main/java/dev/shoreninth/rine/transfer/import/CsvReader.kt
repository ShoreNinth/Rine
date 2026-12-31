package dev.shoreninth.rine.transfer.import

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * 轻量 CSV 解析（RFC4180 兼容）：支持双引号包裹、字段内逗号/换行、`""` 转义。
 *
 * 微信导出的账单是 UTF-8（带 BOM），支付宝导出的是 GBK，因此这里先做字符集嗅探。
 */
object CsvReader {

    private val UTF8: Charset = Charsets.UTF_8
    private val GBK: Charset = Charset.forName("GBK")

    /** 解码字节为文本，自动识别 BOM / UTF-8 / GBK。 */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, UTF8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        return try {
            val decoder = UTF8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, GBK)
        }
    }

    /** 解析成二维表；自动在逗号 / 制表符之间选择分隔符。 */
    fun parse(text: String): List<List<String>> {
        val delimiter = detectDelimiter(text)
        val rows = ArrayList<List<String>>()
        val field = StringBuilder()
        var row = ArrayList<String>()
        var inQuotes = false
        var index = 0
        val length = text.length
        while (index < length) {
            val ch = text[index]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (index + 1 < length && text[index + 1] == '"') {
                            field.append('"')
                            index++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == delimiter -> {
                    row.add(field.toString())
                    field.setLength(0)
                }
                ch == '\r' -> {
                    // 忽略，统一在 \n 处理
                }
                ch == '\n' -> {
                    row.add(field.toString())
                    field.setLength(0)
                    rows.add(row)
                    row = ArrayList()
                }
                else -> field.append(ch)
            }
            index++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            rows.add(row)
        }
        return rows.map { cells -> cells.map { it.trim().trim('"') } }
            .filter { cells -> cells.any { it.isNotEmpty() } }
    }

    private fun detectDelimiter(text: String): Char {
        val firstLine = text.lineSequence().take(30).joinToString("\n")
        val commas = firstLine.count { it == ',' }
        val tabs = firstLine.count { it == '\t' }
        return if (tabs > commas) '\t' else ','
    }
}
