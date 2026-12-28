package com.flux.weather

import org.junit.Assert.*
import org.junit.Test

class SceneRendererTest {
    @Test fun flatColorsAndTransparentEdgesStayClean() {
        val green=0xff28ad40.toInt()
        val flat=SceneRenderer.reconstruct(IntArray(64){green},8,8)
        assertEquals(256,flat.size)
        assertTrue(flat.all{it==green})
        val sky=SceneRenderer.reconstruct(intArrayOf(0,green,0,green),2,2)
        assertEquals(0x28ad40,sky[1] and 0xffffff)
    }
    @Test fun diagonalsFollowTheMatchingPair() {
        val black=0xff000000.toInt()
        val edge=SceneRenderer.reconstruct(intArrayOf(black,-1,black,black),2,2)
        assertEquals(black,edge[5])
    }
}
