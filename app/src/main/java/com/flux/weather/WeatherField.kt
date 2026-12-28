package com.flux.weather

import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

internal const val GRID=5
internal fun interpolate(values:FloatArray,x:Float,y:Float):Float {
    val gx=x.coerceIn(0f,1f)*(GRID-1)
    val gy=y.coerceIn(0f,1f)*(GRID-1)
    val col=gx.toInt().coerceAtMost(GRID-2)
    val row=gy.toInt().coerceAtMost(GRID-2)
    val i=row*GRID+col
    val dx=gx-col
    val dy=gy-row
    val top=values[i]*(1-dx)+values[i+1]*dx
    val bottom=values[i+GRID]*(1-dx)+values[i+GRID+1]*dx
    return top*(1-dy)+bottom*dy
}

private data class Ramp(val min:Float,val max:Float,val colors:List<Color>){
    fun color(v:Float):Color{
        val f=((v-min)/(max-min)).coerceIn(0f,1f)*colors.lastIndex
        val i=f.toInt().coerceAtMost(colors.lastIndex-1)
        return lerp(colors[i],colors[i+1],f-i)
    }
}
private val ramps=mapOf(
    1 to Ramp(-10f,50f,listOf(0xff554ab8,0xff2766d3,0xff08bacc,0xff69d580,0xffffc632,0xfff56323,0xffc21a53).map{Color(it)}),
    2 to Ramp(0f,100f,listOf(0xff3287ca,0xff7eabc8,0xffb6c6d9,0xffedf4ff,0xffffffff).map{Color(it)}),
    3 to Ramp(0f,60f,listOf(0xff245ab3,0xff007e91,0xff10c8a0,0xffffb92d,0xffd62b63).map{Color(it)}),
    5 to Ramp(0f,100f,listOf(0xfffbb553,0xffffdf8f,0xff67ccba,0xff1697b3,0xff374ca9).map{Color(it)}),
    6 to Ramp(0f,10f,listOf(0xffb5ebee,0xff26cbbb,0xff1589df,0xff5448bf,0xff902082).map{Color(it)}),
    4 to Ramp(0f,100f,listOf(0xffbbefe3,0xff45dec1,0xff00a5e7,0xff2850db,0xff49289d).map{Color(it)})
)

@Composable internal fun ForecastScale(layer:Int,m:Model){
    val ramp=ramps.getValue(layer)
    fun value(v:Float)=when(layer){
        1->m.temp(v.toDouble())
        3->m.wind(v.toDouble())
        6->amount(v.toDouble(),m.miles)
        else->"${v.toInt()}%"
    }
    Row(Modifier.fillMaxWidth().padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
        Sub(value(ramp.min))
        Box(Modifier.weight(1f).padding(horizontal=9.dp).height(10.dp).background(Brush.horizontalGradient(ramp.colors),capsule))
        Sub(value(ramp.max))
    }
}

// Build the field once per forecast step. Street names remain visible underneath.
// Cloud texture and rain marks illustrate the model value, not individual storm cells.
private fun raster(values:FloatArray,layer:Int):ImageBitmap{
    val side=192
    val pixels=IntArray(side*side)
    val ramp=ramps.getValue(layer)
    val colors=IntArray(256){ramp.color(ramp.min+(ramp.max-ramp.min)*it/255f).toArgb()}
    for(y in 0 until side)for(x in 0 until side){
        val u=x/(side-1f)
        val v=y/(side-1f)
        val f=interpolate(values,u,v)
        if(!f.isFinite())continue
        var fraction=((f-ramp.min)/(ramp.max-ramp.min)).coerceIn(0f,1f)
        val alpha=when(layer){
            2->{
                val texture=(sin(31*u+sin(22*v)*2)*cos(29*v-9*u)+.5f*sin(64*u+43*v)+.25f*cos(130*v-79*u))*.12f
                fraction=(fraction+texture*4*fraction*(1-fraction)).coerceIn(0f,1f)
                .44f+fraction*.45f
            }
            4,6->.12f+.72f*fraction
            3->.68f
            else->.70f
        }
        pixels[y*side+x]=(colors[(fraction*255).roundToInt()] and 0xffffff) or ((alpha*255).roundToInt() shl 24)
    }
    return Bitmap.createBitmap(pixels,side,side,Bitmap.Config.ARGB_8888).asImageBitmap()
}

private data class Trace(val start:Offset,val end:Offset)
private fun contours(field:FloatArray):List<Trace> = buildList{
    val n=40
    val samples=Array(n+1){y->FloatArray(n+1){x->interpolate(field,x.toFloat()/n,y.toFloat()/n)}}
    for(y in 0 until n)for(x in 0 until n){
        val a=samples[y][x];val b=samples[y][x+1];val c=samples[y+1][x+1];val d=samples[y+1][x]
        val low=minOf(a,b,c,d)
        val high=maxOf(a,b,c,d)
        var level=floor(low/2)*2+2
        while(level<=high){
            var last:Offset?=null
            fun edge(from:Float,to:Float,u:Int,v:Int,du:Int,dv:Int){
                if((from<level)==(to<level))return
                val k=(level-from)/(to-from)
                val p=Offset((x+u+du*k)/n,(y+v+dv*k)/n)
                val origin=last
                if(origin==null)last=p else{add(Trace(origin,p));last=null}
            }
            edge(a,b,0,0,1,0);edge(b,c,1,0,0,1);edge(c,d,1,1,-1,0);edge(d,a,0,1,0,-1)
            level+=2
        }
    }
}

