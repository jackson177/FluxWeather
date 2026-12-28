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
import androidx.compose.ui.layout.ContentScale
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import org.json.JSONArray
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

// Reuse recent frame tiles across the preview, playback and nearby pans.
private val radarTiles=object:android.util.LruCache<String,Bitmap>(12*1024*1024){
    override fun sizeOf(key:String,value:Bitmap)=value.byteCount
}
private fun rainTile(path:String,key:String):Bitmap{
    val coverage=path=="coverage"
    require(coverage || path.matches(Regex("/v2/radar/[0-9a-zA-Z_-]+")))
    val url=if(coverage)"https://tilecache.rainviewer.com/v2/coverage/0/256/$key/0/0_0.png"
        else "https://tilecache.rainviewer.com$path/256/$key/2/1_0.png"
    val cacheKey=if(coverage)url+"-"+System.currentTimeMillis()/3600000 else url
    radarTiles.get(cacheKey)?.let{return it}
    val bytes=download(url)
    return requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size)).also{radarTiles.put(cacheKey,it)}
}

private val tileSlots=Semaphore(4)
private val streets=object:android.util.LruCache<String,Bitmap>(8*1024*1024){
    override fun sizeOf(key:String,value:Bitmap)=value.byteCount
}
private fun streetTile(cache:File,key:String):Bitmap{
    streets.get(key)?.let{return it}
    val file=File(cache,"osm-"+key.replace('/','-')+".png")
    val old=if(file.exists())BitmapFactory.decodeFile(file.path) else null
    val tile=if(old!=null && System.currentTimeMillis()-file.lastModified()<604800000L)old else try{
        val bytes=download("https://tile.openstreetmap.org/$key.png")
        val decoded=requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
        val tmp=File.createTempFile("osm",".png",cache)
        try{tmp.writeBytes(bytes);tmp.renameTo(file)}finally{tmp.delete()}
        decoded
    }catch(e:Exception){old?:throw e}
    streets.put(key,tile)
    return tile
}

// World coordinates are normalized Web Mercator. A zoom step doubles the world width.
internal data class World(val x:Double,val y:Double){
    val lon get()=x*360-180
    val lat get()=Math.toDegrees(atan(sinh(PI*(1-2*y))))
    fun move(dx:Double,dy:Double)=World(x+dx-floor(x+dx),(y+dy).coerceIn(0.0,1.0))
    fun east(other:World)=(other.x-x).let{it-round(it)}
    companion object{
        fun at(p:Place)=World((p.lon+180)/360,(1-asinh(tan(Math.toRadians(p.lat.coerceIn(-85.0511,85.0511))))/PI)/2)
    }
}
private data class Camera(val focus:World,val zoom:Double){
    val span get()=2.0.pow(-zoom)
    fun point(dx:Float,dy:Float)=focus.move(dx*span,dy*span)
    fun project(point:World)=Offset((focus.east(point)/span).toFloat(),((point.y-focus.y)/span).toFloat())
    fun magnify(factor:Float,x:Float,y:Float):Camera{
        val next=copy(zoom=(zoom+log2(factor.toDouble())).coerceIn(3.0,12.0))
        return next.copy(focus=focus.move(x*(span-next.span),y*(span-next.span)))
    }
}

