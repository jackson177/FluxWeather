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

import androidx.compose.foundation.pager.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.material.icons.rounded.*

val haptics = compositionLocalOf<() -> Unit> { {} }
internal fun pillWidth(position: Float) = 64f + 16f * abs(sin(position * Math.PI)).toFloat()
internal fun coversTab(position: Float, index: Int, slot: Float):Boolean {
    val distance = abs(position - index)
    return distance < .5f && distance * slot <= pillWidth(position) / 2
}
private fun PagerState.position() = currentPage + currentPageOffsetFraction

@Composable fun Dock(pager:PagerState,select:(Int)->Unit){
    val pill=cs.secondaryContainer
    Box(Modifier.fillMaxWidth().background(cs.surfaceContainerLow).navigationBarsPadding().padding(vertical=8.dp)){
        Canvas(Modifier.fillMaxWidth().height(32.dp)){
            val pos=pager.position()
            val slot=size.width/tabs.size
            val cx=slot*(pos+.5f)
            val x=if(layoutDirection==LayoutDirection.Rtl)size.width-cx else cx
            val w=minOf(slot,pillWidth(pos).dp.toPx())
            drawRoundRect(pill,Offset(x-w/2,0f),Size(w,size.height),CornerRadius(size.height/2))
        }
        Row(Modifier.fillMaxWidth()){
            tabs.forEachIndexed { i,name->
                val density=LocalDensity.current
                var slot by remember{mutableFloatStateOf(0f)}
                val filled by remember(pager,i){derivedStateOf{coversTab(pager.position(),i,slot)}}
                val scale by animateFloatAsState(if(filled)1.06f else 1f,if(animations.current)spring(.75f,550f) else snap(),label="tab")
                Column(Modifier.weight(1f).onSizeChanged{slot=it.width/density.density}
                    .selectable(pager.settledPage==i,role=Role.Tab,interactionSource=remember{MutableInteractionSource()},indication=null){select(i)},
                    horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.height(32.dp),contentAlignment=Alignment.Center){
                        val tint=if(filled)cs.onSecondaryContainer else muted
                        val mod=Modifier.size(24.dp).graphicsLayer{scaleX=scale;scaleY=scale}
                        when(i){
                            0->Icon(if(filled)Icons.Rounded.WbSunny else Icons.Outlined.WbSunny,null,mod,tint)
                            1->Icon(if(filled)Icons.Rounded.CalendarMonth else Icons.Outlined.CalendarMonth,null,mod,tint)
                            2->RadarGlyph(mod,tint,filled)
                            else->Icon(painterResource(if(filled)R.drawable.flux_menu_selected else R.drawable.flux_menu),null,mod,tint)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Heavy(name,12,color=if(filled)cs.onSurface else muted)
                }
            }
        }
    }
}
@Composable fun RadarGlyph(mod:Modifier,tint:Color,filled:Boolean){
    val angle by animateFloatAsState(if(filled)0f else -55f,if(animations.current)spring(.7f,320f) else snap(),label="Sweep")
    val bg=cs.secondaryContainer
    Canvas(mod){
        val u=size.width/24
        val line=if(filled)bg else tint
        if(filled)drawCircle(tint,10.8f*u) else drawCircle(tint,9.9f*u,style=Stroke(1.9f*u))
        drawCircle(line,5.8f*u,style=Stroke(1.55f*u))
        rotate(angle){
            drawArc(line.copy(.32f),-95f,49f,true,Offset(u*3,u*3),Size(u*18,u*18))
            drawLine(line,center,Offset(18.4f*u,5.6f*u),u*2,StrokeCap.Round)
        }
        drawCircle(line,2.1f*u)
        drawCircle(line,1.55f*u,Offset(7*u,15*u))
    }
}
