package de.jrpie.android.launcher

import de.jrpie.android.launcher.limits.AppBlock
import de.jrpie.android.launcher.limits.BlockedHours
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Calendar.FRIDAY
import java.util.Calendar.MONDAY
import java.util.Calendar.SATURDAY
import java.util.Calendar.SUNDAY
import java.util.Locale
import java.util.TimeZone

class AppBlockTest {
    private val zone = TimeZone.getTimeZone("America/Toronto")
    private val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).apply { timeZone = zone }

    private fun time(s: String) = Calendar.getInstance(zone).apply { time = format.parse(s)!! }
    private fun AppBlock.at(s: String) = openAgain(time(s))?.let { format.format(it.time) }

    private val nights = BlockedHours((1..7).toSet(), 23 * 60, 7 * 60)

    @Test
    fun everyNight() {
        val b = AppBlock(nights)
        assertEquals(null, b.at("2027-01-05 22:59"))
        assertEquals("2027-01-06 07:00", b.at("2027-01-05 23:00"))
        assertEquals("2027-01-06 07:00", b.at("2027-01-06 06:59"))
        assertEquals(null, b.at("2027-01-06 07:00"))
    }

    @Test
    fun certainDays() {
        val day = AppBlock(BlockedHours(setOf(MONDAY), 9 * 60, 18 * 60))
        assertEquals("2027-01-04 18:00", day.at("2027-01-04 09:00")) // a Monday
        assertEquals(null, day.at("2027-01-04 18:00"))
        assertEquals(null, day.at("2027-01-05 12:00"))
        val weekend = AppBlock(BlockedHours(setOf(FRIDAY, SATURDAY), 22 * 60, 8 * 60))
        assertEquals(null, weekend.at("2027-01-08 07:00")) // Thursday night is free
        assertEquals("2027-01-10 08:00", weekend.at("2027-01-10 07:00")) // Saturday's
        assertEquals(null, weekend.at("2027-01-10 23:00"))
    }

    @Test
    fun forAWhile() {
        val b = AppBlock(until = time("2027-01-05 16:00").timeInMillis)
        assertEquals("2027-01-05 16:00", b.at("2027-01-05 12:00"))
        assertEquals(null, b.at("2027-01-05 16:00"))
        // runs into the blocked hours
        val both = AppBlock(nights, time("2027-01-06 00:00").timeInMillis)
        assertEquals("2027-01-06 07:00", both.at("2027-01-05 20:00"))
    }

    @Test
    fun untilTheHoursEnd() {
        assertEquals(time("2027-01-06 07:00"), nights.nextEnd(time("2027-01-05 20:00")))
        assertEquals(time("2027-01-06 07:00"), nights.nextEnd(time("2027-01-06 01:00")))
        val sundays = BlockedHours(setOf(SUNDAY), 10 * 60, 12 * 60)
        assertEquals(time("2027-01-10 12:00"), sundays.nextEnd(time("2027-01-04 08:00")))
        assertEquals(time("2027-01-17 12:00"), sundays.nextEnd(time("2027-01-10 12:00")))
    }

    @Test
    fun clocksChange() {
        // forward an hour at 02:00 on 2027-03-14
        assertEquals("2027-03-14 07:00", AppBlock(nights).at("2027-03-13 23:30"))
    }

    @Test
    fun alwaysBlockedDoesNotHang() {
        val b = AppBlock(BlockedHours((1..7).toSet(), 0, 0))
        assert(b.at("2027-01-05 12:00") != null)
    }
}
