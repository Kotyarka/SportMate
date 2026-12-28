package ru.sportsnearby

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import ru.sportsnearby.databinding.ActivityDetailsBinding

class DetailsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val event = IntentCompat.getParcelableExtra(intent, EXTRA_EVENT, SportEvent::class.java)
        if (event == null) {
            finish()
            return
        }

        val binding = ActivityDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.back.setOnClickListener { finish() }
        binding.title.text = event.title
        binding.`when`.text = getString(R.string.event_schedule, intent.getStringExtra(EXTRA_DAY), event.time)
        binding.place.text = getString(R.string.event_location, event.place, event.distance)
        binding.level.text = intent.getStringExtra(EXTRA_LEVEL)
        binding.courtPhoto.visible(event.id in setOf("basket1", "basket2"))

        val registrations = LocalRegistrations(this)
        fun renderRegistration() {
            val registered = registrations.isRegistered(event)
            val free = registrations.availablePlaces(event)
            binding.availability.text = getString(
                if (registered) R.string.registered_availability else R.string.event_availability,
                placeText(free)
            )
            binding.join.isEnabled = registered || free > 0
            binding.join.setText(when {
                registered -> R.string.cancel_registration
                free > 0 -> R.string.join_game
                else -> R.string.game_full
            })
        }
        binding.join.setOnClickListener {
            registrations.toggle(event)
            renderRegistration()
        }
        renderRegistration()
    }

    companion object {
        private const val EXTRA_EVENT = "event"
        private const val EXTRA_DAY = "day"
        private const val EXTRA_LEVEL = "level"

        fun intent(context: Context, event: SportEvent, catalog: FilterCatalog) =
            Intent(context, DetailsActivity::class.java)
                .putExtra(EXTRA_EVENT, event)
                .putExtra(EXTRA_DAY, catalog.label(catalog.days, event.day))
                .putExtra(EXTRA_LEVEL, catalog.label(catalog.levels, event.level))
    }
}
