package de.jayp33.sonnenregen.text

import de.jayp33.sonnenregen.domain.Change
import de.jayp33.sonnenregen.domain.Condition
import de.jayp33.sonnenregen.domain.Event
import de.jayp33.sonnenregen.domain.Forecast
import de.jayp33.sonnenregen.domain.formatClockTime
import java.time.Duration
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object ForecastFormatter {
    private val SUMMARY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm xx")
    private val SUMMARY_DATE: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

    /**
     * Events this close keep the familiar countdown ("in 45 min"). Anything
     * farther away is rendered as a clock time when that style is enabled.
     */
    private const val CLOCK_THRESHOLD_MINUTES = 90L

    /**
     * One compact line for the notification. Sun is always present. Rain and snow
     * each get a slot when they are forecast in the horizon, so both can appear
     * together. When neither is forecast, the plain "no rain" phrase is used so
     * the line never loses the sun information. Ties go sun > rain > snow.
     *
     * With [clockTimes], events beyond the 90-minute window use "tomorrow at
     * 08:00" instead of a duration.
     */
    fun compact(
        forecast: Forecast,
        phrases: ForecastPhrases,
        clockTimes: Boolean = false,
    ): String {
        val rain = forecast.rain
        val hasRain = rain.currently || rain.minutes != null
        // Snow is optional: forecasts stored before snow support have none.
        val snow = forecast.snow?.takeIf { it.currently || it.minutes != null }
        val known = buildList {
            add(forecast.sun)
            if (hasRain) add(rain)
            if (snow != null) add(snow)
        }
        val handoff = handoffTo(known)
        // A forecast without rain/snow still needs the plain "no rain" slot.
        val changes = if (!hasRain && snow == null) known + rain else known
        return compact(
            changes = changes,
            phrases = phrases,
            rainAgainInMinutes = forecast.rainOutlook.againInMinutes,
            handoffTo = handoff,
            clockTimes = clockTimes,
            now = forecast.now,
        )
    }

    /** Two-condition form for callers without a whole forecast. */
    fun compact(
        sun: Change,
        rain: Change,
        phrases: ForecastPhrases,
        rainAgainInMinutes: Long? = null,
        clockTimes: Boolean = false,
        now: OffsetDateTime? = null,
    ): String = compact(
        changes = listOf(sun, rain),
        phrases = phrases,
        rainAgainInMinutes = rainAgainInMinutes,
        clockTimes = clockTimes,
        now = now,
    )

    /**
     * Compact line from an explicit change list. Stored forecasts use this after
     * restoring their condition changes, so the setting can be applied without
     * another fetch.
     */
    fun compact(
        changes: List<Change>,
        phrases: ForecastPhrases,
        rainAgainInMinutes: Long? = null,
        handoffTo: Condition? = null,
        clockTimes: Boolean = false,
        now: OffsetDateTime? = null,
    ): String {
        val reference = now ?: referenceOf(changes)
        val rendered = changes.map { withMinutes(it, reference) }
        val ordered = rendered.sortedWith(
            compareBy<Change> { orderKey(it) }.thenBy { tieBreak(it.condition) },
        )
        val texts = ordered.mapIndexed { index, change ->
            val text = when {
                change.condition != handoffTo -> phrase(
                    change,
                    phrases,
                    rainAgainInMinutes.takeIf { change.condition == Condition.RAIN },
                    clockTimes,
                    reference,
                )
                change.condition == Condition.SUN -> phrases.thenSun
                change.condition == Condition.RAIN -> phrases.thenRain
                else -> phrases.thenSnow
            }
            if (index > 0 && phrases.lowerCaseTrailing) {
                text.replaceFirstChar { it.lowercase() }
            } else {
                text
            }
        }
        val template = if (texts.size == 3) phrases.triple else phrases.pair
        return format(template, *texts.toTypedArray())
    }

    /** Verbose single-condition text for the app UI. */
    fun verbose(
        change: Change,
        phrases: ForecastPhrases,
        clockTimes: Boolean = false,
        now: OffsetDateTime? = null,
    ): String {
        val reference = now ?: referenceOf(listOf(change))
        val current = withMinutes(change, reference)
        val minutes = current.minutes ?: return when (current.condition) {
            Condition.SUN -> if (current.currently) phrases.summarySunOngoing else phrases.summaryNoSun
            Condition.RAIN -> if (current.currently) phrases.summaryRainOngoing else phrases.summaryNoRain
            Condition.SNOW -> if (current.currently) phrases.summarySnowOngoing else phrases.summaryNoSnow
        }

        if (useClock(current, clockTimes, reference, phrases)) {
            val label = clockLabel(current.at!!, reference!!, phrases, ending = current.currently)
            return when (current.condition) {
                Condition.SUN -> format(
                    if (current.currently) {
                        phrases.clock.summarySunEnds
                    } else {
                        phrases.clock.summarySunStarts
                    },
                    label,
                )
                Condition.RAIN -> format(
                    if (current.currently) {
                        phrases.clock.summaryRainEnds
                    } else {
                        phrases.clock.summaryRainStarts
                    },
                    label,
                )
                Condition.SNOW -> format(
                    if (current.currently) {
                        phrases.clock.summarySnowEnds
                    } else {
                        phrases.clock.summarySnowStarts
                    },
                    label,
                )
            }
        }

        val duration = duration(minutes, phrases)
        val at = current.at?.format(SUMMARY_TIME).orEmpty()
        return when (current.condition) {
            Condition.SUN -> if (current.currently) {
                format(phrases.summarySunEnds, duration, at)
            } else {
                format(phrases.summarySunStarts, duration, at)
            }
            Condition.RAIN -> if (current.currently) {
                format(phrases.summaryRainEnds, duration, at)
            } else {
                format(phrases.summaryRainStarts, duration, at)
            }
            Condition.SNOW -> if (current.currently) {
                format(phrases.summarySnowEnds, duration, at)
            } else {
                format(phrases.summarySnowStarts, duration, at)
            }
        }
    }

    /** Verbose rain text, including a later shower inside the nowcast window. */
    fun verboseRain(
        forecast: Forecast,
        phrases: ForecastPhrases,
        clockTimes: Boolean = false,
    ): String {
        val again = forecast.rainOutlook.againInMinutes ?: return verbose(
            forecast.rain,
            phrases,
            clockTimes,
            forecast.now,
        )
        return verboseRain(
            change = forecast.rain,
            phrases = phrases,
            againInMinutes = again,
            clockTimes = clockTimes,
            now = forecast.now,
        )
    }

    /** Verbose rain text from an explicit change and its later shower. */
    fun verboseRain(
        change: Change,
        phrases: ForecastPhrases,
        againInMinutes: Long? = null,
        clockTimes: Boolean = false,
        now: OffsetDateTime? = null,
    ): String {
        val reference = now ?: referenceOf(listOf(change))
        val base = verbose(change, phrases, clockTimes, reference)
        val again = againInMinutes ?: return base
        val current = withMinutes(change, reference)
        if (current.minutes == null || again <= 0) return base
        return format(phrases.summaryRainAgain, base, duration(again, phrases))
    }

    fun duration(minutes: Long, phrases: ForecastPhrases): String {
        val sign = if (minutes < 0) "-" else ""
        val absolute = abs(minutes)
        val hours = absolute / 60
        val rest = absolute % 60
        val value = when {
            hours > 0 && rest > 0 -> format(phrases.durationHoursMinutes, hours, rest)
            hours > 0 -> format(phrases.durationHours, hours)
            else -> format(phrases.durationMinutes, rest)
        }
        return sign + value
    }

    private fun phrase(
        change: Change,
        phrases: ForecastPhrases,
        againInMinutes: Long? = null,
        clockTimes: Boolean = false,
        reference: OffsetDateTime? = null,
    ): String {
        val minutes = change.minutes
        val text = if (minutes == null) {
            when (change.condition) {
                Condition.SUN -> if (change.currently) phrases.sunNow else phrases.noSun
                Condition.RAIN -> if (change.currently) phrases.rainNow else phrases.noRain
                Condition.SNOW -> if (change.currently) phrases.snowNow else phrases.noSnow
            }
        } else if (useClock(change, clockTimes, reference, phrases)) {
            val label = clockLabel(change.at!!, reference!!, phrases, ending = change.currently)
            when (change.condition) {
                Condition.SUN -> format(
                    if (change.currently) phrases.clock.sunUntil else phrases.clock.sunAt,
                    label,
                )
                Condition.RAIN -> format(
                    if (change.currently) phrases.clock.rainUntil else phrases.clock.rainAt,
                    label,
                )
                Condition.SNOW -> format(
                    if (change.currently) phrases.clock.snowUntil else phrases.clock.snowAt,
                    label,
                )
            }
        } else {
            val duration = duration(minutes, phrases)
            when (change.condition) {
                Condition.SUN -> if (change.currently) {
                    format(phrases.sunFor, duration)
                } else {
                    format(phrases.sunIn, duration)
                }
                Condition.RAIN -> if (change.currently) {
                    format(phrases.rainFor, duration)
                } else {
                    format(phrases.rainIn, duration)
                }
                Condition.SNOW -> if (change.currently) {
                    format(phrases.snowFor, duration)
                } else {
                    format(phrases.snowIn, duration)
                }
            }
        }
        if (change.condition != Condition.RAIN || minutes == null ||
            againInMinutes == null || againInMinutes <= 0
        ) {
            return text
        }
        return format(phrases.rainAgain, text, duration(againInMinutes, phrases))
    }

    private fun useClock(
        change: Change,
        clockTimes: Boolean,
        reference: OffsetDateTime?,
        phrases: ForecastPhrases,
    ): Boolean = clockTimes &&
        phrases.clock.configured &&
        reference != null &&
        change.at != null &&
        change.minutes != null &&
        change.minutes > CLOCK_THRESHOLD_MINUTES

    /** "um 18:30 Uhr" for today, "tomorrow at 08:00", ... in the city's own offset. */
    private fun clockLabel(
        at: OffsetDateTime,
        reference: OffsetDateTime,
        phrases: ForecastPhrases,
        ending: Boolean = false,
    ): String {
        val clock = phrases.clock
        val days = ChronoUnit.DAYS.between(reference.toLocalDate(), at.toLocalDate())
        val time = formatClockTime(at.toLocalTime(), clock.shortFullHours)
        return when {
            days <= 0L -> format(if (ending) clock.untilToday else clock.today, time)
            days == 1L -> format(clock.tomorrow, time)
            days == 2L -> format(clock.dayAfterTomorrow, time)
            else -> format(
                clock.date,
                at.toLocalDate().format(SUMMARY_DATE),
                time,
            )
        }
    }

    /** Recompute a missing countdown from the absolute event and forecast reference. */
    private fun withMinutes(change: Change, reference: OffsetDateTime?): Change {
        if (change.minutes != null) return change
        val at = change.at ?: return change
        if (reference == null) return change
        return change.copy(minutes = minutesBetween(reference, at))
    }

    private fun referenceOf(changes: List<Change>): OffsetDateTime? =
        changes.firstNotNullOfOrNull { change ->
            change.at?.let { at -> change.minutes?.let { at.minusMinutes(it) } }
        }

    private fun minutesBetween(from: OffsetDateTime, to: OffsetDateTime): Long =
        Duration.between(from, to).seconds.toDouble().div(60).roundToLong()

    /** True when [compact] would show at least one absolute clock time. */
    internal fun usesClockTimes(
        changes: List<Change>,
        phrases: ForecastPhrases,
        clockTimes: Boolean,
        reference: OffsetDateTime?,
        handoffTo: Condition? = null,
    ): Boolean {
        if (!clockTimes || !phrases.clock.configured || reference == null) return false
        return changes.any { change ->
            change.condition != handoffTo &&
                useClock(withMinutes(change, reference), clockTimes, reference, phrases)
        }
    }

    /**
     * The condition that starts exactly when another one ends, if any. Used by
     * both the live and the stored-forecast renderers so they agree.
     */
    internal fun handoffTo(changes: List<Change>): Condition? {
        changes.forEach { ending ->
            changes.forEach { starting ->
                if (starting.condition != ending.condition && followsDirectly(ending, starting)) {
                    return starting.condition
                }
            }
        }
        return null
    }

    /** True when [ending]'s end time is exactly [starting]'s onset. */
    private fun followsDirectly(ending: Change, starting: Change): Boolean {
        val end = ending.at ?: return false
        return ending.currently && !starting.currently &&
            ending.event == Event.ENDS && starting.event == Event.STARTS &&
            end.toInstant() == starting.at?.toInstant()
    }

    /** On equal onset times, keep the old sun-first rule and let rain beat snow. */
    private fun tieBreak(condition: Condition): Int = when (condition) {
        Condition.SUN -> 0
        Condition.RAIN -> 1
        Condition.SNOW -> 2
    }

    private fun orderKey(change: Change): Long = when {
        change.currently -> Long.MIN_VALUE
        else -> change.minutes ?: Long.MAX_VALUE
    }

    private fun format(template: String, vararg args: Any): String =
        String.format(Locale.getDefault(), template, *args)
}
