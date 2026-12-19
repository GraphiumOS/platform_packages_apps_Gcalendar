package com.graphium.calendar.ui.custom

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.google.android.material.color.MaterialColors
import com.graphium.calendar.R
import com.graphium.calendar.model.EventOccurrence
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive 24-hour Day Timeline View with:
 * - Overlapping event column placement
 * - Live current-time indicator
 * - Long-press & vertical drag-and-drop rescheduling snapped to 15-minute slots
 * - Tap empty slot to quick-create an event at that hour
 */
class DayTimelineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    val hourHeightPx: Float = 68f * density
    private val timeGutterPx: Float = 56f * density
    private val rightPaddingPx: Float = 12f * density
    private val cornerRadiusPx: Float = 14f * density

    private var date: LocalDate = LocalDate.now()
    private var hidePrivateDetails: Boolean = false
    private var blocks: List<PlacedBlock> = emptyList()

    var onEventClick: ((EventOccurrence) -> Unit)? = null
    var onEmptySlotClick: ((LocalDate, Int) -> Unit)? = null
    var onEventRescheduled: ((eventId: Long, newStartMillis: Long, newEndMillis: Long) -> Unit)? = null

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1f * density
    }
    private val timeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(11f)
        textAlign = Paint.Align.RIGHT
    }
    private val nowLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.now_indicator)
        strokeWidth = 2.2f * density
    }
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(13f)
        isFakeBoldText = true
    }
    private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(11f)
    }
    private val dragBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        alpha = 210
    }
    private val dragBadgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sp(12f)
        isFakeBoldText = true
    }

    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val handler = Handler(Looper.getMainLooper())

    private var downX = 0f
    private var downY = 0f
    private var touchedBlock: PlacedBlock? = null
    private var draggingBlock: PlacedBlock? = null
    private var dragOffsetY = 0f
    private var dragPreviewStartMin = 0

    private val longPressRunnable = Runnable {
        val target = touchedBlock ?: return@Runnable
        draggingBlock = target
        dragPreviewStartMin = target.startMinute
        parent?.requestDisallowInterceptTouchEvent(true)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        invalidate()
    }

    private data class PlacedBlock(
        val occurrence: EventOccurrence,
        val startMinute: Int,
        val endMinute: Int,
        val colIndex: Int,
        val colCount: Int,
        val rect: RectF = RectF()
    )

    fun submitDay(
        date: LocalDate,
        occurrences: List<EventOccurrence>,
        hidePrivateDetails: Boolean
    ) {
        this.date = date
        this.hidePrivateDetails = hidePrivateDetails
        val timed = occurrences.filter { !it.event.isAllDay }
        this.blocks = layoutBlocks(timed)
        invalidate()
    }

    private fun layoutBlocks(occurrences: List<EventOccurrence>): List<PlacedBlock> {
        val zone = ZoneId.systemDefault()
        val items = occurrences.map { occ ->
            val s = occ.startZoned(zone)
            val e = occ.endZoned(zone)
            val startMin = if (s.toLocalDate().isBefore(date)) 0 else s.hour * 60 + s.minute
            val endMin = if (e.toLocalDate().isAfter(date)) 24 * 60 else (e.hour * 60 + e.minute).coerceAtLeast(startMin + 30)
            Triple(occ, startMin, endMin.coerceAtMost(24 * 60))
        }.sortedBy { it.second }

        val result = mutableListOf<PlacedBlock>()
        // Simple greedy column assignment for overlapping clusters
        var i = 0
        while (i < items.size) {
            val cluster = mutableListOf(items[i])
            var clusterEnd = items[i].third
            var j = i + 1
            while (j < items.size && items[j].second < clusterEnd) {
                cluster.add(items[j])
                clusterEnd = maxOf(clusterEnd, items[j].third)
                j++
            }

            val colEnds = mutableListOf<Int>()
            val assigned = mutableListOf<Pair<Triple<EventOccurrence, Int, Int>, Int>>()
            for (item in cluster) {
                var col = colEnds.indexOfFirst { it <= item.second }
                if (col == -1) {
                    col = colEnds.size
                    colEnds.add(item.third)
                } else {
                    colEnds[col] = item.third
                }
                assigned.add(item to col)
            }
            val totalCols = colEnds.size.coerceAtLeast(1)
            for ((item, col) in assigned) {
                result.add(PlacedBlock(item.first, item.second, item.third, col, totalCols))
            }
            i = j
        }
        return result
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = (hourHeightPx * 24f + 24f * density).toInt()
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val outlineColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY)
        val onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)
        val onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.DKGRAY)

        linePaint.color = outlineColor
        linePaint.alpha = 90
        timeTextPaint.color = onSurfaceVariant

        val contentLeft = timeGutterPx
        val contentRight = width - rightPaddingPx
        val contentWidth = (contentRight - contentLeft).coerceAtLeast(1f)

        // 1. Draw 24-hour grid lines & labels
        for (hour in 0..23) {
            val y = hour * hourHeightPx + 12f * density
            canvas.drawLine(contentLeft, y, contentRight, y, linePaint)
            val label = when {
                hour == 0 -> "12 AM"
                hour < 12 -> "$hour AM"
                hour == 12 -> "12 PM"
                else -> "${hour - 12} PM"
            }
            canvas.drawText(label, timeGutterPx - 8f * density, y + 4f * density, timeTextPaint)
        }

        // 2. Draw Event Blocks
        for (block in blocks) {
            val colWidth = contentWidth / block.colCount
            val left = contentLeft + block.colIndex * colWidth + 3f * density
            val right = left + colWidth - 6f * density
            val top = (block.startMinute / 60f) * hourHeightPx + 12f * density
            val bottom = ((block.endMinute / 60f) * hourHeightPx + 12f * density)
                .coerceAtLeast(top + 32f * density)
            block.rect.set(left, top, right, bottom)

            val isBeingDragged = draggingBlock?.occurrence?.event?.id == block.occurrence.event.id
            drawEventBlock(canvas, block, block.rect, onSurface, isGhost = isBeingDragged)
        }

        // 3. Draw active drag-and-drop ghost block
        draggingBlock?.let { dragged ->
            val duration = (dragged.endMinute - dragged.startMinute).coerceAtLeast(30)
            val top = (dragPreviewStartMin / 60f) * hourHeightPx + 12f * density
            val bottom = ((dragPreviewStartMin + duration) / 60f) * hourHeightPx + 12f * density
            val previewRect = RectF(contentLeft + 4f * density, top, contentRight - 4f * density, bottom)
            drawEventBlock(canvas, dragged, previewRect, onSurface, isGhost = false, isElevatedDrag = true)

            val newTime = LocalTime.of((dragPreviewStartMin / 60).coerceIn(0, 23), dragPreviewStartMin % 60)
            val badgeText = "Drop at ${newTime.format(timeFormatter)}"
            val textW = dragBadgeTextPaint.measureText(badgeText)
            val badgeRect = RectF(
                previewRect.left + 8f * density,
                (previewRect.top - 28f * density).coerceAtLeast(4f * density),
                previewRect.left + textW + 24f * density,
                (previewRect.top - 4f * density).coerceAtLeast(28f * density)
            )
            canvas.drawRoundRect(badgeRect, 12f * density, 12f * density, dragBadgePaint)
            canvas.drawText(badgeText, badgeRect.left + 8f * density, badgeRect.bottom - 7f * density, dragBadgeTextPaint)
        }

        // 4. Current Time Red Indicator Line
        if (date == LocalDate.now()) {
            val now = LocalTime.now()
            val nowY = ((now.hour * 60 + now.minute) / 60f) * hourHeightPx + 12f * density
            canvas.drawCircle(contentLeft, nowY, 4.5f * density, nowLinePaint)
            canvas.drawLine(contentLeft, nowY, contentRight, nowY, nowLinePaint)
        }
    }

    private fun drawEventBlock(
        canvas: Canvas,
        block: PlacedBlock,
        rect: RectF,
        onSurface: Int,
        isGhost: Boolean,
        isElevatedDrag: Boolean = false
    ) {
        val color = block.occurrence.displayColor
        cardPaint.color = color
        cardPaint.alpha = when {
            isGhost -> 55
            isElevatedDrag -> 220
            else -> 46
        }
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, cardPaint)

        accentPaint.color = if (block.occurrence.hasConflict) context.getColor(R.color.conflict_red) else color
        accentPaint.alpha = if (isGhost) 90 else 255
        val stripe = RectF(rect.left, rect.top + 4f * density, rect.left + 4.5f * density, rect.bottom - 4f * density)
        canvas.drawRoundRect(stripe, 3f * density, 3f * density, accentPaint)

        val ev = block.occurrence.event
        val masked = ev.isPrivate && hidePrivateDetails
        val title = if (masked) "Private Event" else ev.title
        titlePaint.color = if (isElevatedDrag) Color.WHITE else onSurface
        subtitlePaint.color = if (isElevatedDrag) Color.WHITE else onSurface
        subtitlePaint.alpha = 180

        val textLeft = rect.left + 12f * density
        val maxChars = ((rect.width() - 18f * density) / (7.5f * density)).toInt().coerceAtLeast(6)
        val clippedTitle = if (title.length > maxChars) title.take(maxChars - 1) + "…" else title
        canvas.drawText(clippedTitle, textLeft, rect.top + 19f * density, titlePaint)

        if (rect.height() >= 40f * density) {
            val timeRange = "${block.occurrence.startZoned().format(timeFormatter)} – ${block.occurrence.endZoned().format(timeFormatter)}"
            val extra = if (!masked && ev.location.isNotBlank()) " • ${ev.location}" else ""
            val sub = timeRange + extra
            val clippedSub = if (sub.length > maxChars + 6) sub.take(maxChars + 5) + "…" else sub
            canvas.drawText(clippedSub, textLeft, rect.top + 35f * density, subtitlePaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                touchedBlock = blocks.lastOrNull { it.rect.contains(event.x, event.y) }
                if (touchedBlock != null) {
                    dragOffsetY = event.y - touchedBlock!!.rect.top
                    handler.postDelayed(longPressRunnable, 340L)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dragged = draggingBlock
                if (dragged != null) {
                    val newTopY = (event.y - dragOffsetY - 12f * density).coerceAtLeast(0f)
                    val rawMinutes = ((newTopY / hourHeightPx) * 60f).roundToInt()
                    val snapped = ((rawMinutes + 7) / 15) * 15
                    val duration = (dragged.endMinute - dragged.startMinute).coerceAtLeast(15)
                    dragPreviewStartMin = snapped.coerceIn(0, (24 * 60 - duration).coerceAtLeast(0))
                    invalidate()
                    return true
                } else if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                    handler.removeCallbacks(longPressRunnable)
                    touchedBlock = null
                }
            }

            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressRunnable)
                val dragged = draggingBlock
                if (dragged != null) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    draggingBlock = null
                    val durationMillis = (dragged.occurrence.event.endEpochMillis - dragged.occurrence.event.startEpochMillis)
                        .coerceAtLeast(900_000L)
                    val newStartTime = LocalTime.of((dragPreviewStartMin / 60).coerceIn(0, 23), dragPreviewStartMin % 60)
                    val newStartMillis = date.atTime(newStartTime)
                        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    onEventRescheduled?.invoke(dragged.occurrence.event.id, newStartMillis, newStartMillis + durationMillis)
                    invalidate()
                } else {
                    val tapped = touchedBlock
                    if (tapped != null && abs(event.x - downX) < touchSlop && abs(event.y - downY) < touchSlop) {
                        onEventClick?.invoke(tapped.occurrence)
                    } else if (tapped == null && event.x >= timeGutterPx &&
                        abs(event.x - downX) < touchSlop && abs(event.y - downY) < touchSlop
                    ) {
                        val hour = (((event.y - 12f * density) / hourHeightPx).toInt()).coerceIn(0, 23)
                        onEmptySlotClick?.invoke(date, hour)
                    }
                }
                touchedBlock = null
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                parent?.requestDisallowInterceptTouchEvent(false)
                draggingBlock = null
                touchedBlock = null
                invalidate()
            }
        }
        return super.onTouchEvent(event)
    }

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)
}
