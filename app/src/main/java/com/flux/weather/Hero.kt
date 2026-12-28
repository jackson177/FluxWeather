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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*

fun conditionIcon(code:Int,night:Boolean)=when(code){
    0,1 -> if(!night) R.drawable.wx_clear_day else if(code==0) R.drawable.wx_clear_night else R.drawable.wx_mostly_clear_night
    2 -> if(night)R.drawable.wx_partly_cloudy_night else R.drawable.wx_partly_cloudy_day
    45,48->R.drawable.wx_haze_fog
    in 51..55->R.drawable.wx_drizzle
    56,57,66,67->R.drawable.wx_wintry_mix
    65,82->R.drawable.wx_heavy_rain
    in 61..64,80,81->R.drawable.wx_rain_showers
    in 71..77,85,86->R.drawable.wx_heavy_snow
    in 95..99->R.drawable.wx_thunderstorms
    else->R.drawable.wx_cloudy
}
@Composable fun Sky(code:Int,night:Boolean=false,sz:Int=38){
    if(code<0)Heavy("—") else Image(painterResource(conditionIcon(code,night)),label(code),Modifier.size(sz.dp))
}
private fun scene(code:Int,night:Boolean):Pair<Int,Float> = when(code){
    0 -> if(night)R.drawable.frog24 to .48f else R.drawable.frog1 to .30f
    1 -> if(night)R.drawable.frog48 to .47f else R.drawable.frog35 to .47f
    2 -> if(night)R.drawable.frog75 to .20f else R.drawable.frog55 to .43f
    45,48 -> if(night)R.drawable.frog279 to .48f else R.drawable.frog266 to .39f
    in 51..61 -> if(night)R.drawable.frog148 to .36f else R.drawable.frog136 to .49f
    in 71..77,85,86 -> if(night)R.drawable.frog239 to .49f else R.drawable.frog234 to .49f
    in 62..67,in 80..82 -> if(night)R.drawable.frog164 to .49f else R.drawable.frog154 to .30f
    in 95..99 -> if(night)R.drawable.frog185 to .37f else R.drawable.frog178 to .37f
    else -> if(night)R.drawable.frog285 to .49f else R.drawable.frog113 to .27f
}

@Composable private fun CityCard(m:Model,p:Place?,distance:Float,width:Dp,action:()->Unit){
    val w=p?.let{m.preview(it)}
    val selected=p?.key==m.place.key
    val night=w?.night==true
    val text=if(night)Color.White else ink
    val (art,focus)=scene(w?.code?:2,night)
    val alpha=(1f-abs(distance)*1.6f).coerceIn(0f,1f)
    val bg=if(night)listOf(Color(0xff242446),Color(0xff52558b)) else if((w?.code?:0)>=3)listOf(Color(0xffccd6f1),Color(0xff9eb6c9)) else listOf(Color(0xffbcb9ff),Color(0xffffe4ce))
    val act=if(p==null)"Add city" else if(selected)"Selected city" else "Use city"
    val icon=if(p==null)Icons.Default.Add else if(selected)Icons.Default.Check else Icons.Default.ArrowForward
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(32.dp)).background(Brush.verticalGradient(bg))
        .semantics(mergeDescendants=true){contentDescription=if(p==null)act else "$act ${p.name}"}.springTap(action)){
        val full=width
        val h=150.dp
        val panorama=h*6.075f
        val shift=(maxWidth*(.71f-.21f*abs(distance).coerceAtMost(1f))-panorama*focus).coerceIn(maxWidth-panorama,0.dp)
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(h).wrapContentSize(Alignment.TopStart,unbounded=true)){
            Image(painterResource(art),null,Modifier.absoluteOffset(x=shift).size(panorama,h),contentScale=ContentScale.FillBounds)
        }
        if(p==null){
            Box(Modifier.matchParentSize().background(ink.copy(.42f)),contentAlignment=Alignment.Center){
                Icon(icon, null,Modifier.size(40.dp).background(Color.White,capsule).padding(7.dp),ink)
            }
        }else{
            Box(Modifier.matchParentSize().graphicsLayer{this.alpha=alpha}.wrapContentSize(Alignment.TopStart,unbounded=true)){
                Box(Modifier.size(full,222.dp)){
                    Row(Modifier.padding(14.dp).background(Color.White.copy(if(night).16f else .65f),capsule).padding(horizontal=11.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(icon,null,Modifier.size(17.dp),text)
                        Heavy(" "+p.name,16,Modifier.widthIn(max=full-128.dp),text)
                    }
                    if(w!=null){
                        Box(Modifier.align(Alignment.TopEnd).padding(11.dp)){Sky(w.code,night,62)}
                        Column(Modifier.padding(start=17.dp,top=54.dp)){
                            Heavy(m.temp(w.temp),57,color=text)
                            Heavy(label(w.code),15,Modifier.background(if(night)ink.copy(.85f) else Color.White.copy(.84f),capsule).padding(horizontal=10.dp,vertical=5.dp),text)
                        }
                        val day=w.days.first()
                        Heavy("↑ ${m.temp(day.high)}   ↓ ${m.temp(day.low)}",14,Modifier.align(Alignment.BottomStart).padding(14.dp).background(ink.copy(.8f),capsule).padding(horizontal=12.dp,vertical=7.dp),Color.White)
                    }else Heavy(if(selected)"Weather unavailable" else "Tap for forecast",16,Modifier.padding(start=17.dp,top=65.dp),text)
                }
            }
        }
    }
}

