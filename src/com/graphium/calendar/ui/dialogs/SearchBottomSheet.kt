package com.graphium.calendar.ui.dialogs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.graphium.calendar.databinding.DialogSearchBinding
import com.graphium.calendar.model.EventCategory
import com.graphium.calendar.model.EventFilter
import com.graphium.calendar.model.EventPriority
import com.graphium.calendar.ui.CalendarViewModel
import com.graphium.calendar.ui.adapters.EventCardAdapter

class SearchBottomSheet : BottomSheetDialogFragment() {

    private var _binding: DialogSearchBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CalendarViewModel by activityViewModels()

    private lateinit var adapter: EventCardAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        adapter = EventCardAdapter(
            hidePrivateDetails = { viewModel.preferences.hidePrivateDetails },
            onEventClick = { occ ->
                dismiss()
                EventDetailBottomSheet.newInstance(occ.event.id)
                    .show(parentFragmentManager, "event_detail")
            }
        )
        binding.rvSearchResults.layoutManager = LinearLayoutManager(requireContext())
        binding.rvSearchResults.adapter = adapter

        binding.etSearchQuery.doAfterTextChanged { runSearch() }
        binding.chipFilterMeetings.setOnCheckedChangeListener { _, _ -> runSearch() }
        binding.chipFilterHighPriority.setOnCheckedChangeListener { _, _ -> runSearch() }
        binding.chipFilterWork.setOnCheckedChangeListener { _, _ -> runSearch() }
        binding.chipFilterHealth.setOnCheckedChangeListener { _, _ -> runSearch() }
        binding.chipFilterTravel.setOnCheckedChangeListener { _, _ -> runSearch() }

        runSearch()
    }

    private fun runSearch() {
        val categories = mutableSetOf<EventCategory>()
        if (binding.chipFilterWork.isChecked) {
            categories.add(EventCategory.WORK)
            categories.add(EventCategory.MEETING)
            categories.add(EventCategory.FOCUS)
        }
        if (binding.chipFilterHealth.isChecked) categories.add(EventCategory.HEALTH)
        if (binding.chipFilterTravel.isChecked) categories.add(EventCategory.TRAVEL)

        val filter = EventFilter(
            query = binding.etSearchQuery.text?.toString().orEmpty(),
            categories = categories,
            minPriority = if (binding.chipFilterHighPriority.isChecked) EventPriority.HIGH else null,
            onlyWithMeetingLink = binding.chipFilterMeetings.isChecked
        )
        val results = viewModel.searchEvents(filter)
        binding.tvSearchResultCount.text = "${results.size} match${if (results.size == 1) "" else "es"}"
        adapter.submitList(results)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
