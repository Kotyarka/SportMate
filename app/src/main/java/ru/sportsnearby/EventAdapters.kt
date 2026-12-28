package ru.sportsnearby

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import ru.sportsnearby.databinding.ItemEventBinding

internal data class EventRow(val event: SportEvent, val catalog: FilterCatalog, val available: Int)

internal class EventCardAdapter(private val onDetails: (EventRow) -> Unit) :
    ListAdapter<EventRow, EventCardAdapter.Holder>(Diff) {

    init {
        stateRestorationPolicy = StateRestorationPolicy.PREVENT_WHEN_EMPTY
    }

    class Holder(val binding: ItemEventBinding) : RecyclerView.ViewHolder(binding.root)

    private val displayed = mutableSetOf<String>()
    var selectedId: String? = null
        set(value) {
            val previous = field
            field = value
            currentList.forEachIndexed { index, row ->
                if (row.event.id == previous || row.event.id == value) notifyItemChanged(index)
            }
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val inflater = LayoutInflater.from(parent.context)
        return Holder(ItemEventBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        val (event, catalog, available) = row
        val context = holder.itemView.context
        with(holder.binding) {
            title.text = event.title
            schedule.text = context.getString(
                R.string.event_schedule, catalog.label(catalog.days, event.day), event.time
            )
            place.text = context.getString(R.string.event_location, event.place, event.distance)
            summary.text = context.getString(
                R.string.event_summary, catalog.label(catalog.levels, event.level), context.placeText(available)
            )
            root.background = context.roundBackground(
                R.color.surface, 13f, if (selectedId == event.id) R.color.accent else null
            )
            root.animate().cancel()
            root.alpha = 1f
            root.translationY = 0f
            if (displayed.add(event.id)) {
                root.alpha = 0f
                root.translationY = context.dp(12f).toFloat()
                root.animate().alpha(1f).translationY(0f)
                    .setStartDelay(position.coerceAtMost(4) * 55L).setDuration(220).start()
            }
            details.setOnClickListener {
                details.scaleX = 0.94f
                details.scaleY = 0.94f
                details.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                onDetails(row)
            }
        }
    }

    private object Diff : DiffUtil.ItemCallback<EventRow>() {
        override fun areItemsTheSame(oldItem: EventRow, newItem: EventRow) =
            oldItem.event.id == newItem.event.id

        override fun areContentsTheSame(oldItem: EventRow, newItem: EventRow) = oldItem == newItem
    }
}

internal class MapHeaderAdapter(private val onSelect: (SportEvent) -> Unit) :
    RecyclerView.Adapter<MapHeaderAdapter.Holder>() {
    private var data: EventData? = null
    private var zoom = 1f
    private var onZoomChanged: ((Float) -> Unit)? = null

    class Holder(val map: MapPanel) : RecyclerView.ViewHolder(map)

    fun submit(catalog: FilterCatalog, events: List<SportEvent>, scale: Float, onZoom: (Float) -> Unit) {
        data = EventData(catalog, events)
        zoom = scale
        onZoomChanged = onZoom
        notifyItemChanged(0)
    }

    override fun getItemCount() = 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val context = parent.context
        val map = MapPanel(context)
        map.onMarkerClick = { group -> group.firstOrNull()?.let(onSelect) }
        map.onZoomChanged = {
            zoom = it
            onZoomChanged?.invoke(it)
        }
        map.layoutParams = RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, context.dp(380f)
        ).apply { bottomMargin = context.dp(12f) }
        return Holder(map)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.map.setZoom(zoom)
        data?.let { holder.map.submitEvents(it.catalog, it.events) }
    }
}
