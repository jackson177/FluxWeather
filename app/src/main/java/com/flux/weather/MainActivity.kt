package com.flux.weather
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.pager.*
import androidx.compose.ui.composed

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*
import kotlinx.coroutines.*

import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import android.os.Build
import android.os.Bundle
import android.app.Activity
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.*
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.material.icons.rounded.Add

class MainActivity:ComponentActivity(){
    private val m by viewModels<Model>()
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        enableEdgeToEdge()
        m.sample=BuildConfig.DEBUG && intent.getBooleanExtra("demo",false)
        if(m.sample)m.cities=listOf(baghdad,Place("Erbil",36.19,44.01,"Iraq"))
        if(state==null && !m.sample){
            val key=intent.getStringExtra("alertCity")
            m.cities.firstOrNull{it.key==key}?.let{m.choose(it)}
        }
        setContent { Flux(m) }
    }
    override fun onResume(){ super.onResume(); m.refresh() }
}

val cs @Composable get()=MaterialTheme.colorScheme
val brand=Color(0xff85d6c3)
val ink=Color(0xff00382f)
val tile=RoundedCornerShape(25.dp)
val capsule=RoundedCornerShape(50)
val animations=compositionLocalOf { true }
val muted @Composable get()=cs.onSurfaceVariant
val evergreen=darkColorScheme(primary=brand,onPrimary=ink,primaryContainer=Color(0xff005144),onPrimaryContainer=Color(0xffa4f2df),
    secondary=Color(0xffa2cede),secondaryContainer=Color(0xff244b58),onSecondaryContainer=Color(0xffc4ecfc),
    tertiary=Color(0xffffbe87),tertiaryContainer=Color(0xff673d15),onTertiaryContainer=Color(0xffffdcc0),background=Color(0xff17181e),surface=Color(0xff17181e),
    surfaceContainer=Color(0xff292b33),surfaceContainerHigh=Color(0xff373945),surfaceContainerLow=Color(0xff22242c),
    onSurface=Color(0xfff3f2fa),onSurfaceVariant=Color(0xffc6c7d5))
val paper=lightColorScheme(primary=Color(0xff006b59),primaryContainer=Color(0xffa4f2df),onPrimaryContainer=ink,
    secondary=Color(0xff366273),secondaryContainer=Color(0xffc4ecfc),onSecondaryContainer=Color(0xff062e3a),
    tertiary=Color(0xff89501c),tertiaryContainer=Color(0xffffdcc0),onTertiaryContainer=Color(0xff361b00),surface=Color(0xfff4fbf7),background=Color(0xfff4fbf7),
    surfaceContainer=Color(0xffe5efea),surfaceContainerHigh=Color(0xffdae7e1))
