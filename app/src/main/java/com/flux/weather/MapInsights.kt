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
import androidx.compose.ui.input.pointer.pointerInput

internal fun Reading.mapValue(layer:Int):Double?=when(layer){
    1->temp
    2->clouds.toDouble()
    3->wind
    4->chance.takeIf{it>=0}?.toDouble()
    5->humidity.toDouble()
    6->mm
    else->null
}?.takeIf{it.isFinite()}

internal fun Reading.mapLabel(layer:Int,m:Model):String{
    val n=mapValue(layer)?:return "—"
    return when(layer){
        1->m.temp(n)
        3->m.wind(n)
        6->amount(n,m.miles)
        else->chance(n.roundToInt())
    }
}
internal val mapNames=listOf("Radar history","Temperature","Cloud cover","Wind speed","Rain chance","Humidity","Precipitation")
private val mapIcons=listOf(Icons.Default.Layers,Icons.Default.Thermostat,Icons.Default.Cloud,Icons.Default.Air,
    Icons.Default.Umbrella,Icons.Default.WaterDrop,Icons.Default.Grain)
internal fun mapTime(epoch:Long,zone:ZoneId)=Instant.ofEpochSecond(epoch).atZone(zone).format(DateTimeFormatter.ofPattern("EEE · h a",Locale.US))

@Composable internal fun MapOptions(layer:Int,labels:Boolean,alpha:Float,change:(Int)->Unit,toggle:()->Unit,opacity:(Float)->Unit,close:()->Unit){
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(bottom=28.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Heavy("Map layers",24,Modifier.weight(1f))
            IconButton(close){Icon(Icons.Default.Close,"Close layers")}
        }
        Sub("Past observations")
        LayerChoice(0,layer,Modifier.fillMaxWidth(),change)
        Section("12-hour forecast")
        listOf(1,2,3,5,4,6).chunked(2).forEach{pair->
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                pair.forEach{LayerChoice(it,layer,Modifier.weight(1f),change)}
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment=Alignment.CenterVertically){
            Heavy("Opacity",16,Modifier.weight(1f))
            Heavy("${(alpha*100).roundToInt()}%",16,color=cs.primary)
        }
        Slider(alpha,opacity,valueRange=.15f..1f)
        if(layer!=0)Row(verticalAlignment=Alignment.CenterVertically){
            Heavy("Map values",16,Modifier.weight(1f))
            Switch(labels,{toggle()})
        }
        Button(close,Modifier.fillMaxWidth().padding(top=12.dp)){Text("Done")}
    }
}
@Composable private fun LayerChoice(i:Int,layer:Int,mod:Modifier,change:(Int)->Unit){
    val on=layer==i
    val fg=if(on)cs.onPrimary else cs.onSurface
    Row(mod.padding(top=6.dp).clip(tile).background(if(on)cs.primary else cs.surfaceContainerHigh).springTap{change(i)}
        .padding(horizontal=12.dp,vertical=17.dp),verticalAlignment=Alignment.CenterVertically){
        Icon(mapIcons[i],null,Modifier.size(20.dp),fg)
        Heavy(mapNames[i],14,Modifier.weight(1f).padding(start=6.dp),fg,2)
        if(i==0)Heavy("RainViewer",13,color=fg)
    }
}

@Composable internal fun MapPlayer(times:List<Long>,zone:ZoneId,pos:Int,playing:Boolean,rain:Boolean,rate:Int,
    speed:()->Unit,play:()->Unit,seek:(Int)->Unit){
    val last=times.lastIndex
    val target=if(rain)last else 0
    val stamp=times.getOrNull(pos)?.let{Instant.ofEpochSecond(it).atZone(zone).format(DateTimeFormatter.ofPattern("EEE · h:mm a",Locale.US))}?:"—"
    Column(Modifier.fillMaxWidth().padding(top=8.dp).background(cs.surfaceContainer,tile).padding(horizontal=10.dp,vertical=6.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            FilledIconButton(play,enabled=last>0){
                Icon(if(playing)Icons.Default.Pause else Icons.Default.PlayArrow,if(playing)"Pause" else "Play timeline")
            }
            Column(Modifier.weight(1f).padding(start=6.dp)){
                Heavy(stamp,15)
                Sub(if(rain)"Past radar" else "Forecast")
            }
            FilledTonalButton(speed,contentPadding=PaddingValues(horizontal=10.dp)){Text(listOf("1×","2×","½×")[rate])}
            TextButton({seek(target)},enabled=last>=0){Text(if(rain)"Latest" else "Now")}
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            IconButton({seek(pos-1)},enabled=pos>0){Icon(Icons.Default.ChevronLeft,"Earlier frame")}
            Slider(pos.toFloat(),{seek(it.roundToInt())},Modifier.weight(1f),enabled=last>0,valueRange=0f..max(1,last).toFloat(),steps=max(0,last-1))
            IconButton({seek(pos+1)},enabled=pos<last){Icon(Icons.Default.ChevronRight,"Later frame")}
        }
    }
}

