package ru.sportsnearby

import android.content.Context

class LocalRegistrations(context: Context) {
    private val preferences = context.getSharedPreferences("event_registrations", Context.MODE_PRIVATE)

    fun isRegistered(event: SportEvent) = preferences.getBoolean(event.id, false)

    fun availablePlaces(event: SportEvent) =
        (event.freePlaces - if (isRegistered(event)) 1 else 0).coerceAtLeast(0)

    fun toggle(event: SportEvent) {
        val registered = isRegistered(event)
        if (registered || event.freePlaces > 0) {
            preferences.edit().putBoolean(event.id, !registered).apply()
        }
    }
}
