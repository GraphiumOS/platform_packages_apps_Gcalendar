package com.graphium.calendar.ui.dialogs

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.graphium.calendar.R
import com.graphium.calendar.data.CalendarPreferences
import com.graphium.calendar.data.CalendarRepository
import com.graphium.calendar.databinding.BottomSheetEventDetailBinding
import com.graphium.calendar.ui.editor.EventEditorActivity
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class EventDetailBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetEventDetailBinding? = null
    private val binding get() = _binding!!

    var onEventChanged: (() -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetEventDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val eventId = requireArguments().getLong(ARG_EVENT_ID, -1L)
        val repo = CalendarRepository.getInstance(requireContext())
        val prefs = CalendarPreferences(requireContext())
        val event = repo.getEventById(eventId)
        if (event == null) {
            dismiss()
            return
        }

        val cal = repo.calendars.value.firstOrNull { it.id == event.calendarId }
        val color = event.colorOverride ?: cal?.colorInt ?: event.category.defaultColor
        val masked = event.isPrivate && prefs.hidePrivateDetails

        (binding.detailColorDot.background as? GradientDrawable)?.setColor(color)
        binding.tvDetailTitle.text = if (masked) getString(R.string.private_event_masked) else event.title

        val dateFmt = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        val startZ = event.startZoned()
        val endZ = event.endZoned()

        binding.tvDetailTime.text = if (event.isAllDay) {
            if (startZ.toLocalDate() == endZ.toLocalDate()) {
                "${startZ.format(dateFmt)} • All day"
            } else {
                "${startZ.format(dateFmt)} – ${endZ.format(dateFmt)} • Multi-day"
            }
        } else {
            val base = "${startZ.format(dateFmt)} • ${startZ.format(timeFmt)} – ${endZ.format(timeFmt)}"
            if (event.timeZoneId != ZoneId.systemDefault().id) {
                "$base\nTime Zone: ${event.timeZoneId} (${event.startZoned(event.eventTimeZone()).format(timeFmt)})"
            } else base
        }

        val badges = buildList {
            add(cal?.name ?: "Calendar")
            add(event.category.label)
            if (event.recurrenceRule.rruleValue != null) add(event.recurrenceRule.label)
            if (event.isPrivate) add("Private")
            if (event.persistentAlert) add("Persistent Alert")
        }
        binding.tvDetailBadges.text = badges.joinToString(" • ")

        if (!masked && event.meetingLink.isNotBlank()) {
            binding.btnDetailJoinMeeting.visibility = View.VISIBLE
            binding.btnDetailJoinMeeting.setOnClickListener {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(event.meetingLink)))
                }
            }
        } else {
            binding.btnDetailJoinMeeting.visibility = View.GONE
        }

        if (masked) {
            binding.tvDetailInfo.text = "Private details are hidden. You can reveal them in Settings."
        } else {
            val infoLines = buildList {
                if (event.location.isNotBlank()) add("Location: ${event.location}")
                if (event.remindersMinutes.isNotEmpty()) {
                    add("Reminders: ${event.remindersMinutes.joinToString(", ") { "${it}m before" }}")
                }
                if (event.attendees.isNotEmpty()) add("Attendees: ${event.attendees.joinToString(", ")}")
                if (event.description.isNotBlank()) add("\n${event.description}")
                if (event.notes.isNotBlank()) add("\nNotes: ${event.notes}")
                if (event.attachments.isNotEmpty()) add("\nAttachments: ${event.attachments.joinToString(", ")}")
            }
            binding.tvDetailInfo.text = infoLines.joinToString("\n").ifBlank { "No additional details." }
        }

        binding.btnDetailEdit.setOnClickListener {
            dismiss()
            startActivity(EventEditorActivity.createEditIntent(requireContext(), event.id))
        }

        binding.btnDetailDelete.setOnClickListener {
            repo.deleteEvent(event.id)
            onEventChanged?.invoke()
            dismiss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_EVENT_ID = "arg_event_id"

        fun newInstance(eventId: Long): EventDetailBottomSheet =
            EventDetailBottomSheet().apply {
                arguments = Bundle().apply { putLong(ARG_EVENT_ID, eventId) }
            }
    }
}
