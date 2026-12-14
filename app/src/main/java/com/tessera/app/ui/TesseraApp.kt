package com.tessera.app.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.tessera.app.core.LifeCalendar
import com.tessera.app.core.LifeStatus
import com.tessera.app.data.TesseraSettings
import com.tessera.app.data.TesseraDrafts
import com.tessera.app.data.TesseraStore
import com.tessera.app.data.WeekDraft
import com.tessera.app.data.WeekReflection
import com.tessera.app.reminder.SundayReminderScheduler
import com.tessera.app.widget.refreshTesseraWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate

internal val LifespanOptions = listOf(80, 85, 90, 100)

@Composable
fun TesseraApp(store: TesseraStore, openHome: Int = 0) {
    val settingsFlow = remember(store) {
        store.settings.map<TesseraSettings, TesseraSettings?> { it }
    }
    val settings by settingsFlow.collectAsState(initial = null)
    val context = LocalContext.current
    val draftStore = remember(store) { TesseraDrafts(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()
    val openReflect = remember {
        (context as? Activity)?.intent?.getBooleanExtra("open_reflect", false) == true
    }

    val loaded = settings
    LaunchedEffect(
        loaded?.dob,
        loaded?.lifespanYears,
        loaded?.weekStartDay,
        loaded?.sundayReminder,
    ) {
        if (loaded == null) return@LaunchedEffect
        // Rendering the widget composes Glance and paints bitmaps: off the
        // main thread, or the first screen waits behind it.
        withContext(Dispatchers.Default) { refreshTesseraWidgets(context) }
        if (loaded.dob != null && loaded.sundayReminder) {
            SundayReminderScheduler.schedule(context)
        }
    }

    // The launch is one image: the window background is the mark on ink, and
    // this pane is the same mark at the same size, so the first frame of the
    // app does not jump. It leaves only once there is something to show.
    var launched by remember { mutableStateOf(false) }
    LaunchedEffect(loaded != null) {
        if (loaded != null) {
            delay(180)
            launched = true
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
        if (loaded != null) {
            val dob = loaded.dob
            if (dob == null) {
                SetupScreen(
                    onBegin = { chosenDob, lifespan ->
                        scope.launch {
                            store.setLifespan(lifespan)
                            store.setDob(chosenDob)
                            refreshTesseraWidgets(context)
                        }
                    },
                )
            } else {
                MainScreen(
                    settings = loaded.copy(dob = dob),
                    today = today,
                    store = store,
                    drafts = draftStore,
                    startOnReflect = openReflect,
                    openHome = openHome,
                )
            }
        }
            AnimatedVisibility(
                visible = !launched,
                enter = EnterTransition.None,
                exit = fadeOut(tween(360, easing = LinearOutSlowInEasing)),
            ) {
                LaunchPane()
            }
        }
    }
}

/**
 * The mark on ink, at the size the launch window draws it in
 * (res/drawable/splash.xml). The window background hands over to this without
 * a change of size, so the launch reads as one image rather than a flash.
 */
@Composable
private fun LaunchPane() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF141815)),
        contentAlignment = Alignment.Center,
    ) {
        val tile = 40.dp
        val gap = 6.dp
        val shape = RoundedCornerShape(4.7.dp)
        fun square(colour: Long) = Modifier.size(tile).background(Color(colour.toInt()), shape)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Box(square(0xFFE6D8BB))
                Box(square(0xFFC2A87F))
                Box(square(0xFFE6D8BB))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Spacer(Modifier.size(tile))
                Box(square(0xFF6B7368))
                Spacer(Modifier.size(tile))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Spacer(Modifier.size(tile))
                Box(square(0xFFCE7246))
                Spacer(Modifier.size(tile))
            }
        }
    }
}

