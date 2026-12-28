package com.flux.weather

import org.junit.Assert.*
import org.junit.Test

class SceneRendererTest {
    @Test fun fullCardAndPreviewKeepFrogInFrame(){
        for(focus in listOf(.4f,.48f,.5f,.6f)) for(span in listOf(160,900,1100,1774)){
            val anchor=if(span<200).5f else .68f
            val left=SceneRenderer.cropLeft(1774,span,focus,anchor)
            assertTrue(left>=0 && left+span<=1774)
            assertTrue(1774*focus in left.toFloat()..(left+span).toFloat())
        }
    }
    @Test fun swanSceneIsCenteredInPill(){
        assertEquals(792,SceneRenderer.cropLeft(1774,120,.48f,.5f))
    }
}
