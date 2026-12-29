package ru.sportsnearby

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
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
        val photos = when (event.id) {
            "basket1", "basket2" -> listOf(R.drawable.photo_court)
            else -> emptyList()
        }
        binding.gallery.visible(photos.isNotEmpty())
        if (photos.isNotEmpty()) binding.setupGallery(photos)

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

    private fun ActivityDetailsBinding.setupGallery(images: List<Int>) {
        photos.adapter = CourtPhotos(images)
        photos.isUserInputEnabled = images.size > 1
        previousPhoto.setOnClickListener { photos.setCurrentItem(photos.currentItem - 1, true) }
        nextPhoto.setOnClickListener { photos.setCurrentItem(photos.currentItem + 1, true) }
        fun updateArrows(position: Int) {
            previousPhoto.isEnabled = position > 0
            nextPhoto.isEnabled = position < images.lastIndex
            previousPhoto.alpha = if (previousPhoto.isEnabled) 1f else 0.72f
            nextPhoto.alpha = if (nextPhoto.isEnabled) 1f else 0.72f
        }
        updateArrows(photos.currentItem)
        photos.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = updateArrows(position)
        })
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

private class CourtPhotos(private val images: List<Int>) : RecyclerView.Adapter<CourtPhotos.Holder>() {
    class Holder(val image: ImageView) : RecyclerView.ViewHolder(image)

    override fun getItemCount() = images.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val image = ImageView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        return Holder(image)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.image.setImageResource(images[position])
        holder.image.contentDescription = holder.image.context.getString(
            R.string.court_photo, position + 1, images.size
        )
    }
}
