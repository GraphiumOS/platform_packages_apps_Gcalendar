package com.graphium.calendar.data

import com.graphium.calendar.model.RecurrenceRule
import java.time.LocalDate

/**
 * Built-in offline catalog of public holidays, cultural festivals, and observances.
 * Fixed-date holidays recur annually; movable/lunar festivals include multi-year dates.
 */
object PublicHolidaysCatalog {

    data class PublicHoliday(
        val title: String,
        val description: String,
        val date: LocalDate,
        val recurrence: RecurrenceRule = RecurrenceRule.NONE
    )

    fun getAllHolidays(): List<PublicHoliday> = fixedAnnualHolidays() + movableFestivals()

    private fun fixedAnnualHolidays(): List<PublicHoliday> = listOf(
        PublicHoliday("New Year's Day", "Public holiday celebrating the first day of the year.", LocalDate.of(2024, 1, 1), RecurrenceRule.YEARLY),
        PublicHoliday("Makar Sankranti / Pongal", "Harvest festival marking the sun's transition into Capricorn.", LocalDate.of(2024, 1, 14), RecurrenceRule.YEARLY),
        PublicHoliday("Republic Day", "National holiday commemorating the Constitution of India.", LocalDate.of(2024, 1, 26), RecurrenceRule.YEARLY),
        PublicHoliday("Valentine's Day", "Observance celebrating love and affection.", LocalDate.of(2024, 2, 14), RecurrenceRule.YEARLY),
        PublicHoliday("International Women's Day", "Global day celebrating women's achievements and equality.", LocalDate.of(2024, 3, 8), RecurrenceRule.YEARLY),
        PublicHoliday("Ambedkar Jayanti", "Commemorating the birth anniversary of Dr. B. R. Ambedkar.", LocalDate.of(2024, 4, 14), RecurrenceRule.YEARLY),
        PublicHoliday("Earth Day", "Global observance supporting environmental protection.", LocalDate.of(2024, 4, 22), RecurrenceRule.YEARLY),
        PublicHoliday("International Workers' Day", "Public holiday celebrating workers and labour rights (May Day).", LocalDate.of(2024, 5, 1), RecurrenceRule.YEARLY),
        PublicHoliday("International Yoga Day", "Global observance celebrating yoga and well-being.", LocalDate.of(2024, 6, 21), RecurrenceRule.YEARLY),
        PublicHoliday("Independence Day (US)", "Federal holiday commemorating the Declaration of Independence.", LocalDate.of(2024, 7, 4), RecurrenceRule.YEARLY),
        PublicHoliday("Independence Day (India)", "National holiday celebrating India's independence.", LocalDate.of(2024, 8, 15), RecurrenceRule.YEARLY),
        PublicHoliday("Teachers' Day", "Observance honoring educators and mentors.", LocalDate.of(2024, 9, 5), RecurrenceRule.YEARLY),
        PublicHoliday("Gandhi Jayanti", "National holiday marking Mahatma Gandhi's birth anniversary.", LocalDate.of(2024, 10, 2), RecurrenceRule.YEARLY),
        PublicHoliday("Halloween", "Cultural festival observed on the eve of All Saints' Day.", LocalDate.of(2024, 10, 31), RecurrenceRule.YEARLY),
        PublicHoliday("Children's Day", "Celebration honoring children and youth.", LocalDate.of(2024, 11, 14), RecurrenceRule.YEARLY),
        PublicHoliday("Winter Solstice", "Shortest day of the year in the Northern Hemisphere.", LocalDate.of(2024, 12, 21), RecurrenceRule.YEARLY),
        PublicHoliday("Christmas Day", "Public holiday celebrating Christmas.", LocalDate.of(2024, 12, 25), RecurrenceRule.YEARLY),
        PublicHoliday("New Year's Eve", "Final evening of the calendar year.", LocalDate.of(2024, 12, 31), RecurrenceRule.YEARLY)
    )

