package com.tessera.app.widget

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import com.tessera.app.ui.PaintRenderer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.tessera.app.MainActivity
import com.tessera.app.R
import com.tessera.app.core.LifeCalendar
import com.tessera.app.core.LifeStatus
import com.tessera.app.data.TesseraSettings
import com.tessera.app.data.TesseraStore
import com.tessera.app.data.WeekReflection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WidgetDate: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM", Locale.US)

private fun widgetRange(start: LocalDate, end: LocalDate): String =
    if (start.month == end.month) {
        "${start.dayOfMonth}–${end.dayOfMonth} ${end.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"
    } else {
        "${start.format(WidgetDate)} – ${end.format(WidgetDate)}"
    }

/**
 * The widget sits on the launcher, so it follows the launcher's theme, not
 * the app's last state. Glance resolves its colours when a widget is
 * composed, so the palette is picked once per composition from the night
 * flag and every text style is built with it.
 */
private class WidgetPalette(val dark: Boolean) {
    // Every colour is baked from the same night flag as the card and the
    // strip bitmap. Handing the text to resource ids let the launcher
    // re-resolve it on a theme switch while the baked card stayed put, so a
    // widget could sit half light and half night; as a snapshot it is one
    // theme or the other until it is composed again.
    val ink = ColorProvider(Color(if (dark) 0xFFEDEAE0 else 0xFF141815))
    val soft = ColorProvider(Color(if (dark) 0xFF9DA59B else 0xFF5F665F))
    val accent = ColorProvider(Color(if (dark) 0xFFD88A5A else 0xFFA64A2A))
    val track = ColorProvider(Color(if (dark) 0xFF303830 else 0xFFD4D3C8))

    val weekMedium = TextStyle(
        color = ink,
        fontSize = 34.sp,
        fontWeight = FontWeight.Normal,
        fontFamily = FontFamily.SansSerif,
    )

    val weekSmall = TextStyle(
        color = ink,
        fontSize = 19.sp,
        fontWeight = FontWeight.Normal,
        fontFamily = FontFamily.SansSerif,
    )

    val meta = TextStyle(color = soft, fontSize = 10.sp)
    val tiny = TextStyle(color = soft, fontSize = 9.sp)
    val percent = TextStyle(color = accent, fontSize = 11.sp)
    val pending = TextStyle(color = accent, fontSize = 10.sp)
}

private val LocalWidgetPalette = staticCompositionLocalOf { WidgetPalette(dark = false) }

/**
 * A running process hears the system theme change here. Manifest receivers
 * stopped seeing CONFIGURATION_CHANGED on modern Android, so the widget used
 * to keep the previous theme until the app was opened; with a callback on
 * the application it re-composes as soon as the night flag moves, while the
 * process is alive.
 */
private object NightWatcher : ComponentCallbacks2 {
    private var app: Context? = null
    private var lastNight: Boolean? = null

    fun install(context: Context, night: Boolean) {
        app = context.applicationContext
        if (lastNight != null) {
            lastNight = night
            return
        }
        lastNight = night
        context.applicationContext.registerComponentCallbacks(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        val context = app ?: return
        val night = (newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        if (night == lastNight) return
        lastNight = night
        CoroutineScope(Dispatchers.Default).launch {
            // Compose once the process has actually taken the new
            // configuration, not in the frame the broadcast arrives.
            delay(250)
            TesseraWidget().updateAll(context)
        }
    }

    override fun onLowMemory() {}
    override fun onTrimMemory(level: Int) {}
}

private fun Context.isNight(): Boolean {
    val mode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return mode == Configuration.UI_MODE_NIGHT_YES
}

class TesseraWidget : GlanceAppWidget() {

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable,
    ) {
        Log.e("TesseraWidget", "composition failed for widget $appWidgetId", throwable)
        super.onCompositionError(context, glanceId, appWidgetId, throwable)
    }

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = TesseraStore(context).settings.first()
        NightWatcher.install(context, context.isNight())
        provideContent {
            val dark = LocalContext.current.isNight()
            CompositionLocalProvider(
                LocalWidgetPalette provides WidgetPalette(dark),
            ) {
                TesseraWidgetContent(settings)
            }
        }
    }
}

class TesseraWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TesseraWidget()

    /**
     * A theme switch is a configuration change, not an update: re-render the
     * widgets so the night colours are the ones on the paper.
     */
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_CONFIGURATION_CHANGED) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    // The broadcast itself lands before the process's own
                    // resources have taken the new configuration: rendered
                    // at that instant the palette resolved the old night
                    // flag while the card's drawable resolved the new one,
                    // so a dark card got a dark week number. Wait for the
                    // configuration, then compose.
                    delay(800)
                    Log.d("TesseraWidget", "config refresh night=${context.isNight()}")
                    TesseraWidget().updateAll(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}

suspend fun refreshTesseraWidgets(context: Context) {
    val ids = GlanceAppWidgetManager(context).getGlanceIds(TesseraWidget::class.java)
    Log.d("TesseraWidget", "refresh ${ids.size} widget(s)")
    TesseraWidget().updateAll(context)
}

@Composable
private fun TesseraWidgetContent(settings: TesseraSettings) {
    val context = LocalContext.current
    val medium = LocalSize.current.width >= 200.dp
    val wp = LocalWidgetPalette.current
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(
                    if (wp.dark) R.drawable.widget_bg_card else R.drawable.widget_bg_paper,
                ),
            )
            .clickable(
                actionStartActivity(
                    Intent(context, MainActivity::class.java).apply {
                        action = MainActivity.ACTION_OPEN_HOME
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    },
                ),
            )
            .padding(14.dp),
    ) {
        val dob = settings.dob
        if (dob == null) {
            Column {
                Text(
                    "Tessera",
                    style = TextStyle(
                        color = wp.ink,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Normal,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    "Open to begin",
                    style = TextStyle(color = wp.soft, fontSize = 12.sp),
                )
            }
        } else {
            val status = LifeCalendar.status(
                dob, LocalDate.now(), settings.lifespanYears, settings.weekStartDay
            )
            if (medium) {
                MediumContent(status, settings.reflections)
            } else {
                SmallContent(status, settings.reflections)
            }
        }
    }
}

@Composable
private fun SmallContent(status: LifeStatus, reflections: Map<Long, WeekReflection>) {
    WidgetBody(status, reflections, medium = false)
}

@Composable
private fun MediumContent(status: LifeStatus, reflections: Map<Long, WeekReflection>) {
    WidgetBody(status, reflections, medium = true)
}

/**
 * One composition for every size: the week ledger on the left, the year as a
 * vertical ribbon on the right. The ribbon takes the full height the launcher
 * gives, so no size opens with a block of empty paper under the content.
 */
