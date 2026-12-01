package de.jayp33.sonnenregen.text

import de.jayp33.sonnenregen.data.CityForecast
import de.jayp33.sonnenregen.domain.Change
import de.jayp33.sonnenregen.domain.ChangeSnapshot
import de.jayp33.sonnenregen.domain.Condition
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
        val prepared = prepare(forecast) ?: return forecast.compactSummary
        return ForecastFormatter.compact(
            changes = prepared.changes,
            phrases = phrases,
            rainAgainInMinutes = prepared.againInMinutes,
            handoffTo = prepared.handoff,
            clockTimes = true,
            now = prepared.reference,
        )
    }

    /**
     * True when the compact line contains at least one absolute clock time.
     * A pure countdown line does not need the city's timezone difference.
     */
    fun usesClockTimes(
        forecast: CityForecast,
        phrases: ForecastPhrases,
        clockTimes: Boolean,
    ): Boolean {
        if (!clockTimes) return false
        val prepared = prepare(forecast) ?: return false
        return ForecastFormatter.usesClockTimes(
            changes = prepared.changes,
            phrases = phrases,
            clockTimes = true,
            reference = prepared.reference,
            handoffTo = prepared.handoff,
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

    private data class Prepared(
        val reference: OffsetDateTime,
        val changes: List<Change>,
        val handoff: Condition?,
        val againInMinutes: Long?,
    )

    /** Rebuild the exact change list used by [compact], without rendering it. */
    private fun prepare(forecast: CityForecast): Prepared? {
        val sun = forecast.sunChange ?: return null
        val rain = forecast.rainChange ?: return null
        val snow = forecast.snowChange
        val zone = zone(forecast)
        val reference = reference(forecast, zone)
        val hasRain = rain.currently || rain.event != null
        val hasSnow = snow != null && (snow.currently || snow.event != null)

        val known = buildList {
            add(sun.toChange(zone, reference))
            if (hasRain) add(rain.toChange(zone, reference))
            if (snow != null && hasSnow) add(snow.toChange(zone, reference))
        }
        val handoff = ForecastFormatter.handoffTo(known)
        // A forecast without rain/snow still needs the plain "no rain" slot.
        val changes = if (!hasRain && !hasSnow) known + rain.toChange(zone, reference) else known
        return Prepared(
            reference = reference,
            changes = changes,
            handoff = handoff,
            againInMinutes = againInMinutes(forecast, reference, zone),
        )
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
