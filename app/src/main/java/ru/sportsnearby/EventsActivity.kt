package ru.sportsnearby

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.recyclerview.widget.ConcatAdapter
import ru.sportsnearby.databinding.ActivityEventsBinding

class EventsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEventsBinding
    private val model: EventViewModel by viewModels()
    private val registrations by lazy { LocalRegistrations(this) }
    private val mapHeader = MapHeaderAdapter()
    private val cards = EventCardAdapter { event ->
        val data = (model.state.value as LoadState.Ready).data
        startActivity(DetailsActivity.intent(this, event, data.catalog))
    }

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
        binding.action.setOnClickListener { model.reload() }
        model.state.observe(this) { state ->
            when (state) {
                LoadState.Loading -> showMessage(R.string.loading, loading = true)
                LoadState.Error -> showMessage(R.string.load_error, retry = true)
                is LoadState.Ready -> render(state.data)
            }
        }
    }

    override fun onRestart() {
        super.onRestart()
        (model.state.value as? LoadState.Ready)?.let { render(it.data) }
    }

    private fun render(data: EventData) {
        val events = data.matching(model.filters ?: return, model.query)
        if (events.isEmpty()) {
            showMessage(R.string.no_events)
            return
        }
        binding.state.visible(false)
        binding.results.visible(true)
        val rows = events.map { event ->
            EventRow(event, data.catalog, registrations.availablePlaces(event))
        }
        mapHeader.submit(data.catalog, rows.map { it.event.copy(freePlaces = it.available) })
        cards.submitList(rows)
    }

    private fun showMessage(message: Int, loading: Boolean = false, retry: Boolean = false) {
        binding.results.visible(false)
        binding.state.visible(true)
        binding.progress.visible(loading)
        binding.message.setText(message)
        binding.action.visible(retry)
    }

    companion object {
        fun intent(context: Context, filters: FilterSelection, query: String) =
            Intent(context, EventsActivity::class.java)
                .putExtra(FiltersActivity.EXTRA_FILTERS, filters)
                .putExtra(FiltersActivity.EXTRA_QUERY, query)
    }
}
