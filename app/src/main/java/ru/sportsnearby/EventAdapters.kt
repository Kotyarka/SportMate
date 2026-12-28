package ru.sportsnearby

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import ru.sportsnearby.databinding.ItemEventBinding

internal data class EventRow(val event: SportEvent, val catalog: FilterCatalog, val available: Int)

internal class EventCardAdapter(private val onDetails: (SportEvent) -> Unit) :
    ListAdapter<EventRow, EventCardAdapter.Holder>(Diff) {

    init {
        stateRestorationPolicy = StateRestorationPolicy.PREVENT_WHEN_EMPTY
    }

    class Holder(val binding: ItemEventBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val inflater = LayoutInflater.from(parent.context)
        return Holder(ItemEventBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val (event, catalog, available) = getItem(position)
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
            details.setOnClickListener { onDetails(event) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<EventRow>() {
        override fun areItemsTheSame(oldItem: EventRow, newItem: EventRow) =
            oldItem.event.id == newItem.event.id

        override fun areContentsTheSame(oldItem: EventRow, newItem: EventRow) = oldItem == newItem
    }
}

internal class MapHeaderAdapter : RecyclerView.Adapter<MapHeaderAdapter.Holder>() {
    private var data: EventData? = null

    class Holder(val map: MapPanel) : RecyclerView.ViewHolder(map)

    fun submit(catalog: FilterCatalog, events: List<SportEvent>) {
        data = EventData(catalog, events)
        notifyItemChanged(0)
    }

    override fun getItemCount() = 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val context = parent.context
        val map = MapPanel(context)
        map.layoutParams = RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, context.dp(380f)
        ).apply { bottomMargin = context.dp(12f) }
        return Holder(map)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        data?.let { holder.map.submitEvents(it.catalog, it.events) }
    }
}
