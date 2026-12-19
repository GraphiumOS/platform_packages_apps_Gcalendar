package com.graphium.calendar.ui.productivity

import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.graphium.calendar.R
import com.graphium.calendar.databinding.FragmentProductivityBinding
import com.graphium.calendar.databinding.ItemHabitBinding
import com.graphium.calendar.databinding.ItemTaskBinding
import com.graphium.calendar.model.EventPriority
import com.graphium.calendar.model.HabitItem
import com.graphium.calendar.model.TaskItem
import com.graphium.calendar.ui.CalendarViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class ProductivityFragment : Fragment() {

    private var _binding: FragmentProductivityBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CalendarViewModel by activityViewModels()

    private var showingHabits = false
    private lateinit var taskAdapter: TaskAdapter
    private lateinit var habitAdapter: HabitAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProductivityBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        taskAdapter = TaskAdapter(
            onToggle = { viewModel.toggleTaskCompleted(it.id) },
            onDelete = { viewModel.deleteTask(it.id) }
        )
        habitAdapter = HabitAdapter(
            onToggleDay = { habit, date -> viewModel.toggleHabitDate(habit.id, date) },
            onDelete = { viewModel.deleteHabit(it.id) }
        )

        binding.rvProductivity.layoutManager = LinearLayoutManager(requireContext())
        binding.rvProductivity.adapter = taskAdapter

        binding.toggleProductivity.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            showingHabits = checkedId == R.id.btnTabHabits
            binding.rvProductivity.adapter = if (showingHabits) habitAdapter else taskAdapter
            renderLists()
        }

        binding.btnAddProductivityItem.setOnClickListener {
            if (showingHabits) showAddHabitDialog() else showAddTaskDialog()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.tasks, viewModel.habits) { _, _ -> Unit }
                    .collect { renderLists() }
            }
        }
    }

    private fun renderLists() {
        val tasks = viewModel.tasks.value
        val habits = viewModel.habits.value
        val today = LocalDate.now()
        val openTasks = tasks.count { !it.isCompleted }
        val habitsToday = habits.count { it.isCompletedOn(today) }
        binding.tvProductivitySummary.text = "$openTasks open tasks • $habitsToday/${habits.size} habits done today"

        taskAdapter.submit(tasks)
        habitAdapter.submit(habits)
    }

    private fun showAddTaskDialog() {
        val ctx = requireContext()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val titleInput = EditText(ctx).apply { hint = "Task title" }
        val notesInput = EditText(ctx).apply { hint = "Notes (optional)" }
        container.addView(titleInput)
        container.addView(notesInput)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("New Task")
            .setView(container)
            .setPositiveButton("Add") { _, _ ->
                val title = titleInput.text.toString().trim()
                if (title.isNotBlank()) {
                    viewModel.saveTask(
                        TaskItem(
                            title = title,
                            notes = notesInput.text.toString().trim(),
                            dueDateMillis = System.currentTimeMillis() + 3_600_000L * 4,
                            priority = EventPriority.HIGH,
                            followUpMinutes = 60
                        )
                    )
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddHabitDialog() {
        val ctx = requireContext()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val titleInput = EditText(ctx).apply { hint = "Habit / Routine name (e.g. Evening Walk)" }
        val goalInput = EditText(ctx).apply {
            hint = "Target days per week (1-7)"
            setText("5")
        }
        container.addView(titleInput)
        container.addView(goalInput)

        val palette = listOf(0xFF1A73E8.toInt(), 0xFF0F9D58.toInt(), 0xFFE65100.toInt(), 0xFF8E24AA.toInt(), 0xFF00838F.toInt())

        MaterialAlertDialogBuilder(ctx)
            .setTitle("New Habit Routine")
            .setView(container)
            .setPositiveButton("Create") { _, _ ->
                val title = titleInput.text.toString().trim()
                if (title.isNotBlank()) {
                    val goal = goalInput.text.toString().toIntOrNull()?.coerceIn(1, 7) ?: 5
                    viewModel.saveHabit(
                        HabitItem(
                            title = title,
                            targetDaysPerWeek = goal,
                            colorInt = palette[viewModel.habits.value.size % palette.size]
                        )
                    )
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private class TaskAdapter(
        private val onToggle: (TaskItem) -> Unit,
        private val onDelete: (TaskItem) -> Unit
    ) : RecyclerView.Adapter<TaskAdapter.TaskVH>() {

        private val items = mutableListOf<TaskItem>()
        private val dueFmt = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())

        fun submit(newItems: List<TaskItem>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskVH =
            TaskVH(ItemTaskBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: TaskVH, position: Int) = holder.bind(items[position])
        override fun getItemCount(): Int = items.size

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
                } ?: "No due date"
                val notesPart = if (task.notes.isNotBlank()) " • ${task.notes}" else ""
                binding.tvTaskMeta.text = "$dueStr • ${task.priority.label}$notesPart"

                binding.cbTaskDone.setOnCheckedChangeListener { _, _ -> onToggle(task) }
                binding.btnDeleteTask.setOnClickListener { onDelete(task) }
            }
        }
    }

    private class HabitAdapter(
        private val onToggleDay: (HabitItem, LocalDate) -> Unit,
        private val onDelete: (HabitItem) -> Unit
    ) : RecyclerView.Adapter<HabitAdapter.HabitVH>() {

        private val items = mutableListOf<HabitItem>()

        fun submit(newItems: List<HabitItem>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HabitVH =
            HabitVH(ItemHabitBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: HabitVH, position: Int) = holder.bind(items[position])
        override fun getItemCount(): Int = items.size

        inner class HabitVH(private val binding: ItemHabitBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(habit: HabitItem) {
                val ctx = binding.root.context
                val today = LocalDate.now()
                (binding.viewHabitColor.background as? GradientDrawable)?.setColor(habit.colorInt)
                binding.tvHabitTitle.text = habit.title
                binding.tvHabitStreak.text = "${habit.currentStreak(today)}d streak"
                binding.tvHabitGoal.text =
                    "Goal: ${habit.completionsThisWeek(today)}/${habit.targetDaysPerWeek} days this week • Reminder ${habit.reminderTime}"

                binding.habitWeekRow.removeAllViews()
                val density = ctx.resources.displayMetrics.density
                val inactiveBg = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorSurfaceVariant, Color.LTGRAY)
                val onSurface = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)

                // Show last 7 days ending today
                for (offset in 6 downTo 0) {
                    val day = today.minusDays(offset.toLong())
                    val done = habit.isCompletedOn(day)
                    val btn = TextView(ctx).apply {
                        text = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                        textSize = 12f
                        gravity = Gravity.CENTER
                        setTextColor(if (done) Color.WHITE else onSurface)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(if (done) habit.colorInt else inactiveBg)
                        }
                        val size = (34 * density).toInt()
                        layoutParams = LinearLayout.LayoutParams(size, size).apply {
                            setMargins((4 * density).toInt(), 0, (4 * density).toInt(), 0)
                        }
                        setOnClickListener { onToggleDay(habit, day) }
                    }
                    binding.habitWeekRow.addView(btn)
                }

                binding.root.setOnLongClickListener {
                    MaterialAlertDialogBuilder(ctx)
                        .setTitle("Delete habit \"${habit.title}\"?")
                        .setPositiveButton("Delete") { _, _ -> onDelete(habit) }
                        .setNegativeButton("Cancel", null)
                        .show()
                    true
                }
            }
        }
    }
}
