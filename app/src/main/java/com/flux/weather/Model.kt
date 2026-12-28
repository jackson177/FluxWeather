package com.flux.weather

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.*

class Model(app:Application):AndroidViewModel(app) {
    val store=Store(app)
    private val prefs=store.prefs
    var cities by mutableStateOf(store.places())
    var place by mutableStateOf(store.current())
    var data by mutableStateOf(store.cached(place))
    var busy by mutableStateOf(false)
    var error by mutableStateOf(false)
    var sheet by mutableStateOf("")
    var message by mutableStateOf("")
    var tab by mutableIntStateOf(0)
    var theme by mutableIntStateOf(prefs.getInt("theme",0))
    var fahrenheit by mutableStateOf(prefs.getBoolean("f",false))
    var miles by mutableStateOf(prefs.getBoolean("miles",false))
    var motion by mutableStateOf(prefs.getBoolean("motion",true))
    var extra by mutableStateOf(prefs.getBoolean("extra",true))
    var dynamic by mutableStateOf(prefs.getBoolean("dynamic",false))
    var rain by mutableStateOf(prefs.getBoolean("rain",false))
    var dust by mutableStateOf(prefs.getBoolean("dust",false))
    var sample by mutableStateOf(false)
    private var job:Job?=null

    fun temp(value:Double)=degree(value,fahrenheit)
    fun wind(value:Double)=speed(value,miles)
    fun save(){
        prefs.edit().putInt("theme",theme).putBoolean("f",fahrenheit).putBoolean("miles",miles)
            .putBoolean("motion",motion).putBoolean("extra",extra).putBoolean("dynamic",dynamic)
            .putBoolean("rain",rain).putBoolean("dust",dust).apply()
        WeatherWidget.updateAll(store.context)
        schedule(store.context)
    }
    fun choose(p:Place){
        if(cities.none { it.key==p.key }){
            if(cities.size>=16){ message="Remove a city before saving another.";return }
            cities=cities+p
        } else cities=cities.map { if(it.key==p.key) p else it }
        place=p
        persist()
        sheet=""
        tab=0
        refresh()
    }
    private fun persist(){
        prefs.edit().putString("places",org.json.JSONArray(cities.map{it.json()}).toString())
            .putString("current",place.key).apply()
        WeatherWidget.updateAll(store.context)
    }
    fun remove(p:Place){
        if(cities.size==1)return
        cities=cities.filterNot { it.key==p.key }
        prefs.edit().remove(p.key).apply()
        if(p.key==place.key)choose(cities.first()) else persist()
    }
    fun refresh(force:Boolean=false){
        job?.cancel()
        error=false
        busy=false
        val target=place
        if(BuildConfig.DEBUG && sample){data=example();return}
        data=store.cached(target)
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
private fun example():Weather {
    val zone=ZoneId.of("Asia/Baghdad")
    val start=LocalDate.now(zone)
    val hours=List(240){i->Hour(start.atStartOfDay().plusHours(i.toLong()),22.0-i%5,(i%5)*10,14.0,2,i%24 in 7..17)}
    val days=List(10){ i->val date=start.plusDays(i.toLong())
        Day(date,24.0-i%4,12.0+i%3,listOf(2,0,61,3,1)[i%5],10+i%4*15,
            date.atTime(7,5).toString(),date.atTime(17,6).toString(),4.0,21.0)}
    return Weather(start.atTime(12,0).atZone(zone).toInstant().toEpochMilli(),zone,22.0,21.0,2,false,14.0,310,43,1010,12.0,hours,days,Air(38,8,5))
}
