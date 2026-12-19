package com.graphium.calendar.ui.custom

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import com.google.android.material.color.MaterialColors
import java.time.LocalDate
import java.time.YearMonth

/**
 * Lightweight Canvas-drawn mini-month view for the 12-month Year overview.
 */
class MiniMonthGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private var yearMonth: YearMonth = YearMonth.now()
    private var eventDates: Set<Int> = emptySet()

    private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(9f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(9.5f)
        textAlign = Paint.Align.CENTER
    }
    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val weekInitials = listOf("M", "T", "W", "T", "F", "S", "S")

    fun bind(month: YearMonth, daysWithEvents: Set<Int>) {
        this.yearMonth = month
        this.eventDates = daysWithEvents
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val primary = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, Color.BLUE)
        val onPrimary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE)
        val onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.DKGRAY)
        val onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)

        val cellW = width / 7f
        val rowH = height / 7f

        headerPaint.color = onSurfaceVariant
        for (i in 0..6) {
            canvas.drawText(weekInitials[i], cellW * i + cellW / 2f, rowH * 0.72f, headerPaint)
        }

        val firstDay = yearMonth.atDay(1)
        val startCol = firstDay.dayOfWeek.value - 1
        val daysInMonth = yearMonth.lengthOfMonth()
        val today = LocalDate.now()

        for (day in 1..daysInMonth) {
            val idx = startCol + (day - 1)
            val row = 1 + idx / 7
            val col = idx % 7
            val cx = col * cellW + cellW / 2f
            val cy = row * rowH + rowH * 0.65f

            val isToday = today.year == yearMonth.year && today.month == yearMonth.month && today.dayOfMonth == day
            if (isToday) {
                circlePaint.color = primary
                canvas.drawCircle(cx, cy - 3f * density, 8f * density, circlePaint)
                dayPaint.color = onPrimary
                dayPaint.isFakeBoldText = true
            } else {
                dayPaint.color = onSurface
                dayPaint.isFakeBoldText = eventDates.contains(day)
            }
            canvas.drawText(day.toString(), cx, cy, dayPaint)

            if (!isToday && eventDates.contains(day)) {
                dotPaint.color = primary
                canvas.drawCircle(cx, cy + 3.5f * density, 1.8f * density, dotPaint)
            }
        }
    }

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)
}
