package com.graphium.calendar.system

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.graphium.calendar.R
import com.graphium.calendar.data.CalendarPreferences
import com.graphium.calendar.data.CalendarRepository
import com.graphium.calendar.model.EventOccurrence
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class CalendarWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        CalendarWidgetFactory(applicationContext)
}

private class CalendarWidgetFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<EventOccurrence> = emptyList()
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    override fun onCreate() {
        loadData()
    }

    override fun onDataSetChanged() {
        loadData()
    }

    private fun loadData() {
        val repo = CalendarRepository.getInstance(context)
        repo.refreshAll()
        val today = LocalDate.now()
        items = repo.getOccurrencesInRange(today, today.plusDays(2)).take(8)
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_event_item)
        val occ = items.getOrNull(position) ?: return views
        val hidePrivate = occ.event.isPrivate && CalendarPreferences(context).hidePrivateDetails

        views.setTextViewText(
            R.id.widget_item_title,
            if (hidePrivate) "Private Event" else occ.event.title
        )
        val timeText = if (occ.event.isAllDay) {
            "All day • ${occ.occurrenceDate}"
        } else {
            val dayPrefix = if (occ.occurrenceDate == LocalDate.now()) "" else "${occ.occurrenceDate.dayOfWeek.name.take(3)} "
            "$dayPrefix${occ.startZoned().format(timeFormatter)} – ${occ.endZoned().format(timeFormatter)}"
        }
        views.setTextViewText(R.id.widget_item_time, timeText)
        views.setInt(R.id.widget_item_bar, "setBackgroundColor", occ.displayColor)
        views.setOnClickFillInIntent(R.id.widget_item_root, Intent())
        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = items.getOrNull(position)?.event?.id ?: position.toLong()
    override fun hasStableIds(): Boolean = true
}