@Composable
private fun WidgetBody(
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    medium: Boolean,
) {
    val wp = LocalWidgetPalette.current
    val nf = NumberFormat.getIntegerInstance(Locale.US)
    val size = LocalSize.current
    val lastCompleted = LifeCalendar.lastCompletedIndex(status)
    val pending = status.completedWeeks > 0 && reflections[lastCompleted]?.isMarked != true
    val weekStart = LifeCalendar.weekStart(status.dob, status.currentIndex0, status.weekStartDay)
    val weekEnd = LifeCalendar.weekEnd(status.dob, status.currentIndex0, status.weekStartDay)
    val lived = (status.completedWeeks + 1).coerceAtMost(status.totalWeeks.toLong())
    val fraction =
        if (status.totalWeeks == 0) 0f else lived.toFloat() / status.totalWeeks
    val percent = (fraction * 100).toInt()
    val percentExact = String.format(Locale.US, "%.1f", fraction * 100f)
    val age = LifeCalendar.completedYears(status.dob, status.today)
    val pendingIndex0 = if (pending) lastCompleted else null
    val contentWidth = (size.width - 28.dp).coerceAtLeast(60.dp)
    val week = nf.format(status.currentWeekNumber)
    val date = if (pending) "Last week is unmarked" else widgetRange(weekStart, weekEnd)
    val left = nf.format(status.weeksLeftAfterThis)

    // Wide, tall cards get the poster: header, full-width year band, footer.
    // Everything else gets the ledger, with the year as a vertical ribbon
    // that takes whatever height the launcher gives.
    val narrow = size.width < 200.dp
    if (size.height >= 150.dp && !narrow) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(week, style = wp.weekMedium)
                Spacer(GlanceModifier.defaultWeight())
                Text("$percentExact% of a life", style = wp.percent)
            }
            Text(date, style = if (pending) wp.pending else wp.meta)
            Spacer(GlanceModifier.height(10.dp))
            WidgetProgress(fraction, contentWidth, 2.dp)
            Spacer(GlanceModifier.defaultWeight())
            HorizontalYearStrip(status, reflections, contentWidth, pendingIndex0)
            Spacer(GlanceModifier.height(10.dp))
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                Text("age $age", style = wp.tiny)
                Spacer(GlanceModifier.defaultWeight())
                Text("$left to go", style = wp.tiny)
            }
        }
    } else {
        val stripHeight = (size.height - 28.dp).coerceAtLeast(48.dp)
        val gap = if (medium) 14.dp else 10.dp
        // The ribbon fills the height but never more than 45% of the width,
        // so the week number always has room to stay on one line.
        val stripWidth = minOf(
            stripHeight * VERTICAL_STRIP_RATIO,
            contentWidth * 0.38f,
        )
        val textWidth = (contentWidth - stripWidth - gap).coerceAtLeast(40.dp)
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = GlanceModifier
                    .width(textWidth)
                    .fillMaxHeight(),
            ) {
                Text(
                    week,
                    style = if (medium) wp.weekMedium else wp.weekSmall,
                    maxLines = 1,
                )
                Text(date, style = if (pending) wp.pending else wp.meta, maxLines = 1)
                Spacer(GlanceModifier.height(if (medium) 10.dp else 6.dp))
                Text(
                    if (medium) "$percent% of a life" else "$percent%",
                    style = wp.percent,
                )
                Spacer(GlanceModifier.height(5.dp))
                WidgetProgress(fraction, textWidth, 2.dp)
                Spacer(GlanceModifier.defaultWeight())
                Text("age $age", style = wp.tiny)
                Text("$left to go", style = wp.tiny)
            }
            Spacer(GlanceModifier.width(gap))
            VerticalYearStrip(
                status = status,
                reflections = reflections,
                width = stripWidth,
                pendingIndex0 = pendingIndex0,
            )
        }
    }
}

@Composable
private fun HorizontalYearStrip(
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    width: Dp,
    pendingIndex0: Long? = null,
) {
    val dark = LocalContext.current.isNight()
    val bitmap = remember(status, reflections, pendingIndex0, dark) {
        yearTilesBitmap(status, reflections, columns = 13, rows = 4, pendingIndex0, dark)
    }
    val ratio = bitmap.height.toFloat() / bitmap.width.toFloat()
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = "This year's weeks",
        modifier = GlanceModifier
            .width(width)
            .height(width * ratio),
    )
}

/** Width over height of the rendered 4 by 13 ribbon. */
private const val VERTICAL_STRIP_RATIO = 0.295f

@Composable
private fun VerticalYearStrip(
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    width: Dp,
    pendingIndex0: Long? = null,
) {
    val columns = 4
    val rows = 13
    val dark = LocalContext.current.isNight()
    val bitmap = remember(status, reflections, pendingIndex0, dark) {
        yearTilesBitmap(status, reflections, columns, rows, pendingIndex0, dark)
    }
    val ratio = bitmap.height.toFloat() / bitmap.width.toFloat()
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = "This year's weeks",
        modifier = GlanceModifier
            .width(width)
            .height(width * ratio),
    )
}

@Composable
private fun WidgetProgress(fraction: Float, width: Dp, height: Dp) {
    val wp = LocalWidgetPalette.current
    Box(
        modifier = GlanceModifier
            .width(width)
            .height(height)
            .background(wp.track),
    ) {
        if (fraction > 0f) {
            Box(
                modifier = GlanceModifier
                    .width((width * fraction).coerceAtLeast(1.dp))
                    .height(height)
                    .background(wp.accent),
            ) {}
        }
    }
}

