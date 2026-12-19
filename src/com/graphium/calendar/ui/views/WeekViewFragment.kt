package com.graphium.calendar.ui.views

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.color.MaterialColors
import com.graphium.calendar.databinding.FragmentWeekViewBinding
import com.graphium.calendar.ui.CalendarViewModel
import com.graphium.calendar.ui.dialogs.EventDetailBottomSheet
import com.graphium.calendar.ui.editor.EventEditorActivity
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class WeekViewFragment : Fragment() {

    private var _binding: FragmentWeekViewBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CalendarViewModel by activityViewModels()

    private val rangeFmt = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private var didInitialScroll = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWeekViewBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnPrevWeek.setOnClickListener {
            viewModel.selectDate(viewModel.selectedDate.value.minusWeeks(1))
        }
        binding.btnNextWeek.setOnClickListener {
            viewModel.selectDate(viewModel.selectedDate.value.plusWeeks(1))
        }

        binding.weekTimelineView.onEventClick = { occ ->
            EventDetailBottomSheet.newInstance(occ.event.id).apply {
                onEventChanged = { renderWeek() }
            }.show(parentFragmentManager, "event_detail")
        }
        binding.weekTimelineView.onEmptyCellClick = { date, hour ->
            startActivity(EventEditorActivity.createNewIntent(requireContext(), date, hour))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.selectedDate, viewModel.events, viewModel.calendars) { _, _, _ -> Unit }
                    .collect { renderWeek() }
            }
        }
    }

    private fun renderWeek() {
        val anchor = viewModel.selectedDate.value
        val weekStart = anchor.minusDays((anchor.dayOfWeek.value - 1).toLong())
        val weekEnd = weekStart.plusDays(6)
        binding.tvWeekRange.text = "${weekStart.format(rangeFmt)} – ${weekEnd.format(rangeFmt)}, ${weekEnd.year}"

        binding.weekDaysHeader.removeAllViews()
        val primary = MaterialColors.getColor(requireContext(), androidx.appcompat.R.attr.colorPrimary, Color.BLUE)
        val onSurface = MaterialColors.getColor(requireContext(), com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val onVariant = MaterialColors.getColor(requireContext(), com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)
        val today = LocalDate.now()

        for (i in 0..6) {
            val d = weekStart.plusDays(i.toLong())
            val isToday = d == today
            val col = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { viewModel.selectDate(d) }
            }
            val dowTv = TextView(requireContext()).apply {
                text = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(if (isToday) primary else onVariant)
            }
            val numTv = TextView(requireContext()).apply {
                text = d.dayOfMonth.toString()
                textSize = 14f
                gravity = Gravity.CENTER
                setTypeface(null, if (isToday) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (isToday) primary else onSurface)
            }
            col.addView(dowTv)
            col.addView(numTv)
            binding.weekDaysHeader.addView(col)
        }

        val occurrences = viewModel.getOccurrencesInRange(weekStart, weekEnd)
        binding.weekTimelineView.submitWeek(weekStart, occurrences, viewModel.preferences.hidePrivateDetails)

        if (!didInitialScroll) {
            didInitialScroll = true
            binding.weekScrollView.post {
                binding.weekScrollView.scrollTo(0, (8 * binding.weekTimelineView.hourHeightPx).toInt())
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