@Composable private fun Tiles(camera:Camera,path:String,opacity:Float,refresh:Int,onState:(Boolean?,Boolean?)->Unit){
    val cache=LocalContext.current.cacheDir
    val z=(camera.zoom+0.70).toInt().coerceAtMost(if(path.isEmpty())12 else 7)
    val count=1 shl z
    val cx=camera.focus.x*count
    val cy=camera.focus.y*count
    val radius=camera.span*count/2
    val images=remember(path,z,refresh){mutableStateMapOf<String,Bitmap>()}
    val failed=remember(path,z,refresh){mutableStateMapOf<String,Boolean>()}
    val visible=mutableListOf<String>()
    for(i in floor(cx-radius).toInt()..floor(cx+radius).toInt()){
        for(j in floor(cy-radius).toInt()..floor(cy+radius).toInt()){
            if(j !in 0 until count)continue
            val key="$z/${Math.floorMod(i,count)}/$j"
            visible.add(key)
            androidx.compose.runtime.key(path,key,refresh){
                LaunchedEffect(Unit){
                    delay(if(path.isEmpty())65 else 145)
                    try{
                        images[key]=tileSlots.withPermit{withContext(Dispatchers.IO){
                            if(path.isEmpty())streetTile(cache,key) else rainTile(path,key)
                        }}
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){failed[key]=true}
                }
                DisposableEffect(Unit){onDispose{images.remove(key);failed.remove(key)}}
                images[key]?.let{bitmap->
                    val image=remember(bitmap){bitmap.asImageBitmap()}
                    Canvas(Modifier.fillMaxSize()){
                        val side=size.width/(camera.span*count)
                        val x=(size.width/2+(i-cx)*side).roundToInt()
                        val y=(size.height/2+(j-cy)*side).roundToInt()
                        drawImage(image,dstOffset=IntOffset(x,y),dstSize=IntSize(ceil(side).toInt()+1,ceil(side).toInt()+1),alpha=opacity)
                    }
                }
            }
        }
    }
    val status=when{
        visible.any{failed[it]==true}->false
        visible.all{images.containsKey(it)}->true
        else->null
    }
    val covered=if(path=="coverage")images["$z/${Math.floorMod(floor(cx).toInt(),count)}/${floor(cy).toInt()}"]?.let{
        android.graphics.Color.alpha(it.getPixel(((cx-floor(cx))*it.width).toInt(),((cy-floor(cy))*it.height).toInt()))<128
    } else null
    LaunchedEffect(status,covered,path){onState(status,covered)}
}

private data class Scan(val time:Long,val path:String)
private fun history():List<Scan>{
    val list=getJson("https://api.rainviewer.com/public/weather-maps.json").getJSONObject("radar").getJSONArray("past")
    return List(list.length()){list.getJSONObject(it).let{Scan(it.getLong("time"),it.getString("path"))}}.sortedBy{it.time}.also{require(it.isNotEmpty())}
}
internal data class Reading(val time:Long,val temp:Double,val clouds:Int,val wind:Double,val bearing:Int,val chance:Int,val mm:Double,val humidity:Int,val code:Int,val night:Boolean)
internal data class Site(val point:World,val hours:List<Reading>)
private fun pointForecast(points:List<World>):List<Site>{
    val query="latitude="+points.joinToString(","){it.lat.toString()}+"&longitude="+points.joinToString(","){it.lon.toString()}
    val fields="temperature_2m,cloud_cover,wind_speed_10m,wind_direction_10m,precipitation_probability,precipitation,relative_humidity_2m,weather_code,is_day"
    val raw=download("https://api.open-meteo.com/v1/forecast?$query&hourly=$fields&forecast_hours=12&timeformat=unixtime").toString(Charsets.UTF_8)
    val list=if(points.size==1)JSONArray().put(org.json.JSONObject(raw)) else JSONArray(raw)
    return points.mapIndexed{index,point->
        val h=list.getJSONObject(index).getJSONObject("hourly")
        fun a(name:String)=h.getJSONArray(name)
        Site(point,List(12){i->
            Reading(a("time").getLong(i),a("temperature_2m").getDouble(i),a("cloud_cover").getInt(i),
                a("wind_speed_10m").getDouble(i),a("wind_direction_10m").getInt(i),a("precipitation_probability").optInt(i,-1),
                a("precipitation").optDouble(i),a("relative_humidity_2m").getInt(i),a("weather_code").getInt(i),a("is_day").getInt(i)==0)
        })
    }
}
// Reuse the home preview on entering Radar. Keep only the latest viewport in memory.
private data class FieldCache(val view:Camera,val time:Long,val points:List<Site>)
@Volatile private var lastField:FieldCache?=null
internal fun resetRadarCache(){ lastField=null; radarTiles.evictAll() }
private fun gridPoints(view:Camera)=List(GRID*GRID){view.point((it%GRID)/4f-.5f,(it/GRID)/4f-.5f)}
private fun fetchField(view:Camera,force:Boolean=false):List<Site>{
    val now=System.currentTimeMillis()
    lastField?.let{if(!force && it.view==view && now-it.time in 0..300000L)return it.points}
    return pointForecast(gridPoints(view)).also{lastField=FieldCache(view,now,it)}
}

private fun samples(points:List<World>,w:Weather)=points.mapIndexed{n,p->
    Site(p,w.upcoming().take(12).mapIndexed{i,h->
        Reading(h.time.atZone(w.zone).toEpochSecond(),h.temp+(n%5-2)*1.8+(n/5-2)*2.2,(i*7+n*4)%100,h.wind+n,270+n*4,(i*7+n*4)%100,0.0,w.humidity,h.code,!h.daylight)
    })
}

