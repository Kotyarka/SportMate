package ru.sportsnearby

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import ru.sportsnearby.databinding.ActivityEventsBinding

class EventsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEventsBinding
    private val model: EventViewModel by viewModels()
    private val registrations by lazy { LocalRegistrations(this) }
    private val cards = EventCardAdapter { row ->
        startActivity(DetailsActivity.intent(this, row.event, row.catalog))
    }
    private val mapHeader = MapHeaderAdapter(::scrollToEvent)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val selection = IntentCompat.getParcelableExtra(
            intent, FiltersActivity.EXTRA_FILTERS, FilterSelection::class.java
        )
        if (selection == null) {
            finish()
            return
        }
        model.filters = selection
        model.query = intent.getStringExtra(FiltersActivity.EXTRA_QUERY).orEmpty()
        binding = ActivityEventsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.back.setOnClickListener { finish() }
        binding.results.adapter = ConcatAdapter(mapHeader, cards)
        model.state.observe(this) { state ->
            when (state) {
                LoadState.Loading -> showMessage(R.string.loading)
                LoadState.Error -> showMessage(R.string.load_error, R.string.retry) { model.reload() }
                is LoadState.Ready -> render(state.data)
            }
        }
    }

    private fun scrollToEvent(event: SportEvent) {
        val index = cards.currentList.indexOfFirst { it.event.id == event.id }
        if (index < 0) return
        val manager = binding.results.layoutManager as LinearLayoutManager
        manager.scrollToPositionWithOffset(mapHeader.itemCount + index, 0)
    }

    override fun onRestart() {
        super.onRestart()
        (model.state.value as? LoadState.Ready)?.let { render(it.data) }
    }

    private fun render(data: EventData) {
        val events = data.matching(model.filters ?: return, model.query)
        if (events.isEmpty()) {
            showMessage(R.string.no_events, R.string.change_filters) {
                setResult(EDIT_FILTERS)
                finish()
            }
            return
        }
        binding.state.visible(false)
        binding.results.visible(true)
        val rows = events.map { event ->
            EventRow(event, data.catalog, registrations.availablePlaces(event))
        }
        mapHeader.submit(data.catalog, rows.map { it.event.copy(freePlaces = it.available) }, model.zoom) {
            model.zoom = it
        }
        cards.submitList(rows)
    }

    private fun showMessage(message: Int, action: Int? = null, onClick: (() -> Unit)? = null) {
        binding.results.visible(false)
        binding.state.visible(true)
        binding.progress.visible(message == R.string.loading)
        binding.message.setText(message)
        binding.action.visible(action != null)
        action?.let { binding.action.setText(it) }
        binding.action.setOnClickListener { onClick?.invoke() }
    }

    companion object {
        const val EDIT_FILTERS = android.app.Activity.RESULT_FIRST_USER

        fun intent(context: Context, filters: FilterSelection, query: String) =
            Intent(context, EventsActivity::class.java)
                .putExtra(FiltersActivity.EXTRA_FILTERS, filters)
                .putExtra(FiltersActivity.EXTRA_QUERY, query)
    }
}