@Composable fun Hero(m:Model){
    val cities=m.cities
    val n=cities.size
    val motion=animations.current
    val tick=haptics.current
    val scope=rememberCoroutineScope()
    key(cities){
        var position by remember{mutableFloatStateOf(cities.indexOf(m.place).coerceAtLeast(0).toFloat())}
        var job by remember{mutableStateOf<Job?>(null)}
        val current=position.roundToInt()
        fun city(i:Int)=cities[Math.floorMod(i,n)]
        val center=city(current)
        LaunchedEffect(m.place.key){
            if(job?.isActive!=true && m.place.key!=city(position.roundToInt()).key){
                job?.cancel()
                position=cities.indexOf(m.place).coerceAtLeast(0).toFloat()
            }
        }
        fun glide(target:Int){
            job?.cancel()
            job=scope.launch{
                if(motion)animate(position,target.toFloat(),animationSpec=spring(.91f,360f)){v,_->position=v}
                position=Math.floorMod(target,n).toFloat()
                tick()
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(222.dp).clipToBounds()){
            val gap=9.dp
            val peek=58.dp
            val available=maxWidth
            val active=available-gap-peek
            val stride=with(LocalDensity.current){(active+gap).toPx()}
            val rtl=if(LocalLayoutDirection.current==LayoutDirection.Rtl)-1 else 1
            val drag=rememberDraggableState{dx->position-=rtl*dx/stride}
            Box(Modifier.fillMaxSize().draggable(drag,Orientation.Horizontal,enabled=n>1,
                onDragStarted={job?.cancel()},onDragStopped={v->
                    val bias=(v*rtl/stride*.18f).coerceIn(-.49f,.49f)
                    glide((position-bias).roundToInt())
                })){
                val first=floor(position).toInt()
                for(i in first..first+2){
                    val d=i-position
                    val p=if(n==1&&i!=first)null else city(i)
                    val cw=when{d<=0->active*(1+d);d<=1->active*(1-d)+peek*d;else->peek}
                    val x=when{d<=0->0.dp;d<=1->(active+gap)*d;else->active+gap+(peek+gap)*(d-1)}
                    if(cw>1.dp&&x<available)key(i,p?.key){
                        if(p!=null)LaunchedEffect(p.key,m.place.key){delay(180);m.loadPreview(p)}
                        Box(Modifier.offset(x=x).width(cw).fillMaxHeight()){
                            CityCard(m,p,d,active){
                                if(p==null)m.sheet="places" else {
                                    glide(i)
                                    if(p!=m.place)m.choose(p) else if(m.error)m.refresh(true)
                                }
                            }
                        }
                    }
                }
            }
        }
        if(n>1){
            Row(Modifier.fillMaxWidth().padding(top=9.dp),horizontalArrangement=Arrangement.Center){
                cities.forEachIndexed{i,p->
                    val dot by animateDpAsState(if(center==p)21.dp else 6.dp,if(motion)spring(.7f,420f) else snap(),label="Page")
                    Box(Modifier.padding(horizontal=3.dp).size(dot,6.dp).background(if(center==p)cs.primary else muted.copy(.4f),capsule))
                }
            }
        }
    }
}
@Composable fun AtAGlance(m:Model,w:Weather){
    val next=w.upcoming().take(12)
    val wet=next.firstOrNull{it.rain>=50}
    val note=when{
        wet!=null->"${wet.rain}% precipitation at ${wet.time.toLocalTime()}"
        next.any{it.rain<0}||next.isEmpty()->"Precipitation outlook unavailable"
        else->"Next 12h · ${chance(next.maxOf{it.rain})} peak rain chance"
    }
    val d=w.days.first()
    val motion=animations.current
    val entered=remember{MutableTransitionState(false).apply{targetState=true}}
    AnimatedVisibility(entered,enter=if(motion)fadeIn()+expandVertically() else EnterTransition.None){
        Column(Modifier.fillMaxWidth().padding(top=11.dp).clip(tile).background(cs.secondaryContainer).springTap{
            m.sheet="${m.place.name} · ${label(w.code)}\nSunrise ${clock(d.sunrise)}   Sunset ${clock(d.sunset)}\n$note\nWind ${m.wind(w.wind)} ${direction(w.bearing)}\nHumidity ${w.humidity}%"
        }.padding(15.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Heavy(m.place.name+" · "+m.temp(w.temp),18,Modifier.weight(1f),cs.onSecondaryContainer)
                Heavy("Feels ${m.temp(w.feels)}",14,color=cs.onSecondaryContainer)
            }
            Heavy(note,14,Modifier.padding(top=3.dp),cs.onSecondaryContainer,2)
        }
    }
}
