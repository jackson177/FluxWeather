package com.flux.weather

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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

private val weekday=DateTimeFormatter.ofPattern("EEE",Locale.US)
private val monthDay=DateTimeFormatter.ofPattern("MMM d",Locale.US)
private val chartNames=listOf("Daily","Rain","Wind","UV")
private val chartTitles=listOf("Low & high","Peak chance","Peak gust","Peak UV")

internal fun Day.peak(mode:Int):Double?=when(mode){
    0->high
    1->rain.takeIf{it>=0}?.toDouble()
    2->gust.takeIf{it.isFinite()}
    else->uv.takeIf{it.isFinite()}
}

internal class ForecastDay(val day:Day,w:Weather){
    val hours=w.hours.filter{it.time.toLocalDate()==day.date}
    val prior=w.hours.filter{it.time.toLocalDate()==day.date.minusDays(1)}
    val total=hours.mapNotNull{it.detail.mm}.takeIf{it.size==24 && hours.distinctBy{h->h.time}.size==24}?.sum()
    val daylight=runCatching{Duration.between(LocalDateTime.parse(day.sunrise),LocalDateTime.parse(day.sunset))
        .takeIf{!it.isNegative && !it.isZero}}.getOrNull()
    fun byHour(mode:Int)=hours.map{h->PlotPoint(h.time.format(shortTime),when(mode){
        0->h.temp
        1->h.rain.takeIf{it>=0}?.toDouble()
        2->h.wind
        else->h.detail.uv
    })}
    fun period(i:Int)=hours.filter{it.time.hour/6==i}
}
private fun valueLabel(m:Model,mode:Int,n:Double?)=when{
    n==null->"—"
    mode==0->m.temp(n)
    mode==1->chance(n.roundToInt())
    mode==2->m.wind(n)
    else->decimal(n)
}
private fun Day.caption(w:Weather)=when{
    date==LocalDate.now(w.zone)->"Today"
    date==LocalDate.now(w.zone).plusDays(1)->"Tomorrow"
    else->date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL,Locale.US)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Forecast(m:Model,w:Weather){
    val days=remember(w){w.days.map{ForecastDay(it,w)}}
    var mode by rememberSaveable{mutableIntStateOf(0)}
    var focus by rememberSaveable{mutableIntStateOf(0)}
    var open by rememberSaveable{mutableStateOf(false)}
    val prefs=m.store.prefs
    var compact by rememberSaveable{mutableStateOf(prefs.getBoolean("compactForecast",false))}
    val index=focus.coerceIn(days.indices)
    val active=days[index]
    fun show(i:Int){focus=i;open=true}
    Section(m.place.name){Sub("${days.size} days")}
    Seg(chartNames,mode){mode=it}
    val lower=if(mode==0)w.days.minOf{it.low} else 0.0
    val upper=if(mode==1)100.0 else w.days.mapNotNull{it.peak(mode)}.maxOrNull()?:1.0
    val span=(upper-lower).coerceAtLeast(.1)
    Column(Modifier.fillMaxWidth().padding(top=10.dp).background(cs.primaryContainer,RoundedCornerShape(30.dp)).padding(15.dp)){
        val fg=cs.onPrimaryContainer
        Row(Modifier.fillMaxWidth().springTap{show(index)},verticalAlignment=Alignment.CenterVertically){
            Sky(active.day.code,false,49)
            Column(Modifier.weight(1f).padding(start=10.dp)){
                Heavy(active.day.date.format(dayLabel)+"  ·  "+chartTitles[mode],14,color=fg,lines=2)
                Heavy(if(mode==0)m.temp(active.day.low)+" – "+m.temp(active.day.high) else valueLabel(m,mode,active.day.peak(mode)),26,color=fg)
            }
            Icon(Icons.Default.ArrowForward,"Open day",Modifier.background(fg.copy(.1f),capsule).padding(11.dp),fg)
        }
        val motion=animations.current
        val primary=cs.primary
        val secondary=cs.tertiary
        val count=days.size
        fun pick(x:Float,width:Int){focus=(x*count/width.coerceAtLeast(1)).toInt().coerceIn(days.indices)}
        Row(Modifier.fillMaxWidth().padding(vertical=8.dp)
            .pointerInput(count){detectTapGestures{pick(it.x,size.width)}}
            .pointerInput(count){detectHorizontalDragGestures{change,_->change.consume();pick(change.position.x,size.width)}}){
            days.forEachIndexed{i,item->
                val d=item.day
                val peak=d.peak(mode)
                val start by animateFloatAsState(if(mode==0)((d.low-lower)/span).toFloat() else 0f,tween(if(motion)260 else 0),label="Low")
                val end by animateFloatAsState(if(peak==null)0f else ((peak-lower)/span).toFloat().coerceIn(0f,1f),tween(if(motion)260 else 0),label="Peak")
                val bg by animateColorAsState(if(i==index)fg.copy(.13f) else Color.Transparent,tween(if(motion)140 else 0),label="Day")
                Column(Modifier.weight(1f).background(bg,capsule).padding(vertical=6.dp).semantics(mergeDescendants=true){
                    contentDescription=d.date.format(dayLabel)+", "+chartTitles[mode]+" "+(if(mode==0)m.temp(d.low)+" to " else "")+valueLabel(m,mode,peak)
                    selected=i==index
                    onClick("Select day"){focus=i;true}
                },horizontalAlignment=Alignment.CenterHorizontally){
                    Canvas(Modifier.width(12.dp).height(80.dp)){
                        val width=if(i==index)12.dp.toPx() else 9.dp.toPx()
                        val gap=width/2
                        fun point(t:Float)=Offset(center.x,size.height-gap-(size.height-width)*t)
                        drawLine(fg.copy(.08f),point(0f),point(1f),width,StrokeCap.Round)
                        if(peak!=null){
                            val pen=if(mode==0)Brush.verticalGradient(listOf(secondary,primary),point(end).y,point(start).y+1f) else SolidColor(primary)
                            drawLine(pen,point(start),point(end),width,StrokeCap.Round)
                            drawCircle(if(i==index)fg else primary,if(end==start)2.dp.toPx() else gap*.48f,point(end))
                        }
                    }
                    Heavy(d.date.dayOfMonth.toString(),12,color=fg)
                }
            }
        }
        val strongest=w.days.indices.filter{w.days[it].peak(mode)!=null}.maxByOrNull{w.days[it].peak(mode)!!}
        if(strongest!=null){
            val d=w.days[strongest]
            Row(Modifier.fillMaxWidth().clip(capsule).background(fg.copy(.09f)).springTap{show(strongest)}.padding(horizontal=13.dp,vertical=9.dp),
                verticalAlignment=Alignment.CenterVertically){
                Icon(listOf(Icons.Default.Thermostat,Icons.Default.WaterDrop,Icons.Default.Air,Icons.Default.WbSunny)[mode],null,Modifier.size(18.dp),fg)
                Heavy("  "+listOf("Warmest","Peak rain chance","Strongest gust","Highest UV")[mode],13,Modifier.weight(1f),fg,2)
                Heavy(d.date.format(weekday)+" · "+valueLabel(m,mode,d.peak(mode)),14,color=fg)
                Icon(Icons.Default.ChevronRight,null,Modifier.size(16.dp),fg)
            }
        }
    }
    Section("Day by day"){
        IconButton({compact=!compact;prefs.edit().putBoolean("compactForecast",compact).apply()}){
            Icon(if(compact)Icons.Default.ViewAgenda else Icons.Default.ViewList,if(compact)"Show rich cards" else "Compact cards")
        }
    }
    days.forEachIndexed{i,item->
        val d=item.day
        val accent=cs.primary
        val track=cs.onSurface.copy(.09f)
        val tint=cs.tertiary
        val peak=d.peak(mode)
        val moving=animations.current
        val a by animateFloatAsState(if(mode==0)((d.low-lower)/span).toFloat() else 0f,tween(if(moving)230 else 0),label="Start")
        val b by animateFloatAsState(if(peak==null)0f else ((peak-lower)/span).toFloat().coerceIn(0f,1f),tween(if(moving)230 else 0),label="End")
        Column(Modifier.fillMaxWidth().padding(bottom=5.dp).clip(stackShape(i,days.size)).background(if(i==index)cs.surfaceContainerHigh else cs.surfaceContainer)
            .springTap{show(i)}.then(if(moving)Modifier.animateContentSize(tween(210)) else Modifier).padding(horizontal=14.dp,vertical=12.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Sky(d.code,false,if(compact)32 else 43)
                Column(Modifier.weight(1f).padding(horizontal=9.dp)){
                    Heavy(d.caption(w),16)
                    Sub(d.date.format(monthDay)+(if(compact)"" else " · "+label(d.code)))
                }
                Heavy(if(mode==0)m.temp(d.low)+" / "+m.temp(d.high) else valueLabel(m,mode,peak),17,color=accent)
                Icon(Icons.Default.ChevronRight,null,Modifier.size(20.dp),accent)
            }
            if(!compact){
                Canvas(Modifier.fillMaxWidth().padding(vertical=10.dp).height(7.dp)){
                    val x=center.y+(size.width-size.height)*a
                    val y=center.y+(size.width-size.height)*b
                    drawLine(track,Offset(center.y,center.y),Offset(size.width-center.y,center.y),size.height,StrokeCap.Round)
                    if(peak!=null){
                        if(y>x)drawLine(Brush.horizontalGradient(listOf(accent,tint),x,y),Offset(x,center.y),Offset(y,center.y),size.height,StrokeCap.Round)
                        drawCircle(tint,5.dp.toPx(),Offset(y,center.y))
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    MiniStat(Icons.Default.WaterDrop,chance(d.rain))
                    MiniStat(Icons.Default.Air,valueLabel(m,2,d.peak(2)))
                    MiniStat(Icons.Default.WbSunny,"UV "+valueLabel(m,3,d.peak(3)))
                }
            }
        }
    }
    if(open)ModalBottomSheet(onDismissRequest={open=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=cs.surfaceContainerLow,tonalElevation=0.dp){
        DaySheet(m,w,days,index,mode,{focus=it},{open=false})
    }
}

@Composable private fun MiniStat(icon:ImageVector,str:String){
    Row(verticalAlignment=Alignment.CenterVertically){
        Icon(icon,null,Modifier.size(16.dp),cs.primary)
        Heavy(" "+str,13,color=muted)
    }
}

@Composable private fun DaySheet(m:Model,w:Weather,days:List<ForecastDay>,index:Int,initial:Int,move:(Int)->Unit,close:()->Unit){
    val data=days[index]
    val d=data.day
    var mode by rememberSaveable{mutableIntStateOf(initial)}
    val state=rememberScrollState()
    Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
        IconButton({move(index-1)},enabled=index>0){Icon(Icons.Default.ChevronLeft,"Previous day")}
        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
            Heavy(d.date.format(dayLabel),19)
            Sub(m.place.name)
        }
        IconButton({move(index+1)},enabled=index<days.lastIndex){Icon(Icons.Default.ChevronRight,"Next day")}
        IconButton(close){Icon(Icons.Default.Close,"Close forecast")}
    }
    Column(Modifier.verticalScroll(state).padding(horizontal=16.dp).padding(bottom=30.dp)){
        Column(Modifier.padding(vertical=12.dp).fillMaxWidth().background(cs.primaryContainer,RoundedCornerShape(29.dp)).padding(17.dp)){
            val fg=cs.onPrimaryContainer
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Heavy(label(d.code),17,color=fg,lines=2)
                    Heavy(m.temp(d.high)+" / "+m.temp(d.low),30,color=fg)
                }
                Sky(d.code,false,68)
            }
            val previous=days.getOrNull(index-1)?.day?.high?:data.prior.takeIf{it.size==24}?.maxOfOrNull{it.temp}
            if(previous!=null){
                val delta=((d.high-previous)*(if(m.fahrenheit)1.8 else 1.0)).roundToInt()
                val diff=when{delta==0->"Same high as the day before";delta>0->"High ${delta}° warmer than the day before";else->"High ${-delta}° cooler than the day before"}
                Text(diff,Modifier.padding(top=5.dp),fontSize=13.sp,color=fg)
            }
        }
        Seg(listOf("Temp","Rain","Wind","UV"),mode){mode=it}
        val series=remember(data,mode){data.byHour(mode)}
        val current=data.hours.indexOfFirst{it.time==w.referenceHour()}
        val start=if(current>=0)current else data.hours.indexOfFirst{it.time.hour>=12}.coerceAtLeast(0)
        val name=listOf("Temperature","Precipitation chance","Wind speed","UV index")[mode]
        WeatherPlot(series,name,name,false,start){valueLabel(m,mode,it)}
        Section("Parts of the day")
        listOf("Overnight","Morning","Afternoon","Evening").forEachIndexed{i,title->
            val part=data.period(i)
            if(part.isNotEmpty()){
                val h=part[part.size/2]
                Row(Modifier.fillMaxWidth().padding(bottom=4.dp).background(cs.surfaceContainer,stackShape(i,4)).padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                    Sky(h.code,!h.daylight,37)
                    Column(Modifier.weight(1f).padding(horizontal=9.dp)){
                        Heavy(title,15)
                        Sub(part.first().time.format(shortTime)+" – "+part.last().time.format(shortTime))
                    }
                    Column(horizontalAlignment=Alignment.End){
                        Heavy(m.temp(part.minOf{it.temp})+" – "+m.temp(part.maxOf{it.temp}),16)
                        MiniStat(Icons.Default.WaterDrop,chance(part.maxOf{it.rain}))
                    }
                }
            }
        }
        Section("Daily details")
        val hours=data.hours
        fun summary(metric:Metric,peak:Boolean=false):String{
            val values=hours.mapNotNull{metric.value(it,w.zone)}
            return metric.format(if(peak)values.maxOrNull() else values.takeIf{it.isNotEmpty()}?.average(),m)
        }
        val feels=hours.mapNotNull{it.detail.feels}
        val stats=listOf(
            Triple(Icons.Default.Umbrella,"Peak chance",chance(d.rain)),
            Triple(Icons.Default.WaterDrop,"Precipitation",data.total?.let{amount(it,m.miles)}?:"—"),
            Triple(Icons.Default.Air,"Peak gust",valueLabel(m,2,d.peak(2))),
            Triple(Icons.Default.WbSunny,"Peak UV",valueLabel(m,3,d.peak(3))),
            Triple(Icons.Default.Thermostat,"Feels like",if(feels.isEmpty())"—" else m.temp(feels.min())+" – "+m.temp(feels.max())),
            Triple(Icons.Default.WaterDrop,"Avg humidity",summary(Metric.HUMID)),
            Triple(Icons.Default.Cloud,"Avg cloud cover",summary(Metric.CLOUD)),
            Triple(Icons.Default.Visibility,"Avg visibility",summary(Metric.SIGHT)),
            Triple(Icons.Default.Speed,"Avg pressure",summary(Metric.PRESSURE)),
            Triple(Icons.Default.Eco,"Peak US AQI",summary(Metric.AIR,true))
        )
        stats.chunked(2).forEach{pair->
            Row(Modifier.fillMaxWidth().padding(bottom=6.dp).height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                pair.forEach{(icon,title,value)->
                    Column(Modifier.weight(1f).fillMaxHeight().background(cs.surfaceContainer,tile).padding(14.dp)){
                        Icon(icon,null,Modifier.size(21.dp),cs.primary)
                        Sub(title,Modifier.padding(top=7.dp))
                        Heavy(value,18,lines=2)
                    }
                }
            }
        }
        Section("Sun & moon")
        val moon=phase(d.date.atTime(12,0).atZone(w.zone))
        Column(Modifier.fillMaxWidth().background(cs.secondaryContainer,tile).padding(16.dp)){
            val fg=cs.onSecondaryContainer
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                listOf("Sunrise" to clock(d.sunrise),"Sunset" to clock(d.sunset)).forEach{(title,value)->
                    Column{Heavy(title,13,color=fg);Heavy(value,21,color=fg)}
                }
            }
            data.daylight?.let{Heavy("${it.toHours()}h ${it.toMinutes()%60}m daylight",15,Modifier.padding(vertical=8.dp),fg)}
            Heavy(phaseName(moon)+" · "+illumination(moon).roundToInt()+"% lit",14,color=fg,lines=2)
        }
        Sub("Local time · Moon phase estimated at noon. Dashes indicate missing data.",Modifier.padding(top=10.dp))
    }
}

internal fun stackShape(i:Int,count:Int):RoundedCornerShape {
    val top=if(i==0)26.dp else 7.dp
    val bottom=if(i==count-1)26.dp else 7.dp
    return RoundedCornerShape(top,top,bottom,bottom)
}
