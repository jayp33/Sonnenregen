package de.jayp33.sonnenregen.text

import android.content.Context
import de.jayp33.sonnenregen.R

/** Whether the active locale writes "12 Uhr" instead of "12:00 Uhr". */
fun shortFullHours(context: Context): Boolean =
    context.resources.getBoolean(R.bool.clock_short_full_hours)

/**
 * Phrases for the optional clock-time style ("tomorrow at 08:00") used for
 * events outside the 90-minute countdown window.
 */
data class ClockPhrases(
    /** German writes "12 Uhr" for a full hour; English keeps "12:00". */
    val shortFullHours: Boolean = false,
    val today: String = "",
    /** Same-day end time after "bis", where German omits the extra "um". */
    val untilToday: String = "",
    val tomorrow: String = "",
    val dayAfterTomorrow: String = "",
    val date: String = "",
    val sunAt: String = "",
    val sunUntil: String = "",
    val rainAt: String = "",
    val rainUntil: String = "",
    val snowAt: String = "",
    val snowUntil: String = "",
    val summarySunStarts: String = "",
    val summarySunEnds: String = "",
    val summaryRainStarts: String = "",
    val summaryRainEnds: String = "",
    val summarySnowStarts: String = "",
    val summarySnowEnds: String = "",
) {
    val configured: Boolean get() = tomorrow.isNotEmpty() && date.isNotEmpty()
}

data class ForecastPhrases(
    /** Whether every phrase after the first is lowercased (English style). */
    val lowerCaseTrailing: Boolean,
    val pair: String,
    val triple: String,
    val durationHoursMinutes: String,
    val durationHours: String,
    val durationMinutes: String,
    val sunIn: String,
    val sunFor: String,
    val sunNow: String,
    val rainIn: String,
    val rainFor: String,
    val rainNow: String,
    val rainAgain: String,
    /** Replaces the onset that begins exactly when another condition ends. */
    val thenSun: String,
    val thenRain: String,
    val thenSnow: String,
    val noSun: String,
    val noRain: String,
    val snowIn: String,
    val snowFor: String,
    val snowNow: String,
    val noSnow: String,
    val summarySunStarts: String,
    val summarySunEnds: String,
    val summaryRainStarts: String,
    val summaryRainEnds: String,
    val summaryRainAgain: String,
    val summarySunOngoing: String,
    val summaryRainOngoing: String,
    val summaryNoSun: String,
    val summaryNoRain: String,
    val summarySnowStarts: String,
    val summarySnowEnds: String,
    val summarySnowOngoing: String,
    val summaryNoSnow: String,
    val clock: ClockPhrases = ClockPhrases(),
) {
    companion object {
        fun from(context: Context) = ForecastPhrases(
            lowerCaseTrailing = context.resources.getBoolean(R.bool.forecast_lowercase_second),
            pair = context.getString(R.string.forecast_pair),
            triple = context.getString(R.string.forecast_triple),
            durationHoursMinutes = context.getString(R.string.duration_hours_minutes),
            durationHours = context.getString(R.string.duration_hours),
            durationMinutes = context.getString(R.string.duration_minutes),
            sunIn = context.getString(R.string.sun_in),
            sunFor = context.getString(R.string.sun_for),
            sunNow = context.getString(R.string.sun_now),
            rainIn = context.getString(R.string.rain_in),
            rainFor = context.getString(R.string.rain_for),
            rainNow = context.getString(R.string.rain_now),
            rainAgain = context.getString(R.string.rain_again),
            thenSun = context.getString(R.string.then_sun),
            thenRain = context.getString(R.string.then_rain),
            thenSnow = context.getString(R.string.then_snow),
            noSun = context.getString(R.string.no_sun),
            noRain = context.getString(R.string.no_rain),
            snowIn = context.getString(R.string.snow_in),
            snowFor = context.getString(R.string.snow_for),
            snowNow = context.getString(R.string.snow_now),
            noSnow = context.getString(R.string.no_snow),
            summarySunStarts = context.getString(R.string.summary_sun_starts),
            summarySunEnds = context.getString(R.string.summary_sun_ends),
            summaryRainStarts = context.getString(R.string.summary_rain_starts),
            summaryRainEnds = context.getString(R.string.summary_rain_ends),
            summaryRainAgain = context.getString(R.string.summary_rain_again),
            summarySunOngoing = context.getString(R.string.summary_sun_ongoing),
            summaryRainOngoing = context.getString(R.string.summary_rain_ongoing),
            summaryNoSun = context.getString(R.string.summary_no_sun),
            summaryNoRain = context.getString(R.string.summary_no_rain),
            summarySnowStarts = context.getString(R.string.summary_snow_starts),
            summarySnowEnds = context.getString(R.string.summary_snow_ends),
            summarySnowOngoing = context.getString(R.string.summary_snow_ongoing),
            summaryNoSnow = context.getString(R.string.summary_no_snow),
            clock = ClockPhrases(
                shortFullHours = shortFullHours(context),
                today = context.getString(R.string.clock_today),
                untilToday = context.getString(R.string.clock_until_today),
                tomorrow = context.getString(R.string.clock_tomorrow),
                dayAfterTomorrow = context.getString(R.string.clock_day_after_tomorrow),
                date = context.getString(R.string.clock_date),
                sunAt = context.getString(R.string.sun_at),
                sunUntil = context.getString(R.string.sun_until),
                rainAt = context.getString(R.string.rain_at),
                rainUntil = context.getString(R.string.rain_until),
                snowAt = context.getString(R.string.snow_at),
                snowUntil = context.getString(R.string.snow_until),
                summarySunStarts = context.getString(R.string.summary_sun_starts_clock),
                summarySunEnds = context.getString(R.string.summary_sun_ends_clock),
                summaryRainStarts = context.getString(R.string.summary_rain_starts_clock),
                summaryRainEnds = context.getString(R.string.summary_rain_ends_clock),
                summarySnowStarts = context.getString(R.string.summary_snow_starts_clock),
                summarySnowEnds = context.getString(R.string.summary_snow_ends_clock),
            ),
        )
    }
}
