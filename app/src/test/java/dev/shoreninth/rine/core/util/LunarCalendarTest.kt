package dev.shoreninth.rine.core.util

import dev.shoreninth.rine.ui.encodePattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LunarCalendarTest {

    @Test
    fun gregorianToLunar_knownSpringFestivalsAndLeapMonth() {
        // 2024-02-10: 农历 2024 年正月初一（龙年春节）
        val cny2024 = LunarCalendar.fromGregorian(2024, 2, 10)
        assertNotNull(cny2024)
        assertEquals(2024, cny2024!!.year)
        assertEquals(1, cny2024.month)
        assertEquals(1, cny2024.day)
        assertFalse(cny2024.leap)

        // 2025-01-29: 农历 2025 年正月初一（蛇年春节）
        val cny2025 = LunarCalendar.fromGregorian(2025, 1, 29)
        assertEquals(LunarCalendar.LunarDate(2025, 1, 1, false), cny2025)

        // 2025-07-25: 农历 2025 年闰六月初一
        val leap2025 = LunarCalendar.fromGregorian(2025, 7, 25)
        assertNotNull(leap2025)
        assertEquals(2025, leap2025!!.year)
        assertEquals(6, leap2025.month)
        assertEquals(1, leap2025.day)
        assertTrue(leap2025.leap)

        // 2026-02-17: 农历 2026 年正月初一（马年春节）
        val cny2026 = LunarCalendar.fromGregorian(2026, 2, 17)
        assertEquals(LunarCalendar.LunarDate(2026, 1, 1, false), cny2026)

        // 2027-02-06: 农历 2027 年正月初一（羊年春节）
        val cny2027 = LunarCalendar.fromGregorian(2027, 2, 6)
        assertEquals(LunarCalendar.LunarDate(2027, 1, 1, false), cny2027)
    }

    @Test
    fun solarTermIndex_knownTermsIncludingLeapYears() {
        // 2024 闰年：小寒 1/6 (0)，立春 2/4 (2)，春分 3/20 (5)，清明 4/4 (6)，冬至 12/21 (23)
        assertEquals(0, LunarCalendar.solarTermIndex(2024, 1, 6))
        assertEquals(2, LunarCalendar.solarTermIndex(2024, 2, 4))
        assertEquals(5, LunarCalendar.solarTermIndex(2024, 3, 20))
        assertEquals(6, LunarCalendar.solarTermIndex(2024, 4, 4))
        assertEquals(23, LunarCalendar.solarTermIndex(2024, 12, 21))

        // 2000 闰年：小寒 1/6 (0)，立春 2/4 (2)
        assertEquals(0, LunarCalendar.solarTermIndex(2000, 1, 6))
        assertEquals(2, LunarCalendar.solarTermIndex(2000, 2, 4))

        // 2025 平年：立春 2/3 (2)，清明 4/4 (6)，冬至 12/21 (23)
        assertEquals(2, LunarCalendar.solarTermIndex(2025, 2, 3))
        assertEquals(6, LunarCalendar.solarTermIndex(2025, 4, 4))
        assertEquals(23, LunarCalendar.solarTermIndex(2025, 12, 21))
    }

    @Test
    fun encodePattern_matchesLegacyColumnRowFormat() {
        // 0=(0,0), 1=(col1,row0)="10", 4=(col1,row1)="11", 8=(col2,row2)="22"
        assertEquals("00101122", encodePattern(listOf(0, 1, 4, 8)))
    }
}