@Composable
private fun MainScreen(
    settings: TesseraSettings,
    today: LocalDate,
    store: TesseraStore,
    drafts: TesseraDrafts,
    startOnReflect: Boolean,
    openHome: Int = 0,
) {
    val dob = settings.dob ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status = remember(dob, today, settings.lifespanYears, settings.weekStartDay) {
        LifeCalendar.status(dob, today, settings.lifespanYears, settings.weekStartDay)
    }
    val lastCompleted = remember(status) { LifeCalendar.lastCompletedIndex(status) }
    val pendingIndex: Long? = remember(status, settings.reflections) {
        if (status.completedWeeks > 0 && settings.reflections[lastCompleted]?.isMarked != true) {
            lastCompleted
        } else {
            null
        }
    }

    var tab by rememberSaveable { mutableStateOf(0) }
    var sheetIndex by rememberSaveable { mutableStateOf<Long?>(null) }
    var yearSheetRow by rememberSaveable { mutableStateOf<Int?>(null) }
    var reflectTarget by rememberSaveable {
        mutableStateOf<Long?>(if (startOnReflect) lastCompleted else null)
    }
    // The week whose tile was coloured in during this visit. Home plays the
    // landing once, when the ritual closes.
    var justPlaced by rememberSaveable { mutableStateOf<Long?>(null) }
    var placedSinceOpen by remember { mutableStateOf<Set<Long>>(emptySet()) }

    fun saveReflection(index0: Long, reflection: WeekReflection) {
        if (reflection.colourArgb != null) placedSinceOpen = placedSinceOpen + index0
        scope.launch {
            store.setReflection(index0, reflection)
            // The tile is placed: the paper no longer needs its work kept.
            drafts.set(index0, null)
            refreshTesseraWidgets(context)
        }
    }

    fun saveNote(index0: Long, text: String) {
        val existing = settings.reflections[index0] ?: WeekReflection()
        saveReflection(index0, existing.copy(note = text.trim()))
    }

    fun openReflect(index0: Long) {
        sheetIndex = null
        yearSheetRow = null
        reflectTarget = index0
    }

    // The widget is a request for this week: opening the app from it lands
    // on the week, not wherever the last visit stopped. A ritual left open
    // under the launcher would otherwise reappear as if it had been asked
    // for, and its draft already lives in the drafts store.
    LaunchedEffect(openHome) {
        if (openHome > 0) {
            tab = 0
            sheetIndex = null
            yearSheetRow = null
            reflectTarget = null
        }
    }

    // Back walks out the way it walked in: a sheet first, then a secondary
    // tab returns to the week, and only the week closes the app. Registered
    // before the sheets so the last enabled handler (a sheet) wins.
    BackHandler(enabled = tab != 0) { tab = 0 }
    BackHandler(enabled = sheetIndex != null) { sheetIndex = null }
    BackHandler(enabled = yearSheetRow != null) { yearSheetRow = null }

    val palette = TesseraColors
    val activity = context as? Activity
    val originalStatusBar = remember(activity) {
        activity?.window?.statusBarColor ?: android.graphics.Color.TRANSPARENT
    }
    val sheetOpen = sheetIndex != null || yearSheetRow != null
    DisposableEffect(sheetOpen, palette.isDark) {
        val window = activity?.window
        if (window != null) {
            window.statusBarColor = if (sheetOpen) {
                // Match the sheet's own scrim so the status bar does not sit
                // on a second, darker grey.
                ColorUtils.blendARGB(
                    palette.paper.toArgb(),
                    palette.ink.toArgb(),
                    0.38f,
                )
            } else {
                originalStatusBar
            }
            WindowCompat.getInsetsController(window, window.decorView)
                .isAppearanceLightStatusBars = !palette.isDark
        }
        onDispose { }
    }
    DisposableEffect(activity) {
        onDispose {
            activity?.window?.statusBarColor = originalStatusBar
        }
    }

    PaperBackdrop(Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // A single screen at a time: a short rise and fade, never two
                // heavy screens composited against each other.
                val appear = remember { Animatable(1f) }
                LaunchedEffect(tab) {
                    appear.snapTo(0f)
                    appear.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(120, easing = LinearOutSlowInEasing),
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = appear.value
                            translationY = (1f - appear.value) * 6.dp.toPx()
                        },
                ) {
                    when (tab) {
                        0 -> HomeScreen(
                            status = status,
                            reflections = settings.reflections,
                            pendingIndex = pendingIndex,
                            onPlaceWeek = ::openReflect,
                            onOpenWeek = { sheetIndex = it },
                            justPlacedIndex0 = justPlaced,
                        )
                        1 -> LifeScreen(
                            status = status,
                            reflections = settings.reflections,
                            onOpenWeek = { sheetIndex = it },
                            onOpenYear = { yearSheetRow = it },
                        )
                        else -> SettingsScreen(
                            settings = settings,
                            onDobChange = { newDob ->
                                scope.launch {
                                    store.setDob(newDob)
                                    refreshTesseraWidgets(context)
                                }
                            },
                            onLifespanChange = { years ->
                                scope.launch {
                                    store.setLifespan(years)
                                    refreshTesseraWidgets(context)
                                }
                            },
                            onWeekStartChange = { day ->
                                scope.launch {
                                    store.setWeekStartDay(day)
                                    refreshTesseraWidgets(context)
                                }
                            },
                            onReminderChange = { enabled ->
                                scope.launch {
                                    store.setSundayReminder(enabled)
                                    if (enabled) SundayReminderScheduler.schedule(context)
                                    else SundayReminderScheduler.cancel(context)
                                }
                            },
                            onClearAll = {
                                scope.launch {
                                    store.clearAll()
                                    SundayReminderScheduler.cancel(context)
                                    refreshTesseraWidgets(context)
                                }
                            },
                        )
                    }
                }
            }
            TesseraBottomBar(selected = tab, onSelect = { tab = it })
        }

        val editing = sheetIndex
        if (editing != null) {
            TesseraSheet(onDismiss = { sheetIndex = null }) {
                WeekSheet(
                    status = status,
                    reflections = settings.reflections,
                    index0 = editing,
                    onSelectIndex = { sheetIndex = it },
                    onSaveNote = ::saveNote,
                    onEdit = ::openReflect,
                    onClose = { sheetIndex = null },
                )
            }
        }

        val openYear = yearSheetRow
        if (openYear != null) {
            TesseraSheet(onDismiss = { yearSheetRow = null }) {
                YearSheet(
                    status = status,
                    reflections = settings.reflections,
                    row = openYear,
                    onOpenWeek = {
                        yearSheetRow = null
                        sheetIndex = it
                    },
                    onClose = { yearSheetRow = null },
                )
            }
        }

        val target = reflectTarget
        if (target != null) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = TesseraColors.paper,
            ) {
                ReflectScreen(
                    status = status,
                    reflections = settings.reflections,
                    initialIndex = target,
                    onSave = ::saveReflection,
                    draftsFlow = drafts.flow,
                    onDraft = { index0, draft ->
                        scope.launch { drafts.set(index0, draft) }
                    },
                    onClose = {
                        val placed = reflectTarget
                        reflectTarget = null
                        sheetIndex = null
                        if (placed != null && placed in placedSinceOpen) {
                            placedSinceOpen = placedSinceOpen - placed
                            justPlaced = placed
                            scope.launch {
                                delay(1700)
                                if (justPlaced == placed) justPlaced = null
                            }
                        }
                    },
                )
            }
        }
    }
}

