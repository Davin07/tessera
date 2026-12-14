package com.tessera.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.tessera.app.core.LifeCalendar
import com.tessera.app.data.TesseraSettings
import java.time.DayOfWeek

/**
 * Settings as a short list of real choices, not an essay. The story of the
 * name lives behind one row, where it can be read once and then left alone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    settings: TesseraSettings,
    onDobChange: (java.time.LocalDate) -> Unit,
    onLifespanChange: (Int) -> Unit,
    onWeekStartChange: (DayOfWeek) -> Unit,
    onReminderChange: (Boolean) -> Unit,
    onClearAll: () -> Unit,
) {
    val palette = TesseraColors
    val context = LocalContext.current
    var showPicker by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    val activity = context as? Activity
    val originalStatusBar = remember(activity) {
        activity?.window?.statusBarColor ?: android.graphics.Color.TRANSPARENT
    }
    DisposableEffect(showAbout, palette.isDark) {
        val window = activity?.window
        if (window != null) {
            window.statusBarColor = if (showAbout) {
                palette.paper.toArgb()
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

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDenied = false
            onReminderChange(true)
        } else {
            permissionDenied = true
        }
    }

    BackHandler(enabled = showAbout) { showAbout = false }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            "Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.ink,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "On this phone only. No account, no network, no tracking.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.soft,
        )

        Spacer(Modifier.height(30.dp))
        SectionLabel("Your story")
        SettingRow(
            label = "Born",
            value = settings.dob?.format(DateDisplay) ?: "Not set",
            onClick = { showPicker = true },
        )
        Hairline()

        ChoiceBlock(
            label = "Week begins",
            detail = if (settings.weekStartDay == DayOfWeek.SUNDAY) {
                "Sunday to Saturday. The week's tile is ready on Sunday evening."
            } else {
                "Monday to Sunday. Sunday evening is the last look back."
            },
        ) {
            Segmented(
                options = listOf("Sunday", "Monday"),
                selectedIndex = if (settings.weekStartDay == DayOfWeek.SUNDAY) 0 else 1,
                onSelect = {
                    onWeekStartChange(if (it == 0) DayOfWeek.SUNDAY else DayOfWeek.MONDAY)
                },
            )
        }
        Hairline()

        ChoiceBlock(
            label = "Horizon",
            detail = "${fmt(LifeCalendar.totalWeeks(settings.lifespanYears))} tiles.\n" +
                "An assumption, never a prediction.",
        ) {
            Segmented(
                options = LifespanOptions.map { "$it" },
                selectedIndex = LifespanOptions.indexOf(settings.lifespanYears).coerceAtLeast(0),
                onSelect = { onLifespanChange(LifespanOptions[it]) },
            )
        }

        Spacer(Modifier.height(30.dp))
        SectionLabel("The ritual")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Sunday reminder",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.ink,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "One quiet notification a week, straight to the tile.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.soft,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = settings.sundayReminder,
                onCheckedChange = { enabled ->
                    if (!enabled) {
                        permissionDenied = false
                        onReminderChange(false)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            context, Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        permissionDenied = false
                        onReminderChange(true)
                    }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = palette.paper,
                    checkedTrackColor = palette.accent,
                    uncheckedThumbColor = palette.soft,
                    uncheckedTrackColor = palette.hairline,
                    uncheckedBorderColor = palette.line,
                ),
            )
        }
        if (permissionDenied) {
            Text(
                "Notifications are off for Tessera. Allow them in Android Settings, Apps, Tessera.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.error,
            )
        }
        Hairline()

        Spacer(Modifier.height(30.dp))
        SectionLabel("About")
        SettingRow(
            label = "Why Tessera",
            value = "",
            onClick = { showAbout = true },
        )

        Spacer(Modifier.height(34.dp))
        SectionLabel("Start again")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showClearConfirm = true }
                .padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Delete everything",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.error,
                )
                Text(
                    "Your date of birth, settings, every tile and every line you wrote.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.soft,
                )
            }
        }

        Spacer(Modifier.height(26.dp))
        Text(
            "Tessera phones home to no one. Your weeks are yours.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.soft,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(32.dp))
    }

        if (showAbout) {
            Surface(modifier = Modifier.fillMaxSize(), color = palette.paper) {
                AboutScreen(onClose = { showAbout = false })
            }
        }
    }

    if (showPicker) {
        DobPickerDialog(
            initial = settings.dob,
            onDismiss = { showPicker = false },
            onPick = {
                onDobChange(it)
                showPicker = false
            },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Start again?") },
            text = {
                Text(
                    "Everything will be deleted: your date of birth, your settings, " +
                        "and every tile you marked and wrote on. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearAll()
                }) { Text("Delete everything", color = palette.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Keep my mosaic") }
            },
        )
    }

}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge.copy(
            fontStyle = FontStyle.Italic,
            fontSize = 20.sp,
        ),
        color = TesseraColors.soft,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    val palette = TesseraColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = palette.ink,
            modifier = Modifier.weight(1f),
        )
        if (value.isNotBlank()) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.accent,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            "›",
            style = MaterialTheme.typography.titleLarge,
            color = palette.soft,
        )
    }
}

@Composable
private fun ChoiceBlock(
    label: String,
    detail: String,
    control: @Composable () -> Unit,
) {
    val palette = TesseraColors
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = palette.ink,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            detail,
            style = MaterialTheme.typography.bodySmall,
            color = palette.soft,
        )
        Spacer(Modifier.height(10.dp))
        control()
    }
}

@Composable
private fun AboutScreen(onClose: () -> Unit) {
    val palette = TesseraColors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "About",
                style = MaterialTheme.typography.titleLarge,
                color = palette.ink,
            )
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = onClose,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) {
                Text(
                    "Close",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.soft,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        BrandMark(tile = 24.dp, gap = 4.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            "Why “Tessera”?",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.ink,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Tessera is Latin for a single tile, one small square of stone or glass " +
                "set by hand into a mosaic. It also meant a token, a small thing kept as a pledge.",
            style = MaterialTheme.typography.bodyLarge,
            color = palette.soft,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "A mosaic is made one tile at a time; a life, one week at a time. " +
                "Each week here is a tessera: tiny on its own, and somehow the whole picture.",
            style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
            color = palette.ink,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Memento mori: remember that you must die. Not as a threat. " +
                "As a reminder to spend the tiles well.",
            style = MaterialTheme.typography.bodyLarge,
            color = palette.soft,
        )
        Spacer(Modifier.height(18.dp))
        Hairline()
        Spacer(Modifier.height(10.dp))
        Text(
            "Set in the serif and sans this phone already has. Drawn in code, no downloaded assets.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.soft,
        )
        Spacer(Modifier.height(8.dp))
        Spacer(Modifier.height(24.dp))
    }
}
