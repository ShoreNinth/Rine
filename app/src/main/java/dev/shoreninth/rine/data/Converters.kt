package dev.shoreninth.rine.data

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** Room 类型转换：List<Long> 以 JSON 存储。 */
class Converters {

    @TypeConverter
    fun longListToJson(value: List<Long>?): String =
        gson.toJson(value ?: emptyList<Long>())

    @TypeConverter
    fun jsonToLongList(value: String?): List<Long> {
        if (value.isNullOrBlank()) return emptyList()
        return try {
            gson.fromJson(value, object : TypeToken<List<Long>>() {}.type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    @TypeConverter
    fun intListToJson(value: List<Int>?): String =
        gson.toJson(value ?: emptyList<Int>())

    @TypeConverter
    fun jsonToIntList(value: String?): List<Int> {
        if (value.isNullOrBlank()) return emptyList()
        return try {
            gson.fromJson(value, object : TypeToken<List<Int>>() {}.type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    companion object {
        private val gson = Gson()
    }
}