@Composable internal fun PointPanel(m:Model,site:Site,hour:Int,zone:ZoneId,home:Boolean,layer:Int,saved:ZonedDateTime?,onHour:(Int)->Unit,close:()->Unit){
    val reading=site.hours[hour]
    val options=listOf(1,4,3,2,5,6)
    var metric by rememberSaveable{mutableIntStateOf(if(layer==0)4 else layer)}
    val series=remember(site,metric,zone){site.hours.map{PlotPoint(Instant.ofEpochSecond(it.time).atZone(zone).format(shortTime),it.mapValue(metric))}}
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(bottom=30.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Heavy(if(home)m.place.name else "Pinned forecast",22)
                Sub(String.format(Locale.US,"%.3f°, %.3f°",site.point.lat,site.point.lon))
            }
            IconButton(close){Icon(Icons.Default.Close,"Close point forecast")}
        }
        if(saved!=null)Sub("Saved city forecast · "+saved.format(dayLabel)+" · "+saved.format(minuteTime))
        Row(Modifier.padding(vertical=12.dp).fillMaxWidth().background(cs.primaryContainer,tile).padding(16.dp),verticalAlignment=Alignment.CenterVertically){
            val fg=cs.onPrimaryContainer
            Sky(reading.code,reading.night,54)
            Column(Modifier.weight(1f).padding(start=10.dp)){
                Heavy(label(reading.code),17,color=fg,lines=2)
                Heavy(mapTime(reading.time,zone),14,color=fg)
            }
            Heavy(m.temp(reading.temp),29,color=fg)
        }
        options.chunked(3).forEach{row->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom=5.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                row.forEach{i->
                    val active=metric==i
                    val fg=if(active)cs.onPrimary else cs.onSurface
                    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(19.dp)).background(if(active)cs.primary else cs.surfaceContainerHigh)
                        .springTap{metric=i}.padding(10.dp)){
                        Icon(mapIcons[i],null,Modifier.size(19.dp),fg)
                        Heavy(listOf("","Temp","Clouds","Wind","Chance","Humidity","Amount")[i],13,Modifier.padding(vertical=4.dp),fg)
                        Heavy(reading.mapLabel(i,m),15,color=fg,lines=2)
                    }
                }
            }
        }
        WeatherPlot(series,mapNames[metric],mapNames[metric],false,hour,onSelect=onHour){n->
            if(n==null)"—" else when(metric){1->m.temp(n);3->m.wind(n);6->amount(n,m.miles);else->chance(n.roundToInt())}
        }
        Sub((if(reading.bearing>=0)"Wind from ${direction(reading.bearing)} · " else "")+"${zone.id} time")
        Section("Next 12 hours")
        site.hours.forEachIndexed{i,h->
            Row(Modifier.fillMaxWidth().padding(bottom=4.dp).clip(stackShape(i,site.hours.size))
                .background(if(i==hour)cs.secondaryContainer else cs.surfaceContainer).springTap{onHour(i)}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                Sky(h.code,h.night,33)
                Column(Modifier.weight(1f).padding(start=9.dp)){
                    Heavy(mapTime(h.time,zone),15)
                    Sub(label(h.code))
                }
                Heavy(h.mapLabel(metric,m),16,color=cs.primary)
            }
        }
        Sub("Open-Meteo · Hourly forecasts for this point")
    }
}

