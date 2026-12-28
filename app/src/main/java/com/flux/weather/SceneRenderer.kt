package com.flux.weather

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal data class SceneFrame(val image: Bitmap, val focus: Float)

// Both callers run off the UI thread. Cache only a small window around the subject.
internal object SceneRenderer {
    private val frames by lazy { object : LruCache<Long,SceneFrame>(14*1024*1024) {
        override fun sizeOf(key: Long, value: SceneFrame) = value.image.allocationByteCount
    } }

    fun load(resources: Resources, id: Int, focus: Float, wide: Boolean): SceneFrame {
        val key = id.toLong()*2 + if(wide) 1 else 0
        frames.get(key)?.let { return it }
        val src = BitmapFactory.decodeResource(resources,id)
        val center = src.width*focus
        val w = min(src.width, if(wide) 1920 else 928)
        val h = src.height
        val left = (center-w*(if(wide) .5f else .65f)).roundToInt().coerceIn(0,src.width-w)
        val pixels = IntArray(w*h)
        src.getPixels(pixels,0,w,left,0,w,h)
        val frame = SceneFrame(Bitmap.createBitmap(reconstruct(pixels,w,h),w*2,h*2,
            Bitmap.Config.ARGB_8888), (center-left)/w)
        frames.put(key,frame)
        return frame
    }

    // Interpolate along contours first. Steepen strong transitions locally, leaving the
    // painted texture alone. Do not sharpen through transparency or overshoot either side.
    internal fun reconstruct(p: IntArray, w: Int, h: Int): IntArray {
        val dst = IntArray(4*w*h)
        val stride = 2*w
        for(y in 0 until h) {
            val below = min(y+1,h-1)*w
            for(x in 0 until w) {
                val i = y*w+x
                val right = min(x+1,w-1)
                val a = p[i]
                val b = p[y*w+right]
                val c = p[below+x]
                val d = p[below+right]
                val j = 2*y*stride+2*x
                dst[j] = a
                dst[j+1] = average(a,b)
                dst[j+stride] = average(a,c)
                val ac = difference(a,d)
                val bd = difference(b,c)
                dst[j+stride+1] = when {
                    ac+22 < bd -> average(a,d)
                    bd+22 < ac -> average(b,c)
                    else -> average(average(a,d),average(b,c))
                }
            }
        }
        val result = dst.copyOf()
        for(y in 2 until 2*h-2) for(x in 2 until stride-2) {
            val i = y*stride+x
            val center = dst[i]
            val a = dst[i-2]
            val b = dst[i+2]
            val c = dst[i-2*stride]
            val d = dst[i+2*stride]
            if((center and a and b and c and d) ushr 24 != 255) continue
            val strength = min(120, max(difference(a,b),difference(c,d))-18)
            if(strength<=0)continue
            val mean = average(average(a,b),average(c,d))
            var color = 0xff000000.toInt()
            for(shift in 0..16 step 8) {
                val v = (center ushr shift) and 255
                val delta = v-((mean ushr shift) and 255)
                val sharpened = v+(delta*strength/128).coerceIn(-24,24)
                val lo = min(min(a ushr shift and 255,b ushr shift and 255),min(c ushr shift and 255,d ushr shift and 255))
                val hi = max(max(a ushr shift and 255,b ushr shift and 255),max(c ushr shift and 255,d ushr shift and 255))
                color = color or (sharpened.coerceIn(min(lo,v),max(hi,v)) shl shift)
            }
            result[i]=color
        }
        return result
    }

    private fun difference(a:Int,b:Int) = abs((a ushr 8 and 255)-(b ushr 8 and 255)) +
        (abs((a ushr 16 and 255)-(b ushr 16 and 255))+abs((a and 255)-(b and 255)))/2

    private fun average(a:Int,b:Int):Int {
        val mixed = (a and b) + (((a xor b) and 0xfefefefe.toInt()) ushr 1)
        // Keep transparent sky pixels from introducing dark fringes.
        return when {
            a ushr 24 == 0 -> (mixed and -0x1000000) or (b and 0xffffff)
            b ushr 24 == 0 -> (mixed and -0x1000000) or (a and 0xffffff)
            else -> mixed
        }
    }
}
