package ru.sportsnearby

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val CHANNEL = "new_games"
private const val VERSION = "version"
private const val SEEN = "seen"
private const val QUERY = "query"

internal class EventSubscription(private val context: Context) {
    private val prefs = context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)
    private val work = WorkManager.getInstance(context)
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun allowed(): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 26 ||
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    val active get() = prefs.contains(VERSION)

    fun matches(filters: FilterSelection, query: String) =
        active && prefs.readFilters() == filters && prefs.getString(QUERY, "") == query.trim()

    fun subscribe(filters: FilterSelection, query: String, events: List<SportEvent>) = synchronized(lock) {
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL, context.getString(R.string.new_games), NotificationManager.IMPORTANCE_DEFAULT
            ))
        }
        val version = UUID.randomUUID().toString()
        manager.cancel(CHANNEL, 0)
        prefs.edit().putFilters(filters).putString(QUERY, query.trim())
            .putStringSet(SEEN, events.map { it.id }.toSet()).putString(VERSION, version).apply()
        val request = PeriodicWorkRequestBuilder<EventCheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(VERSION to version)).build()
        work.enqueueUniquePeriodicWork(CHANNEL, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }

    fun cancel() = synchronized(lock) {
        prefs.edit().clear().apply()
        work.cancelUniqueWork(CHANNEL)
        manager.cancel(CHANNEL, 0)
    }

    fun deliver(version: String, data: EventData) {
        synchronized(lock) {
            if (prefs.getString(VERSION, null) != version || !allowed()) return
            val filters = prefs.readFilters() ?: return
            val seen = prefs.getStringSet(SEEN, emptySet()).orEmpty()
            val fresh = data.newMatches(filters, prefs.getString(QUERY, "").orEmpty(), seen)
            if (fresh.isEmpty()) return
            val event = fresh.first()
            val intent = DetailsActivity.intent(context, event, data.catalog)
                .setData(Uri.fromParts("sportmate", event.id, null))
            val open = PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val description = fresh.joinToString("\n") {
                val day = data.catalog.label(data.catalog.days, it.day)
                "${it.title} · ${it.place} · $day ${it.time}"
            }
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_pin)
                .setContentTitle(context.getString(R.string.new_games))
                .setContentText(description)
                .setStyle(NotificationCompat.BigTextStyle().bigText(description))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            manager.notify(CHANNEL, 0, notification)
            prefs.edit().putStringSet(SEEN, seen + fresh.map { it.id }).apply()
        }
    }

    private companion object {
        val lock = Any()
    }
}

class EventCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val version = inputData.getString(VERSION) ?: return Result.failure()
        return try {
            val data = EventRepository(applicationContext).loadRemote()
            EventSubscription(applicationContext).deliver(version, data)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
