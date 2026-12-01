package de.jayp33.sonnenregen.data

import de.jayp33.sonnenregen.domain.displayCity
import de.jayp33.sonnenregen.domain.displayNameFor
import de.jayp33.sonnenregen.domain.displayNameWithTimezone
import java.time.Instant

/** One city's line in the notification, in configured city order. */
data class CityStatus(
    val city: String,
    val displayName: String,
    val compactSummary: String,
    val fetchedAtMillis: Long,
    val stale: Boolean,
)

fun buildStatuses(
    cities: List<String>,
    forecasts: Map<String, CityForecast>,
    staleCities: Set<String> = emptySet(),
    hiddenCities: Set<String> = emptySet(),
    showTimezoneFor: (CityForecast) -> Boolean = { true },
    compactFor: (CityForecast) -> String = { it.compactSummary },
): List<CityStatus> = cities.filterNot { it in hiddenCities }.mapNotNull { city ->
    val forecast = forecasts[city]
    when {
        forecast != null -> CityStatus(
            city = city,
            displayName = if (showTimezoneFor(forecast)) {
                displayNameWithTimezone(
                    displayNameFor(city, forecast.displayName),
                    forecast.timezone,
                    Instant.ofEpochMilli(forecast.referenceMillis),
                )
            } else {
                displayNameFor(city, forecast.displayName)
            },
            compactSummary = compactFor(forecast),
            fetchedAtMillis = forecast.fetchedAtMillis,
            stale = city in staleCities,
        )
        // A city whose very first fetch failed still gets an "unavailable" line.
        city in staleCities -> CityStatus(
            city = city,
            displayName = displayCity(city),
            compactSummary = "",
            fetchedAtMillis = 0L,
            stale = true,
        )
        else -> null
    }
}
