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

// Reuse recent frame tiles across the preview, playback and nearby pans.
private val radarTiles=object:android.util.LruCache<String,Bitmap>(12*1024*1024){
    override fun sizeOf(key:String,value:Bitmap)=value.byteCount
}
private fun rainTile(path:String,key:String):Bitmap{
    val coverage=path=="coverage"
    require(coverage || path.matches(Regex("/v2/radar/[0-9a-zA-Z_-]+")))
    val url=if(coverage)"https://tilecache.rainviewer.com/v2/coverage/0/256/$key/0/0_0.png"
        else "https://tilecache.rainviewer.com$path/256/$key/2/1_1.png"
    val cacheKey=if(coverage)url+"-"+System.currentTimeMillis()/3600000 else url
    radarTiles.get(cacheKey)?.let{return it}
    val bytes=download(url)
    return requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size)).also{radarTiles.put(cacheKey,it)}
}

private class Grid(p:Place,val z:Int){
    val n=1 shl z
    val x=(p.lon+180)/360*n
    val y=(1-asinh(tan(Math.toRadians(p.lat.coerceIn(-85.0,85.0))))/PI)/2*n
    fun lat(d:Double)=Math.toDegrees(atan(sinh(PI*(1-2*(y+d)/n))))
    fun lon(d:Double)=((x+d)*360/n+360)%360-180
    fun offset(p:Place):Offset{
        val city=Grid(p,z)
        val dx=city.x-x
        return Offset((dx-n*round(dx/n)).toFloat(),(city.y-y).toFloat())
    }
    suspend fun map(cache:File,path:String=""):ImageBitmap{
        val bitmap=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888)
        val canvas=android.graphics.Canvas(bitmap)
        for(i in x.roundToInt()-1..x.roundToInt())for(j in y.roundToInt()-1..y.roundToInt()){
            if(j !in 0 until n)continue
            currentCoroutineContext().ensureActive()
            val key="$z/${(i+n)%n}/$j"
            val file=File(cache,"osm-"+key.replace('/','-')+".png")
            val tile=if(path.isNotEmpty())rainTile(path,key) else {
                val cached=if(file.exists())BitmapFactory.decodeFile(file.path) else null
                if(cached!=null && System.currentTimeMillis()-file.lastModified()<7*86400000L)cached
                else try{
                    val bytes=download("https://tile.openstreetmap.org/$key.png")
                    val decoded=requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
                    val tmp=File.createTempFile("osm",".png",cache)
                    try{tmp.writeBytes(bytes);tmp.renameTo(file)}finally{tmp.delete()}
                    decoded
                }catch(e:Exception){cached?:throw e}
            }
            canvas.drawBitmap(requireNotNull(tile),((i-x+.5)*256).roundToInt().toFloat(),((j-y+.5)*256).roundToInt().toFloat(),null)
        }
        return bitmap.asImageBitmap()
    }
}
private data class Frame(val time:Long,val path:String="",val temps:List<Double> = emptyList(),val clouds:List<Int> = emptyList())
private fun frames(g:Grid,rain:Boolean):List<Frame>{
    if(rain){
        val a=getJson("https://api.rainviewer.com/public/weather-maps.json").getJSONObject("radar").getJSONArray("past")
        return List(a.length()){a.getJSONObject(it).let{Frame(it.getLong("time"),it.getString("path"))}}
    }
    val lat=(0..8).joinToString(","){g.lat((it/3-1)*.32).toString()}
    val lon=(0..8).joinToString(","){g.lon((it%3-1)*.32).toString()}
    val a=JSONArray(download("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&hourly=temperature_2m,cloud_cover&forecast_hours=12&timeformat=unixtime").toString(Charsets.UTF_8))
    val points=List(9){a.getJSONObject(it).getJSONObject("hourly")}
    return List(12){i->Frame(points[0].getJSONArray("time").getLong(i),temps=points.map{it.getJSONArray("temperature_2m").getDouble(i)},clouds=points.map{it.getJSONArray("cloud_cover").getInt(i)})}
}
@Composable fun Radar(m:Model){
    var layer by rememberSaveable{mutableIntStateOf(0)}
    var z by rememberSaveable{mutableIntStateOf(7)}
    var mapCenter by remember(m.place.key){mutableStateOf(m.place)}
    var shift by remember{mutableStateOf(Offset.Zero)}
    var zoom by remember{mutableFloatStateOf(1f)}
    var refresh by remember{mutableIntStateOf(0)}
    val tick=haptics.current
    val cache=LocalContext.current.cacheDir
    Section(m.place.name){
        IconButton({if(z>3){z--;tick()}},enabled=z>3){Icon(Icons.Default.Remove,"Zoom out")}
        IconButton({if(z<7){z++;tick()}},enabled=z<7){Icon(Icons.Default.Add,"Zoom in")}
        IconButton({mapCenter=m.place;z=7;tick()}){Icon(Icons.Default.MyLocation,"Recenter on ${m.place.name}")}
        IconButton({refresh++}){Icon(Icons.Default.Refresh,"Refresh map")}
    }
    Seg(listOf("Rain","Temperature","Clouds"),layer){layer=it}
    if(m.sample){Sub("Live maps are disabled in preview mode.");return}
    val grid=remember(z,refresh,mapCenter){Grid(mapCenter,z)}
    Sub(if(mapCenter==m.place)"Drag or pinch to explore · Dot marks ${m.place.name}" else
        String.format(Locale.US,"%.2f°, %.2f°  ·  Zoom %d",mapCenter.lat,mapCenter.lon,z))
    val map by produceState<Result<ImageBitmap>?>(null,grid){
        value=null;value=withContext(Dispatchers.IO){runCatching{grid.map(cache)}}
    }
    key(grid,layer==0){
        val mask by produceState<ImageBitmap?>(null){
            if(layer==0)value=withContext(Dispatchers.IO){runCatching{grid.map(cache,"coverage")}.getOrNull()}
        }
        var data by remember{mutableStateOf<List<Frame>?>(null)}
        var pos by remember{mutableIntStateOf(0)}
        var play by remember{mutableStateOf(false)}
        LaunchedEffect(Unit){
            val list=withContext(Dispatchers.IO){runCatching{frames(grid,layer==0)}.getOrDefault(emptyList())}
            pos=if(layer==0)list.lastIndex.coerceAtLeast(0) else 0
            data=list
        }
        val frame=data?.getOrNull(pos)
        val images=remember{java.util.concurrent.ConcurrentHashMap<String,ImageBitmap>()}
        var overlay by remember(frame){mutableStateOf<Result<ImageBitmap>?>(null)}
        LaunchedEffect(frame,play){
            if(frame!=null){
                if(layer==0&&overlay==null){
                    delay(220)
                    overlay=withContext(Dispatchers.IO){runCatching{images[frame.path]?:grid.map(cache,frame.path).also{images[frame.path]=it}}}
                }
                if(play){
                    delay(1300)
                    pos=(pos+1)%data!!.size
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(tile).background(cs.surfaceContainer)
            .pointerInput(grid){
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed=false)
                    do {
                        val event=awaitPointerEvent()
                        val factor=event.calculateZoom()
                        if(factor.isFinite())zoom=(zoom*factor).coerceIn(.5f,2f)
                        shift+=event.calculatePan()
                        event.changes.forEach{it.consume()}
                    }while(event.changes.any{it.pressed})
                    if(shift.getDistance()>viewConfiguration.touchSlop){
                        val dx=(-shift.x/size.width/zoom).toDouble()
                        val dy=(-shift.y/size.height/zoom).toDouble()
                        mapCenter=Place("Map center",grid.lat(dy).coerceIn(-85.0,85.0),grid.lon(dx))
                    }
                    z=(z+log2(zoom.toDouble()).roundToInt()).coerceIn(3,7)
                    shift=Offset.Zero
                    zoom=1f
                }
            },contentAlignment=Alignment.Center){
            Box(Modifier.fillMaxSize().graphicsLayer{
                translationX=shift.x;translationY=shift.y;scaleX=zoom;scaleY=zoom
            },contentAlignment=Alignment.Center){
            map?.getOrNull()?.let{Image(it,"Map around ${mapCenter.name}",Modifier.fillMaxSize())}
            mask?.let{Image(it,"Outside radar coverage",Modifier.fillMaxSize(),alpha=.40f)}
            overlay?.getOrNull()?.let{Image(it,"Precipitation",Modifier.fillMaxSize())}
            if(layer!=0&&frame!=null){
                Column(Modifier.fillMaxSize().padding(5.dp),verticalArrangement=Arrangement.SpaceAround){
                    repeat(3){r->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceAround){
                        repeat(3){c->
                            val i=r*3+c
                            val fraction=if(layer==1)((frame.temps[i]+10)/55.0).toFloat() else frame.clouds[i]/100f
                            val tone=lerp(Color(0xff234a92),if(layer==1) Color(0xffb53624) else Color(0xff484756),fraction.coerceIn(0f,1f))
                            val tint by animateColorAsState(tone,tween(if(animations.current)300 else 0),label="Forecast point")
                            Heavy(if(layer==1)m.temp(frame.temps[i]) else chance(frame.clouds[i]),15,
                                Modifier.border(if(i==4)3.dp else 1.dp,Color.White,capsule).background(tint,capsule).padding(10.dp),Color.White)
                        }
                    }}
                }
            }else{
                val delta=grid.offset(m.place)
                Canvas(Modifier.fillMaxSize()){
                    val point=this.center+delta*size.width
                    drawCircle(Color.White,9.dp.toPx(),point)
                    drawCircle(ink,6.dp.toPx(),point)
                }
            }
            }
            if(map==null||data==null||(layer==0&&frame!=null&&overlay==null))CircularProgressIndicator()
        }
        if(map?.isFailure==true||data?.isEmpty()==true||overlay?.isFailure==true)
            Text("Map or layer unavailable. Check the connection and refresh.",color=cs.error)
        frame?.let{
            val time=Instant.ofEpochSecond(it.time).atZone(m.data?.zone?:ZoneOffset.UTC)
            Row(Modifier.fillMaxWidth().padding(top=10.dp).background(cs.surfaceContainer,tile).padding(9.dp),verticalAlignment=Alignment.CenterVertically){
                FilledIconButton({play=!play;tick()}){Icon(if(play)Icons.Default.Pause else Icons.Default.PlayArrow,"Play or pause")}
                Spacer(Modifier.width(6.dp))
                Heavy(time.format(DateTimeFormatter.ofPattern("EEE HH:mm z")),16)
                Slider(pos.toFloat(),{play=false;if(pos!=it.roundToInt())tick();pos=it.roundToInt()},Modifier.weight(1f),valueRange=0f..data!!.lastIndex.coerceAtLeast(1).toFloat(),enabled=data!!.size>1)
            }
        }
        if(data?.isNotEmpty()==true){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Heavy(if(layer==0)"Radar history" else "Next 12 hours",17,Modifier.weight(1f))
                FilledTonalButton({play=false;pos=if(layer==0)data!!.lastIndex else 0;tick()}){Text(if(layer==0)"Latest" else "Now")}
            }
        }
        if(layer==0){
            Sub(if(mask==null)"Blank areas may mean no coverage or no precipitation."
                else "Shaded areas have no radar coverage. The dot marks the selected city.")
        }else{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Sub(if(layer==1)m.temp(-10.0) else "Clear")
                Box(Modifier.padding(horizontal=10.dp).weight(1f).height(10.dp).background(Brush.horizontalGradient(listOf(Color(0xff234a92),if(layer==1)Color(0xffb53624) else Color(0xff484756))),capsule))
                Sub(if(layer==1)m.temp(45.0) else "Overcast")
            }
            Sub("Nine forecast points around the map center.")
        }
        Source("© OpenStreetMap contributors","https://www.openstreetmap.org/copyright")
        if(layer==0)Source("Radar by RainViewer","https://www.rainviewer.com/") else Source("Forecast by Open-Meteo","https://open-meteo.com/")
    }
}

