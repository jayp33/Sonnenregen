package de.jayp33.sonnenregen.work

import de.jayp33.sonnenregen.data.CityForecast

/** How often the self-rescheduling frequent refresh should run. */
enum class FrequentRefreshCadence(val minutes: Long) {
    FIVE_MINUTES(5),
    ONE_MINUTE(1),
}

/**
 * Which visible notification cities need the next frequent refresh, and when.
 * An empty [cities] list means the chain should be cancelled.
 */
data class FrequentRefreshPlan(
    val cadence: FrequentRefreshCadence? = null,
    val cities: List<String> = emptyList(),
    val nextRunInMillis: Long = 0L,
) {
    val enabled: Boolean get() = cadence != null && cities.isNotEmpty()
}

/**
 * Picks the cities for the optional faster update chain.
 *
 * WorkManager's periodic work cannot run more often than every 15 minutes, so
 * [WeatherWorker] reschedules a one-shot job after each frequent run. Only
 * cities visible in the ongoing notification participate; hidden cities keep
 * the normal 15-minute cadence.
 */
object FrequentRefreshPlanner {
    /** The same 90-minute horizon used by the nowcast wording. */
    const val WINDOW_MINUTES = 90L

    private const val MILLIS_PER_MINUTE = 60_000L
    private const val MIN_DELAY_MILLIS = 1_000L

    fun plan(
        forecasts: Map<String, CityForecast>,
        visibleCities: Collection<String>,
        fiveMinuteEnabled: Boolean,
        minuteEnabled: Boolean,
        notificationsEnabled: Boolean,
        nowMillis: Long,
    ): FrequentRefreshPlan {
        if (!notificationsEnabled || !fiveMinuteEnabled) return FrequentRefreshPlan()

        val visible = visibleCities.distinct().mapNotNull { city ->
            forecasts[city]?.let { city to it }
        }
        if (visible.isEmpty()) return FrequentRefreshPlan()

        val windowEnd = nowMillis + WINDOW_MINUTES * MILLIS_PER_MINUTE
        val upcoming = visible.filter { (_, forecast) ->
            forecast.nextChangeAtMillis()?.let { it > nowMillis && it <= windowEnd } == true
        }
        // The minute mode is an additional opt-in on top of the five-minute
        // lookahead: an already running condition stays on the faster cadence.
        val active = if (minuteEnabled) {
            visible.filter { (_, forecast) -> forecast.hasActiveCondition() }
        } else {
            emptyList()
        }

        val cadence = when {
            active.isNotEmpty() -> FrequentRefreshCadence.ONE_MINUTE
            upcoming.isNotEmpty() -> FrequentRefreshCadence.FIVE_MINUTES
            else -> return FrequentRefreshPlan()
        }
        val needed = (upcoming + active).mapTo(mutableSetOf()) { it.first }
        val cities = visible.map { it.first }.filter { it in needed }
        val baseDelay = cadence.minutes * MILLIS_PER_MINUTE
        val nextChange = cities.mapNotNull { forecasts[it]?.nextChangeAtMillis() }
            .filter { it > nowMillis }
            .minOrNull()
        val delay = nextChange
            ?.let { (it - nowMillis).coerceAtLeast(MIN_DELAY_MILLIS).coerceAtMost(baseDelay) }
            ?: baseDelay

        return FrequentRefreshPlan(cadence, cities, delay)
    }

    /** Next start or end time; old stored forecasts still have onset timestamps. */
    private fun CityForecast.nextChangeAtMillis(): Long? = listOfNotNull(
        sunChange?.atEpochMillis ?: sunEventAtMillis,
        rainChange?.atEpochMillis ?: rainEventAtMillis,
        snowChange?.atEpochMillis ?: snowEventAtMillis,
    ).filter { it > 0L }.minOrNull()

    private fun CityForecast.hasActiveCondition(): Boolean =
        (sunChange?.currently ?: sunCurrently) ||
            (rainChange?.currently ?: rainCurrently) ||
            (snowChange?.currently ?: snowCurrently)
}
