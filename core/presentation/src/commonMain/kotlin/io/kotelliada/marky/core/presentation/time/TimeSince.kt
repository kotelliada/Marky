package io.kotelliada.marky.core.presentation.time

import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * How long ago a note was edited, before it is put into words: [compactText] for rows (Now, 12m,
 * 3h, Yesterday, 4d, 2w, 12 Oct), [longText] for the note meta (… 4 days ago, on 12 Oct).
 * Thresholds follow marky.js `M.ago` / `M.agoLong`.
 */
sealed interface TimeSince {
    data object JustNow : TimeSince

    /** 1 to 59 minutes. */
    data class Minutes(val count: Int) : TimeSince

    /** 1 to 23 hours. */
    data class Hours(val count: Int) : TimeSince

    /** 24 to 47 hours ago, whatever the calendar day. */
    data object Yesterday : TimeSince

    /** 2 to 6 days. */
    data class Days(val count: Int) : TimeSince

    /** 1 to 3 weeks. The compact form counts weeks ("2w"); the long form names [date] ("on 9 Nov"). */
    data class Weeks(val count: Int, val date: OnDate) : TimeSince

    /** The local date of the edit, without the year. */
    data class OnDate(val day: Int, val month: Month) : TimeSince
}

private const val MINUTE_MS = 60_000L
private const val HOUR_MINUTES = 60L
private const val DAY_MINUTES = 1_440L
private const val TWO_DAYS_MINUTES = 2_880L
private const val WEEK_MINUTES = 10_080L
private const val FOUR_WEEKS_MINUTES = 40_320L

/**
 * @param timeZone where the edit date is read, for edits older than the relative range.
 *   An edit in the future (a clock that went back) reads as just now.
 */
fun timeSince(editedAt: Instant, now: Instant, timeZone: TimeZone): TimeSince {
    val minutes = (now - editedAt).inWholeMilliseconds / MINUTE_MS
    return when {
        minutes < 1 -> TimeSince.JustNow
        minutes < HOUR_MINUTES -> TimeSince.Minutes(minutes.toInt())
        minutes < DAY_MINUTES -> TimeSince.Hours((minutes / HOUR_MINUTES).toInt())
        minutes < TWO_DAYS_MINUTES -> TimeSince.Yesterday
        minutes < WEEK_MINUTES -> TimeSince.Days((minutes / DAY_MINUTES).toInt())
        minutes < FOUR_WEEKS_MINUTES -> TimeSince.Weeks((minutes / WEEK_MINUTES).toInt(), dateOf(editedAt, timeZone))
        else -> dateOf(editedAt, timeZone)
    }
}

private fun dateOf(instant: Instant, timeZone: TimeZone): TimeSince.OnDate =
    instant.toLocalDateTime(timeZone).date.let { TimeSince.OnDate(it.day, it.month) }
