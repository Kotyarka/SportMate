package ru.sportsnearby

import android.content.Context
import android.database.sqlite.SQLiteException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.http.GET
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private interface CatalogApi {
    @GET("Kotyarka/SportMate/main/app/src/main/assets/events.json")
    suspend fun events(): ResponseBody
}

class EventRepository(private val context: Context) {
    private val dao by lazy { EventDatabase.get(context).eventDao() }

    suspend fun load(): EventData = withContext(Dispatchers.IO) {
        try {
            loadRemote()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            refreshLock.withLock {
                readSaved() ?: context.assets.open(DATA_FILE).bufferedReader().use {
                    parseAndSave(JSONObject(it.readText())).copy(offline = true)
                }
            }
        }
    }

    suspend fun loadRemote(): EventData = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            api.events().use { parseAndSave(JSONObject(it.string())) }
        }
    }

    private suspend fun readSaved(): EventData? {
        return try {
            val saved = dao.read() ?: return null
            EventData(parseCatalog(JSONObject(saved.filtersJson)), saved.events, offline = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private fun parseCatalog(root: JSONObject): FilterCatalog {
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
        require(catalog.isUsable)
        return catalog
    }

    private suspend fun parseAndSave(root: JSONObject): EventData {
        val catalog = parseCatalog(root)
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
        require(events.all { it.id.isNotBlank() })
        require(events.distinctBy { it.id }.size == events.size)
        root.remove("events")
        try {
            dao.replace(CatalogSnapshot(root.toString(), events))
        } catch (_: SQLiteException) {
        }
        return EventData(catalog, events)
    }

    private fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> =
        List(length()) { index -> transform(getJSONObject(index)) }

    companion object {
        private val refreshLock = Mutex()
        private const val DATA_FILE = "events.json"
        private val api by lazy {
            val client = OkHttpClient.Builder().callTimeout(6, TimeUnit.SECONDS).build()
            Retrofit.Builder().baseUrl("https://raw.githubusercontent.com/")
                .client(client).build().create(CatalogApi::class.java)
        }
    }
}
