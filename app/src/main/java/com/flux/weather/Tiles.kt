package com.flux.weather

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toBitmap
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import coil.decode.SvgDecoder
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

class FrogWidget : WeatherWidget()
class PillWidget : WeatherWidget()

class TileWorker(c: Context, args: WorkerParameters) : CoroutineWorker(c,args) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext
        val manager = AppWidgetManager.getInstance(c)
        val store = Store(c)
        val home = store.home()
        val painter = TilePainter(c,home,store.cached(home),store.prefs.getBoolean("f",false))
        for (type in listOf(FrogWidget::class.java,PillWidget::class.java)) {
            val pill = type == PillWidget::class.java
            for (id in WeatherWidget.ids(c,type)) {
                val opts = manager.getAppWidgetOptions(id)
                fun dimension(key:String, fallback:Int) = opts.getInt(key).takeIf { it>0 } ?: fallback
                val w = dimension(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,168)
                val h = dimension(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,if(pill)64 else 168)
                val wide = dimension(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,w)
                val short = dimension(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,h)
                val sizes = if (Build.VERSION.SDK_INT >= 31)
                    opts.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                        ?.filter { it.width>0 && it.height>0 }?.distinct()?.take(4).orEmpty()
                    else emptyList()
                val views = if (Build.VERSION.SDK_INT >= 31 && sizes.isNotEmpty()) {
                    RemoteViews(sizes.associateWith { painter.render(it.width,it.height,pill,sizes.size) })
                } else if (w==wide && h==short) painter.render(w.toFloat(),h.toFloat(),pill)
                else RemoteViews(painter.render(wide.toFloat(),short.toFloat(),pill,2),
                    painter.render(w.toFloat(),h.toFloat(),pill,2))
                ensureActive()
                manager.updateAppWidget(id,views)
            }
        }
        Result.success()
    }
}

