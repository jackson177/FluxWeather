package com.flux.weather

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

data class Place(val name: String, val lat: Double, val lon: Double, val region: String = "") {
    val key get() = "$lat,$lon"
    fun json() = JSONObject().put("name",name).put("latitude",lat).put("longitude",lon).put("region",region)
    companion object {
        fun read(o: JSONObject) = Place(o.getString("name"), o.getDouble("latitude"), o.getDouble("longitude"),
            o.optString("region",listOf(o.optString("admin1"),o.optString("country")).filter { it.isNotBlank() }.distinct().joinToString(", ")))
    }
}
val baghdad = Place("Baghdad",33.3152,44.3661,"Iraq")
data class Hour(val time: LocalDateTime, val temp: Double, val rain: Int, val wind: Double, val code: Int, val daylight: Boolean, val detail:HourlyConditions=HourlyConditions())
data class Day(val date: LocalDate, val high: Double, val low: Double, val code: Int, val rain: Int,
               val sunrise: String, val sunset: String, val uv: Double, val gust: Double)
data class Air(val aqi: Int?, val dust: Int?, val pm: Int?,val pollutant:String?=null)
data class Weather(val stamp: Long, val zone: ZoneId, val temp: Double, val feels: Double, val code: Int,
    val night: Boolean, val wind: Double, val bearing: Int, val humidity: Int, val pressure: Int, val visibility: Double,
    val hours: List<Hour>, val days: List<Day>, val air: Air?,val rainSteps:List<RainStep> = emptyList()) {
    val local get() = Instant.ofEpochMilli(stamp).atZone(zone)
    fun upcoming() = hours.dropWhile { it.time < local.toLocalDateTime().withMinute(0).withSecond(0).withNano(0) }
}
fun degree(t:Double, fahrenheit:Boolean) = "${(if(fahrenheit) t*1.8+32 else t).roundToInt()}°"
fun speed(w:Double,miles:Boolean) = if(miles) "${(w*.621371).roundToInt()} mph" else "${w.roundToInt()} km/h"
fun direction(d:Int) = listOf("N","NE","E","SE","S","SW","W","NW")[((d+22.5)/45).toInt()%8]
fun label(c:Int) = when(c){
    0 -> "Clear sky"; 1 -> "Mostly clear"; 2 -> "Partly cloudy"; 3 -> "Overcast"
    45,48 -> "Fog"; in 51..55 -> "Drizzle"; 56,57,66,67 -> "Freezing rain"
    61 -> "Light rain"; 63 -> "Rain"; 65 -> "Heavy rain"; in 71..77,85,86 -> "Snow"
    in 80..82 -> "Showers"; 95 -> "Thunderstorm"; 96,99 -> "Storm with hail"
    else -> "Unavailable"
}
fun clock(value:String) = runCatching { LocalDateTime.parse(value).format(DateTimeFormatter.ofPattern("h:mm a",Locale.US)) }.getOrDefault("—")
fun JSONObject.num(name:String) = optDouble(name).takeIf { it.isFinite() }?.roundToInt()
fun parseWeather(raw:JSONObject):Weather {
    val f=raw.getJSONObject("forecast")
    val c=f.getJSONObject("current")
    val h=f.getJSONObject("hourly")
    val d=f.getJSONObject("daily")
    fun JSONObject.a(k:String)=getJSONArray(k)
    val zone=ZoneId.of(f.getString("timezone"))
    val local=Instant.ofEpochMilli(raw.getLong("stamp")).atZone(zone).toLocalDateTime()
    val airHours=raw.optJSONObject("airHours")
    val airIndex=airHours?.optJSONArray("time")?.let{times->
        (0 until times.length()).associateBy{times.optString(it)}
    }.orEmpty()
    val hours=List(h.a("time").length()){ i ->
        val time=h.a("time").getString(i)
        val j=airIndex[time]
        fun field(key:String)=h.optJSONArray(key)?.optDouble(i)?.takeIf{it.isFinite()}
        fun aq(key:String)=j?.let{airHours?.optJSONArray(key)?.optDouble(it)?.takeIf{n->n.isFinite()}}

        Hour(LocalDateTime.parse(h.a("time").getString(i)),h.a("temperature_2m").optDouble(i),
            h.optJSONArray("precipitation_probability")?.optInt(i,-1)?.takeIf{it in 0..100} ?: -1,h.a("wind_speed_10m").optDouble(i),
            h.a("weather_code").optInt(i,-1),h.a("is_day").optInt(i)==1,
            HourlyConditions(field("relative_humidity_2m"),field("apparent_temperature"),field("dew_point_2m"),
                field("uv_index"),field("surface_pressure"),field("visibility")?.div(1000),
                field("precipitation"),field("cloud_cover"),field("cloud_cover_low"),
                field("cloud_cover_mid"),field("cloud_cover_high"),field("wind_gusts_10m"),
                aq("us_aqi"),aq("dust"),aq("pm2_5")))
    }
    val days=List(d.a("time").length()){i->
        Day(LocalDate.parse(d.a("time").getString(i)),d.a("temperature_2m_max").getDouble(i),
            d.a("temperature_2m_min").getDouble(i),d.a("weather_code").optInt(i,-1),
            d.optJSONArray("precipitation_probability_max")?.optInt(i,-1)?.takeIf{it in 0..100} ?: -1,d.a("sunrise").optString(i),
            d.a("sunset").optString(i),d.a("uv_index_max").optDouble(i),d.a("wind_gusts_10m_max").optDouble(i))
    }
    val validHours=hours.filter{it.temp.isFinite() && it.wind.isFinite()}
    val forecastDays=days.dropWhile{it.date<local.toLocalDate()}.ifEmpty{days}
    require(validHours.isNotEmpty() && forecastDays.isNotEmpty())
    val steps=f.optJSONObject("minutely_15")?.let { short ->
        val times=short.optJSONArray("time")
        (0 until (times?.length()?:0)).mapNotNull{i->
            val t=runCatching{LocalDateTime.parse(times?.optString(i))}.getOrNull()?:return@mapNotNull null
            val mm=short.optJSONArray("precipitation")?.optDouble(i)?.takeIf{it.isFinite() && it>=0}
            if(t>local && t<=local.plusHours(2)) RainStep(t,mm) else null
        }
    }.orEmpty()
    val air=raw.optJSONObject("air")?.let{Air(it.num("us_aqi"),it.num("dust"),it.num("pm2_5"),
        listOf("pm2_5" to "PM2.5","pm10" to "PM10","ozone" to "O₃","nitrogen_dioxide" to "NO₂",
            "sulphur_dioxide" to "SO₂","carbon_monoxide" to "CO").mapNotNull{(field,name)->
                it.num("us_aqi_$field")?.let{n->name to n}
            }.maxByOrNull{p->p.second}?.first)}
    return Weather(raw.getLong("stamp"),ZoneId.of(f.getString("timezone")),c.getDouble("temperature_2m"),
        c.getDouble("apparent_temperature"),c.getInt("weather_code"),c.getInt("is_day")==0,
        c.getDouble("wind_speed_10m"),c.getInt("wind_direction_10m"),c.getInt("relative_humidity_2m"),
        c.getDouble("surface_pressure").roundToInt(),c.optDouble("visibility")/1000,validHours,forecastDays,air,steps)
}

