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

import android.Manifest.permission.*
import android.location.*
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.core.location.LocationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role

@Composable fun Places(m:Model){
    val c=LocalContext.current
    var q by remember{mutableStateOf("")}
    var status by remember{mutableStateOf("")}
    var finding by remember{mutableStateOf(false)}
    var results by remember{mutableStateOf(listOf<Place>())}
    val ask=rememberLauncherForActivityResult(RequestPermission()){
        finding=it
        if(!it)status="Location denied. Search for a city instead."
    }
    if(finding){
        DisposableEffect(Unit){
            val cancel=androidx.core.os.CancellationSignal()
            status="Finding your location…"
            try{
                LocationManagerCompat.getCurrentLocation(c.getSystemService(LocationManager::class.java),LocationManager.NETWORK_PROVIDER,cancel,ContextCompat.getMainExecutor(c)){loc->
                    finding=false
                    status="No location fix. Try searching instead."
                    if(loc!=null)m.choose(Place("My location",round(loc.latitude*100)/100,round(loc.longitude*100)/100,"Saved location"))
                }
            }catch(_:Exception){finding=false;status="Location unavailable"}
            onDispose{cancel.cancel()}
        }
        LaunchedEffect(Unit){delay(15000);finding=false;status="Location timed out. Search instead."}
    }
    LaunchedEffect(q){
        status=""
        results=emptyList()
        if(q.trim().length<2){
            results=(m.cities+listOf(baghdad,Place("Erbil",36.19,44.01,"Iraq"),Place("Basra",30.51,47.78,"Iraq"))).distinctBy{it.key}
        }else{
            status="Searching…"
            delay(400)
            try{
                results=withContext(Dispatchers.IO){searchCities(q.trim())}
                status=if(results.isEmpty())"No matching cities" else ""
            }catch(e:CancellationException){throw e}catch(_:Exception){status="Search is offline. Clear the field for saved places."}
        }
    }
    Column(Modifier.padding(horizontal=16.dp).imePadding()){
        Heavy("Add a city",24)
        OutlinedTextField(q,{q=it},Modifier.fillMaxWidth().padding(vertical=10.dp),placeholder={Text("Search cities")},singleLine=true,shape=capsule,leadingIcon={Icon(Icons.Default.Search,null)})
        TextButton({ask.launch(ACCESS_COARSE_LOCATION)},enabled=!finding){Icon(Icons.Default.MyLocation,null);Text("  Save approximate location")}
        Sub("Search and selected coordinates go to Open-Meteo. Location is a one-time snapshot.")
        if(status.isNotEmpty())Sub(status)
        LazyColumn(Modifier.heightIn(max=400.dp).padding(vertical=10.dp)){
            items(results){p->
                Row(Modifier.fillMaxWidth().padding(bottom=5.dp).clip(tile).background(cs.surfaceContainerHigh).springTap{m.choose(p)}.padding(18.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){Heavy(p.name);Sub(p.region)}
                    Icon(if(m.cities.any{it.key==p.key})Icons.Default.Check else Icons.Default.Add,null)
                }
            }
        }
    }
}
@Composable fun Menu(m:Model){
    val c=LocalContext.current
    var pending by rememberSaveable{mutableIntStateOf(0)}
    val ask=rememberLauncherForActivityResult(RequestPermission()){
        if(it){when(pending){1->m.rain=true;2->m.dust=true;else->m.daily=true};m.save()}
        else m.message="Allow notifications in Android settings to receive alerts."
    }
    fun notify(id:Int,on:Boolean){
        if(on&&Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(c,POST_NOTIFICATIONS)!=0){
            pending=id;ask.launch(POST_NOTIFICATIONS)
        }else if(on&&!c.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()){
            m.message="Enable notifications in Android settings."
        }else{when(id){1->m.rain=on;2->m.dust=on;else->m.daily=on};m.save()}
    }
    Section("Saved cities"){FilledTonalButton({m.sheet="places"}){Icon(Icons.Default.Add,null);Text(" Add")}}
    Sub("Home opens at launch and powers the widget. The bell chooses the city for alerts.")
    m.cities.forEachIndexed{i,p->
        Column(Modifier.padding(top=6.dp).background(cs.surfaceContainer,ends(i,m.cities.size))){
        Row(Modifier.fillMaxWidth().padding(bottom=4.dp).clip(tile).background(cs.surfaceContainer).springTap{m.choose(p)}.padding(13.dp),verticalAlignment=Alignment.CenterVertically){
            Icon(if(m.place.key==p.key)Icons.Default.CheckCircle else Icons.Default.LocationOn,null,tint=cs.primary)
            Column(Modifier.weight(1f).padding(start=10.dp)){Heavy(p.name);Sub(p.region)}
            remember(p,m.data){m.store.cached(p)}?.let{Heavy(m.temp(it.temp),19)}
            if(m.cities.size>1)IconButton({m.remove(p)}){Icon(Icons.Default.Close,"Remove ${p.name}")}
        }
            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
                val main=p.key==m.home.key
                val bell=p.key==m.alerts.key
                IconToggleButton(main,{m.setMainCity(p)}){
                    Icon(if(main)Icons.Filled.Home else Icons.Outlined.Home,"Home city ${p.name}")
                }
                IconToggleButton(bell,{m.notifyFor(p)}){
                    Icon(if(bell)Icons.Filled.Notifications else Icons.Outlined.Notifications,"Alerts for ${p.name}")
                }
                Spacer(Modifier.weight(1f))
                IconButton({m.move(i,-1)},enabled=i>0){Icon(Icons.Default.KeyboardArrowUp,"Move ${p.name} up")}
                IconButton({m.move(i,1)},enabled=i<m.cities.lastIndex){Icon(Icons.Default.KeyboardArrowDown,"Move ${p.name} down")}
            }
        }
    }
    Section("Appearance")
    Seg(listOf("System","Light","Dark","OLED"),m.theme){m.theme=it;m.save()}
    Spacer(Modifier.height(9.dp))
    if(Build.VERSION.SDK_INT>=31)Setting("Wallpaper colors","Use your Material You palette",m.dynamic){m.dynamic=it;m.save()}
    Setting("Expressive motion","Spring feedback and transitions",m.motion){m.motion=it;m.save()}
    Setting("Haptic feedback","Light taps for swipes and selections",m.vibrate){m.vibrate=it;m.save()}
    Setting("More conditions","Air quality, dust, moon and visibility",m.extra){m.extra=it;m.save()}
    Section("Units")
    Seg(listOf("Celsius °C","Fahrenheit °F"),if(m.fahrenheit)1 else 0){m.fahrenheit=it==1;m.save()}
    Spacer(Modifier.height(8.dp))
    Seg(listOf("km/h","mph"),if(m.miles)1 else 0){m.miles=it==1;m.save()}
    Section("Alerts") {Sub(m.alerts.name)}
    Setting("Daily forecast","Today's high, low and rain chance for ${m.alerts.name}",m.daily){notify(3,it)}
    if(m.daily){
        Sub("First refresh after this time · device time")
        Seg(listOf("6 AM","7 AM","8 AM","9 AM"),m.morning-6){m.morning=it+6;m.save()}
        Spacer(Modifier.height(10.dp))
    }
    Setting("Precipitation","60% or higher in the next 3 hours",m.rain){notify(1,it)}
    Setting("Dust","Estimated level of 100 µg/m³ or more",m.dust){notify(2,it)}
    Sub("The widget and alerts check their cities about hourly. Delivery depends on Android. These are forecast reminders, not emergency warnings.")
    Section("Sources and privacy")
    Sub("Saved cities stay on this device. Forecasts send coordinates to Open-Meteo. Radar requests tiles for the visible area. Weather icons load from GitLab by condition and theme. Air quality from CAMS ENSEMBLE via Open-Meteo. City data by GeoNames.")
    Source("Open-Meteo","https://open-meteo.com/")
    Source("GeoNames","https://www.geonames.org/")
    Source("Weather artwork","https://gitlab.com/bignutty/google-weather-icons")
    Source("RainViewer","https://www.rainviewer.com/")
    Source("© OpenStreetMap contributors","https://www.openstreetmap.org/copyright")
    Source("Flux Weather ${BuildConfig.VERSION_NAME} · GitHub","https://github.com/jackson177/FluxWeather")
}
@Composable fun Source(title:String,url:String){
    val uri=LocalUriHandler.current
    TextButton({runCatching{uri.openUri(url)}}){Text(title+" ↗")}
}
@Composable fun Setting(title:String,summary:String,on:Boolean,change:(Boolean)->Unit){
    val tick=haptics.current
    Row(Modifier.fillMaxWidth().padding(bottom=5.dp).clip(tile).background(cs.surfaceContainer).toggleable(on,role=Role.Switch,onValueChange={tick();change(it)}).padding(17.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){Heavy(title,17);Sub(summary)}
        Switch(on,null)
    }
}
