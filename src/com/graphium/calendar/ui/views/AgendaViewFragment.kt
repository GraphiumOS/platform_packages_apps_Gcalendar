package com.graphium.calendar.ui.views

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.graphium.calendar.R
import com.graphium.calendar.databinding.FragmentAgendaViewBinding
import com.graphium.calendar.databinding.ItemAgendaHeaderBinding
import com.graphium.calendar.databinding.ItemEventCardBinding
import com.graphium.calendar.model.EventOccurrence
import com.graphium.calendar.ui.CalendarViewModel
import com.graphium.calendar.ui.dialogs.EventDetailBottomSheet
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class AgendaViewFragment : Fragment() {

    private var _binding: FragmentAgendaViewBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CalendarViewModel by activityViewModels()

    private lateinit var agendaAdapter: AgendaAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAgendaViewBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        agendaAdapter = AgendaAdapter(
            hidePrivate = { viewModel.preferences.hidePrivateDetails },
            onEventClick = { occ ->
                EventDetailBottomSheet.newInstance(occ.event.id).apply {
                    onEventChanged = { renderAgenda() }
                }.show(parentFragmentManager, "event_detail")
            }
        )
        binding.rvAgenda.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAgenda.adapter = agendaAdapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.selectedDate, viewModel.events, viewModel.calendars) { _, _, _ -> }
                    .collect { renderAgenda() }
            }
        }
    }

    private fun renderAgenda() {
        val anchor = viewModel.selectedDate.value
        val occurrences = viewModel.getOccurrencesInRange(anchor, anchor.plusDays(30))
        val grouped = occurrences.groupBy { it.occurrenceDate }

        val rows = mutableListOf<AgendaRow>()
        val today = LocalDate.now()
        val headerFmt = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())

        for ((date, list) in grouped) {
            val prefix = when (date) {
                today -> "Today • "
                today.plusDays(1) -> "Tomorrow • "
                else -> ""
            }
            rows.add(AgendaRow.Header("$prefix${date.format(headerFmt)}", list.size))
            list.forEach { rows.add(AgendaRow.Item(it)) }
        }
        agendaAdapter.submit(rows)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private sealed class AgendaRow {
        data class Header(val title: String, val count: Int) : AgendaRow()
        data class Item(val occurrence: EventOccurrence) : AgendaRow()
    }

    private class AgendaAdapter(
        private val hidePrivate: () -> Boolean,
        private val onEventClick: (EventOccurrence) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private val rows = mutableListOf<AgendaRow>()
        private val timeFmt = DateTimeFormatter.ofPattern("h:mm a")

        fun submit(newRows: List<AgendaRow>) {
            rows.clear()
            rows.addAll(newRows)
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int = when (rows[position]) {
            is AgendaRow.Header -> 0
            is AgendaRow.Item -> 1
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == 0) {
                HeaderVH(ItemAgendaHeaderBinding.inflate(inflater, parent, false))
            } else {
                ItemVH(ItemEventCardBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = rows[position]) {
                is AgendaRow.Header -> (holder as HeaderVH).bind(row)
                is AgendaRow.Item -> (holder as ItemVH).bind(row.occurrence)
            }
        }

        override fun getItemCount(): Int = rows.size

        class HeaderVH(private val binding: ItemAgendaHeaderBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(header: AgendaRow.Header) {
                binding.tvAgendaDateHeader.text = header.title
                binding.tvAgendaDateCount.text = "${header.count} event${if (header.count == 1) "" else "s"}"
            }
        }

        inner class ItemVH(private val binding: ItemEventCardBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(occ: EventOccurrence) {
                val ev = occ.event
                val masked = ev.isPrivate && hidePrivate()
                binding.viewColorAccent.setBackgroundColor(occ.displayColor)
                binding.ivPrivateLock.visibility = if (ev.isPrivate) View.VISIBLE else View.GONE
                binding.tvEventTitle.text = if (masked) {
                    binding.root.context.getString(R.string.private_event_masked)
                } else ev.title
                binding.tvConflictBadge.visibility = if (occ.hasConflict) View.VISIBLE else View.GONE

                val timeText = if (ev.isAllDay) {
                    "All day"
                } else {
                    val base = "${occ.startZoned().format(timeFmt)} – ${occ.endZoned().format(timeFmt)}"
                    if (ev.timeZoneId != ZoneId.systemDefault().id) {
                        "$base (${ev.timeZoneId.substringAfter('/')})"
                    } else base
                }
                binding.tvEventTime.text = "$timeText • ${occ.calendarName}"

                val meta = buildList {
                    if (!masked && ev.location.isNotBlank()) add(ev.location)
                    if (ev.recurrenceRule.rruleValue != null) add(ev.recurrenceRule.label)
                }
                binding.tvEventMeta.visibility = if (meta.isNotEmpty()) View.VISIBLE else View.GONE
                binding.tvEventMeta.text = meta.joinToString(" • ")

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
            }
        }
    }
}
