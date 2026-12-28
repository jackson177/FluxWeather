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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.drawscope.*

internal val Metric.symbol:ImageVector get()=when(this){
    Metric.UV->Icons.Default.WbSunny
    Metric.HUMID->Icons.Default.WaterDrop
    Metric.WIND->Icons.Default.Air
    Metric.FEELS->Icons.Default.Thermostat
    Metric.RAIN->Icons.Default.Umbrella
    Metric.CLOUD->Icons.Default.Cloud
    Metric.SIGHT->Icons.Default.Visibility
    Metric.PRESSURE->Icons.Default.Speed
    Metric.DEW->Icons.Default.InvertColors
    Metric.AIR->Icons.Default.Eco
    Metric.DUST->Icons.Default.Grain
    Metric.MOON->Icons.Default.DarkMode
}

private fun Set<String>.flip(key:String)=if(key in this)this-key else this+key

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ConditionsBoard(m:Model,w:Weather){
    var editing by rememberSaveable{mutableStateOf(false)}
    var detail by rememberSaveable{mutableStateOf<String?>(null)}
    val reports=remember(w){Metric.values().associateWith{Report(it,w)}}
    val selected=detail?.let{reports[Metric.valueOf(it)]}
    Section("Conditions"){IconButton({editing=true}){Icon(Icons.Default.Tune,"Customize conditions")}}
    SunPanel(m,w){detail=Metric.MOON.name}
    val visible=m.cardOrder.filter{it.name !in m.hiddenCards && (m.extra || it in listOf(Metric.UV,Metric.HUMID,Metric.WIND,Metric.FEELS))}
    val rows=mutableListOf<List<Metric>>()
    for(type in visible){
        val last=rows.lastOrNull()?.singleOrNull()
        if(last!=null && last.name !in m.wideCards && type.name !in m.wideCards)rows[rows.lastIndex]=listOf(last,type)
        else rows.add(listOf(type))
    }
    rows.forEachIndexed{i,pair->
        Row(Modifier.fillMaxWidth().padding(top=7.dp).height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(7.dp)){
            pair.forEach{kind->key(kind){
                WeatherCard(m,reports.getValue(kind),i,pair.size==1,Modifier.weight(1f).fillMaxHeight(),
                    {detail=kind.name},{editing=true})
            }}
        }
    }
    if(visible.isEmpty())TextButton({editing=true}){Text("Choose condition cards")}
    DayGuide(m,w)
    Sub("Open-Meteo · CAMS ENSEMBLE\nLocal times · — unavailable",Modifier.padding(vertical=14.dp))
    if(editing) ModalBottomSheet(onDismissRequest={editing=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=cs.surfaceContainerLow,tonalElevation=0.dp){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=16.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Heavy("Edit conditions",23,Modifier.weight(1f))
                Button({editing=false}){Text("Done")}
            }
            Sub("Move, widen or hide cards. Hold any condition to return here.")
            if(!m.extra)TextButton({m.extra=true;m.saveCards()}){Text("Show full set")}
            Spacer(Modifier.height(12.dp))
            m.cardOrder.forEachIndexed{i,type->key(type){
                val wide=type.name in m.wideCards
                val hidden=type.name in m.hiddenCards
                fun move(delta:Int){
                    val next=m.cardOrder.toMutableList()
                    next.add(i+delta,next.removeAt(i))
                    m.cardOrder=next
                    m.saveCards()
                }
                Row(Modifier.fillMaxWidth().padding(bottom=4.dp).background(cs.surfaceContainer,tile).padding(start=13.dp,end=4.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    Heavy(type.title,14,Modifier.weight(1f),if(hidden)muted else cs.onSurface,2)
                    IconButton({move(-1)},enabled=i>0){Icon(Icons.Default.KeyboardArrowUp,"Move ${type.title} up")}
                    IconButton({move(1)},enabled=i<m.cardOrder.lastIndex){Icon(Icons.Default.KeyboardArrowDown,"Move ${type.title} down")}
                    IconToggleButton(wide,{m.wideCards=m.wideCards.flip(type.name);m.saveCards()}){
                        Icon(if(wide)Icons.Default.UnfoldLess else Icons.Default.UnfoldMore,"Wide ${type.title}",Modifier.rotate(90f),if(wide)cs.primary else muted)
                    }
                    IconToggleButton(!hidden,{m.hiddenCards=m.hiddenCards.flip(type.name);m.saveCards()}){
                        Icon(if(hidden)Icons.Default.VisibilityOff else Icons.Default.Visibility,"Show ${type.title}",tint=if(hidden)muted else cs.primary)
                    }
                }
            }}
            TextButton({m.cardOrder=Metric.values().toList();m.hiddenCards=emptySet();m.wideCards=emptySet();m.extra=true;m.saveCards()}){
                Text("Restore defaults")
            }
            Spacer(Modifier.height(22.dp))
        }
    }
    if(selected!=null) ModalBottomSheet(onDismissRequest={detail=null},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=cs.surfaceContainerLow,tonalElevation=0.dp){
        DetailPanel(m,selected){detail=null}
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun WeatherCard(m:Model,r:Report,row:Int,wide:Boolean,mod:Modifier,open:()->Unit,edit:()->Unit){
    val type=r.type
    val motion=animations.current
    val tick=haptics.current
    val intro=remember{Animatable(if(motion)0f else 1f)}
    LaunchedEffect(motion){
        if(motion)intro.animateTo(1f,tween(320,delayMillis=min(row,5)*40)) else intro.snapTo(1f)
    }
    val (status,caption)=r.info(m)
    val featured=type in listOf(Metric.UV,Metric.WIND,Metric.AIR,Metric.MOON)
    val bg=if(featured)cs.primaryContainer else cs.surfaceContainer
    val fg=if(featured)cs.onPrimaryContainer else cs.onSurface
    val accent=if(featured)cs.onPrimaryContainer else cs.primary
    val shape=RoundedCornerShape(28.dp,28.dp,if(featured)12.dp else 28.dp,28.dp)
    Column(mod.graphicsLayer{alpha=intro.value;translationY=12.dp.toPx()*(1-intro.value)}.clip(shape)
        .background(bg).combinedClickable(onLongClickLabel="Edit conditions",onLongClick={tick();edit()},onClick={tick();open()})
        .padding(14.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Icon(type.symbol,null,Modifier.size(19.dp),accent)
            Heavy(type.title,14,Modifier.weight(1f).padding(start=6.dp),fg.copy(.9f),2)
            if(wide)Icon(Icons.Default.ChevronRight,null,tint=fg)
        }
        Spacer(Modifier.height(8.dp))
        val value=type.format(r.value,m)
        Crossfade(value,animationSpec=tween(if(motion)220 else 0),label="HourlyConditions"){v->
            Heavy(v,when{wide->34;v.length>=10->20;v.length>=7->23;else->32},color=fg,lines=2)
        }
        Heavy(status,14,Modifier.padding(top=2.dp),fg,2)
        Text(caption,color=fg.copy(.78f),fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        Meter(r,accent,Modifier.fillMaxWidth().height(54.dp).padding(top=9.dp))
        if(wide) Subline(r,m,fg)
    }
}

@Composable private fun Subline(r:Report,m:Model,fg:Color){
    val text=if(r.yesterday!=null)"Yesterday at this hour · "+r.type.format(r.yesterday,m) else r.type.about.substringBefore('.')
    Text(text,Modifier.padding(top=6.dp),color=fg.copy(.85f),fontSize=13.sp)
}

internal fun DrawScope.moonDisk(fraction:Double,light:Color,dark:Color,at:Offset,radius:Float){
    drawCircle(dark,radius,at)
    val side=if(fraction<.5)1f else -1f
    val edge=cos(2*PI*fraction).toFloat()
    val p=Path()
    for(i in 0..64){
        val a=PI*i/64
        val x=at.x+side*radius*sin(a).toFloat()
        val y=at.y-radius*cos(a).toFloat()
        if(i==0)p.moveTo(x,y) else p.lineTo(x,y)
    }
    for(i in 64 downTo 0){
        val a=PI*i/64
        p.lineTo(at.x+side*radius*edge*sin(a).toFloat(),at.y-radius*cos(a).toFloat())
    }
    p.close()
    drawPath(p,light)
    drawCircle(light.copy(.45f),radius,at,style=Stroke(1.dp.toPx()))
}

@Composable internal fun Meter(r:Report,color:Color,mod:Modifier){
    val kind=r.type
    val motion=animations.current
    val level=remember{Animatable(if(motion)0f else r.position())}
    LaunchedEffect(r,motion){if(motion)level.animateTo(r.position(),tween(680)) else level.snapTo(r.position())}
    val palette=listOf(Color(0xff58bb8f),Color(0xffe7c24b),Color(0xffef9452),Color(0xffdb6364),Color(0xffb775d4),Color(0xff9a505f))
    val shade=color.copy(.17f)
    Canvas(mod){
        val f=level.value
        val w=size.width
        val h=size.height
        val y=h*.61f
        val thick=9.dp.toPx()
        val rad=CornerRadius(thick)
        fun marker(x:Float){
            drawCircle(color,7.dp.toPx(),Offset(x,y))
            drawCircle(if(color.luminance()>.42f)ink else Color.White,3.6.dp.toPx(),Offset(x,y))
        }
        fun bar(x:Float,width:Float,c:Color){
            if(width>0f)drawRoundRect(c,Offset(x,y-thick/2),Size(width,thick),rad)
        }
        if(r.value==null){bar(0f,w,shade);return@Canvas}
        when(kind){
            Metric.UV,Metric.AIR->{
                val cuts=if(kind==Metric.UV)listOf(0f,3f/11,6f/11,8f/11,10f/11,1f) else listOf(0f,1f/6,2f/6,3f/6,4f/6,5f/6,1f)
                cuts.zipWithNext().forEachIndexed{i,(a,b)->bar(w*a,(b-a)*w-2.dp.toPx(),palette[i])}
                marker(7.dp.toPx()+f*(w-14.dp.toPx()))
            }
            Metric.PRESSURE,Metric.DEW,Metric.FEELS->{
                val ramp=if(kind==Metric.DEW)listOf(palette[2],palette[0],Color(0xff42a8ea)) else
                    listOf(Color(0xff65b9e9),color,Color(0xffeb846a))
                drawRoundRect(Brush.horizontalGradient(ramp),Offset(0f,y-thick/2),Size(w,thick),rad)
                marker(7.dp.toPx()+f*(w-14.dp.toPx()))
            }
            Metric.WIND->{
                val radius=h*.46f
                val point=Offset(w*.78f,h*.5f)
                drawCircle(shade,radius,point,style=Stroke(2.dp.toPx()))
                repeat(12){i->rotate(i*30f,point){
                    drawLine(if(i%3==0)color else shade,point-Offset(0f,radius-4.dp.toPx()),point-Offset(0f,radius),2.dp.toPx())
                }}
                rotate(r.w.bearing.toFloat(),point){
                    drawPath(Path().apply{
                        moveTo(point.x,point.y-radius*.82f);lineTo(point.x+radius*.37f,point.y+radius*.6f)
                        lineTo(point.x,point.y+radius*.29f);lineTo(point.x-radius*.37f,point.y+radius*.6f);close()
                    },color)
                }
                repeat(3){i->
                    val end=w*(.29f+.11f*i)
                    val dy=h*(.29f+i*.2f)
                    drawLine(color.copy(.42f+.22f*i),Offset(0f,dy),Offset(end*(.5f+f),dy),3.dp.toPx(),StrokeCap.Round)
                }
            }
            Metric.RAIN->{
                val step=w/12
                r.next.take(12).forEachIndexed{i,a->
                    val v=a.rain.coerceAtLeast(0)/100f
                    val ht=max(4.dp.toPx(),h*.9f*v)
                    drawRoundRect(if(a.rain<=0)shade else color.copy(.4f+.6f*v),Offset(i*step,h-ht),Size(step*.67f,ht),rad)
                }
            }
            Metric.CLOUD->{
                bar(0f,w,shade);bar(0f,w*f,color)
                val x=17.dp.toPx()+f*(w-34.dp.toPx())
                for(j in -1..1)drawCircle(color,if(j==0)10.dp.toPx() else 7.dp.toPx(),Offset(x+j*9.dp.toPx(),y-if(j==0)8.dp.toPx() else 4.dp.toPx()))
            }
            Metric.SIGHT->repeat(18){i->
                val a=i/17f
                val x=3.dp.toPx()+a*(w-6.dp.toPx())
                drawLine(color.copy((.15f+(f-a+.1f).coerceIn(0f,1f)*.85f)),Offset(x,h*.86f),Offset(x,h*(.16f+.5f*a)),4.dp.toPx(),StrokeCap.Round)
            }
            Metric.DUST->repeat(48){i->
                val x=(i*37%97)/97f
                drawCircle(if(x<=f)color.copy(.7f) else shade,(1+i%3*.6f).dp.toPx(),Offset(w*(.03f+.94f*x),h*(.1f+.8f*(i*17%43)/43)))
            }
            Metric.MOON->{
                repeat(5){i->moonDisk((phase(r.w.local)+(i-2)*.125+1)%1,if(i==2)color else color.copy(.45f),shade,
                    Offset(w*(i+.5f)/5,h/2),min(w/10,h*.43f)*(if(i==2).97f else .60f))}
            }
            Metric.HUMID->{
                bar(0f,w,shade)
                if(f>0f){
                    val path=Path().apply{
                        moveTo(0f,y+thick/2)
                        for(i in 0..64){val x=w*f*i/64;lineTo(x,y-thick/2+sin(x/15f+f*8)*thick*.24f)}
                        lineTo(w*f,y+thick/2);close()
                    }
                    clipPath(Path().apply{addRoundRect(RoundRect(Rect(0f,y-thick, w,y+thick/2),rad))}){drawPath(path,color)}
                }
            }
        }
    }
}
