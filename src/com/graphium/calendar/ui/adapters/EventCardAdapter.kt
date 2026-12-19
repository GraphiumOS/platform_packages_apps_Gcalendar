package com.graphium.calendar.ui.adapters

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.graphium.calendar.R
import com.graphium.calendar.databinding.ItemEventCardBinding
import com.graphium.calendar.model.EventOccurrence
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class EventCardAdapter(
    private val hidePrivateDetails: () -> Boolean,
    private val enableDragToMoveDay: Boolean = false,
    private val onEventClick: (EventOccurrence) -> Unit
) : RecyclerView.Adapter<EventCardAdapter.EventViewHolder>() {

    private val items = mutableListOf<EventOccurrence>()
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    fun submitList(newItems: List<EventOccurrence>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EventViewHolder {
        val binding = ItemEventCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return EventViewHolder(binding)
    }

    override fun onBindViewHolder(holder: EventViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class EventViewHolder(
        private val binding: ItemEventCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(occ: EventOccurrence) {
            val ev = occ.event
            val masked = ev.isPrivate && hidePrivateDetails()

            binding.viewColorAccent.setBackgroundColor(occ.displayColor)
            binding.ivPrivateLock.visibility = if (ev.isPrivate) View.VISIBLE else View.GONE
            binding.tvEventTitle.text = if (masked) {
                binding.root.context.getString(R.string.private_event_masked)
            } else {
                ev.title
            }
            binding.tvConflictBadge.visibility = if (occ.hasConflict) View.VISIBLE else View.GONE

            val timeLabel = if (ev.isAllDay) {
                if (occ.isMultiDayContinuation) "All day (cont.)" else "All day"
            } else {
                val base = "${occ.startZoned().format(timeFormatter)} – ${occ.endZoned().format(timeFormatter)}"
                if (ev.timeZoneId != ZoneId.systemDefault().id) {
                    val tzTime = occ.startZoned(ev.eventTimeZone()).format(timeFormatter)
                    "$base ($tzTime ${ev.timeZoneId.substringAfter('/')})"
                } else base
            }
            binding.tvEventTime.text = "$timeLabel • ${occ.calendarName}"

            val metaParts = mutableListOf<String>()
            if (!masked && ev.location.isNotBlank()) metaParts.add(ev.location)
            if (ev.prepMinutes > 0) metaParts.add("${ev.prepMinutes}m prep")
            if (ev.travelMinutes > 0) metaParts.add("${ev.travelMinutes}m travel")
            if (ev.recurrenceRule.rruleValue != null) metaParts.add(ev.recurrenceRule.label)

            if (metaParts.isNotEmpty()) {
                binding.tvEventMeta.visibility = View.VISIBLE
                binding.tvEventMeta.text = metaParts.joinToString(" • ")
            } else {
                binding.tvEventMeta.visibility = View.GONE
            }

            if (!masked && ev.meetingLink.isNotBlank()) {
                binding.btnJoinMeeting.visibility = View.VISIBLE
                binding.btnJoinMeeting.setOnClickListener {
                    runCatching {
                        it.context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ev.meetingLink)))
                    }
                }
            } else {
                binding.btnJoinMeeting.visibility = View.GONE
            }

            binding.cardEvent.setOnClickListener { onEventClick(occ) }

            if (enableDragToMoveDay) {
                binding.cardEvent.setOnLongClickListener { view ->
                    val clip = ClipData.newPlainText("calendar_event_id", ev.id.toString())
                    val shadow = View.DragShadowBuilder(view)
                    view.startDragAndDrop(clip, shadow, ev.id, 0)
                    true
                }
            } else {
                binding.cardEvent.setOnLongClickListener(null)
            }
        }
    }
}