fun download(url:String):ByteArray {
    val connection=URL(url).openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout=8500
        connection.readTimeout=12000
        connection.setRequestProperty("User-Agent","FluxWeather/1.0 (https://github.com/jackson177/FluxWeather)")
        require(connection.responseCode in 200..299)
        connection.inputStream.use { it.readBytes() }
    } finally { connection.disconnect() }
}
fun getJson(url:String)=JSONObject(download(url).toString(Charsets.UTF_8))
fun searchCities(q:String):List<Place>{
    val data=getJson("https://geocoding-api.open-meteo.com/v1/search?count=12&name="+URLEncoder.encode(q,"UTF-8"))
    val a=data.optJSONArray("results")?:return emptyList()
    return List(a.length()){Place.read(a.getJSONObject(it))}.distinctBy { it.key }
}
fun fetchWeather(p:Place):JSONObject {
    val loc="latitude=${p.lat}&longitude=${p.lon}&timezone=auto"
    val extended="https://api.open-meteo.com/v1/forecast?$loc&forecast_days=10"+
        "&current=temperature_2m,apparent_temperature,is_day,weather_code,wind_speed_10m,wind_direction_10m,relative_humidity_2m,surface_pressure,visibility"+
        "&hourly=temperature_2m,precipitation_probability,wind_speed_10m,weather_code,is_day,relative_humidity_2m,apparent_temperature,dew_point_2m,"+
        "uv_index,surface_pressure,visibility,precipitation,cloud_cover,cloud_cover_low,cloud_cover_mid,cloud_cover_high,wind_gusts_10m"+
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset,uv_index_max,wind_gusts_10m_max"
    val forecast=try{
        getJson("$extended&past_days=1&minutely_15=precipitation&forecast_minutely_15=10&past_minutely_15=0")
    } catch(e:IllegalArgumentException){ getJson("$extended&past_days=1") }
    val air=runCatching {
        getJson("https://air-quality-api.open-meteo.com/v1/air-quality?$loc&past_days=1&forecast_days=7"+
            "&current=us_aqi,dust,pm2_5,us_aqi_pm2_5,us_aqi_pm10,us_aqi_ozone,us_aqi_nitrogen_dioxide,us_aqi_sulphur_dioxide,us_aqi_carbon_monoxide"+
            "&hourly=us_aqi,dust,pm2_5")
    }.getOrNull()
    return JSONObject().put("stamp",System.currentTimeMillis()).put("forecast",forecast)
        .put("air",air?.optJSONObject("current")).put("airHours",air?.optJSONObject("hourly"))
}

