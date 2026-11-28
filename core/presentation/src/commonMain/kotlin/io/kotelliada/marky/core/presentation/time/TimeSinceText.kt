package io.kotelliada.marky.core.presentation.time

import androidx.compose.runtime.Composable
import io.kotelliada.marky.core.presentation.resources.Res
import io.kotelliada.marky.core.presentation.resources.date_day_month
import io.kotelliada.marky.core.presentation.resources.month_apr
import io.kotelliada.marky.core.presentation.resources.month_aug
import io.kotelliada.marky.core.presentation.resources.month_dec
import io.kotelliada.marky.core.presentation.resources.month_feb
import io.kotelliada.marky.core.presentation.resources.month_jan
import io.kotelliada.marky.core.presentation.resources.month_jul
import io.kotelliada.marky.core.presentation.resources.month_jun
import io.kotelliada.marky.core.presentation.resources.month_mar
import io.kotelliada.marky.core.presentation.resources.month_may
import io.kotelliada.marky.core.presentation.resources.month_nov
import io.kotelliada.marky.core.presentation.resources.month_oct
import io.kotelliada.marky.core.presentation.resources.month_sep
import io.kotelliada.marky.core.presentation.resources.time_days
import io.kotelliada.marky.core.presentation.resources.time_days_ago
import io.kotelliada.marky.core.presentation.resources.time_hours
import io.kotelliada.marky.core.presentation.resources.time_hours_ago
import io.kotelliada.marky.core.presentation.resources.time_just_now
import io.kotelliada.marky.core.presentation.resources.time_minutes
import io.kotelliada.marky.core.presentation.resources.time_minutes_ago
import io.kotelliada.marky.core.presentation.resources.time_now
import io.kotelliada.marky.core.presentation.resources.time_on_date
import io.kotelliada.marky.core.presentation.resources.time_weeks
import io.kotelliada.marky.core.presentation.resources.time_yesterday
import io.kotelliada.marky.core.presentation.resources.time_yesterday_long
import kotlinx.datetime.Month
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The note row form: Now, 12m, 3h, Yesterday, 4d, 2w, 12 Oct. */
@Composable
fun TimeSince.compactText(): String = when (this) {
    TimeSince.JustNow -> stringResource(Res.string.time_now)
    is TimeSince.Minutes -> stringResource(Res.string.time_minutes, count)
    is TimeSince.Hours -> stringResource(Res.string.time_hours, count)
    TimeSince.Yesterday -> stringResource(Res.string.time_yesterday)
    is TimeSince.Days -> stringResource(Res.string.time_days, count)
    is TimeSince.Weeks -> stringResource(Res.string.time_weeks, count)
    is TimeSince.OnDate -> dateText()
}

/** The note meta form: just now, 12 min ago, 3 h ago, yesterday, 4 days ago, on 12 Oct. */
@Composable
fun TimeSince.longText(): String = when (this) {
    TimeSince.JustNow -> stringResource(Res.string.time_just_now)
    is TimeSince.Minutes -> stringResource(Res.string.time_minutes_ago, count)
    is TimeSince.Hours -> stringResource(Res.string.time_hours_ago, count)
    TimeSince.Yesterday -> stringResource(Res.string.time_yesterday_long)
    is TimeSince.Days -> pluralStringResource(Res.plurals.time_days_ago, count, count)
    // The long form has no weeks: a week or more reads as a date.
    is TimeSince.Weeks -> stringResource(Res.string.time_on_date, date.dateText())
    is TimeSince.OnDate -> stringResource(Res.string.time_on_date, dateText())
}

@Composable
private fun TimeSince.OnDate.dateText(): String =
    stringResource(Res.string.date_day_month, day, stringResource(month.shortName()))

private fun Month.shortName(): StringResource = when (this) {
    Month.JANUARY -> Res.string.month_jan
    Month.FEBRUARY -> Res.string.month_feb
    Month.MARCH -> Res.string.month_mar
    Month.APRIL -> Res.string.month_apr
    Month.MAY -> Res.string.month_may
    Month.JUNE -> Res.string.month_jun
    Month.JULY -> Res.string.month_jul
    Month.AUGUST -> Res.string.month_aug
    Month.SEPTEMBER -> Res.string.month_sep
    Month.OCTOBER -> Res.string.month_oct
    Month.NOVEMBER -> Res.string.month_nov
    Month.DECEMBER -> Res.string.month_dec
}