val tabs=listOf("Today","Forecast","Radar","Menu")
fun Modifier.springTap(action:()->Unit)=composed {
    val interaction=remember{MutableInteractionSource()}
    val tick=haptics.current
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed&&animations.current).95f else 1f,tween(130,easing=FastOutSlowInEasing),label="Press")
    scale(scale).clickable(interaction,null,role=Role.Button,onClick={tick();action()})
}
@Composable fun Heavy(str:String,size:Int=16,modifier:Modifier=Modifier,color:Color=Color.Unspecified,lines:Int=1){
    Text(str,modifier,color,fontSize=size.sp,lineHeight=(size*1.2).sp,fontFamily=FontFamily.Default,fontWeight=FontWeight.Bold,
        letterSpacing=(-size*.035).sp,maxLines=lines,overflow=TextOverflow.Ellipsis)
}
@Composable fun Sub(str:String,modifier:Modifier=Modifier)=Text(str,modifier,color=muted,fontSize=13.sp,lineHeight=18.sp,fontFamily=FontFamily.Default,fontWeight=FontWeight.Medium)
@Composable fun Section(str:String,end:@Composable ()->Unit={}){
    Row(Modifier.fillMaxWidth().padding(start=3.dp,top=17.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically){
        Heavy(str,21,Modifier.weight(1f));end()
    }
}
fun ends(i:Int,n:Int):RoundedCornerShape {
    val a=if(i==0)26.dp else 7.dp
    val b=if(i==n-1)26.dp else 7.dp
    return RoundedCornerShape(a,b,b,a)
}
@Composable fun Seg(items:List<String>,index:Int,mod:Modifier=Modifier,onChange:(Int)->Unit){
    val tick=haptics.current
    Row(mod.clip(capsule).background(cs.surfaceContainer).padding(4.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
        items.forEachIndexed{i,s->
            val active=index==i
            val bg by animateColorAsState(if(active)cs.primary else cs.surfaceContainerHigh,tween(if(animations.current)180 else 0),label="Segment")
            val radius by animateDpAsState(if(active)24.dp else 7.dp,
                if(animations.current)tween(180) else snap(),label="Selected corners")
            val start=if(i==0)24.dp else radius
            val end=if(i==items.lastIndex)24.dp else radius
            Box(Modifier.weight(1f).heightIn(min=43.dp).clip(RoundedCornerShape(start,end,end,start)).background(bg)
                .selectable(active,role=Role.Tab){if(!active)tick();onChange(i)}.padding(horizontal=3.dp,vertical=7.dp),contentAlignment=Alignment.Center){
                Heavy(s,14,color=if(active)cs.onPrimary else cs.onSurface)
            }
        }
    }
}
// Flux Notes uses the light primary tone even when the surrounding UI is light.
val fluxAccent=staticCompositionLocalOf{Color(0xffc1cad6)}
val fluxInk=Color(0xff1c1c1e)

@Composable fun AppIcon(){
    // The launcher vector includes adaptive-icon safe margins. Size the visible glyph to 38 dp.
    Box(Modifier.size(38.dp),contentAlignment=Alignment.Center){
        Icon(painterResource(R.drawable.weather_mono),"Flux Weather",
            Modifier.requiredSize(74.dp).offset(y=(-1).dp),tint=if(cs.surface.luminance()<.5f)fluxAccent.current else cs.primary)
    }
}

@Composable private fun NewCityButton(compact:Boolean,open:()->Unit){
    val progress by animateFloatAsState(
        targetValue=if(compact)0f else 1f,
        animationSpec=if(animations.current)tween(210,easing=FastOutSlowInEasing) else snap(),
        label="New city width")
    val extra=84.dp*LocalDensity.current.fontScale.coerceIn(1f,1.8f)
    val shape=RoundedCornerShape(18.dp+5.dp*progress)
    val tick=haptics.current
    // Hold the trailing edge still while the leading edge and plus slide together.
    Box(Modifier.width(56.dp+extra).height(56.dp),contentAlignment=Alignment.CenterEnd){
        Box(Modifier.width(56.dp+extra*progress).fillMaxHeight().shadow(5.dp,shape).clip(shape)
            .background(fluxAccent.current).semantics(mergeDescendants=true){
                contentDescription="New city"
                stateDescription=if(compact)"Collapsed" else "Expanded"
            }.clickable(role=Role.Button){tick();open()},contentAlignment=Alignment.CenterStart){
            Icon(Icons.Rounded.Add,null,Modifier.padding(start=16.dp).size(24.dp),tint=fluxInk)
            if(progress>0f)Text("New city",Modifier.offset(x=48.dp).wrapContentWidth(Alignment.Start,unbounded=true)
                .graphicsLayer{alpha=((progress-.22f)/.78f).coerceIn(0f,1f)}
                .clearAndSetSemantics{},color=fluxInk,fontSize=16.sp,fontWeight=FontWeight.Bold,maxLines=1)
        }
    }
}

@Composable private fun Profile(m:Model,onPreferences:()->Unit){
    var open by remember{mutableStateOf(false)}
    val picker=rememberLauncherForActivityResult(PickVisualMedia()){uri->if(uri!=null)m.changePhoto(uri)}
    Box{
        Box(Modifier.size(46.dp).border(2.dp,cs.primary,CircleShape).padding(4.dp).clip(CircleShape)
            .background(cs.primaryContainer).clickable{open=true},contentAlignment=Alignment.Center){
            val photo=m.photo
            if(m.photoBusy)CircularProgressIndicator(Modifier.size(19.dp),strokeWidth=2.dp)
            else if(photo==null)Icon(Icons.Filled.Person,"Profile",tint=cs.onPrimaryContainer)
            else coil.compose.AsyncImage(photo,"Profile",Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false},shape=tile){
            DropdownMenuItem(text={Text(if(m.photo==null)"Choose photo" else "Change photo")},
                leadingIcon={Icon(Icons.Default.AddPhotoAlternate,null)},enabled=!m.photoBusy,
                onClick={open=false;picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))})
            if(m.photo!=null)DropdownMenuItem(text={Text("Remove photo")},enabled=!m.photoBusy,
                leadingIcon={Icon(Icons.Default.DeleteOutline,null)},onClick={open=false;m.changePhoto(null)})
            DropdownMenuItem(text={Text("Preferences")},leadingIcon={Icon(Icons.Default.Tune,null)},onClick={open=false;onPreferences()})
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Flux(m:Model){
    val context=LocalContext.current
    val dark=if(m.theme==0)isSystemInDarkTheme() else m.theme!=1
    val accent=remember(context,m.dynamic,LocalConfiguration.current){
        when{
            !m.dynamic->Color(0xffc1cad6)
            Build.VERSION.SDK_INT>=31->dynamicDarkColorScheme(context).primary
            else->Color(0xffbbd1ff)
        }
    }
    val base=if(m.dynamic&&Build.VERSION.SDK_INT>=31){
        if(dark)dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }else if(dark)evergreen else paper
    val colors=if(m.theme==3)base.copy(background=Color.Black,surface=Color.Black,surfaceContainerLow=Color(0xff101014)) else base
    val view=LocalView.current
    SideEffect {
        WindowCompat.getInsetsController((context as Activity).window,view).apply{
            isAppearanceLightStatusBars=!dark
            isAppearanceLightNavigationBars=!dark
        }
    }
    var asked by rememberSaveable{mutableStateOf(m.sample||m.store.prefs.getBoolean("dailyAsked",false)||m.daily)}
    val snackbar=remember{SnackbarHostState()}
    LaunchedEffect(m.message){if(m.message.isNotBlank()){snackbar.showSnackbar(m.message);m.message=""}}
    val enabled=m.motion && Settings.Global.getFloat(context.contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f
    val pager=rememberPagerState(initialPage=m.tab){4}
    val tick:()->Unit={if(m.vibrate)view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)}
    val scope=rememberCoroutineScope()
    fun go(i:Int){
        scope.launch {
            if(enabled)pager.animateScrollToPage(i,animationSpec=tween(280))
            else pager.scrollToPage(i)
        }
    }
    LaunchedEffect(m.request){m.request?.let{m.request=null;go(it)}}
    LaunchedEffect(pager.settledPage){
        if(m.tab!=pager.settledPage)tick()
        m.tab=pager.settledPage
    }
    CompositionLocalProvider(animations provides enabled,haptics provides tick,fluxAccent provides accent){
        MaterialTheme(colorScheme=colors){
            BackHandler(m.tab!=0 && m.sheet.isEmpty()){go(0)}
            val scrolls=List(4){rememberScrollState()}
            val today=scrolls[0]
            var compact by rememberSaveable{mutableStateOf(false)}
            val scrollListener=remember(today){
                object:NestedScrollConnection{
                    override fun onPreScroll(available:Offset,source:NestedScrollSource):Offset{
                        if(source==NestedScrollSource.UserInput && available.y>0f)compact=false
                        return Offset.Zero
                    }
                    override fun onPostScroll(consumed:Offset,available:Offset,source:NestedScrollSource):Offset{
                        if(source==NestedScrollSource.UserInput && consumed.y<0f)compact=true
                        return Offset.Zero
                    }
                }
            }
            LaunchedEffect(m.place.key){today.scrollTo(0);compact=false}
            Scaffold(snackbarHost={SnackbarHost(snackbar)},bottomBar={Dock(pager,::go)},
                floatingActionButton={
                    if(pager.currentPage==0 && m.cities.size<16){
                        NewCityButton(compact && today.canScrollBackward){m.sheet="places"}
                    }
                }){padding->
                Column(Modifier.fillMaxSize().padding(padding).widthIn(max=740.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Row(Modifier.widthIn(max=740.dp).fillMaxWidth().padding(horizontal=16.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically){
                        AppIcon()
                        Spacer(Modifier.width(9.dp))
                        BoxWithConstraints(Modifier.weight(1f)){
                            val page=listOf("weather","forecast","radar","menu")[pager.currentPage]
                            val room=maxWidth.value/LocalDensity.current.fontScale
                            val title=if(room<115f)page else "flux $page"
                            Heavy(title,when{room>=182f->26;room>=155f->22;else->19})
                        }
                        IconButton({m.sheet="places"},Modifier.background(cs.surfaceContainer,CircleShape)){Icon(Icons.Outlined.LocationOn,"Saved places")}
                        Spacer(Modifier.width(9.dp))
                        Profile(m){go(3)}
                    }
                    if(m.sample)Sub("Preview · sample weather")
                    Box(Modifier.height(2.dp)){if(m.busy)LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))}
                    HorizontalPager(pager,Modifier.fillMaxSize(),verticalAlignment=Alignment.Top){tab->
                        Column(Modifier.widthIn(max=740.dp).fillMaxSize().graphicsLayer{
                            if(enabled){
                                val distance=abs(pager.getOffsetDistanceInPages(tab)).coerceIn(0f,1f)
                                alpha=1f-distance*.48f
                                scaleX=1f-distance*.035f
                                scaleY=scaleX
                            }
                        }.then(if(tab==0)Modifier.nestedScroll(scrollListener) else Modifier).verticalScroll(scrolls[tab]).padding(horizontal=15.dp)){
                            if(tab==0){
                                m.data?.let{AtAGlance(m,it)}
                                Hero(m)
                            }
                            val w=m.data
                            if(tab<2 && m.error){
                                Text(if(w==null)"Couldn’t load ${m.place.name}. Check your connection or choose a city." else "Offline · showing saved weather",color=cs.error)
                                TextButton({m.refresh(true)}){Text("Try again")}
                            }
                            when(tab){
                                0,1 -> if(w!=null) key(m.place.key) {
                                    if(tab==0) Today(m,w) else Forecast(m,w)
                                    TextButton(onClick={m.refresh(true)},modifier=Modifier.align(Alignment.CenterHorizontally)){
                                        Icon(Icons.Default.Refresh,null);Text("  Updated "+w.local.format(DateTimeFormatter.ofPattern("MMM d, HH:mm z")))
                                    }
                                    if(w.days.first().date!=LocalDate.now(w.zone))Sub("Saved forecast for ${w.days.first().date}")
                                } else if(m.busy) Box(Modifier.fillMaxWidth().height(230.dp).background(cs.surfaceContainer,tile),contentAlignment=Alignment.Center){CircularProgressIndicator()}
                                2 -> if(pager.currentPage==2 || m.tab==2)key(m.place.key){Radar(m)}
                                else -> Menu(m)
                            }
                            Spacer(Modifier.height(if(tab==0)94.dp else 22.dp))
                        }
                    }
                }
            }
            if(!asked && m.data!=null && m.sheet.isEmpty()){
                fun close(){asked=true;m.store.prefs.edit().putBoolean("dailyAsked",true).apply()}
                val permission=androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                ){allowed->
                    if(allowed){m.daily=true;m.save()}
                    else m.message="Daily forecast is off. Enable it later in Menu."
                    close()
                }
                AlertDialog(onDismissRequest={close()},title={Heavy("Morning forecast",22)},
                    text={Text("Get the high, low and rain chance for ${m.alerts.name} each day after 8 AM. You can change the time in Menu.")},
                    confirmButton={TextButton({
                        if(Build.VERSION.SDK_INT>=33)permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        else {m.daily=true;m.save();close()}
                    }){Text("Enable")}},
                    dismissButton={TextButton({close()}){Text("Not now")}})
            }
            if(m.sheet.isNotEmpty()) ModalBottomSheet(onDismissRequest={m.sheet=""}){
                if(m.sheet=="places") Places(m) else {
                    Column(Modifier.padding(horizontal=22.dp,vertical=15.dp)){
                        Heavy(m.sheet.substringBefore("\n"),23,lines=3)
                        Spacer(Modifier.height(12.dp))
                        Text(m.sheet.substringAfter("\n"))
                        Button({m.sheet=""},Modifier.fillMaxWidth().padding(vertical=20.dp)){Text("Done")}
                    }
                }
            }
        }
    }
}
