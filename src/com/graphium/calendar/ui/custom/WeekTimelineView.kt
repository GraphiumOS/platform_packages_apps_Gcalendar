package com.graphium.calendar.ui.custom

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import com.google.android.material.color.MaterialColors
import com.graphium.calendar.R
import com.graphium.calendar.model.EventOccurrence
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

class WeekTimelineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    val hourHeightPx: Float = 56f * density
    private val timeGutterPx: Float = 48f * density

    private var weekStart: LocalDate = LocalDate.now()
    private var hidePrivateDetails: Boolean = false
    private var blocks: List<WeekBlock> = emptyList()

    var onEventClick: ((EventOccurrence) -> Unit)? = null
    var onEmptyCellClick: ((LocalDate, Int) -> Unit)? = null

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f * density }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10f)
        textAlign = Paint.Align.RIGHT
    }
    private val blockPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sp(10f)
        isFakeBoldText = true
    }
    private val nowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.now_indicator)
        strokeWidth = 2f * density
    }

    private data class WeekBlock(
        val occurrence: EventOccurrence,
        val dayIndex: Int,
        val startMin: Int,
        val endMin: Int,
        val rect: RectF = RectF()
    )

    private var downX = 0f
    private var downY = 0f

    fun submitWeek(
        weekStart: LocalDate,
        occurrences: List<EventOccurrence>,
        hidePrivateDetails: Boolean
    ) {
        this.weekStart = weekStart
        this.hidePrivateDetails = hidePrivateDetails
        val zone = ZoneId.systemDefault()
        val list = mutableListOf<WeekBlock>()
        for (occ in occurrences) {
            if (occ.event.isAllDay) continue
            val idx = java.time.temporal.ChronoUnit.DAYS.between(weekStart, occ.occurrenceDate).toInt()
            if (idx !in 0..6) continue
            val s = occ.startZoned(zone)
            val e = occ.endZoned(zone)
            val sMin = if (s.toLocalDate().isBefore(occ.occurrenceDate)) 0 else s.hour * 60 + s.minute
            val eMin = if (e.toLocalDate().isAfter(occ.occurrenceDate)) 24 * 60 else (e.hour * 60 + e.minute).coerceAtLeast(sMin + 30)
            list.add(WeekBlock(occ, idx, sMin, eMin.coerceAtMost(24 * 60)))
        }
        this.blocks = list
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (hourHeightPx * 24f + 16f * density).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val outline = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY)
        val textCol = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)
        gridPaint.color = outline
        gridPaint.alpha = 85
        timePaint.color = textCol

        val gridWidth = (width - timeGutterPx - 4f * density).coerceAtLeast(1f)
        val colWidth = gridWidth / 7f

        for (day in 0..7) {
            val x = timeGutterPx + day * colWidth
            canvas.drawLine(x, 0f, x, height.toFloat(), gridPaint)
        }
        for (hour in 0..23) {
            val y = hour * hourHeightPx + 8f * density
            canvas.drawLine(timeGutterPx, y, width - 4f * density, y, gridPaint)
            val label = when {
                hour == 0 -> "12a"
                hour < 12 -> "${hour}a"
                hour == 12 -> "12p"
                else -> "${hour - 12}p"
            }
            canvas.drawText(label, timeGutterPx - 6f * density, y + 4f * density, timePaint)
        }

        for (b in blocks) {
            val left = timeGutterPx + b.dayIndex * colWidth + 2f * density
            val right = left + colWidth - 4f * density
            val top = (b.startMin / 60f) * hourHeightPx + 8f * density
            val bottom = ((b.endMin / 60f) * hourHeightPx + 8f * density).coerceAtLeast(top + 22f * density)
            b.rect.set(left, top, right, bottom)

            blockPaint.color = b.occurrence.displayColor
            blockPaint.alpha = 230
            canvas.drawRoundRect(b.rect, 8f * density, 8f * density, blockPaint)

            val title = if (b.occurrence.event.isPrivate && hidePrivateDetails) "Private" else b.occurrence.event.title
            val maxChars = ((b.rect.width() - 6f * density) / (6f * density)).toInt().coerceAtLeast(3)
            val shortTitle = if (title.length > maxChars) title.take(maxChars) else title
            canvas.drawText(shortTitle, b.rect.left + 4f * density, b.rect.top + 14f * density, titlePaint)
        }

        val todayIdx = java.time.temporal.ChronoUnit.DAYS.between(weekStart, LocalDate.now()).toInt()
        if (todayIdx in 0..6) {
            val now = LocalTime.now()
            val y = ((now.hour * 60 + now.minute) / 60f) * hourHeightPx + 8f * density
            val x1 = timeGutterPx + todayIdx * colWidth
            canvas.drawLine(x1, y, x1 + colWidth, y, nowPaint)
            canvas.drawCircle(x1, y, 3.5f * density, nowPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (abs(event.x - downX) < 20f * density && abs(event.y - downY) < 20f * density) {
                    val hit = blocks.lastOrNull { it.rect.contains(event.x, event.y) }
                    if (hit != null) {
                        onEventClick?.invoke(hit.occurrence)
                    } else if (event.x >= timeGutterPx) {
                        val colWidth = (width - timeGutterPx - 4f * density) / 7f
                        val dayIdx = ((event.x - timeGutterPx) / colWidth).toInt().coerceIn(0, 6)
                        val hour = (((event.y - 8f * density) / hourHeightPx).toInt()).coerceIn(0, 23)
                        onEmptyCellClick?.invoke(weekStart.plusDays(dayIdx.toLong()), hour)
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)
}
