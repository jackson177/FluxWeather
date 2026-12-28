package com.flux.weather

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.nio.IntBuffer
import kotlin.math.*

internal data class SceneFrame(val image: Bitmap, val focus: Float)

// Sample the original panorama once at the destination pixel size, off the UI thread.
internal object SceneRenderer {
    private data class Key(val id:Int,val width:Int,val height:Int)
    private val frames by lazy {
        object : LruCache<Key,SceneFrame>(16*1024*1024) {
            override fun sizeOf(key:Key,value:SceneFrame) = value.image.allocationByteCount
        }
    }

    fun load(resources:Resources,id:Int,focus:Float,width:Int,height:Int):SceneFrame {
        val key=Key(id,width,height)
        frames.get(key)?.let{return it}
        val source=BitmapFactory.decodeResource(resources,id,BitmapFactory.Options().apply {
            inScaled=false
            inPreferredConfig=Bitmap.Config.ARGB_8888
        })
        val scale=max(height.toDouble()/source.height,width.toDouble()/source.width)
        // Keep enough extra scenery to follow the frog during carousel motion.
        val window=min(source.width,ceil(width*1.38/scale).toInt()+8)
        val start=(source.width*focus-window*.59).roundToInt().coerceIn(0,source.width-window)
        val dstW=(window*scale).roundToInt()
        val dstH=(source.height*scale).roundToInt()
        val crop=Bitmap.createBitmap(source,start,0,window,source.height)
        val image=if(dstW==window && dstH==source.height)crop else {
            // Android's premultiplied channels keep transparent horizons free of black edges.
            val pixels=IntArray(crop.rowBytes/4*crop.height)
            crop.copyPixelsToBuffer(IntBuffer.wrap(pixels))
            val filtered=resample(pixels,window,crop.height,dstW,dstH,crop.rowBytes/4)
            Bitmap.createBitmap(dstW,dstH,Bitmap.Config.ARGB_8888).apply {
                copyPixelsFromBuffer(IntBuffer.wrap(filtered))
            }
        }
        return SceneFrame(image,(source.width*focus-start)/window).also{frames.put(key,it)}
    }

    // Normalized Lanczos-3. Widen the filter when shrinking for compact widgets.
    private class Axis(input:Int,output:Int) {
        val scale=input.toDouble()/output
        val radius=3*max(1.0,scale)
        val taps=ceil(radius*2).toInt()
        val indices=IntArray(output*taps)
        val weights=IntArray(output*taps)
        init {
            for(i in 0 until output){
                val center=(i+.5)*scale-.5
                val start=ceil(center-radius).toInt()
                val raw=DoubleArray(taps){k->
                    val z=PI*(start+k-center)/max(1.0,scale)
                    if(abs(z)<1e-8)1.0 else sin(z)*sin(z/3)*3/(z*z)
                }
                val total=raw.sum()
                var residual=4096
                for(k in raw.indices){
                    val n=i*taps+k
                    indices[n]=(start+k).coerceIn(0,input-1)
                    weights[n]=(raw[k]*4096/total).roundToInt()
                    residual-=weights[n]
                }
                weights[i*taps+center.roundToInt()-start]+=residual
            }
        }
    }

    private fun pass(src:IntArray,rows:Int,stride:Int,axis:Axis,count:Int):IntArray {
        val out=IntArray(rows*count)
        for(row in 0 until rows) for(x in 0 until count){
            var a=2048; var r=2048; var g=2048; var b=2048
            val base=x*axis.taps
            for(k in base until base+axis.taps){
                val p=src[row*stride+axis.indices[k]]
                val t=axis.weights[k]
                a+=(p ushr 24)*t
                r+=(p ushr 16 and 255)*t
                g+=(p ushr 8 and 255)*t
                b+=(p and 255)*t
            }
            val alpha=(a shr 12).coerceIn(0,255)
            out[x*rows+row]=(alpha shl 24) or ((r shr 12).coerceIn(0,alpha) shl 16) or
                ((g shr 12).coerceIn(0,alpha) shl 8) or (b shr 12).coerceIn(0,alpha)
        }
        return out
    }
    internal fun resample(src:IntArray,w:Int,h:Int,dw:Int,dh:Int,stride:Int=w):IntArray {
        val horizontal=pass(src,h,stride,Axis(w,dw),dw)
        return pass(horizontal,dw,h,Axis(h,dh),dh)
    }
}
