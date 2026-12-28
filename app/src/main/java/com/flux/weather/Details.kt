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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput

internal data class PlotPoint(val label:String,val value:Double?)
internal fun Report.plot(week:Boolean):List<PlotPoint>{
    if(!week)return next.map{PlotPoint(it.time.format(DateTimeFormatter.ofPattern("EEE · h a",Locale.US)),type.value(it,w.zone))}
    return w.days.take(7).map{d->
        val samples=w.hours.filter{it.time.toLocalDate()==d.date}.mapNotNull{type.value(it,w.zone)}
        val v=when(type){
            Metric.UV,Metric.RAIN,Metric.WIND,Metric.DUST,Metric.AIR->samples.maxOrNull()
            Metric.MOON->illumination(phase(d.date.atTime(12,0).atZone(w.zone)))
            else->samples.takeIf{it.isNotEmpty()}?.average()
        }
        PlotPoint(d.date.format(dayLabel),v)
    }
}

@Composable internal fun DetailPanel(m:Model,r:Report,close:()->Unit){
    val kind=r.type
    val w=r.w
    val info=r.info(m)
    val hours=remember(r){r.plot(false)}
    val days=remember(r){r.plot(true)}
    var mode by rememberSaveable(kind){mutableIntStateOf(0)}
    val week=mode==1
    val series=if(week)days else hours
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal=18.dp).padding(bottom=30.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Icon(kind.symbol,null,Modifier.size(40.dp).background(cs.primaryContainer,capsule).padding(9.dp),cs.onPrimaryContainer)
            Column(Modifier.weight(1f).padding(horizontal=10.dp)){
                Heavy(kind.title,22)
                Sub(m.place.name+" · "+w.local.format(minuteTime))
            }
            IconButton(close){Icon(Icons.Default.Close,"Close details")}
        }
        Column(Modifier.padding(vertical=12.dp).fillMaxWidth().background(cs.primaryContainer, RoundedCornerShape(30.dp)).padding(18.dp)){
            Heavy(kind.format(r.value,m),38,color=cs.onPrimaryContainer)
            Heavy(info.first+"  ·  "+info.second,15,color=cs.onPrimaryContainer,lines=3)
            Meter(r,cs.onPrimaryContainer,Modifier.fillMaxWidth().height(56.dp))
            r.yesterday?.let{old->
                val change=r.value?.minus(old)
                val unit=when(kind){
                    Metric.HUMID,Metric.CLOUD,Metric.RAIN,Metric.MOON->" pts"
                    Metric.FEELS,Metric.DEW->"°"
                    Metric.DUST->" µg/m³"
                    Metric.WIND->if(m.miles)" mph" else " km/h"
                    Metric.SIGHT->if(m.miles)" mi" else " km"
                    Metric.PRESSURE->" hPa"
                    else->""
                }
                val factor=when(kind){
                    Metric.FEELS,Metric.DEW->if(m.fahrenheit)1.8 else 1.0
                    Metric.WIND,Metric.SIGHT->if(m.miles).621371 else 1.0
                    else->1.0
                }
                val diff=change?.let{if(abs(it*factor)<.05)"Same" else (if(it>0)"+" else "−")+decimal(abs(it*factor))+unit}
                Text("Yesterday at this hour  ${kind.format(old,m)}"+(diff?.let{"  ·  $it"}?:""),
                    color=cs.onPrimaryContainer,fontSize=13.sp)
            }
        }
        if(days.count{it.value!=null}>1)Seg(listOf("24 hours","7 days"),mode){mode=it}
        val aggregation=when{
            !week->"Hourly forecast"
            kind==Metric.MOON->"Noon illumination"
            kind in listOf(Metric.UV,Metric.RAIN,Metric.WIND,Metric.AIR,Metric.DUST)->"Daily peak"
            else->"Daily average"
        }
        WeatherPlot(series,aggregation,kind.title,week){kind.format(it,m)}
        if(r.readings.isNotEmpty()){
            Section("Today")
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                listOf("Low" to r.low,"Average" to r.readings.average(),"High" to r.high).forEachIndexed{i,(name,v)->
                    Column(Modifier.weight(1f).background(cs.surfaceContainer,ends(i,3)).padding(horizontal=9.dp,vertical=14.dp)){
                        Sub(name);Heavy(kind.format(v,m),15,lines=2)
                    }
                }
            }
        }
        val facts=buildList<String>{
            when(kind){
                Metric.CLOUD->{
                    fun cover(x:Double?)=x?.let{"${it.roundToInt()}%"}?:"—"
                    add("Low ${cover(r.current?.low)}  ·  Middle ${cover(r.current?.mid)}  ·  High ${cover(r.current?.high)}")
                }
                Metric.AIR->{
                    w.air?.pollutant?.let{add("Leading pollutant · $it")}
                    w.air?.pm?.let{add("PM2.5 · $it µg/m³")}
                }
                Metric.RAIN->{
                    val total=r.today.mapNotNull{it.detail.mm}
                    if(total.size>=23)add("Today’s total · "+amount(total.sum(),m.miles))
                }
                Metric.WIND->add("From ${w.bearing}° · ${direction(w.bearing)}")
                Metric.MOON->add("Estimated next full moon · "+nextFull(w.local).format(dayLabel))
                Metric.PRESSURE->add("The scale runs from today’s lowest to highest surface pressure.")
                else->Unit
            }
            if(kind!=Metric.MOON && r.high!=r.low)r.peak?.let{add("Today’s peak · "+it.time.format(shortTime))}
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth().background(cs.surfaceContainer,tile).padding(16.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
            facts.forEach{Heavy(it,15,lines=3)}
            Text(kind.about,fontSize=15.sp,lineHeight=21.sp)
            Sub(when(kind){
                Metric.AIR,Metric.DUST->"Open-Meteo · CAMS model estimates"
                Metric.MOON->"Estimated lunar cycle"
                else->"Open-Meteo · local forecast"
            })
        }
    }
}

