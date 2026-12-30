package com.flux.weather

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.*
import kotlin.math.*
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.CachePolicy
import coil.request.SuccessResult
import java.io.File
import androidx.core.graphics.drawable.toBitmap

class Model(app:Application):AndroidViewModel(app) {
    val store=Store(app)
    private val prefs=store.prefs
    var cities by mutableStateOf(store.places())
    var home by mutableStateOf(store.home())
    var alerts by mutableStateOf(store.alerts())
    var place by mutableStateOf(home)
    var data by mutableStateOf(store.cached(place))
    var refreshVersion by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
    var error by mutableStateOf(false)
    var sheet by mutableStateOf("")
    var message by mutableStateOf("")
    var tab by mutableIntStateOf(0)
    var request by mutableStateOf<Int?>(null)
    var vibrate by mutableStateOf(prefs.getBoolean("vibrate",true))
    var daily by mutableStateOf(prefs.getBoolean("daily",false))
    var morning by mutableIntStateOf(prefs.getInt("morning",8))
    var theme by mutableIntStateOf(prefs.getInt("theme",0))
    var fahrenheit by mutableStateOf(prefs.getBoolean("f",false))
    var miles by mutableStateOf(prefs.getBoolean("miles",false))
    var motion by mutableStateOf(prefs.getBoolean("motion",true))
    var extra by mutableStateOf(prefs.getBoolean("extra",true))
    internal var cardOrder by mutableStateOf(orderedCards(prefs.getString("cardOrder","").orEmpty()))
    internal var hiddenCards by mutableStateOf(prefs.getStringSet("hiddenCards",emptySet()).orEmpty().toSet())
    internal var wideCards by mutableStateOf(prefs.getStringSet("wideCards",emptySet()).orEmpty().toSet())
    internal fun saveCards(){
        prefs.edit().putString("cardOrder",cardOrder.joinToString(","){it.name})
            .putStringSet("hiddenCards",hiddenCards).putStringSet("wideCards",wideCards)
            .putBoolean("extra",extra).apply()
    }
    var dynamic by mutableStateOf(prefs.getBoolean("paletteV2",true))
    var rain by mutableStateOf(prefs.getBoolean("rain",false))
    var dust by mutableStateOf(prefs.getBoolean("dust",false))
    var sample by mutableStateOf(false)
    private var job:Job?=null
    var photo by mutableStateOf(prefs.getString("avatar",null)?.let{File(app.filesDir,it)}?.takeIf{it.isFile})
        private set
    var photoBusy by mutableStateOf(false)
        private set

