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

@Composable fun Sky(code:Int,night:Boolean=false,sz:Int=38) {
    Canvas(Modifier.size(sz.dp).semantics{contentDescription=label(code)}){
        val u=size.width/100
        if(code<0)return@Canvas
        if(code<=2){
            val p=if(code==0)center else Offset(62*u,36*u)
            val r=if(code==0)39*u else 29*u
            if(night){
                drawCircle(Color(0xffffedbe),r,p)
                drawCircle(Color(0xff73719d),r*.89f,p+Offset(r*.36f,-r*.36f))
            }else{
                drawPath(Path().apply{
                    for(i in 0..360){
                        val a=i*PI/180
                        val b=r*(1+.09*sin(12*a))
                        val x=p.x+(b*cos(a)).toFloat()
                        val y=p.y+(b*sin(a)).toFloat()
                        if(i==0)moveTo(x,y) else lineTo(x,y)
                    }
                    close()
                },Brush.verticalGradient(listOf(Color(0xffffec80),Color(0xffffa137))))
            }
        }
        if(code>0){
            val c=if(code<=2)Color(0xfffafaff) else Color(0xffc1c9ee)
            val y=if(code>=45)49f else 64f
            drawCircle(c,19*u,Offset(25*u,y*u))
            drawCircle(c,25*u,Offset(47*u,(y-9)*u))
            drawCircle(c,17*u,Offset(73*u,(y+2)*u))
            drawRect(c,Offset(25*u,y*u),Size(48*u,19*u))
            if(code>=51)for(i in 0..2){
                val p=Offset((29+22*i)*u,78*u)
                if(code in 71..77||code in 85..86)drawCircle(Color.White,6*u,p)
                else drawLine(if(code>=95)Color.Yellow else Color(0xff67baff),p,p+Offset(-6*u,13*u),7*u,StrokeCap.Round)
            } else if(code>=45)for(i in 0..1)drawLine(c,Offset(20*u,(78+12*i)*u),Offset(80*u,(78+12*i)*u),6*u,StrokeCap.Round)
        }
    }
}
@Composable fun Hero(m:Model,w:Weather){
    val day=w.days.first()
    val fg=if(w.night)Color.White else ink
    val sky=if(w.night) listOf(Color(0xff29294c),Color(0xff575995),Color(0xffae7696))
        else listOf(Color(0xffbcbefa),Color(0xffe3dafa),Color(0xffffc499))
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(34.dp)).background(Brush.verticalGradient(sky))
        .pointerInput(m.cities,m.place){
            var drag=0f
            detectHorizontalDragGestures(onDragStart={drag=0f},onDragEnd={
                if(abs(drag)>55.dp.toPx()&&m.cities.size>1)m.choose(m.cities[(m.cities.indexOf(m.place)-drag.sign.toInt()+m.cities.size)%m.cities.size])
            }){_,dx->drag+=dx}
        }){
        Canvas(Modifier.matchParentSize()){
            val x=size.width
            val y=size.height
            for((i,c) in listOf(0xff9a8ec6,0xff706ba6,0xff434476).withIndex()){
                drawPath(Path().apply{
                    moveTo(0f,y)
                    for(t in 0..100){
                        val f=t/100f
                        lineTo(x*f,y*(1.04f+i*.068f-.27f*f+.06f*sin(f*8f+i*2)))
                    }
                    lineTo(x,y);close()
                },Color(c))
            }
            for(i in 0..2)drawOval(ink,Offset(x*(.78f+i*.047f),y*(.72f+.045f*abs(i-1))),Size(x*.037f,y*.23f))
        }
        Column(Modifier.padding(21.dp).padding(bottom=29.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth().springTap{m.sheet="places"}){
                Icon(Icons.Default.LocationOn,null,tint=fg)
                Heavy(" "+m.place.name,22,Modifier.weight(1f,false),fg)
                Icon(Icons.Default.KeyboardArrowDown,null,tint=fg)
                Spacer(Modifier.weight(.01f))
                Heavy(w.local.format(DateTimeFormatter.ofPattern("MMM d")),13,color=fg)
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Heavy(m.temp(w.temp),76,Modifier.weight(1f),fg)
                Sky(w.code,w.night,108)
            }
            Heavy(label(w.code),21,color=fg)
            Heavy("Feels like ${m.temp(w.feels)}   ↑ ${m.temp(day.high)}  ↓ ${m.temp(day.low)}",15,color=fg)
        }
    }
    if(m.cities.size>1)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){
        m.cities.forEach{p->Box(Modifier.clickable{m.choose(p)}.padding(5.dp).size(if(m.place==p)20.dp else 7.dp,7.dp).background(if(m.place==p)cs.primary else muted.copy(.4f),capsule))}
    }
}
fun chance(n:Int)=if(n<0)"—" else "$n%"
@Composable fun Today(m:Model,w:Weather){
    Hero(m,w)
    var mode by rememberSaveable{mutableIntStateOf(0)}
    Section("Next 24 hours"){TextButton({m.tab=1}){Text("10 days  ›")}}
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
    Section("Conditions"){IconButton({m.tab=3}){Icon(Icons.Default.Tune,"Customize conditions")}}
    val d=w.days.first()
    val air=w.air
    val phase=((w.local.toLocalDate().toEpochDay()-10962)/29.53059).let{it-floor(it)}
    val moon=listOf("New moon","Waxing crescent","First quarter","Waxing gibbous","Full moon","Waning gibbous","Last quarter","Waning crescent")[(phase*8).roundToInt()%8]
    val values=listOf(
        Triple(Icons.Default.Air,"Wind","${direction(w.bearing)}  ${m.wind(w.wind)}"),
        Triple(Icons.Default.WaterDrop,"Humidity","${w.humidity}%"),
        Triple(Icons.Default.WbSunny,"UV peak",if(d.uv.isFinite())d.uv.toString() else "—"),
        Triple(Icons.Default.WbTwilight,"Sunset",clock(d.sunset)),
        Triple(Icons.Default.Eco,"US AQI",air?.aqi?.toString()?:"—"),
        Triple(Icons.Default.Grain,"Dust",air?.dust?.let{"$it µg/m³"}?:"—"),
        Triple(Icons.Default.Visibility,"Visibility",if(w.visibility.isFinite())if(m.miles)"${(w.visibility*.621371).roundToInt()} mi" else "${w.visibility.roundToInt()} km" else "—"),
        Triple(Icons.Default.Speed,"Pressure","${w.pressure} hPa"),
        Triple(Icons.Default.DarkMode,"Moon phase",moon),
        Triple(Icons.Default.BlurOn,"PM2.5",air?.pm?.let{"$it µg/m³"}?:"—"))
    values.take(if(m.extra)10 else 4).chunked(2).forEachIndexed{i,pair->
        Row(Modifier.padding(bottom=6.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            pair.forEachIndexed{j,(icon,k,v)->
                Column(Modifier.weight(1f).background(cs.surfaceContainer,tile).padding(15.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.size(36.dp).background(listOf(brand,Color(0xffa6ddfb),Color(0xffffd699),Color(0xffffbab6),Color(0xfface5c2))[(2*i+j)%5],
                            if((i+j)%2==0)RoundedCornerShape(20.dp,8.dp,20.dp,8.dp) else CircleShape),contentAlignment=Alignment.Center){
                            Icon(icon,null,tint=ink,modifier=Modifier.size(21.dp))
                        }
                        Heavy(k,14,Modifier.padding(start=7.dp),muted,2)
                    }
                    Heavy(v,20,Modifier.padding(top=9.dp),lines=2)
                }
            }
        }
    }
    Sub("Open-Meteo · CAMS ENSEMBLE   /   — unavailable")
}
@Composable fun Forecast(m:Model,w:Weather){
    var mode by rememberSaveable{mutableIntStateOf(0)}
    var expanded by rememberSaveable{mutableIntStateOf(-1)}
    Section(m.place.name){Sub("10 days")}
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
                        Box(Modifier.size(13.dp, (4+fraction*85).dp).background(if(mode==1)cs.primary else Color(0xff73acdf),capsule))
                        Sub(d.date.dayOfMonth.toString())
                    }
                }
            }
        }
        Spacer(Modifier.height(9.dp))
    }
    w.days.forEachIndexed{i,d->
        Column(Modifier.fillMaxWidth().padding(bottom=4.dp).clip(RoundedCornerShape(if(i==0)24.dp else 6.dp,if(i==0)24.dp else 6.dp,
            if(i==w.days.lastIndex)24.dp else 6.dp,if(i==w.days.lastIndex)24.dp else 6.dp)).background(cs.surfaceContainer)
            .springTap{expanded=if(expanded==i)-1 else i}.padding(12.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.width(64.dp)){Heavy(if(i==0&&d.date==LocalDate.now(w.zone))"Today" else d.date.format(DateTimeFormatter.ofPattern("EEE")),15);Sub(d.date.format(DateTimeFormatter.ofPattern("MMM d")))}
                Sky(d.code,false,34)
                Spacer(Modifier.width(7.dp))
                if(mode==0)Heavy(chance(d.rain),13,Modifier.width(42.dp),cs.primary)
                if(mode!=2)Heavy(m.temp(d.low),15)
                Canvas(Modifier.weight(1f).padding(horizontal=10.dp).height(8.dp)){
                    val a=if(mode==2)0f else ((d.low-lo)/range).toFloat()
                    val b=if(mode==2)d.rain.coerceAtLeast(0)/100f else ((d.high-lo)/range).toFloat()
                    drawRoundRect(Color.Gray.copy(.32f),cornerRadius=CornerRadius(20f))
                    if(b>a)drawRoundRect(Brush.horizontalGradient(if(mode==2)listOf(brand,Color(0xff60adf7)) else listOf(brand,Color(0xffffb377)),startX=size.width*a,endX=size.width*b),Offset(size.width*a,0f),Size(size.width*(b-a),size.height),CornerRadius(20f))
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

