package de.jayp33.sonnenregen.work

import de.jayp33.sonnenregen.data.CityForecast

/**
 * Which visible notification cities need the next frequent refresh, and when.
 * An empty [cities] list means the chain should be cancelled.
 */
data class FrequentRefreshPlan(
    val cities: List<String> = emptyList(),
    val nextRunInMillis: Long = 0L,
) {
    val enabled: Boolean get() = cities.isNotEmpty()
}

/**
 * Picks the cities for the optional 5-minute refresh chain.
 *
 * WorkManager's periodic work cannot run more often than every 15 minutes, so
 * [WeatherWorker] reschedules a one-shot job after each frequent run. Only
 * cities visible in the ongoing notification participate; hidden cities keep
 * the normal 15-minute cadence.
 */
object FrequentRefreshPlanner {
    /** The same 90-minute horizon used by the nowcast wording. */
    const val WINDOW_MINUTES = 90L

    /** Five minutes is the only accelerated interval; weather data is rarely more precise. */
    const val INTERVAL_MINUTES = 5L

    private const val MILLIS_PER_MINUTE = 60_000L
    private const val MIN_DELAY_MILLIS = 1_000L

    fun plan(
        forecasts: Map<String, CityForecast>,
        visibleCities: Collection<String>,
        frequentRefreshEnabled: Boolean,
        notificationsEnabled: Boolean,
        nowMillis: Long,
    ): FrequentRefreshPlan {
        if (!notificationsEnabled || !frequentRefreshEnabled) return FrequentRefreshPlan()

        val visible = visibleCities.distinct().mapNotNull { city ->
            forecasts[city]?.let { city to it }
        }
        if (visible.isEmpty()) return FrequentRefreshPlan()

        val windowEnd = nowMillis + WINDOW_MINUTES * MILLIS_PER_MINUTE
        val cities = visible.filter { (_, forecast) ->
            forecast.nextChangeAtMillis()?.let { it > nowMillis && it <= windowEnd } == true
        }.map { it.first }
        if (cities.isEmpty()) return FrequentRefreshPlan()

        val nextChange = cities.mapNotNull { forecasts[it]?.nextChangeAtMillis() }
            .filter { it > nowMillis }
            .minOrNull()
        val baseDelay = INTERVAL_MINUTES * MILLIS_PER_MINUTE
        val delay = nextChange
            ?.let { (it - nowMillis).coerceAtLeast(MIN_DELAY_MILLIS).coerceAtMost(baseDelay) }
            ?: baseDelay

        return FrequentRefreshPlan(cities, delay)
    }

    /** Next start or end time; old stored forecasts still have onset timestamps. */
    private fun CityForecast.nextChangeAtMillis(): Long? = listOfNotNull(
        sunChange?.atEpochMillis ?: sunEventAtMillis,
        rainChange?.atEpochMillis ?: rainEventAtMillis,
        snowChange?.atEpochMillis ?: snowEventAtMillis,
    ).filter { it > 0L }.minOrNull()
}