private fun yearTilesBitmap(
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    columns: Int,
    rows: Int,
    pendingIndex0: Long? = null,
    dark: Boolean = false,
): Bitmap {
    val tile = 64f
    val gap = tile * 0.30f
    val width = (columns * tile + (columns - 1) * gap).toInt()
    val height = (rows * tile + (rows - 1) * gap).toInt()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val paper = android.graphics.Color.parseColor(if (dark) "#171B18" else "#F8F6EF")
    val ink = android.graphics.Color.parseColor(if (dark) "#8A8478" else "#141815")
    // A lived tile is paper that has been used, and on the night card it
    // has to read lighter than a week still to come: at #8A8478 the two
    // sat within two levels of each other and the strip read as one mass.
    val lived = android.graphics.Color.parseColor(if (dark) "#D6CFBC" else "#141815")
    val accent = android.graphics.Color.parseColor(if (dark) "#D88A5A" else "#A64A2A")
    // A painting is paint on paper in both themes, the same sheet the app's
    // grids give it: pigment multiplied into near-black paper disappears, so
    // a painted week on the night card would read as a hole in the strip.
    val paintingPaper = android.graphics.Color.parseColor(if (dark) "#F4F1E7" else "#F8F6EF")
    val paintingInk = android.graphics.Color.parseColor(if (dark) "#EDEAE0" else "#141815")
    // Future weeks on a night card: #3A423A sat about 2:1 against the
    // card and read as a hole. A tile still to come must read as a tile.
    val future = android.graphics.Color.parseColor(if (dark) "#414941" else "#A9A292")
    val radius = tile * 0.15f
    val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
    // The strip's tiles are rounded; a painting has to be cut to the same
    // shape, not laid on as a square.
    val clip = android.graphics.Path()

    for (row in 0 until rows) {
        for (col in 0 until columns) {
            val position = row * columns + col
            if (position >= 52) continue
            val index0 = status.currentRow * 52L + position
            val reflection = reflections[index0]
            val left = col * (tile + gap)
            val top = row * (tile + gap)
            val rect = RectF(left, top, left + tile, top + tile)
            val colour = reflection?.colourArgb?.toInt()
            val painted = reflection?.painting?.let {
                PaintRenderer.bitmap(it, tile.toInt(), paintingPaper, paintingInk)
            }
            fill.color = when {
                colour != null -> colour
                // The current tile is the one in hand, not a past one: it
                // takes the mid ink so its ring and dot read against it,
                // while a lived tile stays the lighter paper.
                index0 == status.currentIndex0 -> ink
                index0 < status.currentIndex0 -> lived
                else -> future
            }
            // The tile is laid down first and the painting sits on it. A
            // bitmap is a coat, not the tile: if it ever arrives without
            // pigment, the week must still read as the colour it carries
            // rather than as a hole in the card.
            canvas.drawRoundRect(rect, radius, radius, fill)
            if (painted != null) {
                clip.reset()
                clip.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW)
                canvas.save()
                canvas.clipPath(clip)
                canvas.drawBitmap(painted, null, rect, bitmapPaint)
                canvas.restore()
            }
            if (index0 == status.currentIndex0) {
                fill.style = Paint.Style.STROKE
                fill.strokeWidth = tile * 0.075f
                fill.color = accent
                canvas.drawRoundRect(rect, radius, radius, fill)
                fill.style = Paint.Style.FILL
                fill.color = accent
                canvas.drawCircle(
                    left + tile / 2f,
                    top + tile / 2f,
                    tile * 0.10f,
                    fill,
                )
            }
            if (reflection?.isMarked == true && colour == null &&
                index0 != status.currentIndex0
            ) {
                fill.color = if (index0 < status.currentIndex0) paper else lived
                canvas.drawCircle(
                    left + tile / 2f,
                    top + tile / 2f,
                    tile * 0.10f,
                    fill,
                )
            }
            if (index0 == pendingIndex0) {
                fill.style = Paint.Style.STROKE
                fill.strokeWidth = (tile * 0.11f).coerceAtLeast(3f)
                fill.color = accent
                canvas.drawRoundRect(
                    RectF(
                        left + gap * 0.35f,
                        top + gap * 0.35f,
                        left + tile - gap * 0.35f,
                        top + tile - gap * 0.35f,
                    ),
                    radius,
                    radius,
                    fill,
                )
                fill.style = Paint.Style.FILL
            }
        }
    }
    return bitmap
}
