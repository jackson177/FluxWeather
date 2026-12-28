package com.flux.weather
import org.junit.Test
import org.junit.Assert.*
import org.json.JSONObject
class WeatherTest {
    @Test fun interpolatedWeatherMatchesModelPoints(){
        val field=FloatArray(25){it.toFloat()}
        assertEquals(0f,interpolate(field,0f,0f),.001f)
        assertEquals(24f,interpolate(field,1f,1f),.001f)
        assertEquals(12f,interpolate(field,.5f,.5f),.001f)
        assertEquals(3f,interpolate(field,.125f,.125f),.001f)
    }
    @Test fun hylaDayAndNight(){
        assertEquals("clear_night",hylaIcon(0,true))
        assertEquals("partly_cloudy_day",hylaIcon(2,false))
        assertEquals("mixed_rain_hail_sleet",hylaIcon(67,true))
        assertEquals("scattered_snow_showers_night",hylaIcon(85,true))
    }
    @Test fun mapProjection(){
        val center=World.at(baghdad)
        assertEquals(baghdad.lat,center.lat,1e-7)
        assertEquals(baghdad.lon,center.lon,1e-7)
        val west=World(.99,.5)
        assertEquals(.01,west.move(.02,0.0).x,1e-7)
        assertEquals(.02,west.east(World(.01,.5)),1e-7)
        assertEquals(0.0,west.move(0.0,-1.0).y,1e-7)
    }
    @Test fun briefUsesOnlyNextFourHours(){
        val t=java.time.LocalDateTime.of(2026,1,1,21,0)
        val hours=List(5){Hour(t.plusHours(it.toLong()),20.0,listOf(0,60,20,30,99)[it],32.0,0,false)}
        val text=outlook(hours,true,true)
        assertTrue(text.contains("68° by 12 AM"))
        assertTrue(text.contains("60% precipitation at 10 PM"))
        assertTrue(text.contains("20 mph"))
        assertTrue(outlook(emptyList(),false,false).contains("unavailable"))
    }
    @Test fun units(){
        assertEquals("32°",degree(0.0,true))
        assertEquals("-40°",degree(-40.0,true))
        assertEquals("62 mph",speed(100.0,true))
        assertEquals("N",direction(359))
        assertEquals("NW",direction(315))
        assertEquals("—",clock("null"))
        assertEquals("5:45 PM",clock("2026-12-27T17:45"))
    }
    @Test fun conditions(){
        assertEquals("Snow",label(85))
        assertEquals("Thunderstorm",label(95))
        assertEquals("Unavailable",label(-1))
        assertEquals(baghdad,Place.read(JSONObject(baghdad.json().toString())))
    }

    @Test fun forecastUsesCityTimeAndHandlesGaps(){
        val weather = parseWeather(JSONObject("""
        {
          "stamp": 0,
          "forecast": {
            "timezone": "Asia/Baghdad",
            "current": {
              "temperature_2m": 14, "apparent_temperature": 12, "weather_code": 1, "is_day": 0,
              "wind_speed_10m": 10, "wind_direction_10m": 315, "relative_humidity_2m": 46,
              "surface_pressure": 1011.2, "visibility": 7500
            },
            "hourly": {
              "time":["1970-01-01T02:00","1970-01-01T03:00"],
              "temperature_2m":[12,14], "precipitation_probability":[0,null],
              "wind_speed_10m":[10,10], "weather_code":[1,1], "is_day":[0,0]
            },
            "daily": {
              "time":["1970-01-01"], "temperature_2m_max":[19], "temperature_2m_min":[12],
              "weather_code":[2], "precipitation_probability_max":[null], "sunrise":[null],
              "sunset":[null], "uv_index_max":[null], "wind_gusts_10m_max":[null]
            }
          }
        }
        """))
        assertEquals(3,weather.local.hour)
        assertEquals(-1,weather.upcoming().single().rain)
        assertEquals(7.5,weather.visibility,0.001)
        assertNull(weather.air)
        assertTrue(weather.night)
        assertEquals("—",clock(weather.days.single().sunset))
    }

    @Test fun dailyWindow(){
        val start=java.time.LocalDateTime.parse("2026-12-28T08:00")
        assertFalse(dailyDue(start.minusMinutes(1),8,null))
        assertTrue(dailyDue(start,8,null))
        assertFalse(dailyDue(start.plusHours(7),8,"2026-12-28"))
        assertTrue(dailyDue(start.plusDays(1),8,"2026-12-28"))
    }
    @Test fun movingPill(){
        assertEquals(64f,pillWidth(1f),.001f)
        assertEquals(80f,pillWidth(.5f),.001f)
        assertTrue(coversTab(.9f,1,96f))
        assertFalse(coversTab(.5f,1,96f))
    }
}