    private fun movableFestivals(): List<PublicHoliday> = listOf(
        // 2025
        PublicHoliday("Lunar New Year", "Traditional festival welcoming the lunar new year.", LocalDate.of(2025, 1, 29)),
        PublicHoliday("Maha Shivaratri", "Major Hindu festival honoring Lord Shiva.", LocalDate.of(2025, 2, 26)),
        PublicHoliday("Holi", "Festival of colors celebrating spring and unity.", LocalDate.of(2025, 3, 14)),
        PublicHoliday("Eid al-Fitr", "Festival marking the end of Ramadan.", LocalDate.of(2025, 3, 31)),
        PublicHoliday("Good Friday", "Christian observance commemorating the crucifixion.", LocalDate.of(2025, 4, 18)),
        PublicHoliday("Easter Sunday", "Christian festival celebrating the resurrection.", LocalDate.of(2025, 4, 20)),
        PublicHoliday("Eid al-Adha", "Festival of Sacrifice.", LocalDate.of(2025, 6, 7)),
        PublicHoliday("Raksha Bandhan", "Festival celebrating the bond between siblings.", LocalDate.of(2025, 8, 9)),
        PublicHoliday("Janmashtami", "Festival celebrating the birth of Lord Krishna.", LocalDate.of(2025, 8, 16)),
        PublicHoliday("Ganesh Chaturthi", "Festival honoring Lord Ganesha.", LocalDate.of(2025, 8, 27)),
        PublicHoliday("Dussehra (Vijayadashami)", "Festival celebrating the victory of good over evil.", LocalDate.of(2025, 10, 2)),
        PublicHoliday("Diwali (Deepavali)", "Festival of Lights.", LocalDate.of(2025, 10, 20)),
        PublicHoliday("Guru Nanak Jayanti", "Birth anniversary of Guru Nanak Dev Ji.", LocalDate.of(2025, 11, 5)),
        PublicHoliday("Thanksgiving Day", "Harvest holiday of gratitude.", LocalDate.of(2025, 11, 27)),

        // 2026
        PublicHoliday("Maha Shivaratri", "Major Hindu festival honoring Lord Shiva.", LocalDate.of(2026, 2, 15)),
        PublicHoliday("Lunar New Year", "Traditional festival welcoming the lunar new year.", LocalDate.of(2026, 2, 17)),
        PublicHoliday("Holi", "Festival of colors celebrating spring and unity.", LocalDate.of(2026, 3, 4)),
        PublicHoliday("Eid al-Fitr", "Festival marking the end of Ramadan.", LocalDate.of(2026, 3, 20)),
        PublicHoliday("Ram Navami", "Festival celebrating the birth of Lord Rama.", LocalDate.of(2026, 3, 26)),
        PublicHoliday("Good Friday", "Christian observance commemorating the crucifixion.", LocalDate.of(2026, 4, 3)),
        PublicHoliday("Easter Sunday", "Christian festival celebrating the resurrection.", LocalDate.of(2026, 4, 5)),
        PublicHoliday("Buddha Purnima", "Festival commemorating the birth and enlightenment of Gautama Buddha.", LocalDate.of(2026, 5, 1)),
        PublicHoliday("Eid al-Adha", "Festival of Sacrifice.", LocalDate.of(2026, 5, 27)),
        PublicHoliday("Raksha Bandhan", "Festival celebrating the bond between siblings.", LocalDate.of(2026, 8, 28)),
        PublicHoliday("Janmashtami", "Festival celebrating the birth of Lord Krishna.", LocalDate.of(2026, 9, 4)),
        PublicHoliday("Ganesh Chaturthi", "Festival honoring Lord Ganesha.", LocalDate.of(2026, 9, 14)),
        PublicHoliday("Dussehra (Vijayadashami)", "Festival celebrating the victory of good over evil.", LocalDate.of(2026, 10, 20)),
        PublicHoliday("Diwali (Deepavali)", "Festival of Lights.", LocalDate.of(2026, 11, 8)),
        PublicHoliday("Guru Nanak Jayanti", "Birth anniversary of Guru Nanak Dev Ji.", LocalDate.of(2026, 11, 24)),
        PublicHoliday("Thanksgiving Day", "Harvest holiday of gratitude.", LocalDate.of(2026, 11, 26)),

        // 2027
        PublicHoliday("Lunar New Year", "Traditional festival welcoming the lunar new year.", LocalDate.of(2027, 2, 6)),
        PublicHoliday("Maha Shivaratri", "Major Hindu festival honoring Lord Shiva.", LocalDate.of(2027, 3, 6)),
        PublicHoliday("Eid al-Fitr", "Festival marking the end of Ramadan.", LocalDate.of(2027, 3, 9)),
        PublicHoliday("Holi", "Festival of colors celebrating spring and unity.", LocalDate.of(2027, 3, 22)),
        PublicHoliday("Good Friday", "Christian observance commemorating the crucifixion.", LocalDate.of(2027, 3, 26)),
        PublicHoliday("Easter Sunday", "Christian festival celebrating the resurrection.", LocalDate.of(2027, 3, 28)),
        PublicHoliday("Ram Navami", "Festival celebrating the birth of Lord Rama.", LocalDate.of(2027, 4, 15)),
        PublicHoliday("Eid al-Adha", "Festival of Sacrifice.", LocalDate.of(2027, 5, 16)),
        PublicHoliday("Buddha Purnima", "Festival commemorating the birth and enlightenment of Gautama Buddha.", LocalDate.of(2027, 5, 20)),
        PublicHoliday("Raksha Bandhan", "Festival celebrating the bond between siblings.", LocalDate.of(2027, 8, 17)),
        PublicHoliday("Janmashtami", "Festival celebrating the birth of Lord Krishna.", LocalDate.of(2027, 8, 25)),
        PublicHoliday("Ganesh Chaturthi", "Festival honoring Lord Ganesha.", LocalDate.of(2027, 9, 4)),
        PublicHoliday("Dussehra (Vijayadashami)", "Festival celebrating the victory of good over evil.", LocalDate.of(2027, 10, 10)),
        PublicHoliday("Diwali (Deepavali)", "Festival of Lights.", LocalDate.of(2027, 10, 29)),
        PublicHoliday("Guru Nanak Jayanti", "Birth anniversary of Guru Nanak Dev Ji.", LocalDate.of(2027, 11, 14)),
        PublicHoliday("Thanksgiving Day", "Harvest holiday of gratitude.", LocalDate.of(2027, 11, 25))
    )
}