    fun changePhoto(uri:android.net.Uri?){
        if(photoBusy)return
        photoBusy=true
        viewModelScope.launch{
            try{
                val old=photo
                val saved=withContext(Dispatchers.IO){
                    val context=store.context
                    val next=uri?.let{
                        val request=ImageRequest.Builder(context).data(it).size(512,512)
                            .allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED)
                            .diskCachePolicy(CachePolicy.DISABLED).build()
                        val result=context.imageLoader.execute(request) as? SuccessResult?:kotlin.error("Photo unavailable")
                        val bitmap=result.drawable.toBitmap()
                        val file=File.createTempFile("avatar-", ".png",context.filesDir)
                        try{
                            file.outputStream().use{out->check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))}
                        }catch(e:Exception){file.delete();throw e}
                        file
                    }
                    if(!prefs.edit().putString("avatar",next?.name).commit()){
                        next?.delete()
                        kotlin.error("Photo not saved")
                    }
                    old?.delete()
                    next
                }
                photo=saved
            }catch(e:CancellationException){throw e}
            catch(_:Exception){message="Couldn’t save that photo. Try another image."}
            finally{photoBusy=false}
        }
    }

    fun temp(value:Double)=degree(value,fahrenheit)
    fun wind(value:Double)=speed(value,miles)
    fun save(){
        prefs.edit().putBoolean("daily",daily).putBoolean("vibrate",vibrate).putInt("morning",morning).putInt("theme",theme).putBoolean("f",fahrenheit).putBoolean("miles",miles)
            .putBoolean("motion",motion).putBoolean("extra",extra).putBoolean("paletteV2",dynamic)
            .putBoolean("rain",rain).putBoolean("dust",dust).apply()
        WeatherWidget.updateAll(store.context)
        schedule(store.context)
    }
    private val previews=mutableStateMapOf<String,Weather>()
    fun preview(p:Place)=if(place.key==p.key)data else previews[p.key]
    suspend fun loadPreview(p:Place){
        if(place.key==p.key)return
        if(sample){
            val demo=example()
            previews[p.key]=demo.copy(temp=16.0,code=0,hours=demo.hours.map {
                it.copy(temp=it.temp-6,wind=it.wind+5,rain=it.rain/3,code=0)
            })
            return
        }
        val old=previews[p.key]?:withContext(Dispatchers.IO){store.cached(p)}
        fun updatePreview(reading:Weather){
            if(cities.any{it.key==p.key} && reading.stamp >= (previews[p.key]?.stamp ?: 0L))
                previews[p.key]=reading
        }
        if(old!=null)updatePreview(old)
        if(!busy && System.currentTimeMillis()-(old?.stamp?:0) !in 0L..600000L){
            try{updatePreview(withContext(Dispatchers.IO){store.refresh(p)})}
            catch(e:CancellationException){throw e}
            catch(_:Exception){}
        }
    }
    fun choose(p:Place){
        if(cities.none { it.key==p.key }){
            if(cities.size>=16){ message="Remove a city before saving another.";return }
            cities=cities+p
        } else cities=cities.map { if(it.key==p.key) p else it }
        data?.let{previews[place.key]=it}
        place=p
        if(!sample)persist()
        sheet=""
        request=0
        refresh()
    }
    fun setMainCity(p:Place){
        home=p
        choose(p)
    }
    fun notifyFor(p:Place){
        alerts=p
        persist()
    }
    fun move(i:Int,delta:Int){
        if(i !in cities.indices || i+delta !in cities.indices)return
        cities=cities.toMutableList().apply{add(i+delta,removeAt(i))}
        persist()
    }
    private fun persist(){
        if(sample)return
        prefs.edit().putString("places",org.json.JSONArray(cities.map{it.json()}).toString())
            .putString("current",place.key).putString("home",home.key).putString("alerts",alerts.key).apply()
        WeatherWidget.updateAll(store.context)
    }
    fun remove(p:Place){
        if(cities.size==1)return
        previews.remove(p.key)
        cities=cities.filterNot { it.key==p.key }
        if(p.key==home.key)home=cities.first()
        if(p.key==alerts.key)alerts=home
        if(!sample)prefs.edit().remove(p.key).apply()
        if(p.key==place.key)choose(home) else persist()
    }
    fun refreshAll() {
        if(busy)return
        val selected = place
        val targets = listOf(selected) + cities.filterNot { it.key==selected.key }
        refreshVersion++
        resetRadarCache()
        busy = true
        error = false
        job = viewModelScope.launch {
            try {
                if(BuildConfig.DEBUG && sample) {
                    data=example()
                    delay(2600)
                    return@launch
                }
                val limit = kotlinx.coroutines.sync.Semaphore(3)
                val results = targets.map { target ->
                    async {
                        limit.acquire()
                        try {
                            val updated = withContext(Dispatchers.IO){store.refresh(target)}
                            if(target.key==selected.key)data=updated
                            if(cities.any{it.key==target.key})previews[target.key]=updated
                            if(target.key==home.key)WeatherWidget.updateAll(store.context)
                            true
                        } catch(e:CancellationException){throw e}
                        catch(_:Exception){
                            if(target.key==selected.key)error=true
                            false
                        } finally { limit.release() }
                    }
                }.awaitAll()
                val failed = results.count { !it }
                if(failed>0)message="Couldn’t refresh $failed of ${targets.size} cities"
            } finally { if(isActive)busy=false }
        }
    }

    fun refresh(force:Boolean=false){
        job?.cancel()
        error=false
        busy=false
        val target=place
        if(BuildConfig.DEBUG && sample){data=example();return}
        data=listOfNotNull(store.cached(target),previews[target.key]).maxByOrNull{it.stamp}
        if(!force && System.currentTimeMillis()-(data?.stamp?:0) in 0L..600000L)return
        job=viewModelScope.launch {
            busy=true
            try {
                data=withContext(Dispatchers.IO){store.refresh(target)}
                WeatherWidget.updateAll(store.context)
            } catch(e:CancellationException){throw e}
            catch(e:Exception){error=true}
            finally { if(isActive)busy=false }
        }
    }
}

// Only selected by the debug emulator test intent. Never stored in the weather cache.
internal fun example():Weather {
    val zone=ZoneId.of("Asia/Baghdad")
    val start=LocalDate.now(zone)
    val hours=(-24 until 240).map{i->
        val t=start.atStartOfDay().plusHours(i.toLong())
        val sun=sin((t.hour-6)*PI/12).coerceAtLeast(0.0)
        val rain=if(t.hour in 16..18)65 else (t.hour%5)*10
        Hour(t,14+8*sun+sin(i/19.0),rain,14+5*sin(i*.45),if(rain>50)61 else 2,t.hour in 7..17,
            HourlyConditions(73-30*sun,13+8*sun,7+4*sun,4*sun,1010+3*cos(i*.2),12+5*sin(i*.5),
                if(rain>50)1.5 else 0.0,58+25*cos(i*.4),22.0,36.0,10.0,21+6*cos(i*.6),
                38+11*cos(i*.25),9+5*sin(i*.3),6+2*sin(i*.3)))
    }
    val days=List(10){ i->val date=start.plusDays(i.toLong())
        Day(date,24.0-i%4,12.0+i%3,listOf(2,0,61,3,1)[i%5],10+i%4*15,
            date.atTime(7,5).toString(),date.atTime(17,6).toString(),4.0,21.0)}
    return Weather(start.atTime(12,0).atZone(zone).toInstant().toEpochMilli(),zone,22.0,21.0,2,false,14.0,310,43,1010,12.0,hours,days,Air(38,8,5,"PM2.5"),
        List(8){i->RainStep(start.atTime(12,0).plusMinutes((i+1)*15L),0.0)})
}
