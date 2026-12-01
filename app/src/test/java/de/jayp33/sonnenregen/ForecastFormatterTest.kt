package de.jayp33.sonnenregen

import de.jayp33.sonnenregen.domain.Change
import de.jayp33.sonnenregen.domain.Condition
import de.jayp33.sonnenregen.domain.Event
import de.jayp33.sonnenregen.domain.ForecastAnalyzer
import de.jayp33.sonnenregen.domain.RainOutlook
import de.jayp33.sonnenregen.domain.formatClockTime
import de.jayp33.sonnenregen.text.ForecastFormatter
import de.jayp33.sonnenregen.text.ForecastPhrases
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime
import java.time.OffsetDateTime

class ForecastFormatterTest {
    @Test
    fun english_compact_orders_by_first_event() {
        assertEquals(
            "Sun in 2 h 10 min, rain in 5 h",
            ForecastFormatter.compact(
                sun = change(Condition.SUN, minutes = 130),
                rain = change(Condition.RAIN, minutes = 300),
                phrases = english,
            ),
        )
        assertEquals(
            "Rain in 30 min, sun in 5 h",
            ForecastFormatter.compact(
                sun = change(Condition.SUN, minutes = 300),
                rain = change(Condition.RAIN, minutes = 30),
                phrases = english,
            ),
        )
    }

    @Test
    fun german_compact_orders_by_first_event() {
        assertEquals(
            "Sonne in 2 Std. 10 Min., kein Regen",
            ForecastFormatter.compact(
                sun = change(Condition.SUN, minutes = 130),
                rain = change(Condition.RAIN),
                phrases = german,
            ),
        )
        assertEquals(
            "Regen in 30 Min., Sonne in 5 Std.",
            ForecastFormatter.compact(
                sun = change(Condition.SUN, minutes = 300),
                rain = change(Condition.RAIN, minutes = 30),
                phrases = german,
            ),
        )
    }

    @Test
    fun no_event_and_current_phrases_are_localized() {
        assertEquals(
            "Sun in 2 h 10 min, no rain",
            ForecastFormatter.compact(
                sun = change(Condition.SUN, minutes = 130),
                rain = change(Condition.RAIN),
                phrases = english,
            ),
        )
        assertEquals(
            "Rain now, no sun",
            ForecastFormatter.compact(
                sun = change(Condition.SUN),
                rain = change(Condition.RAIN, currently = true),
                phrases = english,
            ),
        )
        assertEquals(
            "Regen jetzt, keine Sonne",
            ForecastFormatter.compact(
                sun = change(Condition.SUN),
                rain = change(Condition.RAIN, currently = true),
                phrases = german,
            ),
        )
    }

    @Test
    fun current_conditions_use_for_now_phrasing() {
        assertEquals(
            "Sun for 45 min, rain in 5 h",
            ForecastFormatter.compact(
                sun = change(Condition.SUN, currently = true, minutes = 45),
                rain = change(Condition.RAIN, minutes = 300),
                phrases = english,
            ),
        )
        assertEquals(
            "Sonne noch 45 Min., Regen in 5 Std.",
            ForecastFormatter.compact(
                sun = change(Condition.SUN, currently = true, minutes = 45),
                rain = change(Condition.RAIN, minutes = 300),
                phrases = german,
            ),
        )
    }

    @Test
    fun ties_prefer_sun() {
        assertEquals(
            "Sun in 30 min, rain in 30 min",
            ForecastFormatter.compact(
                sun = change(Condition.SUN, minutes = 30),
                rain = change(Condition.RAIN, minutes = 30),
                phrases = english,
            ),
        )
    }

    @Test
    fun compact_shows_sun_rain_and_snow_together() {
        val forecast = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page()).copy(
            rain = change(Condition.RAIN, minutes = 30),
            snow = change(Condition.SNOW, minutes = 5),
        )

