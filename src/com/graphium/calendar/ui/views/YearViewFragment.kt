package com.graphium.calendar.ui.views

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.graphium.calendar.databinding.FragmentYearViewBinding
import com.graphium.calendar.databinding.ItemYearMonthBinding
import com.graphium.calendar.model.CalendarViewMode
import com.graphium.calendar.ui.CalendarViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

class YearViewFragment : Fragment() {

    private var _binding: FragmentYearViewBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CalendarViewModel by activityViewModels()

    private var displayedYear: Int = LocalDate.now().year
    private lateinit var adapter: YearMonthsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentYearViewBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        displayedYear = viewModel.visibleMonth.value.year

        adapter = YearMonthsAdapter { month ->
            viewModel.setVisibleMonth(month)
            viewModel.selectDate(month.atDay(1))
            viewModel.setViewMode(CalendarViewMode.MONTH)
        }
        binding.rvYearMonths.layoutManager = GridLayoutManager(requireContext(), 2)
        binding.rvYearMonths.adapter = adapter

        binding.btnPrevYear.setOnClickListener {
            displayedYear--
            renderYear()
        }
        binding.btnNextYear.setOnClickListener {
            displayedYear++
            renderYear()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.events, viewModel.calendars) { _, _ -> Unit }
                    .collect { renderYear() }
            }
        }
    }

    private fun renderYear() {
        binding.tvYearTitle.text = displayedYear.toString()
        val yearStart = LocalDate.of(displayedYear, 1, 1)
        val yearEnd = LocalDate.of(displayedYear, 12, 31)
        val occurrences = viewModel.getOccurrencesInRange(yearStart, yearEnd)
        val byMonth = occurrences.groupBy { YearMonth.from(it.occurrenceDate) }

        val items = (1..12).map { m ->
            val ym = YearMonth.of(displayedYear, m)
            val days = byMonth[ym].orEmpty().map { it.occurrenceDate.dayOfMonth }.toSet()
            ym to days
        }
        adapter.submit(items)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private class YearMonthsAdapter(
        private val onMonthClick: (YearMonth) -> Unit
    ) : RecyclerView.Adapter<YearMonthsAdapter.MonthVH>() {

        private val data = mutableListOf<Pair<YearMonth, Set<Int>>>()

        fun submit(items: List<Pair<YearMonth, Set<Int>>>) {
            data.clear()
            data.addAll(items)
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MonthVH {
            val binding = ItemYearMonthBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return MonthVH(binding)
        }

        override fun onBindViewHolder(holder: MonthVH, position: Int) {
            val (ym, days) = data[position]
            holder.bind(ym, days)
        }

        override fun getItemCount(): Int = data.size

        inner class MonthVH(private val binding: ItemYearMonthBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(ym: YearMonth, days: Set<Int>) {
                binding.tvMiniMonthTitle.text = ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
                binding.miniMonthGrid.bind(ym, days)
                binding.root.setOnClickListener { onMonthClick(ym) }
            }
        }
    }
}
