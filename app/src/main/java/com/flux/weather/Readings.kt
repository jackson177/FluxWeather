package com.flux.weather

import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

data class RainStep(val end:LocalDateTime,val mm:Double?)
data class HourlyConditions(
    val humidity:Double?=null,val feels:Double?=null,val dew:Double?=null,val uv:Double?=null,
    val pressure:Double?=null,val visibility:Double?=null,val mm:Double?=null,val clouds:Double?=null,
    val low:Double?=null,val mid:Double?=null,val high:Double?=null,val gust:Double?=null,
    val aqi:Double?=null,val dust:Double?=null,val pm:Double?=null
)
internal val shortTime=DateTimeFormatter.ofPattern("h a",Locale.US)
internal val minuteTime=DateTimeFormatter.ofPattern("h:mm a",Locale.US)
internal val dayLabel=DateTimeFormatter.ofPattern("EEE, MMM d",Locale.US)
internal fun decimal(n:Double) = String.format(Locale.US,"%.1f",n).removeSuffix(".0")
internal fun amount(n:Double,miles:Boolean) = if(miles)String.format(Locale.US,"%.2f in",n/25.4) else decimal(n)+" mm"
internal fun Weather.referenceHour()=local.toLocalDateTime().withMinute(0).withSecond(0).withNano(0)
internal fun Weather.atNow()=hours.firstOrNull{it.time==referenceHour()}

internal enum class Metric(val title:String,val about:String) {
    UV("UV index","UV measures the intensity of ultraviolet sunlight. The hourly peak can occur before or after noon."),
    HUMID("Humidity","Relative humidity compares the water vapour in the air with how much it can hold at this temperature."),
    WIND("Wind","The compass points to where the wind comes from. Gusts are short bursts above the sustained speed."),
    FEELS("Feels like","Apparent temperature accounts for humidity, sunlight and wind. Compare it with the measured air temperature."),
    RAIN("Precipitation","Probability describes the chance of precipitation. The amount is the expected depth of rain and melted snow."),
    CLOUD("Cloud cover","Coverage is the share of the sky obscured by clouds. Low, middle and high layers can overlap."),
    SIGHT("Visibility","Estimated horizontal viewing distance. Mist, precipitation and airborne particles can shorten it."),
    PRESSURE("Pressure","Surface pressure depends on elevation. The marker shows where this reading falls in today’s local range."),
    DEW("Dew point","The temperature at which water vapour condenses. Higher dew points usually feel more humid."),
    AIR("Air quality","US AQI combines pollutant indices. The highest available subindex sets the overall value. PM2.5 is fine particulate matter."),
    DUST("Dust","Modelled concentration of airborne mineral dust near the surface. The particles show its level relative to today’s peak."),
    MOON("Moon phase","Illumination estimates the visible lit fraction using the mean lunar cycle. Phase dates are approximate and independent of cloud cover.");

    fun value(h:Hour,zone:ZoneId):Double?=with(h.detail){
        when(this@Metric){
            UV->uv; HUMID->humidity; WIND->h.wind; FEELS->feels
            RAIN->h.rain.takeIf{it>=0}?.toDouble(); CLOUD->clouds; SIGHT->visibility
            PRESSURE->pressure; DEW->dew; AIR->aqi; DUST->dust
            MOON->illumination(phase(h.time.atZone(zone)))
        }
    }
    fun now(w:Weather):Double?=when(this){
        HUMID->w.humidity.toDouble(); WIND->w.wind; FEELS->w.feels; PRESSURE->w.pressure.toDouble()
        SIGHT->w.visibility.takeIf{it.isFinite()}; MOON->illumination(phase(w.local))
        AIR->w.air?.aqi?.toDouble()?:w.atNow()?.detail?.aqi
        DUST->w.air?.dust?.toDouble()?:w.atNow()?.detail?.dust
        else->w.atNow()?.let{value(it,w.zone)}
    }
    fun format(n:Double?,m:Model):String {
        if(n==null || !n.isFinite())return "—"
        return when(this){
            HUMID,RAIN,CLOUD,MOON->"${n.roundToInt()}%"
            UV->decimal(n)
            WIND->m.wind(n)
            FEELS,DEW->m.temp(n)
            PRESSURE->"${n.roundToInt()} hPa"
            SIGHT->if(m.miles)decimal(n*.621371)+" mi" else decimal(n)+" km"
            AIR->n.roundToInt().toString()
            DUST->decimal(n)+" µg/m³"
        }
    }
}

