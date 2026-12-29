package ru.sportsnearby

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.recyclerview.widget.ConcatAdapter
import ru.sportsnearby.databinding.ActivityEventsBinding

class EventsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEventsBinding
    private val model: EventViewModel by viewModels()
    private val registrations by lazy { LocalRegistrations(this) }
    private var selectedIds: Set<String>? = null
    private var allRows: List<EventRow> = emptyList()
    private val cards = EventCardAdapter { row ->
        startActivity(DetailsActivity.intent(this, row.event, row.catalog))
    }
    private val mapHeader = MapHeaderAdapter { group ->
        selectedIds = group.map { it.id }.toSet()
        showCards()
    }
    private val subscription by lazy { EventSubscription(this) }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        enableSubscription()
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
        selectedIds = (savedInstanceState ?: intent.extras)?.getStringArrayList(MARKER_IDS)?.toSet()
        binding = ActivityEventsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.back.setOnClickListener { finish() }
        binding.subscription.setOnClickListener { changeSubscription() }
        binding.results.adapter = ConcatAdapter(mapHeader, cards)
        model.state.observe(this) { state ->
            when (state) {
                LoadState.Loading -> showMessage(R.string.loading)
                LoadState.Error -> showMessage(R.string.load_error, R.string.retry) { model.reload() }
                is LoadState.Ready -> render(state.data)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        selectedIds?.let { outState.putStringArrayList(MARKER_IDS, ArrayList(it)) }
    }

    private fun showCards() {
        val ids = selectedIds
        cards.submitList(if (ids == null) allRows else allRows.filter { it.event.id in ids })
    }

    private fun changeSubscription() {
        val filters = model.filters ?: return
        if (subscription.matches(filters, model.query)) {
            subscription.cancel()
            updateButton(filters)
        } else if (subscription.active) {
            AlertDialog.Builder(this).setMessage(R.string.replace_question)
                .setPositiveButton(R.string.replace) { _, _ -> requestNotifications() }
                .setNegativeButton(R.string.unsubscribe) { _, _ ->
                    subscription.cancel()
                    updateButton(filters)
                }
                .setNeutralButton(android.R.string.cancel, null).show()
        } else requestNotifications()
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !subscription.allowed()) {
            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else enableSubscription()
    }

    private fun enableSubscription() {
        if (!subscription.allowed()) {
            Toast.makeText(this, R.string.blocked, Toast.LENGTH_LONG).show()
            return
        }
        val data = (model.state.value as? LoadState.Ready)?.data ?: return
        val filters = model.filters ?: return
        subscription.subscribe(filters, model.query, data.matching(filters, model.query))
        updateButton(filters)
    }

    private fun updateButton(filters: FilterSelection) {
        binding.subscription.setText(when {
            subscription.matches(filters, model.query) -> R.string.unsubscribe
            subscription.active -> R.string.replace_subscription
            else -> R.string.subscribe
        })
    }

    override fun onRestart() {
        super.onRestart()
        (model.state.value as? LoadState.Ready)?.let { render(it.data) }
    }

    private fun render(data: EventData) {
        val filters = model.filters ?: return
        binding.offline.visible(data.offline)
        binding.subscription.visible(true)
        updateButton(filters)
        val events = data.matching(filters, model.query)
        if (events.isEmpty()) {
            showMessage(R.string.no_events, R.string.change_filters) {
                setResult(EDIT_FILTERS)
                finish()
            }
            return
        }
        binding.state.visible(false)
        binding.results.visible(true)
        allRows = events.map { event ->
            EventRow(event, data.catalog, registrations.availablePlaces(event))
        }
        val mapEvents = allRows.map { it.event.copy(freePlaces = it.available) }
        mapHeader.submit(data.catalog, mapEvents, model.zoom, selectedIds.orEmpty()) {
            model.zoom = it
        }
        showCards()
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

        private const val MARKER_IDS = "marker_event_ids"

        fun intent(context: Context, filters: FilterSelection, query: String, group: List<SportEvent>? = null) =
            Intent(context, EventsActivity::class.java)
                .putExtra(FiltersActivity.EXTRA_FILTERS, filters)
                .putExtra(FiltersActivity.EXTRA_QUERY, query)
                .putStringArrayListExtra(MARKER_IDS, group?.mapTo(ArrayList()) { it.id })
    }
}
