package net.matsudamper.allintoolscreensaver

import java.time.ZoneId
import java.util.TimeZone
import org.junit.rules.ExternalResource

class TimeZoneRule(private val zoneId: ZoneId) : ExternalResource() {
    private val originalTimeZone = TimeZone.getDefault()

    override fun before() {
        TimeZone.setDefault(TimeZone.getTimeZone(zoneId))
    }

    override fun after() {
        TimeZone.setDefault(originalTimeZone)
    }
}
