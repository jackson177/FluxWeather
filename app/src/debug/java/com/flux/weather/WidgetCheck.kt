package com.flux.weather

import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import kotlin.math.roundToInt

// Exercise the same RemoteViews an app widget host inflates, using local sample data.
class WidgetCheck : ComponentActivity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setBackgroundColor(0xff101114.toInt())
        }
        setContentView(root)
        lifecycleScope.launch {
            val tile = TilePainter(this@WidgetCheck,baghdad,example(),false)
            val pill = TilePainter(this@WidgetCheck,baghdad,example().copy(temp=7.0,code=63),false)
            val tall = TilePainter(this@WidgetCheck,Place("Mosul",36.34,43.12),
                example().copy(code=3,night=true,temp=10.0),false)
            val row = LinearLayout(this@WidgetCheck).also { root.addView(it) }
            val left = LinearLayout(this@WidgetCheck).apply { orientation=LinearLayout.VERTICAL }
            row.addView(left)
            val density = resources.displayMetrics.widthPixels / 372f
            suspend fun add(group:LinearLayout,p:TilePainter,w:Int,h:Int) {
                val remote = withContext(Dispatchers.Default){p.render(w.toFloat(),h.toFloat(),p===pill)}
                val view = remote.apply(this@WidgetCheck,group)
                group.addView(view,LinearLayout.LayoutParams((w*density).roundToInt(),(h*density).roundToInt()).apply {
                    val pad=(5*density).roundToInt()
                    setMargins(pad,pad,pad,pad)
                })
            }
            add(left,tile,168,168)
            add(left,pill,168,62)
            add(row,tall,168,306)
            add(root,tile,346,156)
            val manager=getSystemService(android.app.NotificationManager::class.java)
            manager.createNotificationChannel(android.app.NotificationChannel("weather","Weather updates",
                android.app.NotificationManager.IMPORTANCE_LOW))
            val sample=weatherNotification(this@WidgetCheck,2,false)
                .setContentTitle("Baghdad · Sample forecast")
                .setContentText("Partly cloudy · ↑ 24°  ↓ 12°").build()
            check(sample.getLargeIcon()!=null && sample.smallIcon!=null)
            manager.notify(37,sample)
        }
    }
}
