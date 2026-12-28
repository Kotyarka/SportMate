package ru.sportsnearby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilteringTest {
    private val default = FilterSelection("basketball", "central", "today", "any", 5)
    private val catalog = FilterCatalog(
        listOf(Option("all", "Все"), Option("basketball", "Баскетбол"), Option("football", "Футбол")),
        listOf(Option("central", "Центральный округ"), Option("north", "Северный")),
        listOf(Option("today", "Сегодня"), Option("tomorrow", "Завтра")),
        listOf(Option("any", "Любой"), Option("beginner", "Начальный"), Option("intermediate", "Средний")),
        default, 1, 8
    )
    private fun event(id: String, sport: String = "basketball", distance: Double = 2.4,
                      district: String = "central", day: String = "today", level: String = "beginner") =
        SportEvent(id, "Игра $id", sport, district, day, level, "Парк Горького",
            "19:00", distance, 1, .42f, .29f)

    private val data = EventData(catalog, listOf(
        event("1"),
        event("2", level = "intermediate"),
        event("3", "football"),
        event("4", distance = 6.5),
        event("5", district = "north"),
        event("6", day = "tomorrow")
    ))

    @Test fun defaultBasketballHasTwoEvents() {
        assertEquals(listOf("1", "2"), data.matching(default).map { it.id })
    }
    @Test fun allSportsIncludesFootball() {
        assertEquals(3, data.matching(default.copy(sport = "all")).size)
    }
    @Test fun eachFilterActuallyChangesResults() {
        assertEquals(listOf("3"), data.matching(default.copy(sport = "football")).map { it.id })
        assertEquals(listOf("5"), data.matching(default.copy(district = "north")).map { it.id })
        assertEquals(listOf("6"), data.matching(default.copy(day = "tomorrow")).map { it.id })
        assertEquals(listOf("2"), data.matching(default.copy(level = "intermediate")).map { it.id })
        assertTrue(data.matching(default.copy(maxDistance = 1)).isEmpty())
    }
    @Test fun resultsKeepIndividualGamesAtTheSameLocationAndRespectSearch() {
        val results = data.matching(default, "  ГОРЬКОГО  ")
        assertEquals(listOf("1", "2"), results.map { it.id })
        assertEquals(listOf("2"), data.matching(default, "игра 2").map { it.id })
        assertTrue(data.matching(default.copy(sport = "football"), "игра 2").isEmpty())
    }

    @Test fun subscriptionReportsEachMatchingIdOnce() {
        val seen = setOf("1")
        val fresh = data.newMatches(default, "горького", seen)
        assertEquals(listOf("2"), fresh.map { it.id })
        assertTrue(data.newMatches(default, "игра 3", seen).isEmpty())
        assertTrue(data.newMatches(default, "горького", seen + "2").isEmpty())
        val changed = data.copy(events = listOf(event("1").copy(title = "Перенос игры")))
        assertTrue(changed.newMatches(default, "", seen).isEmpty())
    }

    @Test fun queryAndEmptyData() {
        assertEquals(2, data.matching(default, "горького").size)
        assertTrue(data.matching(default, "нет такого места").isEmpty())
        assertTrue(EventData(catalog, emptyList()).matching(default).isEmpty())
    }
    @Test fun normalizationHandlesDefaultMainSelectionAndDistance() {
        assertEquals("basketball", catalog.normalize(default.copy(sport = "all"), false).sport)
        assertEquals(8, catalog.normalize(default.copy(maxDistance = 15), true).maxDistance)
    }
}
