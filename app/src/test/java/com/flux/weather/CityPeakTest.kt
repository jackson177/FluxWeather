package com.flux.weather

import org.junit.Assert.*
import org.junit.Test

class CityPeakTest {
    private val base = example()
    private val start = base.local.toLocalDate().atTime(22, 0)
    private val weather = base.copy(
        stamp = start.plusMinutes(53).atZone(base.zone).toInstant().toEpochMilli(),
        hours = (0..6).map {
            Hour(start.plusHours(it.toLong()), it.toDouble(), 10, 6.0 - it, 1, false)
        }
    )

    @Test fun ranksEachMetricAcrossMidnightAndKeepsFirstTie() {
        assertEquals(start.plusHours(5), weather.cityPeak(0)?.hour?.time)
        assertEquals(start, weather.cityPeak(1)?.hour?.time)
        assertEquals(6.0, weather.cityPeak(2)!!.value, 0.0)
    }

    @Test fun missingRainDoesNotMasqueradeAsDryOrHideWind() {
        val w = weather.copy(hours = weather.hours.map { it.copy(rain = -1) })
        assertNull(w.cityPeak(1))
        assertNotNull(w.cityPeak(2))
    }

    @Test fun gapsDoNotExtendTheWindow() {
        assertNull(weather.copy(hours = weather.hours.filterIndexed { i, _ -> i != 2 }).cityPeak(0))
    }
}