private val rainColors=listOf(0xff88ddee,0xff00a3e0,0xff0077aa,0xff005588,0xffffee00,0xffffaa00,0xffff4400,0xffc10000,0xffffaaff,0xffff77ff).map{Color(it)}
private val layers=listOf("Radar","Temp","Clouds","Wind")
private fun timeLabel(seconds:Long,zone:ZoneId)=Instant.ofEpochSecond(seconds).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))
private fun formatNumber(n:Double)=String.format(Locale.US,"%.1f",n)
private fun scaleText(c:Camera,miles:Boolean):String{
    val km=40075*cos(Math.toRadians(c.focus.lat))*c.span/5
    return if(miles)formatNumber(km*.621371)+" mi" else formatNumber(km)+" km"
}

@Composable private fun PinDetails(m:Model,site:Site,hour:Int,zone:ZoneId,selected:Boolean,onHour:(Int)->Unit){
    val reading=site.hours[hour.coerceIn(site.hours.indices)]
    val title=if(selected)m.place.name else String.format(Locale.US,"%.3f°, %.3f°",site.point.lat,site.point.lon)
    val ink=cs.onSecondaryContainer
    Column(Modifier.fillMaxWidth().padding(top=10.dp).background(cs.secondaryContainer,tile).padding(15.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Sky(reading.code,reading.night,48)
            Column(Modifier.weight(1f).padding(horizontal=9.dp)){
                Heavy(title,16,color=ink)
                Heavy("Forecast · "+timeLabel(reading.time,zone),13,color=ink)
            }
            Heavy(m.temp(reading.temp),30,color=ink)
        }
        Spacer(Modifier.height(10.dp))
        val amount=if(reading.mm.isFinite())" · ${formatNumber(reading.mm)} mm" else ""
        listOf(Icons.Default.WaterDrop to "${chance(reading.chance)} precipitation$amount",
            Icons.Default.Air to "${m.wind(reading.wind)} from ${direction(reading.bearing)}",
            Icons.Default.Cloud to "${reading.clouds}% clouds · ${reading.humidity}% humidity").forEach{(icon,line)->
            Row(Modifier.padding(vertical=3.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(icon,null,Modifier.size(18.dp),ink)
                Heavy(line,14,Modifier.padding(start=8.dp),ink,2)
            }
        }
        Heavy("Precipitation chance · next 12h",15,Modifier.padding(top=13.dp),ink)
        Row(Modifier.fillMaxWidth().padding(top=7.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
            site.hours.forEachIndexed{i,h->
                val time=timeLabel(h.time,zone)
                Column(Modifier.weight(1f).clip(capsule).clickable{onHour(i)}.semantics{contentDescription="$time · ${chance(h.chance)}"},
                    horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.fillMaxWidth().height(45.dp).background(ink.copy(.09f),capsule),contentAlignment=Alignment.BottomCenter){
                        if(h.chance>=0)Box(Modifier.fillMaxWidth().fillMaxHeight(max(.06f,h.chance/100f)).background(if(i==hour)ink else ink.copy(.52f),capsule))
                    }
                    Heavy(if(i%2==0)time.take(2) else " ",10,color=ink)
                }
            }
        }
    }
}

@Composable fun Radar(m:Model){
    val home=remember(m.place.key){World.at(m.place)}
    val zone=m.data?.zone?:ZoneOffset.UTC
    var camera by remember{mutableStateOf(Camera(home,8.0))}
    var pin by remember{mutableStateOf(home)}
    var layer by rememberSaveable{mutableIntStateOf(if(m.sample)1 else 0)}
    var autoSelect by rememberSaveable{mutableStateOf(!m.sample)}
    var fallback by rememberSaveable{mutableStateOf(false)}
    var refresh by remember{mutableIntStateOf(0)}
    val externalRefresh = m.refreshVersion
    var previousRefresh by remember{mutableIntStateOf(externalRefresh)}
    var expanded by remember{mutableStateOf(false)}
    var playing by remember{mutableStateOf(false)}
    LaunchedEffect(externalRefresh){
        if(previousRefresh!=externalRefresh){
            previousRefresh=externalRefresh
            playing=false
            refresh++
        }
    }
    var scans by remember{mutableStateOf<List<Scan>>(emptyList())}
    var index by remember{mutableIntStateOf(0)}
    var hour by remember{mutableIntStateOf(0)}
    var opacity by remember{mutableFloatStateOf(.82f)}
    var basemap by remember{mutableStateOf<Boolean?>(null)}
    var rainReady by remember{mutableStateOf<Boolean?>(null)}
    var coverage by remember{mutableStateOf<Boolean?>(null)}
    var scanError by remember{mutableStateOf(false)}
    var forecastError by remember{mutableStateOf(false)}
    var labels by rememberSaveable{mutableStateOf(true)}
    var intensity by rememberSaveable{mutableFloatStateOf(.94f)}
    var sampledAt by remember{mutableStateOf(camera)}
    var loading by remember{mutableStateOf(false)}
    var points by remember{mutableStateOf<List<Site>>(emptyList())}
    var detail by remember{mutableStateOf<Site?>(null)}
    var detailError by remember{mutableStateOf(false)}
    val rain=layer==0
    val tick=haptics.current
    val scan=scans.getOrNull(index)
    val frameCount=if(rain)scans.size else points.firstOrNull()?.hours?.size?:0
    val pos=if(rain)index else hour
    val instant=if(rain)scan?.time else points.firstOrNull()?.hours?.getOrNull(hour)?.time
    fun seek(i:Int){
        if(rain){if(i!=index)rainReady=null;index=i}else hour=i
    }
    LaunchedEffect(coverage,scanError,rainReady,autoSelect){
        if(autoSelect && rain && camera.focus==home && (coverage==false || scanError || rainReady==false)){
            autoSelect=false
            fallback=true
            playing=false
            layer=4
        }
    }
    LaunchedEffect(refresh,rain){
        if(!rain || m.sample)return@LaunchedEffect
        while(isActive){
            scanError=false
            try{
                val list=withContext(Dispatchers.IO){history()}
                val previous=if(index==scans.lastIndex)null else scans.getOrNull(index)?.time
                scans=list
                index=list.indexOfFirst{it.time==previous}.takeIf{it>=0}?:list.lastIndex
            }catch(e:CancellationException){throw e}
            catch(_:Exception){scanError=true;playing=false}
            delay(600000)
        }
    }
    LaunchedEffect(camera,rain,refresh){
        forecastError=false
        loading=false
        if(rain)return@LaunchedEffect
        val view=camera
        loading=true
        delay(430)
        val coords=gridPoints(view)
        try{
            points=if(m.sample)samples(coords,requireNotNull(m.data)) else withContext(Dispatchers.IO){fetchField(view,refresh>0)}
            sampledAt=view
        }catch(e:CancellationException){throw e}
        catch(_:Exception){forecastError=true;playing=false;points=emptyList()}
        finally{if(isActive)loading=false}
    }
    LaunchedEffect(pin,refresh){
        detail=null
        detailError=false
        delay(220)
        try{
            detail=if(m.sample)samples(listOf(pin),requireNotNull(m.data)).first()
                else withContext(Dispatchers.IO){pointForecast(listOf(pin)).first()}
        }catch(e:CancellationException){throw e}
        catch(_:Exception){detailError=true}
    }
    LaunchedEffect(playing,pos,frameCount,rainReady,rain){
        if(playing && frameCount>1 && (!rain || rainReady!=null)){
            if(rain && rainReady==false){playing=false;return@LaunchedEffect}
            delay(if(pos==frameCount-1)1400 else 850)
            seek((pos+1)%frameCount)
        }
    }
    val gestures=Modifier.pointerInput(home){
        awaitEachGesture{
            val down=awaitFirstDown(requireUnconsumed=false)
            var moved=false
            do{
                val event=awaitPointerEvent()
                val pan=event.calculatePan()
                val factor=event.calculateZoom()
                if(event.changes.size>1 || event.changes.any{(it.position-down.position).getDistance()>viewConfiguration.touchSlop})moved=true
                if(moved){
                    playing=false
                    val point=event.calculateCentroid(false)
                    val side=size.width.toFloat()
                    var next=camera.copy(focus=camera.point(-pan.x/side,-pan.y/side))
                    if(factor.isFinite() && factor>0 && factor!=1f && point.isSpecified && point.x.isFinite() && point.y.isFinite())
                        next=next.magnify(factor,point.x/side-.5f,point.y/side-.5f)
                    camera=next
                }
                event.changes.forEach{it.consume()}
            }while(event.changes.any{it.pressed})
            if(!moved){
                pin=camera.point(down.position.x/size.width-.5f,down.position.y/size.height-.5f)
                playing=false
                hour=0
                tick()
            }
        }
    }
    val panel:@Composable ()->Unit={
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Heavy(m.place.name,20,Modifier.weight(1f),lines=2)
            IconButton({playing=false;refresh++}){Icon(Icons.Default.Refresh,"Refresh weather layers")}
            IconButton({camera=Camera(home,8.0);pin=home;playing=false;hour=0}){Icon(Icons.Default.MyLocation,"Recenter")}
            IconButton({expanded=!expanded}){Icon(if(expanded)Icons.Default.FullscreenExit else Icons.Default.Fullscreen,if(expanded)"Close large map" else "Expand map")}
        }
        Seg(layers,if(layer==4)0 else layer){autoSelect=false;fallback=false;playing=false;layer=it}
        if(layer==0 || layer==4){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                TextButton({autoSelect=false;fallback=false;playing=false;layer=0}){Text(if(rain)"✓ Radar history" else "Radar history")}
                TextButton({autoSelect=false;fallback=false;playing=false;layer=4}){Text(if(!rain)"✓ Rain chance" else "Rain chance")}
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(32.dp)).background(cs.surfaceContainerHigh)){
            Box(Modifier.fillMaxSize().then(gestures).semantics{contentDescription="Map · Tap for local forecast"}){
                Tiles(camera,"",1f,refresh){ok,_->basemap=ok}
                if(rain && scan!=null){
                    Tiles(camera,"coverage",.38f,refresh){_,covered->coverage=covered}
                    Tiles(camera,scan.path,opacity,refresh){ok,_->rainReady=ok}
                }else if(!rain){
                    val offset=camera.project(sampledAt.focus)
                    val scale=(sampledAt.span/camera.span).toFloat()
                    if(scale in .35f..3f)Box(Modifier.fillMaxSize().graphicsLayer{
                        translationX=offset.x*size.width
                        translationY=offset.y*size.height
                        scaleX=scale
                        scaleY=scale
                    }){
                        key(layer){WeatherField(points,hour,layer,m,labels,intensity)}
                    }
                }
                val accent=cs.primary
                val ink=cs.onPrimary
                Canvas(Modifier.fillMaxSize()){
                    val city=center+camera.project(home)*size.width
                    val target=center+camera.project(pin)*size.width
                    drawCircle(Color.White,7.dp.toPx(),city)
                    drawCircle(Color(0xff1463cc),5.dp.toPx(),city)
                    if(pin!=home){
                        drawCircle(accent,12.dp.toPx(),target)
                        drawCircle(ink,7.dp.toPx(),target)
                        drawCircle(accent,3.dp.toPx(),target)
                    }
                }
            }
            if(pin!=home){
                val h=detail?.hours?.getOrNull(hour)
                val note=when{
                    detailError->"Point forecast unavailable"
                    h==null->"Loading point…"
                    else->"Pin · ${timeLabel(h.time,zone)} · "+when(layer){
                        2->"${h.clouds}% cloud"
                        3->"${m.wind(h.wind)} ${direction(h.bearing)}"
                        else->"${m.temp(h.temp)} · ${chance(h.chance)} rain"
                    }
                }
                Heavy(note,13,Modifier.align(Alignment.TopCenter).padding(top=8.dp).background(cs.primary,capsule).padding(horizontal=10.dp,vertical=6.dp),cs.onPrimary)
            }
            val stamp=instant?.let{timeLabel(it,zone)}?:"—"
            val badge=if(rain)"Radar" else if(layer==4)"Rain forecast" else "Forecast"
            if(pin==home)Heavy("$badge  $stamp",14,Modifier.padding(10.dp).background(cs.surface.copy(.94f),capsule).padding(horizontal=12.dp,vertical=7.dp),cs.onSurface)
            if(rain)Column(Modifier.align(Alignment.CenterEnd).padding(end=6.dp).background(cs.surface.copy(.94f),capsule)){
                IconButton({camera=camera.magnify(2f,0f,0f);playing=false},enabled=camera.zoom<12){Icon(Icons.Default.Add,"Zoom in")}
                IconButton({camera=camera.magnify(.5f,0f,0f);playing=false},enabled=camera.zoom>3){Icon(Icons.Default.Remove,"Zoom out")}
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(cs.surface.copy(.92f)).padding(horizontal=15.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.fillMaxWidth(.22f)){
                    Heavy(scaleText(camera,m.miles),10)
                    Box(Modifier.fillMaxWidth().height(2.dp).background(cs.onSurface))
                }
                Spacer(Modifier.weight(1f))
                Heavy("© OpenStreetMap contributors",10)
            }
            if(basemap==null || (rain && scan!=null && rainReady==null) || (!rain && points.isEmpty() && !forecastError))
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp))
            if(!rain && loading && points.isNotEmpty())LinearProgressIndicator(Modifier.align(Alignment.BottomCenter).fillMaxWidth())
            val error=when{
                m.sample && rain->"Sample mode · No radar history"
                rain && scanError->"Radar update failed"
                rain && rainReady==false->"Radar tile unavailable"
                !rain && forecastError->"Forecast layer unavailable"
                basemap==false->"Some map tiles unavailable"
                rain && coverage==false->"No radar coverage at center"
                else->null
            }
            if(error!=null)Heavy(error,12,Modifier.align(Alignment.BottomCenter).padding(bottom=37.dp).background(cs.errorContainer,capsule).padding(9.dp),cs.onErrorContainer)
        }
        Row(Modifier.fillMaxWidth().padding(top=8.dp).background(cs.surfaceContainer,tile).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
            FilledIconButton({playing=!playing;tick()},enabled=frameCount>1){
                Icon(if(playing)Icons.Default.Pause else Icons.Default.PlayArrow,if(playing)"Pause" else "Play timeline")
            }
            Slider(pos.toFloat(),{playing=false;seek(it.roundToInt())},Modifier.weight(1f),enabled=frameCount>1,
                valueRange=0f..max(1,frameCount-1).toFloat(),steps=max(0,frameCount-2))
            TextButton({playing=false;seek(if(rain)max(0,frameCount-1) else 0)},enabled=frameCount>0){Text(if(rain)"Latest" else "Now")}
        }
        if(pin!=home && instant!=null)Sub((if(rain)"Radar" else "Map forecast")+" · "+timeLabel(instant,zone))
        if(rain){
            Row(Modifier.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                Sub("Light")
                Box(Modifier.weight(1f).padding(horizontal=9.dp).height(10.dp).background(Brush.horizontalGradient(rainColors),capsule))
                Sub("Heavy")
            }
            Sub("RainViewer · Past radar · ${zone.id}")
            if(coverage==false || scanError)TextButton({autoSelect=false;fallback=false;playing=false;layer=4}){Text("Show rain chance instead")}
            Sub("Shaded areas lack coverage. Zooming closer enlarges the radar pixels.")
            Row(verticalAlignment=Alignment.CenterVertically){
                Heavy("Opacity ${(opacity*100).roundToInt()}%",14)
                Slider(opacity,{opacity=it},Modifier.weight(1f).padding(start=12.dp),valueRange=.15f..1f)
            }
        }else{
            val units=when(layer){1->if(m.fahrenheit)"°F" else "°C";2->"cloud cover %";4->"rain chance %";else->if(m.miles)"mph" else "km/h"}
            Row(verticalAlignment=Alignment.CenterVertically){
                Sub("12h forecast · $units · ${zone.id}",Modifier.weight(1f))
                IconButton({camera=camera.magnify(.5f,0f,0f);playing=false},enabled=camera.zoom>3){Icon(Icons.Default.Remove,"Zoom out")}
                IconButton({camera=camera.magnify(2f,0f,0f);playing=false},enabled=camera.zoom<12){Icon(Icons.Default.Add,"Zoom in")}
            }
            ForecastScale(layer,m)
            Row(verticalAlignment=Alignment.CenterVertically){
                Icon(Icons.Default.Layers,"Layer opacity")
                Slider(intensity,{intensity=it},Modifier.weight(1f).padding(horizontal=8.dp),valueRange=.15f..1f)
                TextButton({labels=!labels}){Text(if(labels)"Hide values" else "Show values")}
            }
            Sub(when(layer){
                1->"Temperature shading · Lines every "+(if(m.fahrenheit)"3.6°F" else "2°C")
                2->"Brighter areas have more cloud cover."
                3->"Arrows show where the wind is blowing."
                else->"Shading shows precipitation probability."
            })
            if(layer==4 && fallback && camera.focus==home)Sub("Radar unavailable here · Showing forecast probability.")
            Sub("Illustrated forecast from 25 model points · Tap for local values.")
        }
        Sub("Tap to inspect a point · Pinch to zoom")
        detail?.let{site->PinDetails(m,site,hour,zone,pin==home){hour=it;playing=false}}
            ?:if(detailError)TextButton({refresh++}){Text("Retry point forecast")} else LinearProgressIndicator(Modifier.fillMaxWidth())
        Source("© OpenStreetMap contributors","https://www.openstreetmap.org/copyright")
        Source("RainViewer","https://www.rainviewer.com/")
        Source("Open-Meteo","https://open-meteo.com/")
    }
    if(expanded){
        Dialog(onDismissRequest={expanded=false},properties=DialogProperties(usePlatformDefaultWidth=false)){
            Surface(Modifier.fillMaxSize()){
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp)){panel()}
            }
        }
    }else panel()
}