@Composable internal fun WeatherField(sites:List<Site>,hour:Int,layer:Int,m:Model,labels:Boolean,opacity:Float,compact:Boolean=false){
    if(sites.size!=GRID*GRID)return
    val motion=animations.current && !compact
    val readings=remember(sites,hour){sites.map{it.hours[hour]}}
    val field=remember(readings,layer){
        FloatArray(readings.size){i->
            val r=readings[i]
            r.mapValue(layer)?.toFloat()?:Float.NaN
        }
    }
    val bitmap by produceState<ImageBitmap?>(null,field){
        value=withContext(Dispatchers.Default){raster(field,layer)}
    }
    val lines=remember(field){if(layer==1)contours(field) else emptyList()}
    val flow=remember(readings){
        // Interpolate vector components so that 359° and 1° do not average to south.
        val x=FloatArray(readings.size){(-sin(Math.toRadians(readings[it].bearing.toDouble()))*readings[it].wind).toFloat()}
        val y=FloatArray(readings.size){(cos(Math.toRadians(readings[it].bearing.toDouble()))*readings[it].wind).toFloat()}
        List(121){i->
            val u=(i%11+.5f)/11
            val v=(i/11+.5f)/11
            Offset(interpolate(x,u,v),interpolate(y,u,v))
        }
    }
    val phase=if(motion && (layer==3||layer==4||layer==6))
        rememberInfiniteTransition(label="Weather motion").animateFloat(0f,1f,
            infiniteRepeatable(tween(4200,easing=LinearEasing)),label="Flow") else remember{mutableFloatStateOf(.45f)}
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()){
        val side=maxWidth
        Canvas(Modifier.fillMaxSize()){
            val w=size.width
            bitmap?.let{drawImage(it,dstSize=IntSize(w.roundToInt(),size.height.roundToInt()),alpha=opacity,filterQuality=FilterQuality.Medium)}
            lines.forEach{drawLine(Color.White.copy(.70f*opacity),it.start*w,it.end*w,1.15.dp.toPx(),StrokeCap.Round)}
            if(layer==3 || layer==4 || layer==6){
                val t=phase.value
                for(i in flow.indices){
                    val x=(i%11+.5f)/11
                    val y=(i/11+.5f)/11
                    val origin=Offset(x*w,y*w)
                    val local=interpolate(field,x,y)
                    if(!local.isFinite())continue
                    val wind=layer==3
                    val speed=flow[i].getDistance()
                    if(wind && speed<1f)continue
                    if(!wind && local*(if(layer==6)10f else 1f)<=((i*37)%100))continue
                    val dir=if(wind)flow[i]/speed else Offset(-.30f,.954f)
                    val loops=if(wind)(1+speed/10).toInt().coerceAtMost(6) else 5
                    val fraction=(i*.618034f+t*loops)%1f
                    val strength=if(motion)sin(PI.toFloat()*fraction) else 1f
                    val p=origin+dir*((fraction-.5f)*w*.082f)
                    val length=w*(if(wind).025f+min(speed/1300,.028f) else .026f)
                    val color=Color.White.copy(.95f*strength*opacity)
                    drawLine(Color(0xff12345c).copy(.42f*strength*opacity),p-dir*length,p,3.3.dp.toPx(),StrokeCap.Round)
                    drawLine(color,p-dir*length,p,1.65.dp.toPx(),StrokeCap.Round)
                    if(wind){
                        val tangent=Offset(dir.y,-dir.x)*w*.009f
                        val base=p-dir*w*.012f
                        drawLine(color,p,base+tangent,1.5.dp.toPx(),StrokeCap.Round)
                        drawLine(color,p,base-tangent,1.5.dp.toPx(),StrokeCap.Round)
                    }
                }
            }
        }
        // Anchor sparse glyphs at their sampled coordinates, leaving the pin clear.
        for(i in if(compact)listOf(11,13) else listOf(6,8,16,18)){
            val r=readings[i]
            val value=r.mapLabel(layer,m)
            Column(Modifier.align(Alignment.Center).absoluteOffset(side*(i%GRID/4f-.5f),side*(i/GRID/4f-.5f)-if(!compact && i>=15)14.dp else 0.dp),
                horizontalAlignment=Alignment.CenterHorizontally){
                if(layer==1)Sky(r.code,r.night,33)
                if(layer==2 && r.clouds>=10)Sky(if(r.clouds>70)3 else 2,r.night,24+r.clouds/5)
                if(layer==6 && r.mm>0)Sky(r.code,r.night,32)
                if(layer==4 && r.chance>=25)Sky(if(r.chance>=70)65 else 61,r.night,32)
                if(labels)Heavy(value,13,Modifier.background(Color(0xd51a2535),capsule).padding(horizontal=8.dp,vertical=3.dp),Color.White)
            }
        }
    }
}
