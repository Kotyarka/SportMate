package ru.sportsnearby

import android.content.Context
import android.content.SharedPreferences

class FilterPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("last_filters", Context.MODE_PRIVATE)

    fun read() = preferences.readFilters()

    fun save(filters: FilterSelection) {
        preferences.edit().putFilters(filters).apply()
    }
}

internal fun SharedPreferences.readFilters(): FilterSelection? {
    return FilterSelection(
        getString("sport", null) ?: return null,
        getString("district", null) ?: return null,
        getString("day", null) ?: return null,
        getString("level", null) ?: return null,
        getInt("distance", 0)
    )
}

internal fun SharedPreferences.Editor.putFilters(filters: FilterSelection) =
    putString("sport", filters.sport)
        .putString("district", filters.district)
        .putString("day", filters.day)
        .putString("level", filters.level)
        .putInt("distance", filters.maxDistance)
