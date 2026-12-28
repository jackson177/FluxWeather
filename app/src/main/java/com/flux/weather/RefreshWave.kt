package com.flux.weather

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

// A drag fills the track from the leading edge. During refresh a rounded wave travels along it.
@Composable
internal fun RefreshWave(busy:Boolean, fraction:Float, motion:Boolean) {
    val pull = fraction.coerceIn(0f,1f)
    val reveal by animateFloatAsState(if(busy)1f else pull,
        if(motion)tween(if(busy)150 else 90) else snap(),label="Refresh reveal")
    if(!busy && reveal<=0f){Spacer(Modifier.height(2.dp));return}
    val phase = if(busy && motion) {
        rememberInfiniteTransition(label="Weather refresh").animateFloat(
            0f,1f,infiniteRepeatable(tween(1550,easing=LinearEasing)),label="Wave phase")
    } else null
    val accent=cs.primary
    val track=cs.surfaceContainerHigh
    val semantics=if(busy)Modifier.progressSemantics() else Modifier.progressSemantics(pull)
    Canvas(Modifier.fillMaxWidth().height(2.dp+22.dp*reveal).padding(horizontal=20.dp)
        .then(semantics).semantics{
            contentDescription=if(busy)"Refreshing weather" else if(pull>=1f)"Release to refresh" else "Pull to refresh"
        }){
        val t=phase?.value ?: 0f
        val thickness=4.dp.toPx()*reveal
        val amplitude=3.5.dp.toPx()*reveal
        val wavelength=28.dp.toPx()
        val mid=size.height/2
        val len=size.width
        val slide=if(phase==null)0f else (1f-cos(2f*PI.toFloat()*t))/2f
        val left=len*slide*.58f
        val right=if(phase==null)len*reveal else left+len*(.42f+.25f*sin(PI.toFloat()*slide))
        val gap=9.dp.toPx()
        fun rail(a:Float,b:Float){
            if(b>a)drawLine(track,androidx.compose.ui.geometry.Offset(a,mid),
                androidx.compose.ui.geometry.Offset(b,mid),thickness,StrokeCap.Round)
        }
        rail(0f,left-gap)
        rail(right+gap,len)
        val wave=Path()
        var x=left
        while(x<=right){
            val y=mid+amplitude*sin((x/wavelength-t*3f)*2f*PI.toFloat())
            if(x==left)wave.moveTo(x,y) else wave.lineTo(x,y)
            x+=1.25f
        }
        drawPath(wave,accent,style=Stroke(thickness,cap=StrokeCap.Round,join=StrokeJoin.Round))
    }
}
