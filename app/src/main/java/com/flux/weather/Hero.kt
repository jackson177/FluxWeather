package com.flux.weather

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*
import kotlinx.coroutines.*

import androidx.compose.foundation.gestures.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.*

internal fun hylaIcon(code:Int,night:Boolean):String {
    val sky=if(night)"night" else "day"
    return when(code){
        0 -> "clear_$sky"
        1 -> if(night)"mostly_clear_night" else "clear_day"
        2 -> "partly_cloudy_$sky"
        45,48 -> "haze_fog"
        in 51..55 -> "drizzle"
        56,57,66,67 -> "mixed_rain_hail_sleet"
        65,82 -> "heavy_rain"
        61,63,81 -> "rain_showers"
        80 -> "scattered_rain_showers_$sky"
        71,77 -> "flurries"
        73 -> "snow_showers"
        75,86 -> "heavy_snow"
        85 -> "scattered_snow_showers_$sky"
        in 95..99 -> "thunderstorms"
        else -> "cloudy"
    }
}

@Composable fun Sky(code:Int,night:Boolean=false,sz:Int=38){
    if(code<0){Heavy("—");return}
    val palette=if(cs.surface.luminance()<.5f)"dark" else "light"
    val name=hylaIcon(code,night)
    val context=LocalContext.current
    val request=remember(context,name,palette){
        coil.request.ImageRequest.Builder(context)
            .data("file:///android_asset/hyla/$palette/$name.svg")
            .decoderFactory(coil.decode.SvgDecoder.Factory())
            .size(256).build()
    }
    coil.compose.AsyncImage(request,label(code),Modifier.size(sz.dp))
}
internal fun scene(code:Int,night:Boolean):Pair<Int,Float> = when(code){
    0 -> if(night)R.drawable.frog24 to .48f else R.drawable.frog1 to .30f
    1 -> if(night)R.drawable.frog48 to .47f else R.drawable.frog35 to .47f
    2 -> if(night)R.drawable.frog75 to .20f else R.drawable.frog55 to .43f
    45,48 -> if(night)R.drawable.frog279 to .48f else R.drawable.frog266 to .39f
    in 51..61 -> if(night)R.drawable.frog148 to .36f else R.drawable.frog136 to .49f
    in 71..77,85,86 -> if(night)R.drawable.frog239 to .49f else R.drawable.frog234 to .49f
    in 62..67,in 80..82 -> if(night)R.drawable.frog164 to .49f else R.drawable.frog154 to .30f
    in 95..99 -> if(night)R.drawable.frog185 to .37f else R.drawable.frog178 to .37f
    else -> if(night)R.drawable.frog285 to .49f else R.drawable.frog113 to .27f
}

// Keep lossless panorama decoding off the swipe and layout paths.
private val panoramas = android.util.LruCache<Int, ImageBitmap>(5)
@Composable private fun panoramaImage(art:Int):ImageBitmap? {
    val res = LocalContext.current.resources
    return key(art) {
        produceState<ImageBitmap?>(panoramas.get(art),art) {
            if(value==null) value=withContext(Dispatchers.Default) {
                android.graphics.BitmapFactory.decodeResource(res,art)?.asImageBitmap()?.also {
                    panoramas.put(art,it)
                }
            }
        }.value
    }
}

