package com.example.data.local

import androidx.room.TypeConverter
import org.json.JSONArray

class RoomTypeConverters {
    @TypeConverter
    fun fromPackageList(packages: List<String>): String {
        val array = JSONArray()
        packages.forEach { array.put(it) }
        return array.toString()
    }

    @TypeConverter
    fun toPackageList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val value = array.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }
        } catch (_: Exception) {
            raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }
    }

    @TypeConverter
    fun fromStrategy(strategy: VpnExecutionStrategy): String = strategy.key

    @TypeConverter
    fun toStrategy(key: String?): VpnExecutionStrategy = VpnExecutionStrategy.fromKey(key)
}
