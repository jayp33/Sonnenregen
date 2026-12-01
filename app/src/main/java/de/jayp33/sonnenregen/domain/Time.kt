package de.jayp33.sonnenregen.domain

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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