internal fun phase(time:ZonedDateTime):Double {
    val cycles=(time.toEpochSecond()-947182440L)/(86400.0*29.53058885)
    return cycles-floor(cycles)
}
internal fun illumination(p:Double)=50*(1-cos(2*PI*p))
internal fun phaseName(p:Double)=listOf("New moon","Waxing crescent","First quarter","Waxing gibbous",
    "Full moon","Waning gibbous","Last quarter","Waning crescent")[(p*8).roundToInt()%8]
internal fun nextFull(now:ZonedDateTime)=now.plusSeconds((((1.5-phase(now))%1)*29.53058885*86400).toLong())

internal class Report(val type:Metric,val w:Weather) {
    val value=type.now(w)
    val current=w.atNow()?.detail
    val today=w.hours.filter{it.time.toLocalDate()==w.local.toLocalDate()}
    val readings=today.mapNotNull{type.value(it,w.zone)}
    val low=readings.minOrNull()
    val high=readings.maxOrNull()
    val next=w.upcoming().take(24)
    val yesterday=w.hours.find{it.time==w.referenceHour().minusDays(1)}?.let{type.value(it,w.zone)}
    val trend=next.firstOrNull{it.time==w.referenceHour().plusHours(3)}?.let{type.value(it,w.zone)}
    val peak=today.filter{type.value(it,w.zone)!=null}.maxByOrNull{type.value(it,w.zone)!!}
    fun position():Float {
        val v=value?:return 0f
        return when(type){
            Metric.UV->v/11
            Metric.WIND->v/75
            Metric.FEELS->.5+(v-w.temp)/20
            Metric.SIGHT->v/25
            Metric.PRESSURE->if(low!=null && high!=null && high>low)(v-low)/(high-low) else .5
            Metric.DEW->(v+5)/32
            Metric.AIR->when{v<=200->v/300;v<=300->(v-200)/600+2.0/3;else->(v-300)/1200+5.0/6}
            Metric.DUST->v/max(high?:v,1.0)
            else->v/100
        }.coerceIn(0.0,1.0).toFloat()
    }
    fun info(m:Model):Pair<String,String>{
        val v=value?:return "Unavailable" to "No reading"
        fun range()=if(low==null||high==null)"No daily range" else "${low.roundToInt()}–${high.roundToInt()}% today"
        fun change()=when{
            trend==null->"No trend"
            trend>v+0.5->"Rising"
            trend<v-0.5->"Falling"
            else->"Steady"
        }
        return when(type){
            Metric.UV->when{v<3->"Low";v<6->"Moderate";v<8->"High";v<11->"Very high";else->"Extreme"} to
                (if(high!=null&&high>0)"Peak ${decimal(high)} · ${peak?.time?.format(shortTime)}" else "No UV peak")
            Metric.HUMID->when{v<30->"Dry";v<=60->"Comfortable";else->"Humid"} to range()
            Metric.WIND->"From ${direction(w.bearing)}" to (current?.gust?.let{"Gusts ${m.wind(it)}"}?:w.days.first().gust.takeIf{it.isFinite()}?.let{"Peak ${m.wind(it)}"}?:"No gust data")
            Metric.FEELS->when{v-w.temp>.5->"Feels warmer";v-w.temp< -.5->"Feels cooler";else->"Close to actual"} to "Actual ${m.temp(w.temp)}"
            Metric.RAIN->when{v>=70->"Likely";v>=30->"Possible";else->"Low chance"} to (current?.mm?.let{amount(it,m.miles)+" this hour"}?:"No amount")
            Metric.CLOUD->when{v>=90->"Overcast";v>=55->"Mostly cloudy";v>=20->"Partly cloudy";else->"Mostly clear"} to range()
            Metric.SIGHT->when{v<1->"Very limited";v<5->"Limited";v<10->"Fair";else->"Good"} to label(w.code)
            Metric.PRESSURE->change() to (trend?.let{"${it.roundToInt()} hPa in 3h"}?:"Surface")
            Metric.DEW->when{v<10->"Dry";v<16->"Comfortable";v<21->"Humid";else->"Muggy"} to "Humidity ${w.humidity}%"
            Metric.AIR->when{v<=50->"Good";v<=100->"Moderate";v<=150->"Sensitive groups";v<=200->"Unhealthy";v<=300->"Very unhealthy";else->"Hazardous"} to (w.air?.pollutant?.let{"US AQI · $it"}?:"US AQI")
            Metric.DUST->change() to (trend?.let{"${decimal(it)} µg/m³ in 3h"}?:"Mineral dust")
            Metric.MOON->phaseName(phase(w.local)) to "Full ≈ "+nextFull(w.local).format(DateTimeFormatter.ofPattern("MMM d",Locale.US))
        }
    }
}

internal fun orderedCards(raw:String):List<Metric> {
    val all=Metric.values().toList()
    return (raw.split(",").mapNotNull{key->all.find{it.name==key}}+all).distinct()
}
