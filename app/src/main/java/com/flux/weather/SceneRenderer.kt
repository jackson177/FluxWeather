package com.flux.weather

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlin.math.roundToInt

internal data class SceneFrame(val image: Bitmap, val focus: Float)

internal object SceneRenderer {
    private val frames by lazy {
        object : LruCache<Int,Bitmap>(22*1024*1024) {
            override fun sizeOf(key:Int,value:Bitmap) = value.allocationByteCount
        }
    }
    // Decode the original HD image once, without reconstructing or sharpening it.
    fun load(resources:Resources,id:Int,focus:Float):SceneFrame {
        val image=frames.get(id) ?: BitmapFactory.decodeResource(resources,id).also{frames.put(id,it)}
        return SceneFrame(image,focus)
    }

    fun cropLeft(width:Int,span:Int,focus:Float,anchor:Float):Int =
        (width*focus-span*anchor).roundToInt().coerceIn(0,(width-span).coerceAtLeast(0))
}
