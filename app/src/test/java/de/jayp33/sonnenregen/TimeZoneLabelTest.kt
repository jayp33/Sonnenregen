package de.jayp33.sonnenregen

import de.jayp33.sonnenregen.domain.displayNameWithTimezone
import de.jayp33.sonnenregen.domain.timezoneDifferenceLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class TimeZoneLabelTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val winter = Instant.parse("2026-01-15T12:00:00Z")
    private val summer = Instant.parse("2026-07-15T12:00:00Z")

    @Test
    fun london_is_one_hour_behind_berlin_in_both_seasons() {
        assertEquals("-1", timezoneDifferenceLabel("Europe/London", winter, berlin))
        assertEquals("-1", timezoneDifferenceLabel("Europe/London", summer, berlin))
    }

    @Test
    fun singapore_follows_the_device_dst() {
        assertEquals("+7", timezoneDifferenceLabel("Asia/Singapore", winter, berlin))
        assertEquals("+6", timezoneDifferenceLabel("Asia/Singapore", summer, berlin))
    }

    @Test
    fun stored_offsets_are_compared_at_the_same_instant() {
        // The provider stores a fixed offset, so DST only varies on the device side.
        assertNull(timezoneDifferenceLabel("+01:00", winter, berlin))
        assertEquals("-1", timezoneDifferenceLabel("+01:00", summer, berlin))
        assertEquals("-1", timezoneDifferenceLabel("Z", winter, berlin))
        assertEquals(
            "-1",
            timezoneDifferenceLabel("+00:00", winter, ZoneOffset.ofHours(1)),
        )
    }

    @Test
    fun provider_offsets_follow_the_devices_dst() {
        // WetterOnline stores a fixed offset like "+08:00", not an IANA zone.
        assertEquals("+7", timezoneDifferenceLabel("+08:00", winter, berlin))
        assertEquals("+6", timezoneDifferenceLabel("+08:00", summer, berlin))
    }

    @Test
    fun half_hour_offsets_are_not_rounded_to_whole_hours() {
        assertEquals("+3.5", timezoneDifferenceLabel("Asia/Kolkata", summer, berlin))
    }

    @Test
    fun equal_or_unknown_zones_get_no_suffix() {
        assertNull(timezoneDifferenceLabel("Europe/Berlin", summer, berlin))
        assertNull(timezoneDifferenceLabel("not/a/zone", summer, berlin))
    }

    @Test
    fun the_suffix_is_appended_to_the_city_name() {
        assertEquals(
            "London (-1)",
            displayNameWithTimezone("London", "Europe/London", summer, berlin),
        )
        assertEquals(
            "Berlin",
            displayNameWithTimezone("Berlin", "Europe/Berlin", summer, berlin),
        )
        assertEquals("London", displayNameWithTimezone("London", null, summer, berlin))
    }
}
