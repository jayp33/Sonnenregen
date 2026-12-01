package de.jayp33.sonnenregen.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Difference between a city's zone and the device's zone at [at], e.g. `-1`
 * for London or `+7` for Singapore when the device is in Berlin. Both offsets
 * are evaluated at the same instant, so the device's DST is accounted for; an
 * IANA zone also follows the city's DST, while a stored fixed offset is used as
 * fetched. Half-hour zones produce a decimal hour; no difference returns null.
 */
fun timezoneDifferenceLabel(
    zoneId: String,
    at: Instant,
    deviceZone: ZoneId = ZoneId.systemDefault(),
): String? {
    val cityZone = runCatching { ZoneId.of(zoneId) }.getOrNull() ?: return null
    val minutes = (cityZone.rules.getOffset(at).totalSeconds -
        deviceZone.rules.getOffset(at).totalSeconds) / 60
    if (minutes == 0) return null
    return if (minutes % 60 == 0) {
        String.format(Locale.ROOT, "%+d", minutes / 60)
    } else {
        String.format(Locale.ROOT, "%+.1f", minutes / 60f)
    }
}

/** Append the timezone difference to a city name when there is one. */
fun displayNameWithTimezone(
    displayName: String,
    zoneId: String?,
    at: Instant,
    deviceZone: ZoneId = ZoneId.systemDefault(),
): String {
    val suffix = zoneId?.let { timezoneDifferenceLabel(it, at, deviceZone) } ?: return displayName
    return "$displayName ($suffix)"
}

/** Clock time in the forecast's own offset, not the device's timezone. */
internal val CLOCK_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
internal val CLOCK_HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("H", Locale.ROOT)

/** German drops the ":00" of a full hour ("12 Uhr" instead of "12:00 Uhr"). */
internal fun formatClockTime(time: LocalTime, shortFullHours: Boolean): String =
    if (shortFullHours && time.minute == 0 && time.second == 0 && time.nano == 0) {
        time.format(CLOCK_HOUR)
    } else {
        time.format(CLOCK_TIME)
    }

internal fun parseTimestamp(value: String): OffsetDateTime = try {
    OffsetDateTime.parse(value)
} catch (_: Exception) {
    LocalDateTime.parse(value).atZone(ZoneId.of(TIMEZONE)).toOffsetDateTime()
}

internal fun parseTimestampOrNull(value: String?): OffsetDateTime? = try {
    value?.let(::parseTimestamp)
} catch (_: Exception) {
    null
}
