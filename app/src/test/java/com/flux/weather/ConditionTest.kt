package com.flux.weather

import org.junit.Assert.*
import org.junit.Test
import java.time.*
import org.json.JSONObject

class ConditionTest {
    @Test fun orderPreservesPreferencesAndAddsNewCards(){
        val order=orderedCards("DUST,DUST,unknown,UV")
        assertEquals(listOf(Metric.DUST,Metric.UV),order.take(2))
        assertEquals(12,order.distinct().size)
        assertEquals(12,order.size)
    }
    @Test fun reportsHaveTwoScalesAndUseLocalTime(){
        val w=example()
        assertEquals(10,w.days.size)
        for(type in Metric.values()){
            val r=Report(type,w)
            assertNotNull(r.value)
            assertNotNull(r.yesterday)
            assertEquals(24,r.plot(false).size)
            assertEquals(7,r.plot(true).size)
            assertTrue(r.position() in 0f..1f)
        }
        assertEquals(4.0,Report(Metric.UV,w).plot(true).first().value!!,.01)
        assertTrue(lightWindows(w.days.first(),baghdad.lat).all{it.first<it.second})
        assertEquals(4,lightWindows(w.days.first(),baghdad.lat).size)
        assertEquals(0.0,illumination(0.0),.001)
        assertEquals(100.0,illumination(.5),.001)
    }
    @Test fun plannerNeedsTwoConsecutiveDryDaylightHours(){
        val h=Hour(LocalDateTime.of(2026,12,25,10,0),16.0,10,12.0,1,true)
        val later=h.copy(time=h.time.plusHours(1))
        assertEquals(2,bestWindow(listOf(h,later),1).size)
        assertTrue(bestWindow(listOf(h,later.copy(daylight=false)),0).isEmpty())
        assertTrue(bestWindow(listOf(h,later.copy(rain=90)),2).isEmpty())
        assertTrue(bestWindow(listOf(h,later.copy(time=h.time.plusHours(2))),3).isEmpty())
    }
    @Test fun previousDayAndAirDataJoinWithoutShiftingToday(){
        val w=parseWeather(JSONObject("""
        {"stamp":0,"forecast":{"timezone":"UTC","current":{"temperature_2m":10,"apparent_temperature":9,
        "weather_code":1,"is_day":0,"wind_speed_10m":11,"wind_direction_10m":300,"relative_humidity_2m":70,"surface_pressure":998},
        "hourly":{"time":["1969-12-31T00:00","1970-01-01T00:00"],"temperature_2m":[10,11],
        "precipitation_probability":[10,null],"wind_speed_10m":[9,10],"weather_code":[2,3],"is_day":[0,0],"uv_index":[0,0]},
        "minutely_15":{"time":["1970-01-01T00:00","1970-01-01T00:15"],"precipitation":[2,0.7]},
        "daily":{"time":["1969-12-31","1970-01-01"],"temperature_2m_max":[11,12],"temperature_2m_min":[0,2],
        "weather_code":[2,2],"precipitation_probability_max":[10,0],"sunrise":[null,null],"sunset":[null,null],
        "uv_index_max":[2,3],"wind_gusts_10m_max":[19,20]}},
        "airHours":{"time":["1970-01-01T00:00"],"us_aqi":[45]}}
        """))
        assertEquals(LocalDate.of(1970,1,1),w.days.first().date)
        assertEquals(9.0,Report(Metric.WIND,w).yesterday!!,.01)
        assertNull(Report(Metric.RAIN,w).value)
        assertEquals(45.0,Metric.AIR.now(w)!!,.01)
        assertNull(Report(Metric.AIR,w).yesterday)
        assertEquals(.7,w.rainSteps.single().mm!!,.001)
    }
}