        // All three are in the horizon: three slots, ordered by onset, sun kept.
        assertEquals(
            "Snow in 5 min, rain in 30 min, sun in 10 h 33 min",
            ForecastFormatter.compact(forecast, english),
        )
        assertEquals(
            "Schnee in 5 Min., Regen in 30 Min., Sonne in 10 Std. 33 Min.",
            ForecastFormatter.compact(forecast, german),
        )
        // On a tie the old sun-first rule stays; rain still beats snow.
        val tied = forecast.copy(
            sun = change(Condition.SUN, minutes = 30),
            rain = change(Condition.RAIN, minutes = 30),
            snow = change(Condition.SNOW, minutes = 30),
        )
        assertEquals(
            "Sun in 30 min, rain in 30 min, snow in 30 min",
            ForecastFormatter.compact(tied, english),
        )
    }

    @Test
    fun compact_omits_snow_without_an_onset() {
        val base = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page())
        val snowy = base.copy(
            rain = change(Condition.RAIN),
            snow = change(Condition.SNOW, minutes = 30),
        )

        assertEquals(
            "Snow in 30 min, sun in 10 h 33 min",
            ForecastFormatter.compact(snowy, english),
        )
        assertEquals(
            "Schnee in 30 Min., Sonne in 10 Std. 33 Min.",
            ForecastFormatter.compact(snowy, german),
        )
        // A snow change without an onset is not snow in the forecast window.
        val noSnow = base.copy(
            rain = change(Condition.RAIN),
            snow = change(Condition.SNOW),
        )
        assertEquals(
            "Sun in 10 h 33 min, no rain",
            ForecastFormatter.compact(noSnow, english),
        )
    }

    @Test
    fun compact_joins_a_direct_snow_to_rain_handoff() {
        val reference = OffsetDateTime.parse("2026-11-21T08:00:00+01:00")
        val handoff = reference.plusMinutes(79)
        val forecast = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page()).copy(
            sun = change(Condition.SUN),
            rain = changeAt(Condition.RAIN, at = handoff, minutes = 79),
            snow = changeAt(Condition.SNOW, at = handoff, currently = true, minutes = 79),
        )

        assertEquals(
            "Snow for 1 h 19 min, then rain, no sun",
            ForecastFormatter.compact(forecast, english),
        )
        assertEquals(
            "Schnee noch 1 Std. 19 Min., dann Regen, keine Sonne",
            ForecastFormatter.compact(forecast, german),
        )
    }

    @Test
    fun compact_joins_a_direct_rain_to_snow_handoff() {
        val reference = OffsetDateTime.parse("2026-11-21T08:00:00+01:00")
        val handoff = reference.plusMinutes(15)
        val forecast = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page()).copy(
            sun = change(Condition.SUN),
            rain = changeAt(Condition.RAIN, at = handoff, currently = true, minutes = 15),
            snow = changeAt(Condition.SNOW, at = handoff, minutes = 15),
        )

        assertEquals(
            "Rain for 15 min, then snow, no sun",
            ForecastFormatter.compact(forecast, english),
        )
        assertEquals(
            "Regen noch 15 Min., dann Schnee, keine Sonne",
            ForecastFormatter.compact(forecast, german),
        )
    }

    @Test
    fun compact_joins_a_direct_sun_to_rain_handoff() {
        val reference = OffsetDateTime.parse("2026-11-21T08:00:00+01:00")
        val handoff = reference.plusMinutes(32)
        val forecast = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page()).copy(
            now = reference,
            sun = changeAt(Condition.SUN, at = handoff, currently = true, minutes = 32),
            rain = changeAt(Condition.RAIN, at = handoff, minutes = 32),
            snow = change(Condition.SNOW),
        )

        assertEquals("Sun for 32 min, then rain", ForecastFormatter.compact(forecast, english))
        assertEquals("Sonne noch 32 Min., dann Regen", ForecastFormatter.compact(forecast, german))
    }

    @Test
    fun compact_joins_a_direct_rain_to_sun_handoff() {
        val reference = OffsetDateTime.parse("2026-11-21T08:00:00+01:00")
        val handoff = reference.plusMinutes(32)
        val forecast = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page()).copy(
            now = reference,
            sun = changeAt(Condition.SUN, at = handoff, minutes = 32),
            rain = changeAt(Condition.RAIN, at = handoff, currently = true, minutes = 32),
            snow = change(Condition.SNOW),
        )

        assertEquals("Rain for 32 min, then sun", ForecastFormatter.compact(forecast, english))
        assertEquals("Regen noch 32 Min., dann Sonne", ForecastFormatter.compact(forecast, german))
    }

    @Test
    fun compact_joins_sun_and_rain_in_clock_mode_too() {
        val reference = OffsetDateTime.parse("2026-11-30T08:00:00+01:00")
        val handoff = reference.plusHours(3)
        val forecast = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page()).copy(
            now = reference,
            sun = changeAt(Condition.SUN, at = handoff, currently = true, minutes = 180),
            rain = changeAt(Condition.RAIN, at = handoff, minutes = 180),
            snow = change(Condition.SNOW),
        )

        assertEquals(
            "Sonne bis 11 Uhr, dann Regen",
            ForecastFormatter.compact(forecast, german, clockTimes = true),
        )
    }

    @Test
    fun compact_joins_a_long_range_rain_to_sun_handoff_in_clock_mode() {
        val reference = OffsetDateTime.parse("2026-11-30T20:00:00+01:00")
        val handoff = OffsetDateTime.parse("2026-12-01T15:00:00+01:00")
        val forecast = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page()).copy(
            now = reference,
            sun = changeAt(Condition.SUN, at = handoff, minutes = 1140),
            rain = changeAt(Condition.RAIN, at = handoff, currently = true, minutes = 1140),
            snow = change(Condition.SNOW),
        )

        assertEquals(
            "Rain until tomorrow at 15:00, then sun",
            ForecastFormatter.compact(forecast, english, clockTimes = true),
        )
        assertEquals(
            "Regen bis morgen um 15 Uhr, dann Sonne",
            ForecastFormatter.compact(forecast, german, clockTimes = true),
        )
    }

    @Test
    fun compact_joins_both_direct_sun_and_snow_handoffs() {
        val reference = OffsetDateTime.parse("2026-11-21T08:00:00+01:00")
        val handoff = reference.plusMinutes(15)
        val base = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page())
        val snowToSun = base.copy(
            now = reference,
            sun = changeAt(Condition.SUN, at = handoff, minutes = 15),
            rain = change(Condition.RAIN),
            snow = changeAt(Condition.SNOW, at = handoff, currently = true, minutes = 15),
        )
        val sunToSnow = base.copy(
            now = reference,
            sun = changeAt(Condition.SUN, at = handoff, currently = true, minutes = 15),
            rain = change(Condition.RAIN),
            snow = changeAt(Condition.SNOW, at = handoff, minutes = 15),
        )

        assertEquals("Snow for 15 min, then sun", ForecastFormatter.compact(snowToSun, english))
        assertEquals("Schnee noch 15 Min., dann Sonne", ForecastFormatter.compact(snowToSun, german))
        assertEquals("Sun for 15 min, then snow", ForecastFormatter.compact(sunToSnow, english))
        assertEquals("Sonne noch 15 Min., dann Schnee", ForecastFormatter.compact(sunToSnow, german))
    }

    @Test
    fun compact_keeps_separate_onsets_without_a_handoff() {
        val base = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page())
        val reference = OffsetDateTime.parse("2026-11-21T08:00:00+01:00")
        val gap = base.copy(
            sun = change(Condition.SUN),
            rain = changeAt(Condition.RAIN, at = reference.plusMinutes(95), minutes = 95),
            snow = changeAt(
                Condition.SNOW,
                at = reference.plusMinutes(79),
                currently = true,
                minutes = 79,
            ),
        )
        assertEquals(
            "Snow for 1 h 19 min, rain in 1 h 35 min, no sun",
            ForecastFormatter.compact(gap, english),
        )
        // Two upcoming onsets at the same instant are not a handoff either.
        val simultaneous = base.copy(
            sun = change(Condition.SUN),
            rain = changeAt(Condition.RAIN, at = reference.plusMinutes(30), minutes = 30),
            snow = changeAt(Condition.SNOW, at = reference.plusMinutes(30), minutes = 30),
        )
        assertEquals(
            "Rain in 30 min, snow in 30 min, no sun",
            ForecastFormatter.compact(simultaneous, english),
        )
    }

    @Test
    fun full_hours_are_shortened_only_when_the_locale_asks_for_it() {
        assertEquals("12", formatClockTime(LocalTime.of(12, 0), true))
        assertEquals("0", formatClockTime(LocalTime.MIDNIGHT, true))
        assertEquals("12:30", formatClockTime(LocalTime.of(12, 30), true))
        assertEquals("12:00", formatClockTime(LocalTime.of(12, 0), false))
    }

    @Test
    fun german_shortens_only_full_hours_in_clock_times() {
        val reference = OffsetDateTime.parse("2026-11-30T08:00:00+01:00")
        val noon = changeAt(
            Condition.RAIN,
            at = OffsetDateTime.parse("2026-11-30T12:00:00+01:00"),
            minutes = 240,
        )
        val halfPast = noon.copy(
            at = OffsetDateTime.parse("2026-11-30T12:30:00+01:00"),
            minutes = 270,
        )

        assertEquals(
            "Regen um 12 Uhr, keine Sonne",
            ForecastFormatter.compact(
                sun = change(Condition.SUN),
                rain = noon,
                phrases = german,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Regen um 12:30 Uhr, keine Sonne",
            ForecastFormatter.compact(
                sun = change(Condition.SUN),
                rain = halfPast,
                phrases = german,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Rain at 12:00, no sun",
            ForecastFormatter.compact(
                sun = change(Condition.SUN),
                rain = noon,
                phrases = english,
                clockTimes = true,
                now = reference,
            ),
        )

        val rainEnds = noon.copy(currently = true, event = Event.ENDS)
        assertEquals(
            "Regen bis 12 Uhr, keine Sonne",
            ForecastFormatter.compact(
                sun = change(Condition.SUN),
                rain = rainEnds,
                phrases = german,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Regen dauert noch bis 12 Uhr.",
            ForecastFormatter.verbose(
                rainEnds,
                german,
                clockTimes = true,
                now = reference,
            ),
        )
    }

    @Test
    fun clock_times_replace_long_durations() {
        val reference = OffsetDateTime.parse("2026-11-30T20:00:00+01:00")
        val tomorrowMorning = OffsetDateTime.parse("2026-12-01T08:00:00+01:00")
        val sunTomorrow = changeAt(
            Condition.SUN,
            at = tomorrowMorning,
            minutes = 720,
        )

        assertEquals(
            "Sun tomorrow at 08:00, no rain",
            ForecastFormatter.compact(
                sun = sunTomorrow,
                rain = change(Condition.RAIN),
                phrases = english,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Sonne morgen um 8 Uhr, kein Regen",
            ForecastFormatter.compact(
                sun = sunTomorrow,
                rain = change(Condition.RAIN),
                phrases = german,
                clockTimes = true,
                now = reference,
            ),
        )
    }

    @Test
    fun clock_times_omit_today_and_name_the_day_after_tomorrow() {
        val reference = OffsetDateTime.parse("2026-11-30T08:00:00+01:00")
        val laterToday = changeAt(
            Condition.RAIN,
            at = OffsetDateTime.parse("2026-11-30T18:30:00+01:00"),
            minutes = 630,
        )
        val dayAfterTomorrow = changeAt(
            Condition.SUN,
            at = OffsetDateTime.parse("2026-12-02T08:00:00+01:00"),
            minutes = 2880,
        )

        assertEquals(
            "Rain at 18:30, no sun",
            ForecastFormatter.compact(
                sun = change(Condition.SUN),
                rain = laterToday,
                phrases = english,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Regen um 18:30 Uhr, keine Sonne",
            ForecastFormatter.compact(
                sun = change(Condition.SUN),
                rain = laterToday,
                phrases = german,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Sun the day after tomorrow at 08:00, no rain",
            ForecastFormatter.compact(
                sun = dayAfterTomorrow,
                rain = change(Condition.RAIN),
                phrases = english,
                clockTimes = true,
                now = reference,
            ),
        )
    }

    @Test
    fun clock_times_keep_the_countdown_inside_ninety_minutes() {
        val reference = OffsetDateTime.parse("2026-11-30T08:00:00+01:00")
        val soon = changeAt(
            Condition.SUN,
            at = OffsetDateTime.parse("2026-11-30T09:15:00+01:00"),
            minutes = 75,
        )

        assertEquals(
            "Sun in 1 h 15 min, no rain",
            ForecastFormatter.compact(
                sun = soon,
                rain = change(Condition.RAIN),
                phrases = english,
                clockTimes = true,
                now = reference,
            ),
        )
    }

    @Test
    fun clock_times_switch_after_the_ninety_minute_boundary() {
        val reference = OffsetDateTime.parse("2026-11-30T08:00:00+01:00")
        val atBoundary = changeAt(
            Condition.SUN,
            at = OffsetDateTime.parse("2026-11-30T09:30:00+01:00"),
            minutes = 90,
        )
        val justPast = atBoundary.copy(
            at = OffsetDateTime.parse("2026-11-30T09:31:00+01:00"),
            minutes = 91,
        )

        assertEquals(
            "Sun in 1 h 30 min, no rain",
            ForecastFormatter.compact(
                sun = atBoundary,
                rain = change(Condition.RAIN),
                phrases = english,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Sun at 09:31, no rain",
            ForecastFormatter.compact(
                sun = justPast,
                rain = change(Condition.RAIN),
                phrases = english,
                clockTimes = true,
                now = reference,
            ),
        )
    }

    @Test
    fun clock_times_describe_the_end_of_ongoing_rain() {
        val reference = OffsetDateTime.parse("2026-11-30T20:00:00+01:00")
        val rainEndsTomorrow = changeAt(
            Condition.RAIN,
            at = OffsetDateTime.parse("2026-12-01T08:00:00+01:00"),
            currently = true,
            minutes = 720,
        )

        assertEquals(
            "Rain until tomorrow at 08:00, no sun",
            ForecastFormatter.compact(
                sun = change(Condition.SUN),
                rain = rainEndsTomorrow,
                phrases = english,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Regen bis morgen um 8 Uhr, keine Sonne",
            ForecastFormatter.compact(
                sun = change(Condition.SUN),
                rain = rainEndsTomorrow,
                phrases = german,
                clockTimes = true,
                now = reference,
            ),
        )
    }

    @Test
    fun verbose_clock_summaries_name_the_day_and_time() {
        val reference = OffsetDateTime.parse("2026-11-30T20:00:00+01:00")
        val tomorrowMorning = changeAt(
            Condition.SUN,
            at = OffsetDateTime.parse("2026-12-01T08:00:00+01:00"),
            minutes = 720,
        )
        val laterTonight = changeAt(
            Condition.RAIN,
            at = OffsetDateTime.parse("2026-11-30T23:00:00+01:00"),
            minutes = 180,
        )

        assertEquals(
            "Sunshine starts tomorrow at 08:00.",
            ForecastFormatter.verbose(
                tomorrowMorning,
                english,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Sonne scheint morgen um 8 Uhr.",
            ForecastFormatter.verbose(
                tomorrowMorning,
                german,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Rain starts at 23:00.",
            ForecastFormatter.verbose(
                laterTonight,
                english,
                clockTimes = true,
                now = reference,
            ),
        )
        assertEquals(
            "Regen beginnt um 23 Uhr.",
            ForecastFormatter.verbose(
                laterTonight,
                german,
                clockTimes = true,
                now = reference,
            ),
        )
    }

    @Test
    fun verbose_summaries_are_localized() {
        val page = TestData.page()
        val forecast = ForecastAnalyzer.analyze("berlin", page, page)

        assertEquals(
            "Sunshine starts in 10 h 33 min (2026-11-21 08:00 +0100).",
            ForecastFormatter.verbose(forecast.sun, english),
        )
        assertEquals(
            "Sonne scheint in 10 Std. 33 Min. (2026-11-21 08:00 +0100).",
            ForecastFormatter.verbose(forecast.sun, german),
        )
        assertEquals(
            "Innerhalb des Vorhersagezeitraums ist kein Regen zu erwarten.",
            ForecastFormatter.verbose(change(Condition.RAIN), german),
        )
    }

    @Test
    fun verbose_snow_is_localized() {
        assertEquals(
            "Snow starts in 30 min (2026-11-21 08:00 +0100).",
            ForecastFormatter.verbose(change(Condition.SNOW, minutes = 30), english),
        )
        assertEquals(
            "Schnee beginnt in 30 Min. (2026-11-21 08:00 +0100).",
            ForecastFormatter.verbose(change(Condition.SNOW, minutes = 30), german),
        )
        assertEquals(
            "Snow ends in 45 min (2026-11-21 08:00 +0100).",
            ForecastFormatter.verbose(change(Condition.SNOW, currently = true, minutes = 45), english),
        )
        assertEquals(
            "No snow expected within the forecast horizon.",
            ForecastFormatter.verbose(change(Condition.SNOW), english),
        )
        assertEquals(
            "Innerhalb des Vorhersagezeitraums ist kein Schnee zu erwarten.",
            ForecastFormatter.verbose(change(Condition.SNOW), german),
        )
    }

    @Test
    fun real_forecast_is_compact_in_both_languages() {
        val page = TestData.page()
        val forecast = ForecastAnalyzer.analyze("berlin", page, page)

        assertEquals(
            "Sun in 10 h 33 min, rain in 22 h 33 min",
            ForecastFormatter.compact(forecast, english),
        )
        assertEquals(
            "Sonne in 10 Std. 33 Min., Regen in 22 Std. 33 Min.",
            ForecastFormatter.compact(forecast, german),
        )
    }

    @Test
    fun compact_adds_the_next_rain_inside_the_nowcast_window() {
        assertEquals(
            "Rain for 15 min (again in 45 min), sun in 2 h",
            ForecastFormatter.compact(
                sun = change(Condition.SUN, minutes = 120),
                rain = change(Condition.RAIN, currently = true, minutes = 15),
                phrases = english,
                rainAgainInMinutes = 45,
            ),
        )
        assertEquals(
            "Regen noch 15 Min. (wieder in 45 Min.), Sonne in 2 Std.",
            ForecastFormatter.compact(
                sun = change(Condition.SUN, minutes = 120),
                rain = change(Condition.RAIN, currently = true, minutes = 15),
                phrases = german,
                rainAgainInMinutes = 45,
            ),
        )
    }

    @Test
    fun verbose_rain_mentions_the_later_shower() {
        val forecast = ForecastAnalyzer.analyze("berlin", TestData.page(), TestData.page()).copy(
            rain = change(Condition.RAIN, currently = true, minutes = 15),
            rainOutlook = RainOutlook(againInMinutes = 45),
        )

        assertEquals(
            "Rain ends in 15 min (2026-11-21 08:00 +0100). Then again in 45 min.",
            ForecastFormatter.verboseRain(forecast, english),
        )
    }

    private fun change(
        condition: Condition,
        currently: Boolean = false,
        minutes: Long? = null,
    ) = Change(
        currently = currently,
        event = if (currently) Event.ENDS else if (minutes != null) Event.STARTS else null,
        at = if (minutes != null) OffsetDateTime.parse("2026-11-21T08:00:00+01:00") else null,
        minutes = minutes,
        condition = condition,
    )

    /** Explicit onset times let tests model a direct precipitation handoff. */
    private fun changeAt(
        condition: Condition,
        at: OffsetDateTime,
        currently: Boolean = false,
        minutes: Long? = null,
    ) = Change(
        currently = currently,
        event = if (currently) Event.ENDS else Event.STARTS,
        at = at,
        minutes = minutes,
        condition = condition,
    )

    private val english = TestPhrases.english
    private val german = TestPhrases.german
}
