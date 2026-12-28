package ru.sportsnearby

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class EventRepository(private val context: Context) {
    suspend fun load(): EventData = withContext(Dispatchers.IO) {
        delay(MOCK_DELAY_MS)
        val json = context.assets.open(DATA_FILE).bufferedReader().use { it.readText() }
        parse(JSONObject(json))
    }

    private fun parse(root: JSONObject): EventData {
        fun options(key: String) = root.getJSONArray(key).mapObjects {
            Option(it.getString("id"), it.getString("label"), it.optString("symbol"))
        }
        val defaults = root.getJSONObject("defaults")
        val range = root.getJSONObject("distanceRange")
        val catalog = FilterCatalog(
            sports = options("sports"),
            districts = options("districts"),
            days = options("days"),
            levels = options("levels"),
            defaults = FilterSelection(
                defaults.getString("sport"), defaults.getString("district"),
                defaults.getString("day"), defaults.getString("level"),
                defaults.getInt("maxDistance")
            ),
            minDistance = range.getInt("min"),
            maxDistance = range.getInt("max")
        )
        require(catalog.minDistance >= 0 && catalog.maxDistance >= catalog.minDistance)
        val events = root.getJSONArray("events").mapObjects { obj ->
            SportEvent(
                id = obj.getString("id"),
                title = obj.getString("title"),
                sport = obj.getString("sport"),
                district = obj.getString("district"),
                day = obj.getString("day"),
                level = obj.getString("level"),
                place = obj.getString("place"),
                time = obj.getString("time"),
                distance = obj.getDouble("distance"),
                freePlaces = obj.getInt("freePlaces"),
                mapY = obj.getDouble("latitudeOnMap").toFloat(),
                mapX = obj.getDouble("longitudeOnMap").toFloat()
            ).also {
                require(it.distance >= 0 && it.freePlaces >= 0)
                require(it.mapX in 0f..1f && it.mapY in 0f..1f)
            }
        }
        return EventData(catalog, events)
    }

    private fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> =
        List(length()) { index -> transform(getJSONObject(index)) }

    companion object {
        private const val DATA_FILE = "events.json"
        private const val MOCK_DELAY_MS = 2_000L
    }
}