@Composable fun RadarPreview(m:Model,w:Weather){
    val cache=LocalContext.current.cacheDir
    val city=m.place
    Section("Rain radar"){
        FilledTonalButton({m.request=2}){
            RadarGlyph(Modifier.size(20.dp),cs.onSecondaryContainer,false)
            Text("  Explore")
        }
    }
    if(m.sample){Sub("Live maps are disabled in preview mode.");return}
    key(city.key,w.stamp){
        var base by remember{mutableStateOf<ImageBitmap?>(null)}
        var rain by remember{mutableStateOf<ImageBitmap?>(null)}
        var coverage by remember{mutableStateOf<ImageBitmap?>(null)}
        var status by remember{mutableStateOf("Loading radar…")}
        LaunchedEffect(Unit){
            val grid=Grid(city,7)
            while(isActive){
                try{
                    if(base==null)base=withContext(Dispatchers.IO){grid.map(cache)}
                    val latest=withContext(Dispatchers.IO){frames(grid,true).last()}
                    rain=withContext(Dispatchers.IO){grid.map(cache,latest.path)}
                    status=Instant.ofEpochSecond(latest.time).atZone(w.zone).format(DateTimeFormatter.ofPattern("EEE HH:mm z"))
                    if(coverage==null)coverage=withContext(Dispatchers.IO){runCatching{grid.map(cache,"coverage")}.getOrNull()}
                }catch(e:CancellationException){throw e}
                catch(_:Exception){rain=null;status="Radar unavailable"}
                delay(600000)
            }
        }
        Box(Modifier.fillMaxWidth().height(182.dp).clip(RoundedCornerShape(32.dp)).background(cs.surfaceContainer)
            .springTap{m.request=2},contentAlignment=Alignment.Center){
            base?.let{Image(it,"Map of ${city.name}",Modifier.matchParentSize(),contentScale=ContentScale.Crop)}
            coverage?.let{Image(it,null,Modifier.matchParentSize(),contentScale=ContentScale.Crop,alpha=.4f)}
            rain?.let{Image(it,"Rain radar",Modifier.matchParentSize(),contentScale=ContentScale.Crop)}
            if(base!=null)Box(Modifier.size(17.dp).background(cs.primary,CircleShape).border(3.dp,Color.White,CircleShape))
            Heavy(status,13,Modifier.align(Alignment.TopStart).padding(12.dp).background(cs.surface,capsule).padding(horizontal=12.dp,vertical=6.dp),cs.onSurface)
            Heavy("© OpenStreetMap contributors · RainViewer",11,Modifier.align(Alignment.BottomEnd).background(cs.surface.copy(.92f),tile).padding(horizontal=9.dp,vertical=4.dp),cs.onSurface)
        }
        Sub(if(coverage==null)"Blank areas may lack coverage." else "Shading marks areas outside radar coverage.")
    }
}