@Composable fun RadarPreview(m:Model,w:Weather){
    val camera=remember(m.place.key){Camera(World.at(m.place),8.0)}
    var forecast by remember{mutableStateOf<List<Site>>(emptyList())}
    var frame by remember{mutableStateOf<Scan?>(null)}
    var error by remember{mutableStateOf(false)}
    var ready by remember{mutableStateOf<Boolean?>(null)}
    var coverage by remember{mutableStateOf<Boolean?>(null)}
    var base by remember{mutableStateOf<Boolean?>(null)}
    LaunchedEffect(w.stamp,m.refreshVersion){
        if(m.sample)return@LaunchedEffect
        while(isActive){
            try{
                frame=withContext(Dispatchers.IO){history().last()}
                error=false
            }catch(e:CancellationException){throw e}
            catch(_:Exception){error=true}
            delay(600000)
        }
    }
    val fallback=coverage==false || error || ready==false
    LaunchedEffect(fallback,w.stamp,frame?.time,m.refreshVersion){
        if(fallback && !m.sample){
            try{forecast=withContext(Dispatchers.IO){fetchField(camera)}}
            catch(e:CancellationException){throw e}
            catch(_:Exception){forecast=emptyList()}
        }
    }
    val showing=fallback && forecast.isNotEmpty()
    Section(if(showing)"Rain forecast" else "Rain radar"){
        FilledTonalButton({m.request=2}){
            RadarGlyph(Modifier.size(20.dp),cs.onSecondaryContainer,false)
            Text("  Explore")
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(184.dp).clip(RoundedCornerShape(32.dp)).background(cs.surfaceContainer)
        .springTap{m.request=2},contentAlignment=Alignment.Center){
        val side=maxWidth
        Box(Modifier.requiredSize(side)){
            Tiles(camera,"",1f,m.refreshVersion){ok,_->base=ok}
            frame?.let{
                Tiles(camera,"coverage",if(showing)0f else .38f,m.refreshVersion){_,covered->coverage=covered}
                Tiles(camera,it.path,if(showing)0f else .86f,m.refreshVersion){ok,_->ready=ok}
            }
            if(showing)WeatherField(forecast,0,4,m,true,.92f,compact=true)
        }
        Box(Modifier.size(17.dp).background(cs.primary,CircleShape).border(3.dp,Color.White,CircleShape))
        val status=when{
            m.sample->"Sample · ${m.place.name}"
            showing->"Forecast · "+timeLabel(forecast.first().hours.first().time,w.zone)
            error || ready==false || base==false->"Map unavailable"
            coverage==false->"Outside radar coverage"
            ready==true->frame?.let{"Radar · "+timeLabel(it.time,w.zone)}?:"Loading"
            else->"Loading radar…"
        }
        Heavy(status,13,Modifier.align(Alignment.TopStart).padding(12.dp).background(cs.surface,capsule).padding(horizontal=12.dp,vertical=6.dp),cs.onSurface)
        Heavy(if(showing)"© OpenStreetMap contributors · Open-Meteo" else "© OpenStreetMap contributors · RainViewer",11,Modifier.align(Alignment.BottomEnd).background(cs.surface.copy(.92f),tile).padding(horizontal=9.dp,vertical=4.dp),cs.onSurface)
    }
    Sub(if(showing)"Radar unavailable here · Showing forecast probability." else "Shading marks missing coverage. Blank areas may have no data.")
}
