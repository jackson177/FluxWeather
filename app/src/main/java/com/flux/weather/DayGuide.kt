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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.drawscope.*

// Approximate photographic light windows using local sunrise and sunset as anchors.
internal fun lightWindows(day:Day,latitude:Double):List<Pair<LocalDateTime,LocalDateTime>> {
    val rise=runCatching{LocalDateTime.parse(day.sunrise)}.getOrNull()?:return emptyList()
    val set=runCatching{LocalDateTime.parse(day.sunset)}.getOrNull()?:return emptyList()
    val lat=Math.toRadians(latitude)
    val decl=Math.toRadians(23.44)*sin(2*PI*(day.date.dayOfYear-81)/365.2422)
    fun angle(elevation:Double):Double{
        val c=(sin(Math.toRadians(elevation))-sin(lat)*sin(decl))/(cos(lat)*cos(decl))
        return Math.toDegrees(acos(c))
    }
    val base=angle(-.833)
    val minutes=listOf(-6.0,-4.0,6.0).map{(angle(it)-base)*4}
    if(minutes.any{!it.isFinite()})return emptyList()
    val (blue,gold,daylight)=minutes.map{it.roundToLong()}
    return listOf(rise.minusMinutes(blue) to rise.minusMinutes(gold),
        rise.minusMinutes(gold) to rise.minusMinutes(daylight),
        set.plusMinutes(daylight) to set.plusMinutes(gold),
        set.plusMinutes(gold) to set.plusMinutes(blue))
}