@Composable private fun CityCard(m:Model,p:Place?,distance:()->Float,width:Dp,visibleWidth:()->Dp,action:()->Unit){
    val w=p?.let{m.preview(it)}
    val selected=p?.key==m.place.key
    val night=w?.night==true
    val text=cs.onPrimaryContainer
    val (art,focus)=scene(w?.code?:2,night)
    val bg=listOf(cs.primaryContainer,cs.secondaryContainer)
    val act=if(p==null)"Add city" else if(selected)"Selected city" else "Use city"
    val icon=if(p==null)Icons.Default.Add else if(selected)Icons.Default.Check else Icons.Default.ArrowForward
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(32.dp)).background(Brush.verticalGradient(bg))
        .semantics(mergeDescendants=true){contentDescription=if(p==null)act else "$act ${p.name}"}.clickable(onClick=action)){
        val full=width
        val h=with(LocalDensity.current){480.toDp().coerceIn(146.dp,166.dp)}
        val bitmap=panoramaImage(art)
        if(bitmap!=null){
            val panorama=h*(bitmap.width.toFloat()/bitmap.height)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(h).wrapContentSize(Alignment.TopStart,unbounded=true)){
                Image(bitmap,null,Modifier.size(panorama,h).graphicsLayer{
                    val cardWidth=visibleWidth()
                    val focusX=cardWidth*(.735f-.235f*abs(distance()).coerceAtMost(1f))
                    translationX=(focusX-panorama*focus).coerceIn(minOf(0.dp,cardWidth-panorama),0.dp).toPx()
                },contentScale=ContentScale.Fit,filterQuality=FilterQuality.High)
            }
            val sky=cs.primaryContainer
            // Extend the transparent horizon into the sky and preserve contrast at the temperature.
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to sky, .26f to sky, .48f to sky.copy(alpha=0f))))
            Box(Modifier.matchParentSize().graphicsLayer{
                alpha=(1f-abs(distance())*1.6f).coerceIn(0f,1f)
            }.background(Brush.radialGradient(listOf(sky,sky.copy(.82f),sky.copy(0f)),
                center=with(LocalDensity.current){Offset(39.dp.toPx(),90.dp.toPx())},
                radius=with(LocalDensity.current){121.dp.toPx()})))
        }
        if(p==null){
            Box(Modifier.matchParentSize().background(ink.copy(.42f)),contentAlignment=Alignment.Center){
                Icon(icon, null,Modifier.size(40.dp).background(Color.White,capsule).padding(7.dp),ink)
            }
        }else{
            Box(Modifier.matchParentSize().graphicsLayer{alpha=(1f-abs(distance())*1.6f).coerceIn(0f,1f)}.wrapContentSize(Alignment.TopStart,unbounded=true)){
                Box(Modifier.size(full,222.dp)){
                    Row(Modifier.padding(14.dp).background(cs.primaryContainer.copy(.94f),capsule).padding(horizontal=11.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(icon,null,Modifier.size(17.dp),text)
                        Heavy(" "+p.name,16,Modifier.widthIn(max=full-128.dp),text)
                    }
                    if(w!=null){
                        Box(Modifier.align(Alignment.TopEnd).padding(11.dp)){Sky(w.code,night,62)}
                        Column(Modifier.padding(start=17.dp,top=54.dp)){
                            Heavy(m.temp(w.temp),54,color=text)
                            Heavy(label(w.code),15,Modifier.background(cs.primaryContainer.copy(.96f),capsule).padding(horizontal=10.dp,vertical=5.dp),text)
                        }
                        val day=w.days.first()
                        Heavy("↑ ${m.temp(day.high)}   ↓ ${m.temp(day.low)}",14,Modifier.align(Alignment.BottomStart).padding(14.dp).background(cs.onPrimaryContainer,capsule).padding(horizontal=12.dp,vertical=7.dp),cs.primaryContainer)
                    }else Heavy(if(selected)"Weather unavailable" else "Tap for forecast",16,Modifier.padding(start=17.dp,top=65.dp),text)
                }
            }
        }
    }
}

@Composable fun Hero(m:Model){
    val cities=m.cities
    val n=cities.size
    val motion=animations.current
    val tick=haptics.current
    key(cities.map{it.key}){
        val scope=rememberCoroutineScope()
        var position by remember{mutableFloatStateOf(cities.indexOfFirst{it.key==m.place.key}.coerceAtLeast(0).toFloat())}
        var job by remember{mutableStateOf<Job?>(null)}
        val nearest by remember{derivedStateOf{position.roundToInt()}}
        fun glide(target:Int){
            job?.cancel()
            val start=position
            val delta=abs(target-start)
            if(delta<.0001f || !motion){position=target.toFloat();return}
            job=scope.launch{
                val ms=(145+175*delta.coerceAtMost(1f)).roundToInt()
                animate(start,target.toFloat(),animationSpec=tween(ms,easing=CubicBezierEasing(.20f,.69f,.24f,1f))){v,_->position=v}
            }
        }
        LaunchedEffect(m.place.key){
            val index=cities.indexOfFirst{it.key==m.place.key}
            if(index>=0 && job?.isActive!=true && nearest!=index)glide(index)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(222.dp).clipToBounds()){
            val gap=9.dp
            val available=maxWidth
            val peek=58.dp
            val active=available-gap-peek
            val stride=with(LocalDensity.current){(active+gap).toPx()}
            val rtl=if(LocalLayoutDirection.current==LayoutDirection.Rtl)-1 else 1
            val drag=rememberDraggableState{dx->position=(position-rtl*dx/stride).coerceIn(0f,n-1f)}
            Box(Modifier.fillMaxSize().draggable(drag,Orientation.Horizontal,enabled=n>1,
                onDragStarted={job?.cancel()},onDragStopped={velocity->
                    val bias=(velocity*rtl/stride*.16f).coerceIn(-.49f,.49f)
                    glide((position-bias).roundToInt().coerceIn(cities.indices))
                })){
                // Measure the rounded container at its actual width. Only the artwork
                // and clip change during a swipe, while text keeps its full layout.
                for(i in maxOf(0,nearest-1)..minOf(if(n<16)n else n-1,nearest+2)){
                    val p=cities.getOrNull(i)
                    key(p?.key){
                        if(p!=null)LaunchedEffect(p.key,m.place.key){delay(80);m.loadPreview(p)}
                        val full=if(n==16 && i==15)available else active
                        fun visibleWidth():Dp{
                            val d=i-position
                            return when{
                                d<=0f->full*(1f+d).coerceAtLeast(0f)
                                d<1f->full*(1f-d)+peek*d
                                else->peek
                            }
                        }
                        Box(Modifier.layout{measurable,constraints->
                            val d=i-position
                            val x=when{
                                d<=0f->0.dp
                                d<=1f->(active+gap)*d
                                else->active+gap+(peek+gap)*(d-1f)
                            }.roundToPx()
                            val w=visibleWidth().roundToPx()
                            val child=measurable.measure(Constraints.fixed(w.coerceAtLeast(1),constraints.maxHeight))
                            layout(constraints.maxWidth,constraints.maxHeight){
                                if(w>0 && x<constraints.maxWidth)child.placeRelative(x,0)
                            }
                        }){
                            CityCard(m,p,{i-position},full,::visibleWidth){
                                tick()
                                if(p==null)m.sheet="places" else {
                                    glide(i)
                                    if(p!=m.place)m.choose(p) else if(m.error)m.refresh(true)
                                }
                            }
                        }
                    }
                }
            }
        }
        if(n>1){
            val selected=cs.primary
            val other=muted.copy(.4f)
            // Transfer the extra 15 dp between neighbors, keeping the group centered
            // and the original 6 dp gaps intact even halfway between pages.
            Canvas(Modifier.fillMaxWidth().padding(top=9.dp).height(6.dp)){
                val dot=6.dp.toPx()
                val extra=15.dp.toPx()
                var left=(size.width-((2*n-1)*dot+extra))/2
                for(i in cities.indices){
                    val share=(1f-abs(i-position)).coerceIn(0f,1f)
                    val width=dot+extra*share
                    val x=if(layoutDirection==LayoutDirection.Rtl)size.width-left-width else left
                    drawRoundRect(lerp(other,selected,share),Offset(x,0f),Size(width,size.height),CornerRadius(dot/2))
                    left+=width+dot
                }
            }
        }
    }
}

