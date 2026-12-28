package com.flux.weather
import org.junit.Test
import org.junit.Assert.*
import org.json.JSONObject
class WeatherTest {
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
}
