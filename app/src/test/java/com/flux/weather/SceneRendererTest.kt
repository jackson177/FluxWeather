package com.flux.weather

import org.junit.Assert.*
import org.junit.Test

class SceneRendererTest {
    @Test fun nativeSizePreservesEveryPixel(){
        val src=IntArray(42){0xff000000.toInt() or (it*98765)}
        assertArrayEquals(src,SceneRenderer.resample(src,7,6,7,6))
    }
    @Test fun flatColorAndTransparencyRemainStable(){
        val value=0x80551832.toInt()
        for(w in listOf(2,14,30)){
            assertTrue(SceneRenderer.resample(IntArray(80){value},10,8,w,w).all{it==value})
        }
        val edge=SceneRenderer.resample(intArrayOf(0,-1,0,-1),2,2,9,9)
        assertTrue(edge.all{(it ushr 24)==(it and 255)})
    }
}
