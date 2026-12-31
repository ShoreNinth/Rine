package dev.shoreninth.rine.transfer.lch

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Read the committed LMDB B-tree without opening the user's database for writing.
 * ObjectBox keys use network order. LMDB pages and FlatBuffers use little endian.
 * Schema layout follows objectbox-backup-dump (pi, MIT).
 */
internal class ObjectBoxReader(private val input: ByteBuffer) {
    private val db = input.order(ByteOrder.LITTLE_ENDIAN)
    private val word = when {
        db.getInt(16) == MAGIC -> 8
        db.getInt(12) == MAGIC -> 4
        else -> throw IllegalArgumentException("无法识别 ObjectBox 数据库")
    }
    private val header = word + 8
    private val pageSize = db.getInt(header + 8 + 2 * word)
    private val schemas = mutableMapOf<Int, Schema>()
    private val visited = mutableSetOf<Int>()
    private val rows = mutableMapOf<String, MutableList<LchRow>>()
    private var recordCount = 0
    private var textBytes = 0L

    private data class Schema(val name: String, val fields: Map<Int, Field>)
    private data class Field(val name: String, val type: Int)

    fun read(): Map<String, List<LchRow>> {
        require(pageSize in 1024..65536 && pageSize.countOneBits() == 1)
        val rootOffset = header + 8 + 2 * word + 2 * (8 + 5 * word) - word
        val txOffset = rootOffset + 2 * word
        val meta = listOf(0, pageSize).filter {
            db.getInt(it + header) == MAGIC && db.u16(it + word + 2) == 8
        }.maxBy { db.word(it + txOffset) }
        val root = db.word(meta + rootOffset)
        walk(root, 0)
        val detail = schemas.values.single { it.name == "DetailEntity" }
        val names = detail.fields.values.map { it.name }
        require(names.containsAll(listOf("time", "amount", "detailType")))
        return rows
    }

    private fun ByteBuffer.word(offset: Int) = if (word == 8) getLong(offset) else getInt(offset).toLong() and 0xffffffffL
    private fun ByteBuffer.u16(offset: Int) = getShort(offset).toInt() and 0xffff

    private fun pageOffset(page: Long): Int {
        require(page >= 2 && page < db.limit() / pageSize)
        val offset = page.toInt() * pageSize
        require(db.word(offset) == page)
        return offset
    }

    private fun walk(page: Long, depth: Int) {
        val start = pageOffset(page)
        require(depth < 32 && visited.add(start))
        val flags = db.u16(start + word + 2)
        require(flags == 1 || flags == 2)
        val lower = db.u16(start + word + 4)
        val upper = db.u16(start + word + 6)
        require(lower in header..upper && upper <= pageSize && lower % 2 == 0)
        for (slot in header until lower step 2) {
            val offset = db.u16(start + slot)
            require(offset in upper..pageSize - 8)
            val node = start + offset
            val valueSize = db.getInt(node)
            val nodeFlags = db.u16(node + 4)
            if (flags == 1) {
                val child = (valueSize.toLong() and 0xffffffffL) or (nodeFlags.toLong() shl 32)
                walk(child, depth + 1)
                continue
            }
            if (db.u16(node + 6) != 8) continue // index entries have longer keys
            require(offset + 16 <= pageSize)
            val type = Integer.reverseBytes(db.getInt(node + 8))
            val id = Integer.reverseBytes(db.getInt(node + 12)).toLong() and 0xffffffffL
            if (id == 0L) continue
            val schema = if (type == 0) null else {
                if ((type and 0xffff0003.toInt()) != 0x18000000) continue
                schemas[(type and 0xffff) / 4] ?: continue
            }
            require(valueSize in 4..4 * 1024 * 1024)
            val pos = if (nodeFlags == 1) {
                require(offset + 16 + word <= pageSize)
                val overflow = pageOffset(db.word(node + 16))
                require(db.u16(overflow + word + 2) == 4)
                val count = db.getInt(overflow + word + 4)
                require(count in 1..db.limit() / pageSize && valueSize <= count * pageSize - header)
                overflow + header
            } else {
                require(nodeFlags == 0 && offset + 16 + valueSize <= pageSize)
                node + 16
            }
            require(pos <= db.limit() - valueSize)
            val slice = db.duplicate()
            slice.position(pos)
            slice.limit(pos + valueSize)
            val fb = Table(slice.slice().order(ByteOrder.LITTLE_ENDIAN))
            if (schema == null) {
                val model = fb.schema() ?: continue
                require(id <= 16383 && schemas.put(id.toInt(), model) == null)
            } else {
                require(++recordCount <= 100_000)
                val row = fb.record(id, schema)
                rows.getOrPut(schema.name) { mutableListOf() }.add(row)
            }
        }
    }

