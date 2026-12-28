package com.flux.weather

import org.junit.Assert.*
import org.junit.Test
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

class RadarLayerTest {
    @Test fun cityFallback(){
        val w=example()
        val home=World(.5,.5)
        val site=savedSite(w,home)!!
        assertEquals(home,site.point)
        assertEquals(12,site.hours.size)
        assertEquals(w.upcoming().first().temp,site.hours.first().temp,.001)
        assertNull(savedSite(w.copy(hours=emptyList()),home))
    }
    @Test fun stackCorners(){
        assertEquals(RoundedCornerShape(26.dp,26.dp,7.dp,7.dp),stackShape(0,10))
        assertEquals(RoundedCornerShape(7.dp,7.dp,26.dp,26.dp),stackShape(9,10))
        assertEquals(RoundedCornerShape(26.dp),stackShape(0,1))
    }
    @Test fun rangeOnlyUsesReportedReadings(){
        val a=Reading(0L,5.0,40,12.0,180,-1,Double.NaN,53,2,false)
        val b=a.copy(mm=2.1,chance=0,humidity=31)
        val sites=listOf(Site(World(.5,.5),listOf(a)),Site(World(.6,.5),listOf(b)))
        assertEquals(listOf(sites.last()),rangeSites(sites,0,6))
        assertEquals(listOf(sites.last()),rangeSites(sites,0,4))
        assertEquals(sites.reversed(),rangeSites(sites,0,5))
        assertTrue(rangeSites(sites,1,5).isEmpty())
        assertNull(a.mapValue(0))
    }
}