internal fun rangeSites(sites:List<Site>,hour:Int,layer:Int)=sites.mapNotNull{site->
    site.hours.getOrNull(hour)?.mapValue(layer)?.let{it to site}
}.sortedBy{it.first}.map{it.second}

@Composable internal fun AreaRange(m:Model,sites:List<Site>,hour:Int,layer:Int,pin:(Site)->Unit){
    val ranked=remember(sites,hour,layer){rangeSites(sites,hour,layer)}
    if(ranked.isEmpty()){Sub("No readings for this layer");return}
    Row(Modifier.fillMaxWidth().padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        listOf(ranked.first(),ranked.last()).forEachIndexed{i,site->
            val fg=if(i==0)cs.onSecondaryContainer else cs.onTertiaryContainer
            Column(Modifier.weight(1f).clip(tile).background(if(i==0)cs.secondaryContainer else cs.tertiaryContainer).springTap{pin(site)}.padding(14.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Heavy(if(i==0)"Area low" else "Area high",14,Modifier.weight(1f),fg)
                    Icon(Icons.Default.LocationOn,null,Modifier.size(17.dp),fg)
                }
                Heavy(site.hours[hour].mapLabel(layer,m),21,color=fg)
            }
        }
    }
    Sub("Tap either value to pin its sampled location.")
}

@Composable internal fun PointSummary(m:Model,site:Site,hour:Int,zone:ZoneId,seek:(Int)->Unit,open:()->Unit){
    val h=site.hours[hour]
    val fg=cs.onPrimaryContainer
    Column(Modifier.fillMaxWidth().background(cs.primaryContainer,tile).padding(14.dp)){
        Row(Modifier.fillMaxWidth().springTap(open),verticalAlignment=Alignment.CenterVertically){
            Sky(h.code,h.night,44)
            Column(Modifier.weight(1f).padding(horizontal=8.dp)){
                Heavy(label(h.code),16,color=fg)
                Heavy(mapTime(h.time,zone),14,color=fg)
            }
            Heavy(m.temp(h.temp),27,color=fg)
            Icon(Icons.Default.ChevronRight,"Explore point",tint=fg)
        }
        Heavy(m.wind(h.wind)+(if(h.bearing>=0)" from ${direction(h.bearing)}" else "")+" · ${h.humidity}% humidity",14,Modifier.padding(vertical=10.dp),fg,2)
        Heavy("Rain chance  ·  "+chance(h.chance),15,color=fg)
        Row(Modifier.fillMaxWidth().padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            site.hours.forEachIndexed{i,r->
                val time=Instant.ofEpochSecond(r.time).atZone(zone).hour
                Column(Modifier.weight(1f).clickable(onClickLabel="${mapTime(r.time,zone)} · ${chance(r.chance)}"){seek(i)},horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.fillMaxWidth().height(54.dp).background(fg.copy(.09f),capsule),contentAlignment=Alignment.BottomCenter){
                        if(r.chance>0)Box(Modifier.fillMaxWidth().fillMaxHeight(r.chance/100f).background(if(hour==i)fg else fg.copy(.5f),capsule))
                        if(r.chance<0)Heavy("—",10,color=fg)
                    }
                    Heavy(if(i%2==0)time.toString() else " ",11,color=fg)
                    Box(Modifier.size(6.dp).background(if(i==hour)fg else Color.Transparent,capsule))
                }
            }
        }
        val peak=site.hours.filter{it.chance>=0}.maxByOrNull{it.chance}
        if(peak!=null)Heavy(if(peak.chance==0)"Peak chance 0% over 12h" else "Peak ${chance(peak.chance)} · ${mapTime(peak.time,zone)}",14,Modifier.padding(top=9.dp),fg)
    }
}

// A city forecast can stand in for its own point only. Never paint it over the region.
internal fun savedSite(w:Weather,home:World):Site? {
    val hours=w.upcoming().take(12)
    if(hours.size!=12)return null
    return Site(home,hours.map{h->
        val cloud=h.detail.clouds?:return null
        val humidity=h.detail.humidity?:return null
        Reading(h.time.atZone(w.zone).toEpochSecond(),h.temp,cloud.roundToInt(),h.wind,-1,
            h.rain,h.detail.mm?:Double.NaN,humidity.roundToInt(),h.code,!h.daylight)
    })
}