class Store(val context:Context) {
    val prefs=context.getSharedPreferences("weather",Context.MODE_PRIVATE)
    fun places():List<Place> = runCatching {
        val a=JSONArray(prefs.getString("places","[]")!!)
        List(a.length()){Place.read(a.getJSONObject(it))}
    }.getOrNull().orEmpty().ifEmpty { listOf(baghdad) }
    fun current()=places().firstOrNull { it.key==prefs.getString("current","") }?:places().first()
    fun home()=places().firstOrNull { it.key==prefs.getString("home",null) }?:current()
    fun alerts()=places().firstOrNull { it.key==prefs.getString("alerts",null) }?:home()
    fun cached(p:Place)=runCatching {parseWeather(JSONObject(prefs.getString(p.key,null)!!))}.getOrNull()
    fun refresh(p:Place):Weather {
        val raw=fetchWeather(p)
        val w=parseWeather(raw)
        if(places().any { it.key==p.key }) prefs.edit().putString(p.key,raw.toString()).apply()
        return w
    }
}

fun dailyDue(now:LocalDateTime,hour:Int,last:String?) =
    now.hour>=hour && now.toLocalDate().toString()!=last

fun outlook(hours:List<Hour>,fahrenheit:Boolean,miles:Boolean):String {
    val next=hours.takeWhile { it.time < hours.first().time.plusHours(4) }.take(4)
    if(next.isEmpty())return "Hourly outlook unavailable"
    val end=next.last()
    val clock=DateTimeFormatter.ofPattern("h a",Locale.US)
    val peak=next.filter{it.rain>=0}.maxByOrNull{it.rain}
    val wind=next.maxBy{it.wind}
    val rain=when{
        peak==null -> "Precipitation data unavailable"
        peak.rain>=50 -> "${peak.rain}% precipitation at ${peak.time.format(clock)}"
        next.size<4 || next.any{it.rain<0} -> "Partial precipitation forecast"
        else -> "Peak precipitation chance ${peak.rain}%"
    }
    val breeze=if(wind.wind>=30)" · Wind up to ${speed(wind.wind,miles)}" else ""
    return "${label(end.code)} and ${degree(end.temp,fahrenheit)} by ${end.time.format(clock)} · $rain$breeze"
}