    private inner class Table(val b: ByteBuffer) {
        private val root = b.getInt(0)

        // Vtables may be shared and can follow a table. Their delta is signed.
        private fun field(table: Int, index: Int): Int? {
            val vt = table - b.getInt(table)
            val relative = 4 + index * 2
            if (relative >= b.u16(vt)) return null
            val offset = b.u16(vt + relative)
            if (offset == 0) return null
            require(offset >= 4 && offset < b.u16(vt + 2))
            return table + offset
        }

        private fun target(p: Int): Int {
            val offset = b.getInt(p)
            require(offset in 4..b.limit() - p - 4)
            return p + offset
        }

        private fun string(p: Int): String {
            val pos = target(p)
            val n = b.getInt(pos)
            require(n in 0..minOf(262144, b.limit() - pos - 4))
            textBytes += n
            require(textBytes <= 24L * 1024 * 1024)
            val bytes = ByteArray(n)
            b.position(pos + 4)
            b.get(bytes)
            return String(bytes, Charsets.UTF_8)
        }

        fun schema(): Schema? {
            val name = string(field(root, 3) ?: return null)
            if (name !in SUPPORTED) return null
            val vector = target(requireNotNull(field(root, 4)))
            val n = b.getInt(vector)
            require(n in 1..512)
            val fields = mutableMapOf<Int, Field>()
            for (i in 1..n) {
                val property = target(vector + 4 * i)
                val uid = b.getInt(field(property, 1) ?: continue)
                val key = string(field(property, 6) ?: continue)
                val kind = b.getInt(field(property, 7) ?: continue) and 255
                require(uid in 1..4096)
                fields[uid - 1] = Field(key, kind)
            }
            return Schema(name, fields)
        }

        fun record(id: Long, schema: Schema): LchRow {
            val values = mutableMapOf<String, Any>()
            for ((slot, property) in schema.fields) {
                val pos = field(root, slot) ?: continue
                val value: Any = when (property.type) {
                    1, 2 -> b.get(pos).toInt()
                    3, 4 -> b.u16(pos)
                    5 -> b.getInt(pos)
                    6, 10, 11 -> b.getLong(pos)
                    7 -> b.getFloat(pos)
                    8 -> b.getDouble(pos)
                    9 -> string(pos)
                    else -> continue
                }
                values[property.name] = value
            }
            require((values["id"] as? Number)?.toLong()?.let { it == id } != false)
            return LchRow(id, values)
        }
    }

    companion object {
        private const val MAGIC = -1091583778 // 0xBEEFC0DE
        private val SUPPORTED = setOf("AccountBookEntity", "AccountEntity", "TypeEntity", "ItemTypeEntity",
            "DetailEntity", "ShopEntity", "MemberEntity", "TagEntity")
    }
}

internal class LchRow(val id: Long, private val values: Map<String, Any>) {
    fun text(key: String) = (values[key] as? String)?.takeIf { it.isNotBlank() }
    fun long(key: String) = (values[key] as? Number)?.toLong() ?: 0L
    fun intOrNull(key: String) = (values[key] as? Number)?.toInt()
    fun int(key: String) = intOrNull(key) ?: 0
    fun flag(key: String) = int(key) != 0
    fun amount(key: String): Double {
        val value = (values[key] as? Number)?.toDouble() ?: 0.0
        require(value.isFinite())
        return value
    }
    fun ids(key: String): List<Long> = text(key)?.trim('[', ']')?.split(',')
        ?.mapNotNull { it.trim().toLongOrNull() }?.distinct().orEmpty()
    val book get() = long("accountBookId").takeIf { it > 0 } ?: long("bookId")
}
