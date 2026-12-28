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

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*

fun chance(n:Int)=if(n<0)"—" else "$n%"
@Composable fun Today(m:Model,w:Weather){
    AtAGlance(m,w)
    var mode by rememberSaveable{mutableIntStateOf(0)}
    Section("Next 24 hours"){TextButton({m.request=1}){Text("10 days  ›")}}
    Seg(listOf("Temperature","Rain","Wind"),mode){mode=it}
    LazyRow(Modifier.padding(top=10.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
        items(w.upcoming().take(24)){h->
            Column(Modifier.clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainer).springTap{
                m.sheet="${h.time.toLocalTime()} · ${label(h.code)}\n${m.temp(h.temp)}  ·  ${chance(h.rain)} precipitation  ·  ${m.wind(h.wind)}"
            }.padding(vertical=13.dp).widthIn(min=66.dp).padding(horizontal=7.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Sub(h.time.format(DateTimeFormatter.ofPattern("h a",Locale.US)))
                Sky(h.code,!h.daylight)
                Heavy(when(mode){0->m.temp(h.temp);1->chance(h.rain);else->m.wind(h.wind)},15)
            }
        }
    }
    RadarPreview(m,w)
    Section("Conditions"){IconButton({m.request=3}){Icon(Icons.Default.Tune,"Customize conditions")}}
    val d=w.days.first()
    Daylight(w,d)
    Instruments(m,w)
    val air=w.air
    val phase=((w.local.toLocalDate().toEpochDay()-10962)/29.53059).let{it-floor(it)}
    val moon=listOf("New moon","Waxing crescent","First quarter","Waxing gibbous","Full moon","Waning gibbous","Last quarter","Waning crescent")[(phase*8).roundToInt()%8]
    val values=listOf(
        Triple(Icons.Default.WbSunny,"UV peak",if(d.uv.isFinite())d.uv.toString() else "—"),
        Triple(Icons.Default.Eco,"US AQI",air?.aqi?.toString()?:"—"),
        Triple(Icons.Default.Grain,"Dust",air?.dust?.let{"$it µg/m³"}?:"—"),
        Triple(Icons.Default.Visibility,"Visibility",if(w.visibility.isFinite())if(m.miles)"${(w.visibility*.621371).roundToInt()} mi" else "${w.visibility.roundToInt()} km" else "—"),
        Triple(Icons.Default.Speed,"Pressure","${w.pressure} hPa"),
        Triple(Icons.Default.DarkMode,"Moon phase",moon),
        Triple(Icons.Default.BlurOn,"PM2.5",air?.pm?.let{"$it µg/m³"}?:"—"))
    val visible=values.take(if(m.extra)values.size else 1)
    visible.forEachIndexed{i,(icon,title,value)->
        val a=if(i==0)28.dp else 6.dp
        val b=if(i==visible.lastIndex)28.dp else 6.dp
        Row(Modifier.fillMaxWidth().padding(bottom=3.dp).background(cs.surfaceContainer,RoundedCornerShape(a,a,b,b)).padding(12.dp),verticalAlignment=Alignment.CenterVertically){
            Icon(icon,null,Modifier.background(if(i%2==0)cs.primaryContainer else cs.secondaryContainer,capsule).padding(8.dp),
                if(i%2==0)cs.onPrimaryContainer else cs.onSecondaryContainer)
            Heavy(title,15,Modifier.padding(start=10.dp).weight(1f),muted,2)
            Heavy(value,17,Modifier.widthIn(max=170.dp),lines=2)
        }
    }
    Sub("Open-Meteo · CAMS ENSEMBLE   /   — unavailable")
}
@Composable fun Forecast(m:Model,w:Weather){
    var mode by rememberSaveable{mutableIntStateOf(0)}
    var expanded by rememberSaveable{mutableIntStateOf(-1)}
    Section(m.place.name){Sub("10 days")}
    val warm=w.days.maxBy{it.high}
    val wet=w.days.filter{it.rain>=0}.maxByOrNull{it.rain}
    Row(Modifier.fillMaxWidth().padding(bottom=12.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        listOf("Warmest" to warm,"Peak rain chance" to wet).forEachIndexed{i,(title,day)->
            val tone=if(i==0)cs.tertiaryContainer else cs.secondaryContainer
            val content=if(i==0)cs.onTertiaryContainer else cs.onSecondaryContainer
            Column(Modifier.weight(1f).clip(tile).background(tone).springTap{if(day!=null)expanded=w.days.indexOf(day)}.padding(13.dp)){
                Heavy(title,14,color=content)
                Heavy(if(day==null)"—" else (if(i==0)m.temp(day.high) else chance(day.rain))+" · "+day.date.format(DateTimeFormatter.ofPattern("EEE")),19,color=content)
            }
        }
    }
    Seg(listOf("Daily","Temperature","Rain"),mode){mode=it}
    Spacer(Modifier.height(13.dp))
    val lo=w.days.minOf{it.low}
    val range=(w.days.maxOf{it.high}-lo).coerceAtLeast(1.0)
    if(mode!=0){
        Column(Modifier.fillMaxWidth().background(cs.surfaceContainer,tile).padding(12.dp)){
            Heavy(if(mode==1)"Daily highs" else "Peak precipitation chance")
            Row(Modifier.fillMaxWidth().padding(top=12.dp),verticalAlignment=Alignment.Bottom){
                w.days.forEach{d->
                    val fraction=if(mode==1)((d.high-lo)/range).toFloat() else d.rain.coerceAtLeast(0)/100f
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                        Box(Modifier.size(13.dp, (4+fraction*85).dp).background(if(mode==1)cs.primary else cs.secondary,capsule))
                        Sub(d.date.dayOfMonth.toString())
                    }
                }
            }
        }
        Spacer(Modifier.height(9.dp))
    }
    val motion=animations.current
    w.days.forEachIndexed{i,d->
        Column(Modifier.fillMaxWidth().padding(bottom=4.dp).clip(RoundedCornerShape(if(i==0)24.dp else 6.dp,if(i==0)24.dp else 6.dp,
            if(i==w.days.lastIndex)24.dp else 6.dp,if(i==w.days.lastIndex)24.dp else 6.dp)).background(cs.surfaceContainer)
            .springTap{expanded=if(expanded==i)-1 else i}.then(if(motion)Modifier.animateContentSize(spring(.83f,480f)) else Modifier).padding(12.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.width(64.dp)){Heavy(if(i==0&&d.date==LocalDate.now(w.zone))"Today" else d.date.format(DateTimeFormatter.ofPattern("EEE")),15);Sub(d.date.format(DateTimeFormatter.ofPattern("MMM d")))}
                Sky(d.code,false,34)
                Spacer(Modifier.width(7.dp))
                if(mode==0)Heavy(chance(d.rain),13,Modifier.width(42.dp),cs.primary)
                if(mode!=2)Heavy(m.temp(d.low),15)
                val rangeColors=listOf(cs.primary,if(mode==2)cs.secondary else cs.tertiary)
                Canvas(Modifier.weight(1f).padding(horizontal=10.dp).height(8.dp)){
                    val a=if(mode==2)0f else ((d.low-lo)/range).toFloat()
                    val b=if(mode==2)d.rain.coerceAtLeast(0)/100f else ((d.high-lo)/range).toFloat()
                    drawRoundRect(Color.Gray.copy(.32f),cornerRadius=CornerRadius(20f))
                    if(b>a)drawRoundRect(Brush.horizontalGradient(rangeColors,startX=size.width*a,endX=size.width*b),Offset(size.width*a,0f),Size(size.width*(b-a),size.height),CornerRadius(20f))
                }
                Heavy(if(mode==2)chance(d.rain) else m.temp(d.high))
                Icon(if(expanded==i)Icons.Default.ExpandLess else Icons.Default.ExpandMore,null)
            }
            if(expanded==i){
                Heavy(label(d.code),18,Modifier.padding(vertical=10.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                    w.hours.filter{it.time.toLocalDate()==d.date&&it.time.hour in listOf(6,12,18,22)}.forEach{h->
                        Column(horizontalAlignment=Alignment.CenterHorizontally){Sub(h.time.toLocalTime().toString());Sky(h.code,!h.daylight);Heavy(m.temp(h.temp));Sub(chance(h.rain))}
                    }
                }
                Sub("Sunrise ${clock(d.sunrise)}  ·  Sunset ${clock(d.sunset)}")
                if(d.gust.isFinite())Sub("Peak gusts ${m.wind(d.gust)}")
            }
        }
    }
}

private fun daylightMinutes(start:String,end:String):Long?=runCatching{
    Duration.between(LocalDateTime.parse(start),LocalDateTime.parse(end)).toMinutes().takeIf{it>0}
}.getOrNull()

@Composable private fun Daylight(w:Weather,d:Day){
    val tone=cs.onTertiaryContainer
    val length=daylightMinutes(d.sunrise,d.sunset)
    val elapsed=daylightMinutes(d.sunrise,w.local.toLocalDateTime().toString())?:0L
    val fraction=if(length==null)0f else (elapsed.toFloat()/length).coerceIn(0f,1f)
    val motion=animations.current
    val sweep=remember{Animatable(if(motion)0f else fraction)}
    LaunchedEffect(fraction,motion){
        if(motion)sweep.animateTo(fraction,tween(800)) else sweep.snapTo(fraction)
    }
    Column(Modifier.fillMaxWidth().background(cs.tertiaryContainer,RoundedCornerShape(34.dp,34.dp,10.dp,10.dp)).padding(18.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Icon(Icons.Default.WbTwilight,null,tint=tone)
            Heavy("  Daylight",18,Modifier.weight(1f),tone)
            if(length!=null)Heavy("${length/60}h ${length%60}m",16,color=tone)
        }
        if(length!=null)Canvas(Modifier.fillMaxWidth().height(82.dp).padding(horizontal=14.dp,vertical=13.dp)){
            fun point(t:Float)=Offset(size.width*t,size.height*(1f-4f*t*(1f-t)))
            drawLine(tone.copy(.24f),point(0f),point(1f),2.dp.toPx())
            for(i in 0..60)drawCircle(if(i/60f<=sweep.value)tone else tone.copy(.27f),1.65.dp.toPx(),point(i/60f))
            if(elapsed in 1 until length){
                val pos=point(sweep.value)
                drawCircle(tone.copy(.16f),15.dp.toPx(),pos)
                drawCircle(tone,9.dp.toPx(),pos)
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Column{Heavy("Sunrise",13,color=tone);Heavy(clock(d.sunrise),19,color=tone)}
            Column(horizontalAlignment=Alignment.End){Heavy("Sunset",13,color=tone);Heavy(clock(d.sunset),19,color=tone)}
        }
    }
}

@Composable private fun Instruments(m:Model,w:Weather){
    Row(Modifier.fillMaxWidth().padding(vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        repeat(2){index->
            val wind=index==0
            val tone=if(wind)cs.onPrimaryContainer else cs.onSecondaryContainer
            val container=if(wind)cs.primaryContainer else cs.secondaryContainer
            val shape=if(wind)RoundedCornerShape(10.dp,10.dp,10.dp,38.dp) else RoundedCornerShape(10.dp,10.dp,38.dp,10.dp)
            Column(Modifier.weight(1f).background(container,shape).padding(vertical=14.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Heavy(if(wind)"Wind from ${direction(w.bearing)}" else "Humidity",15,color=tone)
                Box(Modifier.padding(vertical=8.dp).size(84.dp),contentAlignment=Alignment.Center){
                    Canvas(Modifier.fillMaxSize()){
                        for(i in 0 until 36){
                            val theta=Math.toRadians(i*10.0-90)
                            val unit=Offset(cos(theta).toFloat(),sin(theta).toFloat())
                            val radius=size.minDimension*.47f
                            val strong=if(wind)i%9==0 else i*100<w.humidity*36
                            drawLine(if(strong)tone else tone.copy(.23f),center+unit*(radius-if(i%9==0)10.dp.toPx() else 6.dp.toPx()),center+unit*radius,3.dp.toPx(),StrokeCap.Round)
                        }
                    }
                    if(wind)Icon(Icons.Default.Navigation,"Wind from ${w.bearing} degrees",Modifier.size(40.dp).rotate(w.bearing.toFloat()),tone)
                    else Icon(Icons.Default.WaterDrop,null,Modifier.size(35.dp),tone)
                }
                Heavy(if(wind)m.wind(w.wind) else "${w.humidity}%",22,color=tone)
            }
        }
    }
}