@Composable internal fun SunPanel(m:Model,w:Weather,moon:()->Unit){
    var now by remember(w.stamp){mutableStateOf(w.local)}
    LaunchedEffect(w.stamp,m.sample){
        if(!m.sample)while(isActive){now=ZonedDateTime.now(w.zone);delay(60000)}
    }
    val day=w.days.find{it.date==now.toLocalDate()}?:w.days.first()
    val rise=runCatching{LocalDateTime.parse(day.sunrise)}.getOrNull()
    val set=runCatching{LocalDateTime.parse(day.sunset)}.getOrNull()
    val current=now.toLocalDateTime()
    val tone=cs.onPrimaryContainer
    val windows=remember(day,m.place.lat){lightWindows(day,m.place.lat)}
    var show by rememberSaveable{mutableStateOf(false)}
    val motion=animations.current
    Column(Modifier.fillMaxWidth().background(cs.primaryContainer,RoundedCornerShape(30.dp,30.dp,13.dp,13.dp))
        .then(if(motion)Modifier.animateContentSize(tween(240)) else Modifier).padding(16.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Icon(Icons.Default.WbTwilight,null,tint=tone)
            Heavy("  Sun & moon",18,Modifier.weight(1f),tone)
            IconButton({show=!show},Modifier.size(38.dp).background(tone.copy(.12f),capsule)){
                Icon(if(show)Icons.Default.ExpandLess else Icons.Default.ExpandMore,"Photography light times",tint=tone)
            }
        }
        if(rise!=null && set!=null && set>rise){
            val minutes=Duration.between(rise,set).toMinutes().coerceAtLeast(1)
            val elapsed=Duration.between(rise,current).toMinutes()
            val fraction=(elapsed.toFloat()/minutes).coerceIn(0f,1f)
            val progress by animateFloatAsState(fraction,if(motion)tween(550) else snap(),label="Daylight")
            val isDay=current>=rise && current<set
            val nextRise=if(current<rise)rise else w.days.firstOrNull{it.date>day.date}?.let{
                runCatching{LocalDateTime.parse(it.sunrise)}.getOrNull()
            }
            fun duration(n:Long)="${n/60}h ${n%60}m"
            val remaining=when{
                isDay->duration(minutes-elapsed)+" left"
                nextRise!=null && nextRise>current->"Sunrise in "+duration(Duration.between(current,nextRise).toMinutes())
                else->"After sunset"
            }
            Text(duration(minutes)+" daylight · "+remaining,color=tone,fontSize=13.sp)
            Canvas(Modifier.fillMaxWidth().height(88.dp).padding(horizontal=15.dp,vertical=16.dp)){
                fun point(u:Float)=Offset(size.width*u,size.height*(1f-4f*u*(1f-u)))
                val gold=if(tone.luminance()>.4f)Color(0xffffd480) else Color(0xff925200)
                val line=Path().apply{moveTo(0f,size.height);quadraticBezierTo(size.width/2,-size.height,size.width,size.height)}
                drawPath(line,Brush.verticalGradient(listOf(gold.copy(.19f),gold.copy(0f))))
                drawLine(tone.copy(.25f),point(0f),point(1f),1.dp.toPx())
                repeat(49){i->drawCircle(if(i/48f<=progress)gold else tone.copy(.32f),1.65.dp.toPx(),point(i/48f))}
                if(isDay){
                    val p=point(progress)
                    drawCircle(gold.copy(.23f),16.dp.toPx(),p)
                    drawCircle(gold,9.dp.toPx(),p)
                    repeat(8){i->rotate(i*45f,p){drawLine(gold,p-Offset(0f,12.dp.toPx()),p-Offset(0f,15.dp.toPx()),2.dp.toPx(),StrokeCap.Round)}}
                }else moonDisk(phase(now),tone,tone.copy(.22f),point(.5f),14.dp.toPx())
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Column{Heavy("Sunrise",13,color=tone);Heavy(clock(day.sunrise),19,color=tone)}
            Column(horizontalAlignment=Alignment.End){Heavy("Sunset",13,color=tone);Heavy(clock(day.sunset),19,color=tone)}
        }
        Row(Modifier.padding(top=10.dp).fillMaxWidth().clip(capsule).background(tone.copy(.1f)).springTap(moon).padding(horizontal=12.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
            Canvas(Modifier.size(23.dp)){moonDisk(phase(now),tone,tone.copy(.15f),center,size.minDimension*.47f)}
            Heavy(phaseName(phase(now)),14,Modifier.weight(1f).padding(start=8.dp),tone,2)
            Heavy("${illumination(phase(now)).roundToInt()}%",14,color=tone)
            Icon(Icons.Default.ChevronRight,null,tint=tone)
        }
        if(show){
            Spacer(Modifier.height(12.dp))
            Heavy("Photography light · estimated",15,color=tone)
            if(windows.isEmpty())Text("Light windows unavailable",color=tone)
            windows.forEachIndexed{i,(from,to)->
                Row(Modifier.fillMaxWidth().padding(top=6.dp),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(10.dp).background(if(i==1||i==2)Color(0xffffbc59) else Color(0xff709ee8),CircleShape))
                    Heavy(if(i==1||i==2)"  Golden" else "  Blue",13,Modifier.weight(1f),tone)
                    Text(from.format(minuteTime)+" – "+to.format(minuteTime),fontSize=13.sp,color=tone)
                }
            }
        }
    }
}

internal fun bestWindow(hours:List<Hour>,activity:Int):List<Hour>{
    val target=listOf(19.0,13.0,17.0,18.0)[activity]
    return hours.windowed(2).filter{(a,b)->
        a.time.plusHours(1)==b.time && listOf(a,b).all{it.daylight && it.rain in 0..45 && it.code in 0..3 &&
            it.wind<(if(activity==2)24 else 38) && (it.detail.gust?:0.0)<55 && (it.detail.aqi?:0.0)<=100}
    }.minByOrNull{pair->pair.sumOf{h->
        val light=if(activity==3)abs((h.detail.uv?:2.0)-1)*8 else (h.detail.uv?:0.0)*1.5
        abs((h.detail.feels?:h.temp)-target)+h.rain*.35+h.wind*(if(activity==2)1.0 else .3)+light
    }}.orEmpty()
}

@Composable private fun Planner(m:Model,w:Weather){
    val next=w.upcoming().drop(1).take(24)
    val activities=listOf("Walk","Run","Cycle","Photos")
    val icons=listOf(Icons.Default.DirectionsWalk,Icons.Default.DirectionsRun,Icons.Default.DirectionsBike,Icons.Default.PhotoCamera)
    var choice by rememberSaveable{mutableIntStateOf(0)}
    val best=remember(w,choice){bestWindow(next,choice)}
    Section("Outdoor planner")
    Seg(activities,choice){choice=it}
    Row(Modifier.padding(top=7.dp).fillMaxWidth().background(cs.tertiaryContainer,tile).padding(16.dp),verticalAlignment=Alignment.CenterVertically){
        val fg=cs.onTertiaryContainer
        Icon(icons[choice],null,Modifier.size(48.dp).background(fg.copy(.12f),capsule).padding(10.dp),fg)
        Column(Modifier.padding(start=12.dp).weight(1f)){
            if(best.isEmpty())Heavy("No suitable two-hour window in the next day",16,color=fg,lines=3)
            else{
                val start=best.first().time
                Heavy(if(start.toLocalDate()==w.local.toLocalDate())"Today" else "Tomorrow",13,color=fg)
                Heavy(start.format(shortTime)+" – "+start.plusHours(2).format(shortTime),22,color=fg)
                Text(m.temp(best.map{it.temp}.average())+"  ·  "+chance(best.maxOf{it.rain})+" rain  ·  "+m.wind(best.maxOf{it.wind}),fontSize=13.sp,color=fg)
            }
        }
    }
    Sub(if(choice==3)"Favors softer daylight and lower rain chances. See Sun & moon for twilight." else
        "Ranks forecast daylight hours by comfort, wind and rain chance.",Modifier.padding(top=6.dp))
    val soon=w.upcoming().take(4)
    val feels=soon.mapNotNull{it.detail.feels}.plus(w.feels).min()
    val wet=soon.any{it.rain>=40 || it.code in 51..99}
    val windy=soon.any{it.wind>=25}
    val bright=soon.any{(it.detail.uv?:0.0)>=3}
    val garment=when{feels<4->"Warm coat";feels<13->"Jacket and layers";feels<20->"Light layer";else->"Light clothing"}
    val extras=buildList{
        if(wet)add("rain shell")
        if(windy)add("windbreaker")
        if(bright)add("sun hat")
        if(feels<4)add("gloves")
    }
    Section("What to wear")
    Row(Modifier.fillMaxWidth().background(cs.surfaceContainer,tile).padding(16.dp),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.size(66.dp).background(cs.primaryContainer,RoundedCornerShape(23.dp)),contentAlignment=Alignment.Center){
            Icon(Icons.Default.Checkroom,null,Modifier.size(38.dp),cs.onPrimaryContainer)
            if(wet||windy||bright)Icon(if(wet)Icons.Default.Umbrella else if(windy)Icons.Default.Air else Icons.Default.WbSunny,
                null,Modifier.align(Alignment.BottomEnd).background(cs.primary,capsule).padding(4.dp).size(18.dp),cs.onPrimary)
        }
        Column(Modifier.weight(1f).padding(start=14.dp)){
            Heavy(garment,18,lines=2)
            Sub("Feels as low as "+m.temp(feels)+" · next 4h")
            if(extras.isNotEmpty())Sub(extras.joinToString(" · ").replaceFirstChar{it.uppercase()})
        }
    }
}

