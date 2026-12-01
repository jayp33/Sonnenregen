package de.jayp33.sonnenregen

import de.jayp33.sonnenregen.data.CityForecast
import de.jayp33.sonnenregen.domain.ChangeSnapshot
import de.jayp33.sonnenregen.domain.Condition
import de.jayp33.sonnenregen.domain.Event
import de.jayp33.sonnenregen.text.ForecastText
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.OffsetDateTime

class ForecastTextTest {
    private val reference = OffsetDateTime.parse("2026-11-30T20:00:00+01:00")
    private val tomorrowMorning = OffsetDateTime.parse("2026-12-01T08:00:00+01:00")

    @Test
    fun clock_mode_re_renders_a_stored_forecast_without_a_fetch() {
        val forecast = storedForecast()

        assertEquals("Sun in 12 h, no rain", ForecastText.compact(forecast, english, false))
        assertEquals(
            "Sun tomorrow at 08:00, no rain",
            ForecastText.compact(forecast, english, true),
        )
    }

    @Test
    fun clock_mode_re_renders_the_verbose_lines_too() {
        val forecast = storedForecast()

        assertEquals(
            "Sunshine starts in 12 h (2026-12-01 08:00 +0100).",
            ForecastText.sunSummary(forecast, english, false),
        )
        assertEquals(
            "Sunshine starts tomorrow at 08:00.",
            ForecastText.sunSummary(forecast, english, true),
        )
        assertEquals(
            "Sonne scheint morgen um 8 Uhr.",
            ForecastText.sunSummary(forecast, german, true),
        )
    }

    @Test
    fun clock_mode_re_renders_a_direct_sun_to_rain_handoff() {
        val handoff = storedForecast().copy(
            sunChange = ChangeSnapshot(
                condition = Condition.SUN,
                currently = true,
                event = Event.ENDS,
                atEpochMillis = tomorrowMorning.toInstant().toEpochMilli(),
            ),
            rainChange = ChangeSnapshot(
                condition = Condition.RAIN,
                currently = false,
                event = Event.STARTS,
                atEpochMillis = tomorrowMorning.toInstant().toEpochMilli(),
            ),
        )

        assertEquals(
            "Sun until tomorrow at 08:00, then rain",
            ForecastText.compact(handoff, english, true),
        )
        assertEquals(
            "Sonne bis morgen um 8 Uhr, dann Regen",
            ForecastText.compact(handoff, german, true),
        )
    }

    @Test
    fun clock_suffix_is_only_reported_when_the_line_has_a_clock_time() {
        val far = storedForecast()
        assertEquals(false, ForecastText.usesClockTimes(far, english, false))
        assertEquals(true, ForecastText.usesClockTimes(far, english, true))

        val near = far.copy(
            compactSummary = "Rain in 20 min, sun in 45 min",
            sunChange = ChangeSnapshot(
                condition = Condition.SUN,
                currently = false,
                event = Event.STARTS,
                atEpochMillis = reference.plusMinutes(45).toInstant().toEpochMilli(),
            ),
            rainChange = ChangeSnapshot(
                condition = Condition.RAIN,
                currently = false,
                event = Event.STARTS,
                atEpochMillis = reference.plusMinutes(20).toInstant().toEpochMilli(),
            ),
        )
        assertEquals("Rain in 20 min, sun in 45 min", ForecastText.compact(near, english, true))
        assertEquals(false, ForecastText.usesClockTimes(near, english, true))

        val mixed = near.copy(
            sunChange = far.sunChange,
            compactSummary = "Rain in 20 min, sun tomorrow at 08:00",
        )
        assertEquals(true, ForecastText.usesClockTimes(mixed, english, true))
    }

    @Test
    fun forecasts_without_snapshots_keep_their_stored_text() {
        val old = storedForecast().copy(sunChange = null, rainChange = null)

        assertEquals("Sun in 12 h, no rain", ForecastText.compact(old, english, true))
    }

    private fun storedForecast() = CityForecast(
        city = "berlin",
        compactSummary = "Sun in 12 h, no rain",
        sunSummary = "Sunshine starts in 12 h (2026-12-01 08:00 +0100).",
        rainSummary = "No rain expected within the forecast horizon.",
        fetchedAtMillis = reference.toInstant().toEpochMilli(),
        timezone = "+01:00",
        forecastReferenceMillis = reference.toInstant().toEpochMilli(),
        sunChange = ChangeSnapshot(
            condition = Condition.SUN,
            currently = false,
            event = Event.STARTS,
            atEpochMillis = tomorrowMorning.toInstant().toEpochMilli(),
        ),
        rainChange = ChangeSnapshot(
            condition = Condition.RAIN,
            currently = false,
            event = null,
        ),
    )

    private val english = TestPhrases.english
    private val german = TestPhrases.german
}