@Composable internal fun WeatherPlot(series:List<PlotPoint>,aggregation:String,title:String,week:Boolean,
    initial:Int=0,onSelect:((Int)->Unit)?=null,format:(Double?)->String){
    var localIndex by remember(series,title){mutableIntStateOf(initial.coerceIn(0,max(0,series.lastIndex)))}
    val index=if(onSelect==null)localIndex else initial
    fun select(i:Int){localIndex=i;onSelect?.invoke(i)}
    val range=series.mapNotNull{it.value}
    val accent=cs.primary
    if(range.isNotEmpty()){
        Row(Modifier.fillMaxWidth().padding(top=16.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Sub(aggregation)
                Heavy(series[index].label,16)
            }
            Heavy(format(series[index].value),22,color=accent)
        }
        val floor=range.min()
        val span=(range.max()-floor).coerceAtLeast(.01)
        fun pick(x:Float,width:Int){select((x/width.coerceAtLeast(1)*(series.size-1)).roundToInt().coerceIn(series.indices))}
        Canvas(Modifier.fillMaxWidth().height(140.dp).padding(horizontal=9.dp,vertical=14.dp)
            .semantics{
                contentDescription="Inspect ${title}. ${series[index].label}, ${format(series[index].value)}"
                setProgress{select(it.roundToInt().coerceIn(series.indices));true}
            }.progressSemantics(index.toFloat(),0f..max(1,series.lastIndex).toFloat(),max(0,series.size-2))
            .pointerInput(series){detectTapGestures{pick(it.x,size.width)}}
            .pointerInput(series){detectHorizontalDragGestures{change,_->change.consume();pick(change.position.x,size.width)}}){
            fun x(i:Int)=size.width*i/max(1,series.lastIndex)
            fun y(v:Double)=if(range.max()==floor)center.y else size.height*(1f-((v-floor)/span).toFloat())
            for(i in 0..3)drawLine(accent.copy(.14f),Offset(0f,size.height*i/3),Offset(size.width,size.height*i/3),1.dp.toPx())
            val path=Path()
            var prior:Offset?=null
            series.forEachIndexed{i,pt->
                if(pt.value==null){prior=null;return@forEachIndexed}
                val here=Offset(x(i),y(pt.value))
                val start=prior
                if(start==null)path.moveTo(here.x,here.y) else {
                    val mid=(start.x+here.x)/2
                    path.cubicTo(mid,start.y,mid,here.y,here.x,here.y)
                }
                drawCircle(accent,if(week)4.dp.toPx() else 2.dp.toPx(),here)
                prior=here
            }
            drawPath(path,accent,style=Stroke(3.dp.toPx(),cap=StrokeCap.Round))
            drawLine(accent.copy(.65f),Offset(x(index),0f),Offset(x(index),size.height),2.dp.toPx())
            series[index].value?.let{
                val dot=Offset(x(index),y(it))
                drawCircle(accent.copy(.23f),12.dp.toPx(),dot)
                drawCircle(accent,6.dp.toPx(),dot)
                drawCircle(if(accent.luminance()>.42f)ink else Color.White,3.dp.toPx(),dot)
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Sub(series.first().label);Sub(series.last().label)
        }
        if(range.size<series.size)Sub("Gaps indicate unavailable forecasts")
    }else Sub("Hourly data unavailable for this forecast")
}