@Composable internal fun DayGuide(m:Model,w:Weather){
    val steps=w.rainSteps
    Section("Next two hours")
    Column(Modifier.fillMaxWidth().background(cs.surfaceContainer,tile).padding(16.dp)){
        if(steps.isNotEmpty() && steps.any{it.mm!=null}){
            val maximum=steps.maxOf{it.mm?:0.0}
            val total=steps.sumOf{it.mm?:0.0}
            Heavy(if(maximum==0.0 && steps.size==8 && steps.none{it.mm==null})"No precipitation expected"
                else amount(total,m.miles)+" forecast"+(if(steps.any{it.mm==null}||steps.size<8)" · partial" else ""),18,lines=2)
            val accent=cs.primary
            Canvas(Modifier.fillMaxWidth().height(65.dp).padding(vertical=9.dp)){
                val step=size.width/steps.size
                steps.forEachIndexed{i,entry->
                    val left=i*step+2.dp.toPx()
                    val width=step-4.dp.toPx()
                    val round=CornerRadius(10.dp.toPx())
                    drawRoundRect(accent.copy(.10f),Offset(left,0f),Size(width,size.height),round)
                    entry.mm?.let{
                        val height=max(4.dp.toPx(),size.height*(it/max(maximum,.5)).toFloat())
                        drawRoundRect(accent,Offset(left,size.height-height),Size(width,height),round)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Sub(steps.first().end.format(minuteTime));Sub(steps.last().end.format(minuteTime))
            }
            Sub("15-minute model estimates · may be interpolated")
        }else{
            Heavy("Hourly rain chance")
            w.upcoming().drop(1).take(2).forEach{Sub(it.time.format(shortTime)+"  ·  "+chance(it.rain))}
        }
    }
    Section("Weather timeline")
    val changes=remember(w){
        w.upcoming().take(24).zipWithNext().mapNotNull{(a,b)->
            val line=when{
                b.code!=a.code && b.code>=0->label(b.code)
                a.rain in 0..49 && b.rain>=50->"Rain chance rises to "+chance(b.rain)
                a.rain>=50 && b.rain in 0..49->"Rain chance falls to "+chance(b.rain)
                a.wind<25 && b.wind>=25->"Wind picks up"
                abs(b.temp-a.temp)>=3->if(b.temp<a.temp)"Cooling quickly" else "Warming quickly"
                a.daylight!=b.daylight->if(b.daylight)"Daybreak" else "Nightfall"
                else->null
            }
            line?.let{b to it}
        }.take(5)
    }
    if(changes.isEmpty())Sub("No major changes in the available forecast")
    changes.forEachIndexed{i,(h,description)->
        val shape=RoundedCornerShape(if(i==0)24.dp else 6.dp,if(i==0)24.dp else 6.dp,
            if(i==changes.lastIndex)24.dp else 6.dp,if(i==changes.lastIndex)24.dp else 6.dp)
        Row(Modifier.fillMaxWidth().padding(bottom=3.dp).background(cs.surfaceContainer,shape).padding(12.dp),verticalAlignment=Alignment.CenterVertically){
            Sky(h.code,!h.daylight,32)
            Column(Modifier.weight(1f).padding(horizontal=10.dp)){
                Sub(h.time.format(DateTimeFormatter.ofPattern("EEE · h a",Locale.US)))
                Heavy(description,15,lines=2)
            }
            Heavy(m.temp(h.temp),19)
        }
    }
    Planner(m,w)
}
