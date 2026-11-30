package de.jayp33.sonnenregen.text

import de.jayp33.sonnenregen.data.CityForecast
import de.jayp33.sonnenregen.domain.ChangeSnapshot
import de.jayp33.sonnenregen.domain.Condition
import de.jayp33.sonnenregen.domain.Event
import de.jayp33.sonnenregen.domain.toChange
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Renders a stored forecast on demand. The optional clock-time setting needs
 * this because the compact summary is otherwise frozen at fetch time; a stored
 * forecast without [ChangeSnapshot]s keeps its original strings until refresh.
 */
object ForecastText {
    fun compact(
        forecast: CityForecast,
        phrases: ForecastPhrases,
        clockTimes: Boolean,
    ): String {
        if (!clockTimes) return forecast.compactSummary
        val sun = forecast.sunChange ?: return forecast.compactSummary
        val rain = forecast.rainChange ?: return forecast.compactSummary
        val snow = forecast.snowChange
        val zone = zone(forecast)
        val reference = reference(forecast, zone)
        val hasRain = rain.currently || rain.event != null
        val hasSnow = snow != null && (snow.currently || snow.event != null)

        val changes = buildList {
            add(sun.toChange(zone, reference))
            if (hasRain) add(rain.toChange(zone, reference))
            if (snow != null && hasSnow) add(snow.toChange(zone, reference))
            if (!hasRain && !hasSnow) add(rain.toChange(zone, reference)) // renders as "no rain"
        }
        return ForecastFormatter.compact(
            changes = changes,
            phrases = phrases,
            rainAgainInMinutes = againInMinutes(forecast, reference, zone),
            handoffTo = handoff(snow, rain),
            clockTimes = true,
            now = reference,
        )
    }

    fun sunSummary(
        forecast: CityForecast,
        phrases: ForecastPhrases,
        clockTimes: Boolean,
    ): String {
        if (!clockTimes) return forecast.sunSummary
        val change = forecast.sunChange ?: return forecast.sunSummary
        val zone = zone(forecast)
        val reference = reference(forecast, zone)
        return ForecastFormatter.verbose(
            change.toChange(zone, reference),
            phrases,
            clockTimes = true,
            now = reference,
        )
    }

    fun rainSummary(
        forecast: CityForecast,
        phrases: ForecastPhrases,
        clockTimes: Boolean,
    ): String {
        if (!clockTimes) return forecast.rainSummary
        val change = forecast.rainChange ?: return forecast.rainSummary
        val zone = zone(forecast)
        val reference = reference(forecast, zone)
        return ForecastFormatter.verboseRain(
            change = change.toChange(zone, reference),
            phrases = phrases,
            againInMinutes = againInMinutes(forecast, reference, zone),
            clockTimes = true,
            now = reference,
        )
    }

    fun snowSummary(
        forecast: CityForecast,
        phrases: ForecastPhrases,
        clockTimes: Boolean,
    ): String {
        if (!clockTimes) return forecast.snowSummary
        val change = forecast.snowChange?.takeIf { it.currently || it.event != null }
            ?: return forecast.snowSummary
        val zone = zone(forecast)
        val reference = reference(forecast, zone)
        return ForecastFormatter.verbose(
            change.toChange(zone, reference),
            phrases,
            clockTimes = true,
            now = reference,
        )
    }

    /** A direct handoff is one phrase, not two repeated times. */
    private fun handoff(snow: ChangeSnapshot?, rain: ChangeSnapshot): Condition? = when {
        snow != null && snow.currently && !rain.currently &&
            snow.event == Event.ENDS && rain.event == Event.STARTS &&
            snow.atEpochMillis == rain.atEpochMillis -> Condition.RAIN

        snow != null && rain.currently && !snow.currently &&
            rain.event == Event.ENDS && snow.event == Event.STARTS &&
            rain.atEpochMillis == snow.atEpochMillis -> Condition.SNOW

        else -> null
    }

    private fun againInMinutes(
        forecast: CityForecast,
        reference: OffsetDateTime,
        zone: ZoneId,
    ): Long? = forecast.rainAgainAtMillis?.let { millis ->
        val at = Instant.ofEpochMilli(millis).atZone(zone).toOffsetDateTime()
        // Match the half-up minute rounding used by the analyzer.
        val minutes = ((at.toInstant().toEpochMilli() - reference.toInstant().toEpochMilli() +
            30_000L) / 60_000L)
        minutes.takeIf { it > 0L }
    }

    private fun reference(forecast: CityForecast, zone: ZoneId): OffsetDateTime =
        Instant.ofEpochMilli(forecast.referenceMillis).atZone(zone).toOffsetDateTime()

    private fun zone(forecast: CityForecast): ZoneId =
        runCatching { ZoneId.of(forecast.timezone) }.getOrDefault(ZoneOffset.UTC)
}
