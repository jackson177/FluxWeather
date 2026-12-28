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

// Widgets and notifications render the same local SVG as the in-app Sky composable.
internal suspend fun hylaBitmap(c:Context, name:String, dark:Boolean):Bitmap? {
    val mode = if(dark)"dark" else "light"
    val request = ImageRequest.Builder(c).data("file:///android_asset/hyla/$mode/$name.svg")
        .decoderFactory(SvgDecoder.Factory()).size(256).allowHardware(false).build()
    val result = c.imageLoader.execute(request) as? SuccessResult ?: return null
    return result.drawable.toBitmap(256,256)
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
    private fun temp(v:Double) = degree(v,fahrenheit)

    private suspend fun icon(canvas:Canvas,code:Int,night:Boolean,x:Float,y:Float,size:Float) {
        val name = hylaIcon(code,night)
        val bitmap = icons[name] ?: hylaBitmap(c,name,dark)?.also { icons[name]=it } ?: return
        canvas.drawBitmap(bitmap,null,RectF(x-size/2,y-size/2,x+size/2,y+size/2),Paint(Paint.FILTER_BITMAP_FLAG))
    }

    suspend fun render(width:Float,height:Float,pill:Boolean,variants:Int=1):RemoteViews {
        val dm = c.resources.displayMetrics
        val w = width.coerceIn(60f,1000f)
        val h = height.coerceIn(32f,1000f)
        // Share a bounded bitmap budget across portrait and landscape layouts.
        val budget = min(2000000f,dm.widthPixels*dm.heightPixels*1.2f) / variants
        val scale = min(dm.density,sqrt(budget/(w*h)))
        val out = Bitmap.createBitmap((w*scale).roundToInt(),(h*scale).roundToInt(),Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.scale(scale,scale)
        val compact = pill || h<82f
        val visibleHeight = if(compact) h*.83f else h
        val radius = if(compact)visibleHeight/2 else min(26f,min(w,h)*.13f)
        val inset = (h-visibleHeight)/2
        val bounds = RectF(0f,inset,w,h-inset)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.color = bg
        canvas.drawRoundRect(bounds,radius,radius,paint)
        canvas.clipPath(Path().apply { addRoundRect(bounds,radius,radius,Path.Direction.CW) })
        // The launcher lays out system text at its own density. Only the artwork is rasterized.
        val v = weather
        val degrees = v?.let { temp(it.temp) } ?: "—"
        val wide = w>=h*1.47f && w>=225f
        val tall = h>=w*1.38f && h>=215f
        val layout = when {
            compact -> R.layout.tile_pill
            wide -> R.layout.tile_wide
            tall -> R.layout.tile_tall
            else -> R.layout.tile_square
        }
        val labels = RemoteViews(c.packageName,layout)
        fun line(id:Int,value:String) {
            labels.setTextViewText(id,value)
            labels.setTextColor(id,fg)
        }
        line(R.id.tile_temp,degrees)
        if(compact) {
            val size = min(visibleHeight*.66f,w*.26f)
            if(v!=null)icon(canvas,v.code,v.night,w*.21f,h*.5f,size)
        } else {
            val panel = if(wide) w*.53f else w
            val top = h*(if(tall).42f else .64f)
            val artHeight = h*(if(tall).44f else .51f)
            if(v!=null){
                val (id,subject)=scene(v.code,v.night)
                val (image,focus)=SceneRenderer.load(c.resources,id,subject)
                val factor = max(w/(image.width*1.64f),artHeight/image.height)
                val span = image.width*factor
                val left = w*.5f-span*focus
                // Extend only the scenery into the outer edges of wide launcher slots.
                val shader=BitmapShader(image,Shader.TileMode.MIRROR,Shader.TileMode.CLAMP)
                shader.setLocalMatrix(Matrix().apply {
                    setScale(factor,factor)
                    postTranslate(left,h-artHeight+(artHeight-image.height*factor)*.5f)
                })
                paint.shader=shader
                canvas.drawRect(0f,0f,w,h,paint)
                paint.shader = LinearGradient(0f,0f,0f,h,
                    intArrayOf(bg,bg,bg and 0xffffff),
                    floatArrayOf(0f,if(tall).578f else .525f,if(tall).649f else .61f),Shader.TileMode.CLAMP)
                canvas.drawRect(0f,0f,w,h,paint)
                paint.shader = null
            }
            line(R.id.tile_city,city.name)
            line(R.id.tile_condition,v?.let { label(it.code) } ?: "Tap to refresh")
            line(R.id.tile_range,v?.days?.firstOrNull()?.let { "H "+temp(it.high)+" / L "+temp(it.low) } ?: "")
            if(v!=null){
                icon(canvas,v.code,v.night,panel*.2f,top*.38f,min(panel*.29f,top*.54f))
                if(wide || tall){
                    val times = intArrayOf(R.id.tile_time0,R.id.tile_time1,R.id.tile_time2,R.id.tile_time3)
                    val temps = intArrayOf(R.id.tile_degree0,R.id.tile_degree1,R.id.tile_degree2,R.id.tile_degree3)
                    val count = if(wide)3 else 4
                    val start = if(wide)panel else w*.055f
                    val slot = (w-start-w*.055f)/count
                    val center = if(wide)top*.53f else h*.525f
                    val size = min(slot*.70f,if(wide)top*.30f else h*.076f)
                    v.upcoming().drop(1).take(count).forEachIndexed { i,hour ->
                        line(times[i],hour.time.format(DateTimeFormatter.ofPattern("ha",Locale.US)))
                        icon(canvas,hour.code,!hour.daylight,start+slot*(i+.5f),center,size)
                        line(temps[i],temp(hour.temp))
                    }
                }
            }
        }
        val description = if(v==null)"${city.name}, tap to refresh" else
            "${city.name}, $degrees, ${label(v.code)}, high ${temp(v.days.first().high)}, low ${temp(v.days.first().low)}"
        return RemoteViews(c.packageName,R.layout.weather_tile).apply {
            setImageViewBitmap(R.id.tile_art,out)
            removeAllViews(R.id.tile_labels)
            addView(R.id.tile_labels,labels)
            setContentDescription(R.id.weather_tile,description)
            setOnClickPendingIntent(R.id.weather_tile,launchApp(c))
        }
    }
}
