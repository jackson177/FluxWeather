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
import androidx.compose.ui.res.imageResource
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
import androidx.compose.ui.semantics.*

fun conditionIcon(code:Int,night:Boolean)=when(code){
    0,1 -> if(!night) R.drawable.wx_clear_day else if(code==0) R.drawable.wx_clear_night else R.drawable.wx_mostly_clear_night
    2 -> if(night)R.drawable.wx_partly_cloudy_night else R.drawable.wx_partly_cloudy_day
    45,48->R.drawable.wx_haze_fog
    in 51..55->R.drawable.wx_drizzle
    56,57,66,67->R.drawable.wx_wintry_mix
    65,82->R.drawable.wx_heavy_rain
    in 61..64,80,81->R.drawable.wx_rain_showers
    in 71..77,85,86->R.drawable.wx_heavy_snow
    in 95..99->R.drawable.wx_thunderstorms
    else->R.drawable.wx_cloudy
}
@Composable fun Sky(code:Int,night:Boolean=false,sz:Int=38){
    if(code<0){Heavy("—");return}
    val fallback=conditionIcon(code,night)
    val resources=LocalContext.current.resources
    val name=when(code){
        71,77 -> "flurries"
        73 -> "snow_showers"
        85 -> if(night)"scattered_snow_showers_night" else "scattered_snow_showers_day"
        80 -> if(night)"scattered_rain_showers_night" else "scattered_rain_showers_day"
        else -> resources.getResourceEntryName(fallback).removePrefix("wx_")
    }
    val palette=if(cs.surface.luminance()<.5f)"dark" else "light"
    val context=LocalContext.current
    val request=remember(context,name,palette){
        coil.request.ImageRequest.Builder(context)
            .data("https://gitlab.com/bignutty/google-weather-icons/-/raw/dee79dac2ec100229000c752457c041325ff7ed8/icons/weather/v2/$palette/$name.svg")
            .decoderFactory(coil.decode.SvgDecoder.Factory())
            .size(256).build()
    }
    val local=painterResource(fallback)
    coil.compose.AsyncImage(request,label(code),Modifier.size(sz.dp),placeholder=local,error=local)
}
private fun scene(code:Int,night:Boolean):Pair<Int,Float> = when(code){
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

@Composable private fun CityCard(m:Model,p:Place?,distance:Float,width:Dp,action:()->Unit){
    val w=p?.let{m.preview(it)}
    val selected=p?.key==m.place.key
    val night=w?.night==true
    val text=cs.onPrimaryContainer
    val (art,focus)=scene(w?.code?:2,night)
    val alpha=(1f-abs(distance)*1.6f).coerceIn(0f,1f)
    val bg=listOf(cs.primaryContainer,cs.secondaryContainer)
    val act=if(p==null)"Add city" else if(selected)"Selected city" else "Use city"
    val icon=if(p==null)Icons.Default.Add else if(selected)Icons.Default.Check else Icons.Default.ArrowForward
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(32.dp)).background(Brush.verticalGradient(bg))
        .semantics(mergeDescendants=true){contentDescription=if(p==null)act else "$act ${p.name}"}.springTap(action)){
        val full=width
        val h=minOf(132.dp,with(LocalDensity.current){320.toDp()}.coerceAtLeast(108.dp))
        val bitmap=ImageBitmap.imageResource(art)
        val panorama=h*(bitmap.width.toFloat()/bitmap.height)
        val shift=(maxWidth*(.71f-.21f*abs(distance).coerceAtMost(1f))-panorama*focus).coerceIn(minOf(0.dp,maxWidth-panorama),0.dp)
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(h).wrapContentSize(Alignment.TopStart,unbounded=true)){
            Image(bitmap,null,Modifier.absoluteOffset(x=shift).size(panorama,h),contentScale=ContentScale.Fit,filterQuality=FilterQuality.High)
        }
        if(p==null){
            Box(Modifier.matchParentSize().background(ink.copy(.42f)),contentAlignment=Alignment.Center){
                Icon(icon, null,Modifier.size(40.dp).background(Color.White,capsule).padding(7.dp),ink)
            }
        }else{
            Box(Modifier.matchParentSize().graphicsLayer{this.alpha=alpha}.wrapContentSize(Alignment.TopStart,unbounded=true)){
                Box(Modifier.size(full,222.dp)){
                    Row(Modifier.padding(14.dp).background(cs.primaryContainer.copy(.94f),capsule).padding(horizontal=11.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(icon,null,Modifier.size(17.dp),text)
                        Heavy(" "+p.name,16,Modifier.widthIn(max=full-128.dp),text)
                    }
                    if(w!=null){
                        Box(Modifier.align(Alignment.TopEnd).padding(11.dp)){Sky(w.code,night,62)}
                        Column(Modifier.padding(start=17.dp,top=54.dp)){
                            Heavy(m.temp(w.temp),50,Modifier.background(cs.primaryContainer.copy(.90f),tile).padding(horizontal=6.dp),text)
                            Heavy(label(w.code),15,Modifier.background(cs.primaryContainer.copy(.96f),capsule).padding(horizontal=10.dp,vertical=5.dp),text)
                        }
                        val day=w.days.first()
                        Heavy("↑ ${m.temp(day.high)}   ↓ ${m.temp(day.low)}",14,Modifier.align(Alignment.BottomStart).padding(14.dp).background(cs.primary,capsule).padding(horizontal=12.dp,vertical=7.dp),cs.onPrimary)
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
    val scope=rememberCoroutineScope()
    key(cities){
        var position by remember{mutableFloatStateOf(cities.indexOf(m.place).coerceAtLeast(0).toFloat())}
        var job by remember{mutableStateOf<Job?>(null)}
        val current=position.roundToInt()
        fun city(i:Int)=cities[i.coerceIn(cities.indices)]
        val center=city(current)
        LaunchedEffect(m.place.key){
            if(job?.isActive!=true && m.place.key!=city(position.roundToInt()).key){
                job?.cancel()
                position=cities.indexOf(m.place).coerceAtLeast(0).toFloat()
            }
        }
        fun glide(target:Int){
            job?.cancel()
            job=scope.launch{
                if(motion)animate(position,target.toFloat(),animationSpec=spring(.91f,360f)){v,_->position=v.coerceIn(0f,n-1f)}
                position=target.toFloat()
                tick()
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(222.dp).clipToBounds()){
            val gap=9.dp
            val peek=58.dp
            val available=maxWidth
            val active=available-gap-peek+if(n==16)(gap+peek)*(position-14f).coerceIn(0f,1f) else 0.dp
            val stride=with(LocalDensity.current){(active+gap).toPx()}
            val rtl=if(LocalLayoutDirection.current==LayoutDirection.Rtl)-1 else 1
            val drag=rememberDraggableState{dx->position=(position-rtl*dx/stride).coerceIn(0f,n-1f)}
            Box(Modifier.fillMaxSize().draggable(drag,Orientation.Horizontal,enabled=n>1,
                onDragStarted={job?.cancel()},onDragStopped={v->
                    val bias=(v*rtl/stride*.18f).coerceIn(-.49f,.49f)
                    glide((position-bias).roundToInt().coerceIn(cities.indices))
                })){
                val first=floor(position).toInt()
                for(i in first..first+2){
                    val d=i-position
                    if(i>n || (i==n && n>=16))continue
                    val p=cities.getOrNull(i)
                    val cw=when{d<=0->active*(1+d);d<=1->active*(1-d)+peek*d;else->peek}
                    val x=when{d<=0->0.dp;d<=1->(active+gap)*d;else->active+gap+(peek+gap)*(d-1)}
                    if(cw>1.dp&&x<available)key(i,p?.key){
                        if(p!=null)LaunchedEffect(p.key,m.place.key){delay(180);m.loadPreview(p)}
                        Box(Modifier.offset(x=x).width(cw).fillMaxHeight()){
                            CityCard(m,p,d,active){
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
            Row(Modifier.fillMaxWidth().padding(top=9.dp),horizontalArrangement=Arrangement.Center){
                cities.forEachIndexed{i,p->
                    val dot by animateDpAsState(if(center==p)21.dp else 6.dp,if(motion)spring(.7f,420f) else snap(),label="Page")
                    Box(Modifier.padding(horizontal=3.dp).size(dot,6.dp).background(if(center==p)cs.primary else muted.copy(.4f),capsule))
                }
            }
        }
    }
}
@Composable fun AtAGlance(m:Model,w:Weather){
    val note=outlook(w.upcoming().drop(1),m.fahrenheit,m.miles)
    val d=w.days.first()
    val motion=animations.current
    val entered=remember{MutableTransitionState(false).apply{targetState=true}}
    AnimatedVisibility(entered,enter=if(motion)fadeIn()+expandVertically() else EnterTransition.None){
        Column(Modifier.fillMaxWidth().padding(top=11.dp).clip(tile).background(cs.secondaryContainer).springTap{
            m.sheet="${m.place.name} · ${label(w.code)}\nSunrise ${clock(d.sunrise)}   Sunset ${clock(d.sunset)}\n$note\nWind ${m.wind(w.wind)} ${direction(w.bearing)}\nHumidity ${w.humidity}%"
        }.padding(15.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Heavy(m.place.name+" · "+m.temp(w.temp),18,Modifier.weight(1f),cs.onSecondaryContainer)
                Heavy("Feels ${m.temp(w.feels)}",14,color=cs.onSecondaryContainer)
            }
            Heavy(note,15,Modifier.padding(top=6.dp),cs.onSecondaryContainer,4)
        }
    }
}