/**
 * A footer, not a floating card: hairline, three quiet destinations, and one
 * copper rule that slides to the one you are on. No pill, no shadow, no
 * second surface competing with the page.
 */
@Composable
private fun TesseraBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val palette = TesseraColors
    val labels = listOf("This week", "Your life", "Settings")
    Column(modifier = Modifier.fillMaxWidth().background(palette.surface)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tabWidth = maxWidth / labels.size
            val ruleWidth = 40.dp
            val x by animateDpAsState(
                targetValue = tabWidth * selected + (tabWidth - ruleWidth) / 2,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 700f),
                label = "tab rule",
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.line.copy(alpha = 0.26f)),
            )
            Box(
                Modifier
                    .offset(x = x)
                    .width(ruleWidth)
                    .height(2.dp)
                    .background(palette.accent),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(52.dp),
        ) {
            labels.forEachIndexed { index, label ->
                TabItem(
                    label = label,
                    index = index,
                    selected = selected == index,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun TabItem(
    label: String,
    index: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TesseraColors
    val colour by animateColorAsState(
        targetValue = if (selected) palette.ink else palette.soft.copy(alpha = 0.72f),
        animationSpec = tween(130),
        label = "tab tint",
    )
    val glyphColour by animateColorAsState(
        targetValue = if (selected) palette.accent else palette.soft.copy(alpha = 0.72f),
        animationSpec = tween(130),
        label = "tab glyph",
    )
    Box(
        modifier = modifier.selectable(
            selected = selected,
            role = Role.Tab,
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TabGlyph(kind = index, selected = selected, tint = glyphColour)
            Spacer(Modifier.height(3.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = colour,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
