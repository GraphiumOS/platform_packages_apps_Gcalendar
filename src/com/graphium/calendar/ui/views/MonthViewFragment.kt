package com.graphium.calendar.ui.views

import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.DragEvent
import android.view.Gravity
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
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.color.MaterialColors
import com.graphium.calendar.R
import com.graphium.calendar.databinding.FragmentMonthViewBinding
import com.graphium.calendar.databinding.ItemAgendaHeaderBinding
import com.graphium.calendar.databinding.ItemEventCardBinding
import com.graphium.calendar.databinding.ItemMonthDayBinding
import com.graphium.calendar.databinding.ItemTaskBinding
import com.graphium.calendar.model.EventOccurrence
import com.graphium.calendar.model.TaskItem
import com.graphium.calendar.ui.CalendarViewModel
import com.graphium.calendar.ui.dialogs.EventDetailBottomSheet
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

class MonthViewFragment : Fragment() {

    private var _binding: FragmentMonthViewBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CalendarViewModel by activityViewModels()

    private lateinit var monthGridAdapter: MonthGridAdapter
    private lateinit var dayScheduleAdapter: DayScheduleAdapter

    private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
    private val selectedDayFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())
    private var isCalendarCollapsed = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMonthViewBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        buildWeekDayHeaders()
        setupCollapsingCalendarBehavior()

        monthGridAdapter = MonthGridAdapter(
            onDateClick = { date -> viewModel.selectDate(date) },
            onEventDroppedOnDate = { eventId, targetDate ->
                viewModel.moveEventToDate(eventId, targetDate)
                viewModel.selectDate(targetDate)
                Toast.makeText(
                    requireContext(),
                    "Rescheduled to ${targetDate.format(selectedDayFormatter)}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
        binding.rvMonthGrid.layoutManager = GridLayoutManager(requireContext(), 7)
        binding.rvMonthGrid.adapter = monthGridAdapter

        dayScheduleAdapter = DayScheduleAdapter(
            hidePrivateDetails = { viewModel.preferences.hidePrivateDetails },
            onEventClick = { occ ->
                EventDetailBottomSheet.newInstance(occ.event.id).apply {
                    onEventChanged = { renderMonth() }
                }.show(parentFragmentManager, "event_detail")
            },
            onTaskToggle = { task -> viewModel.toggleTaskCompleted(task.id) },
            onTaskDelete = { task -> viewModel.deleteTask(task.id) }
        )
        binding.rvDaySchedule.layoutManager = LinearLayoutManager(requireContext())
        binding.rvDaySchedule.adapter = dayScheduleAdapter

        binding.btnPrevMonth.setOnClickListener {
            viewModel.setVisibleMonth(viewModel.visibleMonth.value.minusMonths(1))
        }
        binding.btnNextMonth.setOnClickListener {
            viewModel.setVisibleMonth(viewModel.visibleMonth.value.plusMonths(1))
        }
        binding.btnToggleCalendarVisibility.setOnClickListener {
            binding.monthAppBar.setExpanded(isCalendarCollapsed, true)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    viewModel.visibleMonth,
                    viewModel.selectedDate,
                    viewModel.events,
                    viewModel.calendars,
                    viewModel.tasks
                ) { _, _, _, _, _ -> }.collect {
                    renderMonth()
                }
            }
        }
    }

    private fun setupCollapsingCalendarBehavior() {
        binding.monthAppBar.addOnOffsetChangedListener(
            AppBarLayout.OnOffsetChangedListener { appBarLayout, verticalOffset ->
                val range = appBarLayout.totalScrollRange
                if (range <= 0) return@OnOffsetChangedListener
                val collapseFraction = abs(verticalOffset).toFloat() / range.toFloat()
                val visibleAlpha = (1f - collapseFraction * 1.25f).coerceIn(0f, 1f)
                binding.calendarCollapsibleContainer.alpha = visibleAlpha
                binding.calendarCollapsibleContainer.visibility =
                    if (collapseFraction >= 0.98f) View.INVISIBLE else View.VISIBLE

                val nowCollapsed = collapseFraction > 0.55f
                if (nowCollapsed != isCalendarCollapsed) {
                    isCalendarCollapsed = nowCollapsed
                    binding.btnToggleCalendarVisibility.text =
                        if (isCalendarCollapsed) "Show calendar" else "Hide calendar"
                }
            }
        )
    }

    private fun buildWeekDayHeaders() {
        binding.weekDayHeaderRow.removeAllViews()
        val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val textColor = MaterialColors.getColor(
            requireContext(),
            com.google.android.material.R.attr.colorOnSurfaceVariant,
            Color.GRAY
        )
        for (label in labels) {
            val tv = TextView(requireContext()).apply {
                text = label
                textSize = 11f
                setTextColor(textColor)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            binding.weekDayHeaderRow.addView(tv)
        }
    }

    private fun renderMonth() {
        val month = viewModel.visibleMonth.value
        val selected = viewModel.selectedDate.value
        binding.tvMonthLabel.text = month.format(monthFormatter)
        binding.tvSelectedDateHeading.text = selected.format(selectedDayFormatter)

        val firstOfMonth = month.atDay(1)
        val leadingEmpty = firstOfMonth.dayOfWeek.value - 1
        val gridStart = firstOfMonth.minusDays(leadingEmpty.toLong())
        val gridEnd = gridStart.plusDays(41)

        val occurrences = viewModel.getOccurrencesInRange(gridStart, gridEnd)
        val byDate = occurrences.groupBy { it.occurrenceDate }

        val cells = (0..41).map { offset ->
            val date = gridStart.plusDays(offset.toLong())
            MonthCell(
                date = date,
                inCurrentMonth = YearMonth.from(date) == month,
                isToday = date == LocalDate.now(),
                isSelected = date == selected,
                dotColors = byDate[date].orEmpty().map { it.displayColor }.distinct().take(4)
            )
        }
        monthGridAdapter.submitCells(cells)

        val selectedEvents = byDate[selected].orEmpty()
        val selectedTasks = viewModel.getTasksForDate(selected)

        val rows = mutableListOf<DayScheduleRow>()
        if (selectedEvents.isNotEmpty()) {
            rows.add(DayScheduleRow.SectionHeader("Events", "${selectedEvents.size}"))
            selectedEvents.forEach { rows.add(DayScheduleRow.EventRow(it)) }
        }
        if (selectedTasks.isNotEmpty()) {
            val openCount = selectedTasks.count { !it.isCompleted }
            rows.add(DayScheduleRow.SectionHeader("Tasks", "$openCount open"))
            selectedTasks.forEach { rows.add(DayScheduleRow.TaskRow(it)) }
        }
        if (rows.isEmpty()) {
            rows.add(DayScheduleRow.EmptyRow("No events or tasks for this day. Tap + to add one."))
        }
        dayScheduleAdapter.submit(rows)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private data class MonthCell(
        val date: LocalDate,
        val inCurrentMonth: Boolean,
        val isToday: Boolean,
        val isSelected: Boolean,
        val dotColors: List<Int>
    )

    private sealed class DayScheduleRow {
        data class SectionHeader(val title: String, val trailing: String) : DayScheduleRow()
        data class EventRow(val occurrence: EventOccurrence) : DayScheduleRow()
        data class TaskRow(val task: TaskItem) : DayScheduleRow()
        data class EmptyRow(val message: String) : DayScheduleRow()
    }

    private class DayScheduleAdapter(
        private val hidePrivateDetails: () -> Boolean,
        private val onEventClick: (EventOccurrence) -> Unit,
        private val onTaskToggle: (TaskItem) -> Unit,
        private val onTaskDelete: (TaskItem) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private val items = mutableListOf<DayScheduleRow>()
        private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")
        private val dueFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

        fun submit(newItems: List<DayScheduleRow>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int = when (items[position]) {
            is DayScheduleRow.SectionHeader -> 0
            is DayScheduleRow.EventRow -> 1
            is DayScheduleRow.TaskRow -> 2
            is DayScheduleRow.EmptyRow -> 3
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return when (viewType) {
                0 -> HeaderVH(ItemAgendaHeaderBinding.inflate(inflater, parent, false))
                1 -> EventVH(ItemEventCardBinding.inflate(inflater, parent, false))
                2 -> TaskVH(ItemTaskBinding.inflate(inflater, parent, false))
                else -> {
                    val tv = TextView(parent.context).apply {
                        gravity = Gravity.CENTER
                        val p = (28 * parent.context.resources.displayMetrics.density).toInt()
                        setPadding(p, p, p, p)
                        textSize = 14f
                        setTextColor(
                            MaterialColors.getColor(
                                parent.context,
                                com.google.android.material.R.attr.colorOnSurfaceVariant,
                                Color.GRAY
                            )
                        )
                        layoutParams = RecyclerView.LayoutParams(
                            RecyclerView.LayoutParams.MATCH_PARENT,
                            RecyclerView.LayoutParams.WRAP_CONTENT
                        )
                    }
                    EmptyVH(tv)
                }
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = items[position]) {
                is DayScheduleRow.SectionHeader -> (holder as HeaderVH).bind(row)
                is DayScheduleRow.EventRow -> (holder as EventVH).bind(row.occurrence)
                is DayScheduleRow.TaskRow -> (holder as TaskVH).bind(row.task)
                is DayScheduleRow.EmptyRow -> (holder as EmptyVH).bind(row.message)
            }
        }

        override fun getItemCount(): Int = items.size

        class HeaderVH(private val binding: ItemAgendaHeaderBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(header: DayScheduleRow.SectionHeader) {
                binding.tvAgendaDateHeader.text = header.title
                binding.tvAgendaDateCount.text = header.trailing
            }
        }

        class EmptyVH(private val tv: TextView) : RecyclerView.ViewHolder(tv) {
            fun bind(msg: String) {
                tv.text = msg
            }
        }

        inner class EventVH(private val binding: ItemEventCardBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(occ: EventOccurrence) {
                val ev = occ.event
                val masked = ev.isPrivate && hidePrivateDetails()

                binding.viewColorAccent.setBackgroundColor(occ.displayColor)
                binding.ivPrivateLock.visibility = if (ev.isPrivate) View.VISIBLE else View.GONE
                binding.tvEventTitle.text = if (masked) {
                    binding.root.context.getString(R.string.private_event_masked)
                } else ev.title
                binding.tvConflictBadge.visibility = if (occ.hasConflict) View.VISIBLE else View.GONE

                val timeLabel = if (ev.isAllDay) {
                    if (occ.isMultiDayContinuation) "All day (cont.)" else "All day"
                } else {
                    val base = "${occ.startZoned().format(timeFormatter)} – ${occ.endZoned().format(timeFormatter)}"
                    if (ev.timeZoneId != ZoneId.systemDefault().id) {
                        "$base (${ev.timeZoneId.substringAfter('/')})"
                    } else base
                }
                binding.tvEventTime.text = "$timeLabel • ${occ.calendarName}"

                val metaParts = buildList {
                    if (!masked && ev.location.isNotBlank()) add(ev.location)
                    if (ev.recurrenceRule.rruleValue != null) add(ev.recurrenceRule.label)
                }
                binding.tvEventMeta.visibility = if (metaParts.isNotEmpty()) View.VISIBLE else View.GONE
                binding.tvEventMeta.text = metaParts.joinToString(" • ")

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
                binding.cardEvent.setOnLongClickListener { view ->
                    val clip = ClipData.newPlainText("calendar_event_id", ev.id.toString())
                    val shadow = View.DragShadowBuilder(view)
                    view.startDragAndDrop(clip, shadow, ev.id, 0)
                    true
                }
            }
        }

        inner class TaskVH(private val binding: ItemTaskBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(task: TaskItem) {
                binding.cbTaskDone.setOnCheckedChangeListener(null)
                binding.cbTaskDone.isChecked = task.isCompleted
                binding.tvTaskTitle.text = task.title
                binding.tvTaskTitle.paintFlags = if (task.isCompleted) {
                    binding.tvTaskTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                } else {
                    binding.tvTaskTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                }
                val dueStr = task.dueDateMillis?.let {
                    "Due " + Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(dueFmt)
                } ?: "Task"
                val notesPart = if (task.notes.isNotBlank()) " • ${task.notes}" else ""
                binding.tvTaskMeta.text = "$dueStr$notesPart"

                binding.cbTaskDone.setOnCheckedChangeListener { _, _ -> onTaskToggle(task) }
                binding.btnDeleteTask.setOnClickListener { onTaskDelete(task) }
            }
        }
    }

    private class MonthGridAdapter(
        private val onDateClick: (LocalDate) -> Unit,
        private val onEventDroppedOnDate: (Long, LocalDate) -> Unit
    ) : RecyclerView.Adapter<MonthGridAdapter.DayVH>() {

        private val cells = mutableListOf<MonthCell>()

        fun submitCells(newCells: List<MonthCell>) {
            cells.clear()
            cells.addAll(newCells)
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DayVH {
            val binding = ItemMonthDayBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return DayVH(binding)
        }

        override fun onBindViewHolder(holder: DayVH, position: Int) {
            holder.bind(cells[position])
        }

        override fun getItemCount(): Int = cells.size

        inner class DayVH(private val binding: ItemMonthDayBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(cell: MonthCell) {
                val ctx = binding.root.context
                val primary = MaterialColors.getColor(ctx, androidx.appcompat.R.attr.colorPrimary, Color.BLUE)
                val onPrimary = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE)
                val primaryContainer = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorPrimaryContainer, Color.LTGRAY)
                val onPrimaryContainer = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnPrimaryContainer, Color.BLACK)
                val onSurface = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
                val onSurfaceVariant = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)

                binding.tvDayNumber.text = cell.date.dayOfMonth.toString()

                when {
                    cell.isToday -> {
                        val bg = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(primary)
                        }
                        binding.tvDayNumber.background = bg
                        binding.tvDayNumber.setTextColor(onPrimary)
                    }
                    cell.isSelected -> {
                        val bg = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(primaryContainer)
                        }
                        binding.tvDayNumber.background = bg
                        binding.tvDayNumber.setTextColor(onPrimaryContainer)
                    }
                    else -> {
                        binding.tvDayNumber.background = null
                        binding.tvDayNumber.setTextColor(if (cell.inCurrentMonth) onSurface else onSurfaceVariant)
                    }
                }
                binding.tvDayNumber.alpha = if (cell.inCurrentMonth) 1f else 0.42f

                binding.dotsContainer.removeAllViews()
                val density = ctx.resources.displayMetrics.density
                val dotSize = (6 * density).toInt()
                val margin = (2 * density).toInt()
                for (color in cell.dotColors) {
                    val dot = View(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                            setMargins(margin, 0, margin, 0)
                        }
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(color)
                        }
                    }
                    binding.dotsContainer.addView(dot)
                }

                binding.dayCellRoot.setOnClickListener { onDateClick(cell.date) }

                binding.dayCellRoot.setOnDragListener { v, dragEvent ->
                    when (dragEvent.action) {
                        DragEvent.ACTION_DRAG_STARTED -> true
                        DragEvent.ACTION_DRAG_ENTERED -> {
                            v.setBackgroundColor(primaryContainer)
                            true
                        }
                        DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> {
                            v.setBackgroundColor(Color.TRANSPARENT)
                            true
                        }
                        DragEvent.ACTION_DROP -> {
                            v.setBackgroundColor(Color.TRANSPARENT)
                            val eventId = (dragEvent.localState as? Long)
                                ?: dragEvent.clipData?.getItemAt(0)?.text?.toString()?.toLongOrNull()
                            if (eventId != null) {
                                onEventDroppedOnDate(eventId, cell.date)
                            }
                            true
                        }
                        else -> false
                    }
                }
            }
        }
    }
}
