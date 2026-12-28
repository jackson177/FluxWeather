package com.flux.weather

import android.app.*
import android.appwidget.*
import android.content.*
import android.widget.RemoteViews
import androidx.work.*
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

fun launchApp(c:Context,city:Place?=null):PendingIntent = PendingIntent.getActivity(c,if(city==null)0 else 1,
    Intent(c,MainActivity::class.java).putExtra("alertCity",city?.key),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

open class WeatherWidget:AppWidgetProvider(){
    override fun onUpdate(context:Context, manager:AppWidgetManager, ids:IntArray){
        updateAll(context)
        schedule(context)
        val db=Store(context)
        if(System.currentTimeMillis()-(db.cached(db.home())?.stamp?:0)>1800000)
            WorkManager.getInstance(context).enqueueUniqueWork("widget-refresh",ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<WeatherWorker>().setConstraints(network()).build())
    }
    override fun onAppWidgetOptionsChanged(context:Context,manager:AppWidgetManager,id:Int,options:android.os.Bundle){
        updateAll(context)
    }
    override fun onReceive(context:Context,intent:Intent){
        super.onReceive(context,intent)
        if(intent.action==Intent.ACTION_MY_PACKAGE_REPLACED || intent.action==Intent.ACTION_WALLPAPER_CHANGED){
            updateAll(context)
            schedule(context)
        }
    }
    override fun onDisabled(context:Context){schedule(context)}
    companion object {
        fun ids(c:Context,type:Class<out WeatherWidget>)=
            AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c,type))
        fun installed(c:Context)=listOf(WeatherWidget::class.java,FrogWidget::class.java,PillWidget::class.java)
            .any{ids(c,it).isNotEmpty()}
        fun updateAll(c:Context){
            if(ids(c,FrogWidget::class.java).isNotEmpty() || ids(c,PillWidget::class.java).isNotEmpty()){
                WorkManager.getInstance(c).enqueueUniqueWork("render-weather-tiles",ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<TileWorker>().build())
            }
            val ids=ids(c,WeatherWidget::class.java)
            if(ids.isEmpty())return
            val db=Store(c)
            val p=db.home()
            val w=db.cached(p)
            val views=RemoteViews(c.packageName,R.layout.widget)
            views.setTextViewText(R.id.city,p.name)
            views.setTextViewText(R.id.degrees,w?.let{degree(it.temp,db.prefs.getBoolean("f",false))}?:"—")
            views.setTextViewText(R.id.condition,w?.let{label(it.code)+" · "+it.local.format(DateTimeFormatter.ofPattern("MMM d HH:mm"))}?:"Open to refresh")
            views.setOnClickPendingIntent(R.id.widget,launchApp(c))
            AppWidgetManager.getInstance(c).updateAppWidget(ids,views)
        }
    }
}
private fun network()=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
fun schedule(c:Context){
    val p=Store(c).prefs
    val wm=WorkManager.getInstance(c)
    if(p.getBoolean("daily",false)||p.getBoolean("rain",false)||p.getBoolean("dust",false)||WeatherWidget.installed(c)){
        val request=PeriodicWorkRequestBuilder<WeatherWorker>(1,TimeUnit.HOURS).setConstraints(network()).build()
        wm.enqueueUniquePeriodicWork("weather",ExistingPeriodicWorkPolicy.KEEP,request)
    }else wm.cancelUniqueWork("weather")
}
internal suspend fun weatherNotification(c:Context,code:Int,night:Boolean):Notification.Builder {
    val builder=Notification.Builder(c,"weather").setSmallIcon(R.drawable.ic_cloud)
    val dark=(c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK)==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
    val artwork=hylaBitmap(c,hylaIcon(code,night),dark) ?: return builder
    // Android tints the small status icon. Keep the original colors in the shade's large icon.
    val small=android.graphics.Bitmap.createScaledBitmap(artwork,96,96,true)
    return builder.setSmallIcon(android.graphics.drawable.Icon.createWithBitmap(small))
        .setLargeIcon(artwork)
}

class WeatherWorker(c:Context,args:WorkerParameters):CoroutineWorker(c,args){
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        val c=applicationContext
        val db=Store(c)
        val prefs=db.prefs
        val home=db.home()
        val p=db.alerts()
        val widget=WeatherWidget.installed(c)
        val saved=if(widget)runCatching{db.refresh(home)}.getOrNull() else null
        if(widget)WeatherWidget.updateAll(c)
        val outcome=if(widget && saved==null && runAttemptCount<2)Result.retry() else Result.success()
        if(listOf("rain","dust","daily").none{prefs.getBoolean(it,false)})return@withContext outcome
        val w=saved?.takeIf{p.key==home.key}?:try{db.refresh(p)}catch(e:Exception){
            return@withContext if(runAttemptCount<2)Result.retry() else Result.failure()
        }
        if(db.alerts().key!=p.key)return@withContext outcome
        val manager=c.getSystemService(NotificationManager::class.java)
        if(!manager.areNotificationsEnabled())return@withContext Result.success()
        manager.createNotificationChannel(NotificationChannel("weather","Weather updates",NotificationManager.IMPORTANCE_DEFAULT))
        suspend fun alert(id:Int,title:String,body:String,code:Int,night:Boolean){
            val key="sent-$id-${p.key}"
            val now=System.currentTimeMillis()
            if(now-prefs.getLong(key,0)<6*3600000)return
            val notification=weatherNotification(c,code,night)
                .setContentTitle("${p.name} · $title").setContentText(body).setContentIntent(launchApp(c,p)).setAutoCancel(true).build()
            try {manager.notify(id,notification);prefs.edit().putLong(key,now).apply()}catch(_:SecurityException){}
        }
        val now=java.time.LocalDateTime.now()
        if(prefs.getBoolean("daily",false)&&dailyDue(now,prefs.getInt("morning",8),prefs.getString("dailySent-${p.key}",null))){
            val day=w.days.first()
            val f=prefs.getBoolean("f",false)
            val rain=if(day.rain>=0)" · ${day.rain}% precipitation" else ""
            val body="${label(day.code)} · ↑ ${degree(day.high,f)}  ↓ ${degree(day.low,f)}$rain"
            val notification=weatherNotification(c,day.code,false)
                .setContentTitle("${p.name} · ${day.date.format(DateTimeFormatter.ofPattern("EEEE, MMM d"))}")
                .setContentText(body).setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(launchApp(c,p)).setOnlyAlertOnce(true).setAutoCancel(true).build()
            try{
                manager.notify(3,notification)
                prefs.edit().putString("dailySent-${p.key}",now.toLocalDate().toString()).apply()
            }catch(_:SecurityException){}
        }
        val peak=w.upcoming().take(3).maxByOrNull {it.rain}
        val chance=peak?.rain?:0
        if(peak!=null && prefs.getBoolean("rain",false)&&chance>=60)alert(1,"Precipitation likely","Up to $chance% chance in the next three hours.",if(peak.code in 51..99)peak.code else 61,!peak.daylight)
        val dust=w.air?.dust
        if(prefs.getBoolean("dust",false)&&dust!=null&&dust>=100)alert(2,"Dust forecast","Estimated dust concentration $dust µg/m³.",45,w.night)
        outcome
    }
}
