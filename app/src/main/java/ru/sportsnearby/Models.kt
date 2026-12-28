package ru.sportsnearby

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

data class Option(val id: String, val label: String, val symbol: String = "")

@Parcelize
data class FilterSelection(
    val sport: String,
    val district: String,
    val day: String,
    val level: String,
    val maxDistance: Int
) : Parcelable

data class FilterCatalog(
    val sports: List<Option>,
    val districts: List<Option>,
    val days: List<Option>,
    val levels: List<Option>,
    val defaults: FilterSelection,
    val minDistance: Int,
    val maxDistance: Int
) {
    val filterSports get() = sports.filterNot { it.id == ALL_SPORTS }
    val isUsable get() = filterSports.isNotEmpty() && districts.isNotEmpty() &&
        days.isNotEmpty() && levels.isNotEmpty()

    fun mainDefaults() = defaults.copy(sport = ALL_SPORTS)

    fun normalize(selection: FilterSelection, allowAll: Boolean): FilterSelection {
        fun valid(value: String, options: List<Option>, fallback: String) =
            value.takeIf { v -> options.any { it.id == v } }
                ?: fallback.takeIf { f -> options.any { it.id == f } }
                ?: options.firstOrNull()?.id.orEmpty()
        return FilterSelection(
            valid(selection.sport, if (allowAll) sports else filterSports, defaults.sport),
            valid(selection.district, districts, defaults.district),
            valid(selection.day, days, defaults.day),
            valid(selection.level, levels, defaults.level),
            selection.maxDistance.coerceIn(minDistance, maxDistance)
        )
    }

    fun label(options: List<Option>, id: String) = options.firstOrNull { it.id == id }?.label.orEmpty()
    fun symbol(sport: String) = sports.firstOrNull { it.id == sport }?.symbol.orEmpty()

    companion object {
        const val ALL_SPORTS = "all"
        const val ANY_LEVEL = "any"
    }
}

@Parcelize
data class SportEvent(
    val id: String,
    val title: String,
    val sport: String,
    val district: String,
    val day: String,
    val level: String,
    val place: String,
    val time: String,
    val distance: Double,
    val freePlaces: Int,
    val mapY: Float,
    val mapX: Float
) : Parcelable

data class EventData(val catalog: FilterCatalog, val events: List<SportEvent>, val offline: Boolean = false)

fun EventData.newMatches(filters: FilterSelection, query: String, seen: Set<String>) =
    matching(filters, query).filterNot { it.id in seen }

fun EventData.matching(filters: FilterSelection, query: String = ""): List<SportEvent> {
    val search = query.trim()
    return events.filter { event ->
        (filters.sport == FilterCatalog.ALL_SPORTS || event.sport == filters.sport) &&
        event.district == filters.district &&
        event.day == filters.day &&
        (filters.level == FilterCatalog.ANY_LEVEL || event.level == filters.level) &&
        event.distance <= filters.maxDistance &&
        (search.isEmpty() || listOf(
            event.title, event.place,
            catalog.label(catalog.sports, event.sport),
            catalog.label(catalog.districts, event.district)
        ).any { it.contains(search, ignoreCase = true) })
    }
}
