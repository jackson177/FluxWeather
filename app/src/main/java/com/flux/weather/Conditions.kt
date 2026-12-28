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

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*

fun chance(n:Int)=if(n<0)"—" else "$n%"
@Composable fun Today(m:Model,w:Weather){
    var mode by rememberSaveable{mutableIntStateOf(0)}
    Section("Next 24 hours"){TextButton({m.request=1}){Text("10 days  ›")}}
    Seg(listOf("Temperature","Rain","Wind"),mode){mode=it}
    LazyRow(Modifier.padding(top=10.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
        items(w.upcoming().take(24)){h->
            Column(Modifier.clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainer).springTap{
                m.sheet="${h.time.toLocalTime()} · ${label(h.code)}\n${m.temp(h.temp)}  ·  ${chance(h.rain)} precipitation  ·  ${m.wind(h.wind)}"
            }.padding(vertical=13.dp).widthIn(min=66.dp).padding(horizontal=7.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Sub(h.time.format(DateTimeFormatter.ofPattern("h a",Locale.US)))
                Sky(h.code,!h.daylight)
                Heavy(when(mode){0->m.temp(h.temp);1->chance(h.rain);else->m.wind(h.wind)},15)
            }
        }
    }
    RadarPreview(m,w)
    ConditionsBoard(m,w)
}
