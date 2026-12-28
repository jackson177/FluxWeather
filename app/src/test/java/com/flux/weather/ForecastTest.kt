package com.flux.weather
import org.junit.Assert.*
import org.junit.Test

class ForecastTest {
    @Test fun localDaySummary(){
        val w=example()
        w.days.forEach{d->
            val f=ForecastDay(d,w)
            assertEquals(24,f.hours.size)
            assertEquals(f.hours,(0..3).flatMap{f.period(it)})
            assertEquals(601L,f.daylight!!.toMinutes())
            assertEquals(4.5,f.total!!,.001)
            assertTrue(f.hours.all{it.time.toLocalDate()==d.date})
            assertEquals(24,f.byHour(0).size)
            assertEquals(4.0,f.byHour(3)[12].value!!,.01)
        }
    }
    @Test fun incompleteDataDoesNotImplyDry(){
        val w=example()
        val d=w.days.first().copy(rain=-1,uv=Double.NaN,gust=Double.NaN,sunset="")
        val f=ForecastDay(d,w.copy(hours=w.hours.filter{it.time.hour!=3}.map{it.copy(rain=-1)}))
        assertNull(f.total)
        assertNull(f.daylight)
        assertTrue(f.byHour(1).all{it.value==null})
        for(mode in 1..3)assertNull(d.peak(mode))
    }
}
