package io.kotelliada.marky.core.presentation.time

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class TimeSinceTest {

    // Break vectors:
    // - each threshold exactly, and one millisecond / minute below it (off-by-one in < vs <=)
    // - an edit in the future (clock went back) and the same instant twice
    // - the date of old edits read in the right time zone (a UTC instant just after midnight is
    //   still the previous day west of UTC), and 29 February
    // - epoch 0 and very old edits (no overflow in the elapsed minutes)
    // - weeks carry the date the long form shows

    private val utc = TimeZone.UTC
    private val now = LocalDateTime(2026, 11, 23, 12, 0).toInstant(utc)

    private fun ago(duration: Duration, timeZone: TimeZone = utc) = timeSince(now - duration, now, timeZone)

    @Test
    fun `under a minute is just now - including the same instant`() {
        assertThat(ago(Duration.ZERO)).isEqualTo(TimeSince.JustNow)
        assertThat(ago(60.seconds - 1.milliseconds)).isEqualTo(TimeSince.JustNow)
    }

    @Test
    fun `an edit in the future reads as just now`() {
        assertThat(ago(-(5.minutes))).isEqualTo(TimeSince.JustNow)
        assertThat(ago(-(365 * 1440).minutes)).isEqualTo(TimeSince.JustNow)
    }

    @Test
    fun `minutes count whole minutes from 1 to 59`() {
        assertThat(ago(1.minutes)).isEqualTo(TimeSince.Minutes(1))
        assertThat(ago(60.minutes - 1.milliseconds)).isEqualTo(TimeSince.Minutes(59))
    }

    @Test
    fun `hours count whole hours from 1 to 23`() {
        assertThat(ago(60.minutes)).isEqualTo(TimeSince.Hours(1))
        assertThat(ago(1439.minutes)).isEqualTo(TimeSince.Hours(23))
    }

    @Test
    fun `24 to 47 hours ago is yesterday whatever the calendar day`() {
        assertThat(ago(1440.minutes)).isEqualTo(TimeSince.Yesterday)
        assertThat(ago(2879.minutes)).isEqualTo(TimeSince.Yesterday)
    }

    @Test
    fun `days count from 2 to 6`() {
        assertThat(ago(2880.minutes)).isEqualTo(TimeSince.Days(2))
        assertThat(ago(10079.minutes)).isEqualTo(TimeSince.Days(6))
    }

    @Test
    fun `weeks count from 1 to 3 and carry the date of the edit`() {
        assertThat(ago(10080.minutes)).isEqualTo(TimeSince.Weeks(1, TimeSince.OnDate(16, Month.NOVEMBER)))
        assertThat(ago(40319.minutes)).isEqualTo(TimeSince.Weeks(3, TimeSince.OnDate(26, Month.OCTOBER)))
    }

    @Test
    fun `four weeks and older read as the date`() {
        assertThat(ago(40320.minutes)).isEqualTo(TimeSince.OnDate(26, Month.OCTOBER))
    }

    @Test
    fun `the date is read in the given time zone`() {
        val editedAt = LocalDateTime(2026, 9, 1, 0, 30).toInstant(utc)
        assertThat(timeSince(editedAt, now, utc)).isEqualTo(TimeSince.OnDate(1, Month.SEPTEMBER))
        assertThat(timeSince(editedAt, now, UtcOffset(hours = -5).asTimeZone())).isEqualTo(TimeSince.OnDate(31, Month.AUGUST))
        assertThat(timeSince(editedAt, now, UtcOffset(hours = 14).asTimeZone())).isEqualTo(TimeSince.OnDate(1, Month.SEPTEMBER))
    }

    @Test
    fun `29 February is a valid date`() {
        val leapDay = LocalDateTime(2024, 2, 29, 23, 59).toInstant(utc)
        assertThat(timeSince(leapDay, now, utc)).isEqualTo(TimeSince.OnDate(29, Month.FEBRUARY))
    }

    @Test
    fun `epoch zero and very old edits read as their date`() {
        assertThat(timeSince(Instant.fromEpochMilliseconds(0), now, utc)).isEqualTo(TimeSince.OnDate(1, Month.JANUARY))
        val old = LocalDateTime(1900, 12, 31, 12, 0).toInstant(utc)
        assertThat(timeSince(old, now, utc)).isEqualTo(TimeSince.OnDate(31, Month.DECEMBER))
    }
}
