package com.graphium.calendar.system

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.graphium.calendar.MainActivity
import com.graphium.calendar.data.CalendarPreferences
import com.graphium.calendar.data.CalendarRepository
import java.time.format.DateTimeFormatter

/**
 * Android Quick Settings Calendar Tile showing the next upcoming event.
 */
class CalendarTileService : TileService() {

    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        val repo = CalendarRepository.getInstance(applicationContext)
        val prefs = CalendarPreferences(applicationContext)
        val next = repo.getNextUpcomingOccurrence()

        if (next != null) {
            val masked = next.event.isPrivate && prefs.hidePrivateDetails
            tile.label = if (masked) "Private Event" else next.event.title
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = if (next.event.isAllDay) "All day" else next.startZoned().format(timeFormatter)
            }
            tile.state = Tile.STATE_ACTIVE
        } else {
            tile.label = "Calendar"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "No upcoming"
            }
            tile.state = Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                applicationContext,
                7001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