@Composable fun AtAGlance(m:Model,w:Weather){
    val next=w.upcoming().drop(1).take(4)
    val note=outlook(next,m.fahrenheit,m.miles)
    val d=w.days.first()
    val accent=cs.primaryContainer
    val color=cs.onPrimaryContainer
    val motion=animations.current
    val temperatures=listOf(w.temp)+next.map{it.temp}
    val low=temperatures.min()
    val span=(temperatures.max()-low).coerceAtLeast(2.0)
    val peak=next.filter{it.rain>=0}.maxByOrNull{it.rain}
    val end=next.lastOrNull()
    val clockFormat=DateTimeFormatter.ofPattern("h a",Locale.US)
    val headline=if(end==null)"Hourly outlook unavailable" else
        "${label(end.code)} · ${m.temp(end.temp)} by ${end.time.format(clockFormat)}"
    val detail=when{
        peak==null->"Rain chance unavailable"
        peak.rain>=50->"${peak.rain}% rain at ${peak.time.format(clockFormat)}"
        next.any{it.rain<0}->"Partial rain forecast"
        else->"${peak.rain}% peak rain chance"
    }
    val shape=RoundedCornerShape(28.dp)
    Column(Modifier.fillMaxWidth().padding(bottom=11.dp).clip(shape).background(accent)
        .clickable{
            m.sheet="${m.place.name} · ${label(w.code)}\nSunrise ${clock(d.sunrise)}   Sunset ${clock(d.sunset)}\n$note\nWind ${m.wind(w.wind)} ${direction(w.bearing)}\nHumidity ${w.humidity}%"
        }.padding(horizontal=16.dp,vertical=12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f).padding(end=6.dp)){
                Heavy(m.place.name+" · "+m.temp(w.temp),20,color=cs.onSurface)
                Heavy("Feels like "+m.temp(w.feels),13,color=color.copy(.78f))
            }
            if(next.isNotEmpty())Column(horizontalAlignment=Alignment.End){
                Heavy("Next ${next.size}h",12,color=color)
                Canvas(Modifier.width(88.dp).height(26.dp).padding(4.dp).semantics{
                    contentDescription="Temperature trend "+temperatures.joinToString{m.temp(it)}
                }){
                    val pts=temperatures.mapIndexed{i,t->Offset(size.width*i/temperatures.lastIndex,
                        size.height*(.85f-.75f*((t-low)/span).toFloat()))}
                    val path=Path().apply{
                        moveTo(pts[0].x,pts[0].y)
                        pts.zipWithNext().forEach{(a,b)->
                            val mid=(a.x+b.x)/2
                            cubicTo(mid,a.y,mid,b.y,b.x,b.y)
                        }
                    }
                    drawPath(path,color,style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(),cap=StrokeCap.Round))
                    drawCircle(color,3.dp.toPx(),pts.first())
                    drawCircle(color,4.dp.toPx(),pts.last())
                    drawCircle(accent,2.dp.toPx(),pts.last())
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Crossfade(headline to detail,animationSpec=tween(if(motion)170 else 0),label="Forecast summary"){(summary,rain)->
            Row(verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.size(38.dp),contentAlignment=Alignment.Center){
                    if(end==null)Icon(Icons.Default.Schedule,null,tint=color)
                    else Sky(end.code,!end.daylight,38)
                }
                Column(Modifier.weight(1f).padding(start=10.dp)){
                    Heavy(summary,15,color=color,lines=2)
                    Heavy(rain,13,color=color.copy(.82f),lines=2)
                }
            }
        }
    }
}
