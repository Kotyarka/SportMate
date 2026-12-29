package ru.sportsnearby

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.bottomsheet.BottomSheetDialog
import ru.sportsnearby.databinding.ActivityDetailsBinding
import ru.sportsnearby.databinding.DialogLeaveGameBinding
import ru.sportsnearby.databinding.ItemPlayerBinding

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
        binding.home.setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            ))
            finish()
        }
        binding.title.text = event.title
        binding.`when`.text = getString(R.string.event_schedule, intent.getStringExtra(EXTRA_DAY), event.time)
        binding.place.text = getString(R.string.event_location, event.place, event.distance)
        binding.level.text = intent.getStringExtra(EXTRA_LEVEL)
        val filled = when (event.level) {
            "beginner" -> 1
            "intermediate" -> 3
            "advanced" -> 5
            else -> 0
        }
        binding.levelBar.visible(filled > 0)
        repeat(5) { index ->
            val segment = View(this)
            segment.background = roundBackground(if (index < filled) R.color.accent else R.color.surface_high, 4f)
            binding.levelBar.addView(segment, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                .apply { if (index > 0) marginStart = dp(4f) })
        }
        val roster = demoRosters[event.id]
        binding.organizer.visible(roster != null)
        roster?.let { binding.organizer.addPlayer(it.names.first()) }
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
            binding.participation.visible(registered)
            binding.availability.text = getString(R.string.event_availability, placeText(free))
            binding.playerCount.visible(roster != null)
            binding.players.removeAllViews()
            if (roster != null) {
                val capacity = maxOf(roster.capacity, event.freePlaces)
                val occupied = capacity - event.freePlaces
                val names = roster.names.take(occupied)
                binding.playerCount.text = getString(R.string.players, capacity - free, capacity)
                names.forEach { binding.players.addPlayer(it) }
                if (registered) binding.players.addPlayer(getString(R.string.you))
                if (occupied > names.size) {
                    binding.players.addView(TextView(this).apply {
                        text = getString(R.string.more_players, occupied - names.size)
                        setTextColor(color(R.color.text_secondary))
                        setPadding(dp(34f), dp(3f), 0, 0)
                    })
                }
            }
            binding.join.backgroundTintList = ColorStateList.valueOf(
                color(if (registered) R.color.leave_game else R.color.accent)
            )
            binding.join.isEnabled = registered || free > 0
            binding.join.setText(when {
                registered -> R.string.cancel_registration
                free > 0 -> R.string.join_game
                else -> R.string.game_full
            })
        }
        binding.join.setOnClickListener {
            if (registrations.isRegistered(event)) {
                confirmLeave(binding.root) {
                    if (registrations.isRegistered(event)) registrations.toggle(event)
                    renderRegistration()
                }
            } else {
                registrations.toggle(event)
                renderRegistration()
            }
        }
        renderRegistration()
    }

    private fun LinearLayout.addPlayer(name: String) {
        val row = ItemPlayerBinding.inflate(layoutInflater, this, false)
        row.initial.text = name.take(1)
        row.initial.background = roundBackground(when (name) {
            "Алексей" -> R.color.marker_football
            "Мария" -> R.color.marker_volleyball
            else -> R.color.accent
        }, 12f)
        row.playerName.text = name
        addView(row.root)
    }

    private fun confirmLeave(content: View, onConfirm: () -> Unit) {
        val dialog = BottomSheetDialog(this)
        val sheet = DialogLeaveGameBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)
        sheet.close.setOnClickListener { dialog.dismiss() }
        sheet.confirm.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val radius = dp(6f).toFloat()
            content.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
            dialog.setOnDismissListener { content.setRenderEffect(null) }
        }
        dialog.show()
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
        // The demo feed supplies free places only. Keep the sample rosters scoped to known games.
        private data class Roster(val capacity: Int, val names: List<String>)
        private val demoRosters = mapOf(
            "basket1" to Roster(6, listOf("Алексей", "Мария")),
            "basket2" to Roster(6, listOf("Алексей", "Мария")),
            "football1" to Roster(10, listOf("Мария", "Алексей")),
            "volley1" to Roster(12, listOf("Алексей", "Мария")),
            "basket3" to Roster(6, listOf("Мария", "Алексей")),
            "basket4" to Roster(6, listOf("Алексей", "Мария"))
        )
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