// Render on a worker so launchers only need standard RemoteViews and never decode SVGs.
internal class TilePainter(private val c:Context, private val city:Place,
                           private val weather:Weather?, private val fahrenheit:Boolean) {
    private val dark = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    private val colors = fluxPalette(c,dark,false,true)
    private val bg = colors.surfaceContainer.toArgb()
    private val fg = colors.primary.toArgb()
    private val icons = mutableMapOf<String,Bitmap>()
    private val art by lazy { weather?.let {
        val (id,focus) = scene(it.code,it.night)
        BitmapFactory.decodeResource(c.resources,id) to focus
    } }
    private fun temp(v:Double) = degree(v,fahrenheit)

    private suspend fun icon(canvas:Canvas,code:Int,night:Boolean,x:Float,y:Float,size:Float) {
        val name = hylaIcon(code,night)
        val mode = if(dark)"dark" else "light"
        val bitmap = icons[name] ?: run {
            val request = ImageRequest.Builder(c).data("file:///android_asset/hyla/$mode/$name.svg")
                .decoderFactory(SvgDecoder.Factory()).size(256).allowHardware(false).build()
            val result = c.imageLoader.execute(request) as? SuccessResult ?: return
            result.drawable.toBitmap(256,256).also { icons[name]=it }
        }
        canvas.drawBitmap(bitmap,null,RectF(x-size/2,y-size/2,x+size/2,y+size/2),Paint(Paint.FILTER_BITMAP_FLAG))
    }

    suspend fun render(width:Float,height:Float,pill:Boolean,variants:Int=1):RemoteViews {
        val dm = c.resources.displayMetrics
        val w = width.coerceIn(60f,1000f)
        val h = height.coerceIn(32f,1000f)
        // Share a bounded bitmap budget across portrait and landscape layouts.
        val budget = min(900000f,dm.widthPixels*dm.heightPixels*.9f) / variants
        val scale = min(dm.density,sqrt(budget/(w*h)))
        val out = Bitmap.createBitmap((w*scale).roundToInt(),(h*scale).roundToInt(),Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.scale(scale,scale)
        val radius = if(pill)h/2 else min(26f,min(w,h)*.13f)
        val bounds = RectF(0f,0f,w,h)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.color = bg
        canvas.drawRoundRect(bounds,radius,radius,paint)
        canvas.clipPath(Path().apply { addRoundRect(bounds,radius,radius,Path.Direction.CW) })
        fun text(value:String,x:Float,y:Float,size:Float,room:Float,bold:Boolean=false,center:Boolean=false) {
            paint.color = fg
            paint.typeface = if(bold)Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            paint.textAlign = if(center)Paint.Align.CENTER else Paint.Align.RIGHT
            paint.textSize = size
            paint.textSize = size * (room/paint.measureText(value).coerceAtLeast(1f)).coerceIn(.72f,1f)
            var display = value
            if(paint.measureText(value)>room){
                val end = paint.breakText(value,true,(room-paint.measureText("…")).coerceAtLeast(0f),null)
                display = value.take(end)+"…"
            }
            canvas.drawText(display,x,y-(paint.ascent()+paint.descent())/2,paint)
        }
        val v = weather
        val degrees = v?.let { temp(it.temp) } ?: "—"
        if(pill || h<82f) {
            val size = min(h*.69f,w*.31f)
            if(v!=null)icon(canvas,v.code,v.night,w*.21f,h*.5f,size)
            else text("↻",w*.22f,h*.5f,size,w*.36f,center=true)
            text(degrees,w*.88f,h*.49f,min(h*.51f,w*.23f),w*.49f,true)
        } else {
            val wide = w>=h*1.47f && w>=225f
            val tall = h>=w*1.38f && h>=215f
            val panel = if(wide) w*.53f else w
            val top = min(h*(if(tall).45f else .64f),panel*.77f)
            val artHeight = min(h-top,max(h*.37f,w*.20f)).coerceAtMost(h*.46f)
            art?.let { (image,focus) ->
                val factor = max(w/image.width,artHeight/image.height)
                val span = image.width*factor
                val left = (w*.5f-span*focus).coerceIn(min(0f,w-span),0f)
                canvas.drawBitmap(image,null,RectF(left,h-artHeight,left+span,h),paint)
                paint.shader = LinearGradient(0f,h-artHeight,0f,h-artHeight*.64f,bg,bg and 0xffffff,Shader.TileMode.CLAMP)
                canvas.drawRect(0f,h-artHeight,w,h,paint)
                paint.shader = null
            }
            val edge = panel*.91f
            val room = panel*.57f
            if(v==null){
                text(city.name,w*.5f,h*.4f,18f,w*.85f,true,true)
                text("Tap to refresh",w*.5f,h*.6f,14f,w*.85f,center=true)
            } else {
                icon(canvas,v.code,v.night,panel*.235f,top*.39f,min(panel*.32f,top*.57f))
                text(degrees,edge,top*.29f,top*.31f,room,true)
                text(city.name,edge,top*.55f,top*.132f,room,true)
                text(label(v.code),edge,top*.703f,top*.128f,room)
                val day = v.days.first()
                text("H "+temp(day.high)+" / L "+temp(day.low),edge,top*.856f,top*.126f,panel*.78f)
                if(wide || tall){
                    val next = v.upcoming().drop(1).take(if(wide)3 else 4)
                    val start = if(wide)panel else w*.055f
                    val slot = (w-start-w*.055f)/next.size.coerceAtLeast(1)
                    val center = if(wide)top*.53f else (top+h-artHeight)*.5f
                    val unit = min(slot*.32f,if(wide)top*.13f else (h-artHeight-top)*.16f)
                    next.forEachIndexed { i,hour ->
                        val x = start+slot*(i+.5f)
                        text(hour.time.format(DateTimeFormatter.ofPattern("ha",Locale.US)),x,center-unit*1.96f,unit*.87f,slot*.96f,center=true)
                        icon(canvas,hour.code,!hour.daylight,x,center,unit*2.24f)
                        text(temp(hour.temp),x,center+unit*1.95f,unit,slot*.96f,true,true)
                    }
                }
            }
        }
        val description = if(v==null)"${city.name}, tap to refresh" else
            "${city.name}, $degrees, ${label(v.code)}, high ${temp(v.days.first().high)}, low ${temp(v.days.first().low)}"
        return RemoteViews(c.packageName,R.layout.weather_tile).apply {
            setImageViewBitmap(R.id.weather_tile,out)
            setContentDescription(R.id.weather_tile,description)
            setOnClickPendingIntent(R.id.weather_tile,launchApp(c))
        }
    }
}
