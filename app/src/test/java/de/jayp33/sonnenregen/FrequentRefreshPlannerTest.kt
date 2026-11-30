package de.jayp33.sonnenregen

import de.jayp33.sonnenregen.data.CityForecast
import de.jayp33.sonnenregen.domain.ChangeSnapshot
import de.jayp33.sonnenregen.domain.Condition
import de.jayp33.sonnenregen.domain.Event
import de.jayp33.sonnenregen.work.FrequentRefreshCadence
import de.jayp33.sonnenregen.work.FrequentRefreshPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrequentRefreshPlannerTest {
    private val now = 1_800_000_000_000L
    private val minute = 60_000L

    @Test
    fun frequent_refresh_is_opt_in_and_respects_notifications() {
        val forecast = forecast("berlin", rainAt = now + 30 * minute)

        assertFalse(
            plan(forecast, fiveMinute = false, minuteMode = false).enabled,
        )
        assertFalse(
            plan(forecast, fiveMinute = true, minuteMode = false, notifications = false).enabled,
        )
    }

    @Test
    fun an_upcoming_change_uses_the_five_minute_cadence() {
        val plan = plan(forecast("berlin", rainAt = now + 30 * minute))

        assertTrue(plan.enabled)
        assertEquals(FrequentRefreshCadence.FIVE_MINUTES, plan.cadence)
        assertEquals(listOf("berlin"), plan.cities)
        assertEquals(5 * minute, plan.nextRunInMillis)
    }

    @Test
    fun a_change_inside_five_minutes_is_not_delayed_past_it() {
        val plan = plan(forecast("berlin", sunAt = now + 3 * minute))

        assertEquals(FrequentRefreshCadence.FIVE_MINUTES, plan.cadence)
        assertEquals(3 * minute, plan.nextRunInMillis)
    }

    @Test
    fun changes_outside_the_ninety_minute_window_stop_the_chain() {
        assertFalse(plan(forecast("berlin", rainAt = now + 91 * minute)).enabled)
    }

    @Test
    fun a_change_exactly_at_the_ninety_minute_boundary_still_counts() {
        val plan = plan(forecast("berlin", rainAt = now + 90 * minute))

        assertEquals(FrequentRefreshCadence.FIVE_MINUTES, plan.cadence)
    }

    @Test
    fun only_cities_visible_in_the_notification_are_refreshed() {
        val forecasts = mapOf(
            "berlin" to forecast("berlin", rainAt = now + 30 * minute),
            "hamburg" to forecast("hamburg", rainAt = now + 20 * minute),
        )

        val plan = FrequentRefreshPlanner.plan(
            forecasts = forecasts,
            visibleCities = listOf("berlin"),
            fiveMinuteEnabled = true,
            minuteEnabled = false,
            notificationsEnabled = true,
            nowMillis = now,
        )

        assertEquals(listOf("berlin"), plan.cities)
    }

    @Test
    fun an_ongoing_condition_uses_minutes_only_when_that_switch_is_on() {
        val raining = forecast("berlin", rainAt = now + 4 * 60 * minute, rainActive = true)

        assertFalse(plan(raining, fiveMinute = true, minuteMode = false).enabled)

        val plan = plan(raining, fiveMinute = true, minuteMode = true)
        assertEquals(FrequentRefreshCadence.ONE_MINUTE, plan.cadence)
        assertEquals(listOf("berlin"), plan.cities)
        assertEquals(minute, plan.nextRunInMillis)
    }

    @Test
    fun an_ongoing_condition_ending_soon_uses_the_five_minute_cadence() {
        val raining = forecast("berlin", rainAt = now + 60 * minute, rainActive = true)

        val plan = plan(raining, fiveMinute = true, minuteMode = false)

        assertEquals(FrequentRefreshCadence.FIVE_MINUTES, plan.cadence)
        assertEquals(5 * minute, plan.nextRunInMillis)
    }

    @Test
    fun the_minute_mode_requires_the_five_minute_switch() {
        val raining = forecast("berlin", rainAt = now + 4 * 60 * minute, rainActive = true)

        assertFalse(plan(raining, fiveMinute = false, minuteMode = true).enabled)
    }

    @Test
    fun ongoing_and_upcoming_cities_share_the_faster_chain() {
        val forecasts = mapOf(
            "berlin" to forecast("berlin", sunAt = now + 6 * 60 * minute, sunActive = true),
            "hamburg" to forecast("hamburg", snowAt = now + 30 * minute),
            "munich" to forecast("munich", rainAt = now + 3 * 60 * minute),
        )

        val plan = FrequentRefreshPlanner.plan(
            forecasts = forecasts,
            visibleCities = listOf("berlin", "hamburg"),
            fiveMinuteEnabled = true,
            minuteEnabled = true,
            notificationsEnabled = true,
            nowMillis = now,
        )

        assertEquals(FrequentRefreshCadence.ONE_MINUTE, plan.cadence)
        assertEquals(listOf("berlin", "hamburg"), plan.cities)
    }

    @Test
    fun stored_old_forecasts_fall_back_to_the_onset_timestamp() {
        val old = forecast("berlin").copy(
            rainChange = null,
            rainCurrently = false,
            rainEventAtMillis = now + 20 * minute,
        )

        val plan = plan(old)

        assertEquals(FrequentRefreshCadence.FIVE_MINUTES, plan.cadence)
        assertEquals(listOf("berlin"), plan.cities)
    }

    private fun plan(
        forecast: CityForecast,
        fiveMinute: Boolean = true,
        minuteMode: Boolean = false,
        notifications: Boolean = true,
    ) = FrequentRefreshPlanner.plan(
        forecasts = mapOf(forecast.city to forecast),
        visibleCities = listOf(forecast.city),
        fiveMinuteEnabled = fiveMinute,
        minuteEnabled = minuteMode,
        notificationsEnabled = notifications,
        nowMillis = now,
    )

    private fun forecast(
        city: String,
        sunAt: Long? = null,
        rainAt: Long? = null,
        snowAt: Long? = null,
        sunActive: Boolean = false,
        rainActive: Boolean = false,
        snowActive: Boolean = false,
    ) = CityForecast(
        city = city,
        compactSummary = "Sun in 2 h, no rain",
        sunSummary = "Sunshine starts in 2 h.",
        rainSummary = "No rain expected.",
        fetchedAtMillis = now,
        sunChange = snapshot(Condition.SUN, sunActive, sunAt),
        rainChange = snapshot(Condition.RAIN, rainActive, rainAt),
        snowChange = snapshot(Condition.SNOW, snowActive, snowAt),
    )

    private fun snapshot(condition: Condition, currently: Boolean, at: Long?) = ChangeSnapshot(
        condition = condition,
        currently = currently,
        event = if (currently) Event.ENDS else Event.STARTS,
        atEpochMillis = at,
    )
}
