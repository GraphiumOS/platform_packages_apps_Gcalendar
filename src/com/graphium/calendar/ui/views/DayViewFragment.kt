package com.graphium.calendar.ui.views

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.graphium.calendar.databinding.FragmentDayViewBinding
import com.graphium.calendar.ui.CalendarViewModel
import com.graphium.calendar.ui.dialogs.EventDetailBottomSheet
import com.graphium.calendar.ui.editor.EventEditorActivity
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class DayViewFragment : Fragment() {

    private var _binding: FragmentDayViewBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CalendarViewModel by activityViewModels()

    private val dayFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")
    private var didInitialScroll = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDayViewBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnPrevDay.setOnClickListener {
            viewModel.selectDate(viewModel.selectedDate.value.minusDays(1))
        }
        binding.btnNextDay.setOnClickListener {
            viewModel.selectDate(viewModel.selectedDate.value.plusDays(1))
        }

        binding.dayTimelineView.onEventClick = { occ ->
            EventDetailBottomSheet.newInstance(occ.event.id).apply {
                onEventChanged = { renderDay() }
            }.show(parentFragmentManager, "event_detail")
        }

        binding.dayTimelineView.onEmptySlotClick = { date, hour ->
            startActivity(EventEditorActivity.createNewIntent(requireContext(), date, hour))
        }

        binding.dayTimelineView.onEventRescheduled = { eventId, newStart, newEnd ->
            viewModel.rescheduleEvent(eventId, newStart, newEnd)
            val newTime = Instant.ofEpochMilli(newStart).atZone(ZoneId.systemDefault()).format(timeFormatter)
            Toast.makeText(requireContext(), "Moved event to $newTime", Toast.LENGTH_SHORT).show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.selectedDate, viewModel.events, viewModel.calendars) { _, _, _ -> Unit }
                    .collect { renderDay() }
            }
        }
    }

    private fun renderDay() {
        val date = viewModel.selectedDate.value
        binding.tvDayTitle.text = date.format(dayFormatter)
        val occurrences = viewModel.getOccurrencesInRange(date, date)
        val hidePrivate = viewModel.preferences.hidePrivateDetails

        val allDay = occurrences.filter { it.event.isAllDay }
        binding.allDayContainer.removeAllViews()
        if (allDay.isNotEmpty()) {
            binding.allDayContainer.visibility = View.VISIBLE
            val density = resources.displayMetrics.density
            for (occ in allDay) {
                val pill = TextView(requireContext()).apply {
                    text = if (occ.event.isPrivate && hidePrivate) "All day • Private Event" else "All day • ${occ.event.title}"
                    setTextColor(Color.WHITE)
                    textSize = 12f
                    setPadding((12 * density).toInt(), (6 * density).toInt(), (12 * density).toInt(), (6 * density).toInt())
                    background = GradientDrawable().apply {
                        cornerRadius = 12 * density
                        setColor(occ.displayColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (4 * density).toInt() }
                    setOnClickListener {
                        EventDetailBottomSheet.newInstance(occ.event.id)
                            .show(parentFragmentManager, "event_detail")
                    }
                }
                binding.allDayContainer.addView(pill)
            }
        } else {
            binding.allDayContainer.visibility = View.GONE
        }

        binding.dayTimelineView.submitDay(date, occurrences, hidePrivate)

        if (!didInitialScroll) {
            didInitialScroll = true
            binding.dayTimelineScroll.post {
                val scrollHour = (LocalTime.now().hour - 1).coerceIn(7, 18)
                binding.dayTimelineScroll.scrollTo(0, (scrollHour * binding.dayTimelineView.hourHeightPx).toInt())
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
