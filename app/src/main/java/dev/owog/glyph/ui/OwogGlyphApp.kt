package dev.owog.glyph.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.owog.glyph.R
import dev.owog.glyph.core.AudioGlyphRenderer
import dev.owog.glyph.core.AudioWaveMode
import dev.owog.glyph.core.EditorHistory
import dev.owog.glyph.core.EditorTool
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphCodec
import dev.owog.glyph.core.GlyphFrame
import dev.owog.glyph.core.GlyphTrigger
import dev.owog.glyph.core.MatrixGeometry
import dev.owog.glyph.core.NightScheduleMode
import dev.owog.glyph.core.PixelEditorOps
import dev.owog.glyph.core.PixelFont
import dev.owog.glyph.core.PixelFontSize
import dev.owog.glyph.core.SmartPowerPolicy
import dev.owog.glyph.data.AnimatedMediaImporter
import dev.owog.glyph.data.DecodedMediaImport
import dev.owog.glyph.data.GlyphAppState
import dev.owog.glyph.data.GlyphRepository
import dev.owog.glyph.service.GlyphHardwareBridge
import dev.owog.glyph.service.GlyphRuntimeCoordinator
import dev.owog.glyph.service.LiveGlyphMonitorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

private enum class MainTab(@StringRes val labelRes: Int) {
    STATES(R.string.tab_states),
    APPS(R.string.tab_apps),
    EDITOR(R.string.tab_editor),
    GALLERY(R.string.tab_gallery),
}

private class EditorSessionState(defaultName: String) {
    var animId by mutableStateOf("custom_${UUID.randomUUID().toString().take(8)}")
    var name by mutableStateOf(defaultName)
    var frames by mutableStateOf(listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 200)))
    var selectedFrameIdx by mutableIntStateOf(0)
    val history = EditorHistory(frames)
    var historyVersion by mutableIntStateOf(0)

    fun loadAnimation(context: Context, anim: GlyphAnimation) {
        val loadedFrames = anim.frames.ifEmpty { listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 200)) }
        animId = if (!anim.builtIn) anim.id else "custom_${UUID.randomUUID().toString().take(8)}"
        name = if (anim.builtIn) {
            context.getString(R.string.editor_copy_suffix, anim.localizedName(context))
        } else {
            anim.name
        }
        frames = loadedFrames
        selectedFrameIdx = 0
        history.reset(loadedFrames)
        historyVersion++
    }

    fun resetBlank(defaultName: String) {
        val blank = listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 200))
        animId = "custom_${UUID.randomUUID().toString().take(8)}"
        name = defaultName
        frames = blank
        selectedFrameIdx = 0
        history.reset(blank)
        historyVersion++
    }
}

@Composable
fun OwogGlyphApp() {
    val context = LocalContext.current
    val appState by GlyphRepository.state.collectAsState()
    var activeTab by remember { mutableStateOf(MainTab.STATES) }
    val defaultEditorName = stringResource(R.string.editor_default_name)
    val editorSession = remember { EditorSessionState(defaultEditorName) }
    var forceShowOnboarding by remember { mutableStateOf(false) }

    if (!appState.data.onboardingCompleted || forceShowOnboarding) {
        OnboardingScreen(
            onFinished = {
                GlyphRepository.setOnboardingCompleted(true)
                forceShowOnboarding = false
            },
        )
        return
    }

    Scaffold(
        containerColor = NothingColors.Bg,
        bottomBar = {
            NavigationBar(
                containerColor = NothingColors.Surface,
                contentColor = NothingColors.TextPrimary,
            ) {
                MainTab.entries.forEach { tab ->
                    val label = stringResource(tab.labelRes)
                    val icon = when (tab) {
                        MainTab.STATES -> Icons.Default.Tune
                        MainTab.APPS -> Icons.Default.Apps
                        MainTab.EDITOR -> Icons.Default.Brush
                        MainTab.GALLERY -> Icons.Default.GridView
                    }
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NothingColors.Red,
                            selectedTextColor = NothingColors.TextPrimary,
                            indicatorColor = NothingColors.SurfaceAlt,
                            unselectedIconColor = NothingColors.TextMuted,
                            unselectedTextColor = NothingColors.TextMuted,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(NothingColors.Bg),
        ) {
            when (activeTab) {
                MainTab.STATES -> StatesScreen(
                    appState = appState,
                    onOpenSetupGuide = { forceShowOnboarding = true },
                )
                MainTab.APPS -> AppRulesScreen(appState = appState)
                MainTab.EDITOR -> EditorScreen(
                    session = editorSession,
                    masterBrightness = appState.data.masterBrightnessPercent,
                    onSaved = {
                        editorSession.resetBlank(defaultEditorName)
                        activeTab = MainTab.GALLERY
                    },
                )
                MainTab.GALLERY -> GalleryScreen(
                    appState = appState,
                    onEditAnimation = { anim ->
                        editorSession.loadAnimation(context, anim)
                        activeTab = MainTab.EDITOR
                    },
                )
            }
        }
    }
}

@Composable
private fun StatesScreen(
    appState: GlyphAppState,
    onOpenSetupGuide: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pickerTrigger by remember { mutableStateOf<GlyphTrigger?>(null) }
    var permRefreshTick by remember { mutableIntStateOf(0) }
    var pendingDisclosure by remember { mutableStateOf<PermissionDisclosureType?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permRefreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val recordAudioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permRefreshTick++
        if (granted) {
            GlyphRepository.setAudioWaveMode(AudioWaveMode.AUTO_SYNC)
            Toast.makeText(context, context.getString(R.string.toast_audio_sync_enabled), Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, context.getString(R.string.toast_audio_sync_denied), Toast.LENGTH_LONG).show()
        }
    }

    val postNotifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        if (!LiveGlyphMonitorService.start(context)) {
            Toast.makeText(context, context.getString(R.string.toast_live_service_failed), Toast.LENGTH_LONG).show()
        }
    }

    val liveRunning by GlyphRuntimeCoordinator.liveServiceRunning.collectAsState()
    val toyBound by GlyphRuntimeCoordinator.toyServiceBound.collectAsState()
    val liveStatus by GlyphRuntimeCoordinator.liveStatus.collectAsState()
    val activeTimer by GlyphRuntimeCoordinator.activeTimer.collectAsState()
    val hardwareSupported by GlyphRuntimeCoordinator.hardwareSupported.collectAsState()
    var timerUiTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(activeTimer) {
        while (activeTimer != null) {
            timerUiTick++
            delay(1_000L)
        }
    }
    val timerSnap = remember(activeTimer, timerUiTick) {
        GlyphRuntimeCoordinator.readTimerSnapshot()
    }

    val hasUsage = remember(appState, permRefreshTick) { hasUsageStatsPermission(context) }
    val hasNotif = remember(appState, permRefreshTick) { hasNotificationListenerPermission(context) }
    val hasAudio = remember(appState, permRefreshTick) { hasRecordAudioPermission(context) }

    val youtubeWavePreview = remember {
        GlyphAnimation(
            id = "preview_yt_wave",
            name = "YouTube",
            frames = (0 until 12).map { tick ->
                AudioGlyphRenderer.renderAudioWaveFrame(
                    packageName = "com.google.android.youtube",
                    bands = AudioGlyphRenderer.syntheticBands(tick * 2, 0.88f),
                    tick = tick * 2,
                    durationMs = 95,
                )
            },
        )
    }

    val stateTriggers = remember(appState.data.rules) {
        val base = listOf(
            GlyphTrigger.IN_CALL,
            GlyphTrigger.TIMER_ACTIVE,
            GlyphTrigger.ANY_NOTIFICATION,
            GlyphTrigger.NAVIGATION,
            GlyphTrigger.DOWNLOADING,
            GlyphTrigger.MUSIC_PLAYING,
            GlyphTrigger.CHARGING,
            GlyphTrigger.DND_NIGHT,
            GlyphTrigger.SCREEN_OFF_AOD,
            GlyphTrigger.SCREEN_ON,
        )
        base.sortedByDescending { trig ->
            appState.data.rules.firstOrNull { it.trigger == trig && it.targetPackage == null }?.priority
                ?: trig.defaultPriority
        }
    }

    val liveAnim = remember(appState, liveStatus.activeAnimationId) {
        val id = liveStatus.activeAnimationId
        if (id != null) appState.allAnimations.find { it.id == id } else null
    }

    val previewAnim = remember(appState, liveAnim) {
        if (liveAnim != null) {
            liveAnim
        } else {
            val screenOnRule = appState.data.rules.firstOrNull {
                it.trigger == GlyphTrigger.SCREEN_ON && it.enabled
            }
            appState.allAnimations.find { it.id == screenOnRule?.animationId }
                ?: appState.allAnimations.first()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        color = NothingColors.TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = stringResource(R.string.app_subtitle),
                        color = NothingColors.TextMuted,
                        fontSize = 12.sp,
                    )
                    TextButton(
                        onClick = onOpenSetupGuide,
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.setup_guide_button),
                            color = NothingColors.Red,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                AnimatedGlyphPreview(
                    animation = previewAnim,
                    modifier = Modifier.size(64.dp),
                )
            }
        }

        if (!hardwareSupported) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NothingColors.SurfaceAlt),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.preview_mode_banner_title),
                            color = NothingColors.Red,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.preview_mode_banner_body),
                            color = NothingColors.TextMuted,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }

        // Live status hero card ("What's currently on the LED?") + one-tap Pause/Resume
        item {
            val isEngineActive = liveRunning || toyBound
            val isPaused = appState.data.glyphPaused
            val suppression = liveStatus.suppressionReason
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingColors.SurfaceAlt),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedGlyphPreview(
                        animation = previewAnim,
                        modifier = Modifier.size(54.dp),
                        playing = !isPaused && suppression == null,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val badgeText = when {
                            isPaused -> stringResource(R.string.hero_paused_label)
                            isEngineActive && suppression == null -> stringResource(R.string.hero_live_label)
                            else -> stringResource(R.string.hero_standby_label)
                        }
                        val badgeColor = when {
                            isPaused || suppression != null -> NothingColors.Red
                            isEngineActive -> Color(0xFF4ADE80)
                            else -> NothingColors.TextMuted
                        }
                        Text(
                            text = badgeText + (liveStatus.batteryPercent?.let { " • $it%" } ?: ""),
                            color = badgeColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        val headline = when {
                            suppression != null -> suppression.localizedLabel()
                            liveAnim != null -> liveAnim.localizedName()
                            else -> previewAnim.localizedName()
                        }
                        Text(
                            text = headline,
                            color = NothingColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val detail = when {
                            suppression != null -> null
                            liveStatus.activeTrigger != null -> liveStatus.activeTrigger?.localizedTitle()
                            !isEngineActive -> stringResource(R.string.hero_standby_hint)
                            else -> null
                        }
                        if (detail != null) {
                            Text(
                                text = detail,
                                color = NothingColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { GlyphRepository.setGlyphPaused(!isPaused) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            tint = if (isPaused) Color(0xFF4ADE80) else NothingColors.Red,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isPaused) stringResource(R.string.hero_action_resume)
                            else stringResource(R.string.hero_action_pause),
                            color = NothingColors.TextPrimary,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }

        // Control card: Live monitor + Boot auto-start + Brightness + Glyph Toys
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.live_mode_title),
                                color = NothingColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = when {
                                    toyBound && liveRunning -> stringResource(R.string.live_mode_desc_toy_active)
                                    toyBound -> stringResource(R.string.live_mode_desc_toy_bound)
                                    else -> stringResource(R.string.live_mode_desc_default)
                                },
                                color = if (toyBound) Color(0xFF4ADE80) else NothingColors.TextMuted,
                                fontSize = 12.sp,
                            )
                        }
                        Switch(
                            checked = liveRunning,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    val hasPostNotif = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPostNotif) {
                                        if (!LiveGlyphMonitorService.start(context)) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.toast_live_service_failed),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    } else {
                                        postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    LiveGlyphMonitorService.stop(context)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = NothingColors.Red,
                            ),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.auto_start_boot_title),
                                color = NothingColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                stringResource(R.string.auto_start_boot_desc),
                                color = NothingColors.TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = appState.data.autoStartOnBoot,
                            onCheckedChange = { GlyphRepository.setAutoStartOnBoot(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = NothingColors.Red,
                            ),
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(stringResource(R.string.led_brightness), color = NothingColors.TextPrimary, fontSize = 13.sp)
                            Text(
                                "${appState.data.masterBrightnessPercent}%",
                                color = NothingColors.Red,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                            )
                        }
                        Slider(
                            value = appState.data.masterBrightnessPercent.toFloat(),
                            onValueChange = { GlyphRepository.setMasterBrightness(it.toInt()) },
                            valueRange = 10f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = NothingColors.Red,
                                activeTrackColor = NothingColors.Red,
                            ),
                        )
                    }

                    Button(
                        onClick = { openNothingToysManager(context) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.open_toys_manager), color = Color.White)
                    }
                }
            }
        }

        // Quick Pomodoro / Countdown Timer card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.pomodoro_card_title),
                                color = NothingColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                            val subText = if (timerSnap != null) {
                                val rem = timerSnap.first
                                if (rem <= 0) {
                                    stringResource(R.string.pomodoro_finished_status)
                                } else {
                                    val formatted = String.format(Locale.US, "%02d:%02d", rem / 60, rem % 60)
                                    stringResource(R.string.pomodoro_running_status, formatted)
                                }
                            } else {
                                stringResource(R.string.pomodoro_card_desc)
                            }
                            Text(
                                subText,
                                color = if (timerSnap != null) Color(0xFF4ADE80) else NothingColors.TextMuted,
                                fontSize = 11.sp,
                                fontFamily = if (timerSnap != null) FontFamily.Monospace else FontFamily.Default,
                            )
                        }
                        if (timerSnap != null) {
                            OutlinedButton(
                                onClick = { GlyphRuntimeCoordinator.stopTimer() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(stringResource(R.string.pomodoro_btn_stop), color = NothingColors.Red, fontSize = 11.sp)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 15, 25).forEach { mins ->
                            OutlinedButton(
                                onClick = { GlyphRuntimeCoordinator.startTimerMinutes(mins) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    stringResource(R.string.pomodoro_btn_min, mins),
                                    color = NothingColors.TextPrimary,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Smart Power, Sensors & Night Schedule card
        item {
            val schedule = appState.data.nightSchedule
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.power_card_title),
                        color = NothingColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.pocket_mode_title),
                                color = NothingColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                stringResource(R.string.pocket_mode_desc),
                                color = NothingColors.TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = appState.data.pocketModeEnabled,
                            onCheckedChange = { GlyphRepository.setPocketModeEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = NothingColors.Red,
                            ),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.flip_glyph_title),
                                color = NothingColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                stringResource(R.string.flip_glyph_desc),
                                color = NothingColors.TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = appState.data.flipToGlyphOnly,
                            onCheckedChange = { GlyphRepository.setFlipToGlyphOnly(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = NothingColors.Red,
                            ),
                        )
                    }

                    Text(
                        stringResource(R.string.night_schedule_title),
                        color = NothingColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            NightScheduleMode.OFF to stringResource(R.string.night_mode_off),
                            NightScheduleMode.DIM to stringResource(R.string.night_mode_dim),
                            NightScheduleMode.SLEEP_LED_OFF to stringResource(R.string.night_mode_led_off),
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = schedule.mode == mode,
                                onClick = { GlyphRepository.setNightSchedule(schedule.copy(mode = mode)) },
                                label = { Text(label, fontSize = 11.sp) },
                                modifier = Modifier.weight(1f),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NothingColors.Red,
                                    selectedLabelColor = Color.White,
                                ),
                            )
                        }
                    }

                    if (schedule.mode != NightScheduleMode.OFF) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            GlyphRepository.setNightSchedule(schedule.copy(startHour = h, startMinute = m))
                                        },
                                        schedule.startHour,
                                        schedule.startMinute,
                                        DateFormat.is24HourFormat(context),
                                    ).show()
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    stringResource(
                                        R.string.night_start_time,
                                        SmartPowerPolicy.formatTime(schedule.startHour, schedule.startMinute),
                                    ),
                                    fontSize = 11.sp,
                                    color = NothingColors.TextPrimary,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            GlyphRepository.setNightSchedule(schedule.copy(endHour = h, endMinute = m))
                                        },
                                        schedule.endHour,
                                        schedule.endMinute,
                                        DateFormat.is24HourFormat(context),
                                    ).show()
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    stringResource(
                                        R.string.night_end_time,
                                        SmartPowerPolicy.formatTime(schedule.endHour, schedule.endMinute),
                                    ),
                                    fontSize = 11.sp,
                                    color = NothingColors.TextPrimary,
                                )
                            }
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                stringResource(R.string.notif_duration_title),
                                color = NothingColors.TextPrimary,
                                fontSize = 13.sp,
                            )
                            Text(
                                stringResource(R.string.notif_duration_value, appState.data.notificationDurationSec),
                                color = NothingColors.Red,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                            )
                        }
                        Slider(
                            value = appState.data.notificationDurationSec.toFloat(),
                            onValueChange = { GlyphRepository.setNotificationDurationSec(it.toInt()) },
                            valueRange = 3f..15f,
                            steps = 11,
                            colors = SliderDefaults.colors(
                                thumbColor = NothingColors.Red,
                                activeTrackColor = NothingColors.Red,
                            ),
                        )
                    }
                }
            }
        }

        // Audio equalizer mode selector card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.audio_card_title),
                                color = NothingColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                            Text(
                                stringResource(R.string.audio_card_desc),
                                color = NothingColors.TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        AnimatedGlyphPreview(
                            animation = youtubeWavePreview,
                            modifier = Modifier.size(48.dp),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = appState.data.audioWaveMode == AudioWaveMode.AUTO_SYNC,
                            onClick = {
                                if (hasAudio) {
                                    GlyphRepository.setAudioWaveMode(AudioWaveMode.AUTO_SYNC)
                                } else {
                                    pendingDisclosure = PermissionDisclosureType.RECORD_AUDIO
                                }
                            },
                            label = { Text(stringResource(R.string.audio_mode_sync), fontSize = 11.sp) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NothingColors.Red,
                                selectedLabelColor = Color.White,
                            ),
                        )
                        FilterChip(
                            selected = appState.data.audioWaveMode == AudioWaveMode.SYNTHETIC,
                            onClick = { GlyphRepository.setAudioWaveMode(AudioWaveMode.SYNTHETIC) },
                            label = { Text(stringResource(R.string.audio_mode_synthetic), fontSize = 11.sp) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NothingColors.Red,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }

                    val modeHint = when {
                        appState.data.audioWaveMode == AudioWaveMode.SYNTHETIC ->
                            stringResource(R.string.audio_hint_synthetic)
                        hasAudio ->
                            stringResource(R.string.audio_hint_sync_ready)
                        else ->
                            stringResource(R.string.audio_hint_sync_needs_perm)
                    }
                    Text(
                        text = modeHint,
                        color = if (appState.data.audioWaveMode == AudioWaveMode.AUTO_SYNC && hasAudio) {
                            Color(0xFF4ADE80)
                        } else {
                            NothingColors.TextMuted
                        },
                        fontSize = 11.sp,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.audio_screen_off_title),
                                color = NothingColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                stringResource(R.string.audio_screen_off_desc),
                                color = NothingColors.TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = appState.data.audioWaveOnScreenOff,
                            onCheckedChange = { GlyphRepository.setAudioWaveOnScreenOff(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = NothingColors.Red,
                            ),
                        )
                    }
                }
            }
        }

        // Permissions helper card (rootless!)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.permissions_title),
                        color = NothingColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (hasUsage) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                                } else {
                                    pendingDisclosure = PermissionDisclosureType.USAGE_ACCESS
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                if (hasUsage) stringResource(R.string.perm_usage_on) else stringResource(R.string.perm_usage_off),
                                fontSize = 11.sp,
                                color = if (hasUsage) Color(0xFF4ADE80) else NothingColors.TextPrimary,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (hasNotif) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                                } else {
                                    pendingDisclosure = PermissionDisclosureType.NOTIFICATION_LISTENER
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                if (hasNotif) stringResource(R.string.perm_notif_on) else stringResource(R.string.perm_notif_off),
                                fontSize = 11.sp,
                                color = if (hasNotif) Color(0xFF4ADE80) else NothingColors.TextPrimary,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (hasAudio) {
                                GlyphRepository.setAudioWaveMode(AudioWaveMode.AUTO_SYNC)
                            } else {
                                pendingDisclosure = PermissionDisclosureType.RECORD_AUDIO
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (hasAudio) stringResource(R.string.perm_audio_on) else stringResource(R.string.perm_audio_off),
                            fontSize = 11.sp,
                            color = if (hasAudio) Color(0xFF4ADE80) else NothingColors.TextPrimary,
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    stringResource(R.string.section_state_rules),
                    color = NothingColors.TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
                TextButton(
                    onClick = { GlyphRepository.resetRulePriorities() },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text(
                        stringResource(R.string.priority_reset_btn),
                        color = NothingColors.Red,
                        fontSize = 11.sp,
                    )
                }
            }
        }

        items(stateTriggers, key = { it.name }) { trigger ->
            val rule = appState.data.rules.firstOrNull {
                it.trigger == trigger && it.targetPackage == null
            }
            val anim = appState.allAnimations.find { it.id == rule?.animationId }
            val priorityVal = rule?.priority ?: trigger.defaultPriority
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.clickable { pickerTrigger = trigger },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (anim != null) {
                        AnimatedGlyphPreview(animation = anim, modifier = Modifier.size(46.dp))
                    } else {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(NothingColors.SurfaceAlt),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(trigger.localizedTitle(), color = NothingColors.TextPrimary, fontWeight = FontWeight.Medium)
                            Text(
                                stringResource(R.string.priority_badge, priorityVal),
                                color = NothingColors.TextMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        Text(
                            anim?.localizedName() ?: stringResource(R.string.not_selected_tap),
                            color = NothingColors.Red,
                            fontSize = 12.sp,
                        )
                        Text(trigger.localizedSubtitle(), color = NothingColors.TextMuted, fontSize = 11.sp)
                    }
                    if (rule != null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { GlyphRepository.adjustRulePriority(rule.id, +5) },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    Icons.Default.ArrowUpward,
                                    contentDescription = stringResource(R.string.cd_priority_up),
                                    tint = NothingColors.TextMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            IconButton(
                                onClick = { GlyphRepository.adjustRulePriority(rule.id, -5) },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    Icons.Default.ArrowDownward,
                                    contentDescription = stringResource(R.string.cd_priority_down),
                                    tint = NothingColors.TextMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                    Switch(
                        checked = rule?.enabled == true,
                        onCheckedChange = { checked ->
                            val animId = rule?.animationId ?: appState.allAnimations.first().id
                            GlyphRepository.upsertStateRule(trigger, animId, checked)
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = NothingColors.Red),
                    )
                }
            }
        }

        // About & Privacy card
        item {
            val versionName = remember {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                }.getOrDefault("")
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.about_card_title),
                            color = NothingColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                        )
                        if (versionName.isNotBlank()) {
                            Text(
                                stringResource(R.string.about_version_label, versionName),
                                color = NothingColors.TextMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.about_unofficial_note),
                        color = NothingColors.TextMuted,
                        fontSize = 11.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { openExternalUrl(context, PRIVACY_POLICY_URL) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.about_privacy_btn), fontSize = 11.sp, color = NothingColors.TextPrimary)
                        }
                        OutlinedButton(
                            onClick = { openExternalUrl(context, GITHUB_REPO_URL) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.about_source_btn), fontSize = 11.sp, color = NothingColors.TextPrimary)
                        }
                    }
                }
            }
        }
    }

    pickerTrigger?.let { trig ->
        AnimationPickerDialog(
            title = stringResource(R.string.pick_anim_for_trigger, trig.localizedTitle()),
            animations = appState.allAnimations,
            onDismiss = { pickerTrigger = null },
            onSelected = { anim ->
                GlyphRepository.upsertStateRule(trig, anim.id, enabled = true)
                pickerTrigger = null
            },
        )
    }

    pendingDisclosure?.let { type ->
        PermissionDisclosureDialog(
            type = type,
            onDismiss = { pendingDisclosure = null },
            onConfirm = {
                pendingDisclosure = null
                when (type) {
                    PermissionDisclosureType.USAGE_ACCESS ->
                        runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    PermissionDisclosureType.NOTIFICATION_LISTENER ->
                        runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    PermissionDisclosureType.RECORD_AUDIO ->
                        recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
        )
    }
}

@Composable
private fun AppRulesScreen(appState: GlyphAppState) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var selectedTrigger by remember { mutableStateOf(GlyphTrigger.APP_FOREGROUND) }
    var pickingApp by remember { mutableStateOf<Pair<String, String>?>(null) }

    var installedApps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loadingApps by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                .mapNotNull { ri ->
                    val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                    val label = ri.loadLabel(pm)?.toString() ?: pkg
                    Pair(pkg, label)
                }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }
        loadingApps = false
    }

    val appRules = appState.data.rules.filter { it.targetPackage != null }
    val filteredApps = remember(installedApps, search) {
        if (search.isBlank()) installedApps
        else installedApps.filter {
            it.second.contains(search, ignoreCase = true) ||
                it.first.contains(search, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(R.string.apps_title),
            color = NothingColors.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            stringResource(R.string.apps_subtitle),
            color = NothingColors.TextMuted,
            fontSize = 12.sp,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedTrigger == GlyphTrigger.APP_FOREGROUND,
                onClick = { selectedTrigger = GlyphTrigger.APP_FOREGROUND },
                label = { Text(stringResource(R.string.chip_app_foreground)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NothingColors.Red,
                    selectedLabelColor = Color.White,
                ),
            )
            FilterChip(
                selected = selectedTrigger == GlyphTrigger.APP_NOTIFICATION,
                onClick = { selectedTrigger = GlyphTrigger.APP_NOTIFICATION },
                label = { Text(stringResource(R.string.chip_app_notification)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NothingColors.Red,
                    selectedLabelColor = Color.White,
                ),
            )
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text(stringResource(R.string.apps_search_placeholder), fontSize = 13.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (appRules.isNotEmpty() && search.isBlank()) {
                item {
                    Text(
                        stringResource(R.string.section_active_app_rules, appRules.size),
                        color = NothingColors.Red,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                items(appRules, key = { it.id }) { rule ->
                    val anim = appState.allAnimations.find { it.id == rule.animationId }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NothingColors.SurfaceAlt),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (anim != null) {
                                AnimatedGlyphPreview(animation = anim, modifier = Modifier.size(40.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    rule.targetAppLabel ?: rule.targetPackage.orEmpty(),
                                    color = NothingColors.TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${rule.trigger.localizedTitle()} → ${anim?.localizedName() ?: "?"}",
                                    color = NothingColors.TextMuted,
                                    fontSize = 11.sp,
                                )
                            }
                            IconButton(onClick = { GlyphRepository.removeRule(rule.id) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = NothingColors.TextMuted,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    if (loadingApps) {
                        stringResource(R.string.section_loading_apps)
                    } else {
                        stringResource(R.string.section_installed_apps, filteredApps.size)
                    },
                    color = NothingColors.TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            items(filteredApps, key = { it.first }) { (pkg, label) ->
                val existing = appState.data.rules.firstOrNull {
                    it.trigger == selectedTrigger && it.targetPackage == pkg
                }
                val anim = appState.allAnimations.find { it.id == existing?.animationId }
                Card(
                    colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.clickable { pickingApp = Pair(pkg, label) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, color = NothingColors.TextPrimary, fontWeight = FontWeight.Medium)
                            Text(pkg, color = NothingColors.TextMuted, fontSize = 10.sp)
                        }
                        Text(
                            text = anim?.localizedName() ?: stringResource(R.string.assign_animation_cta),
                            color = if (anim != null) NothingColors.Red else NothingColors.TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }

    pickingApp?.let { (pkg, label) ->
        AnimationPickerDialog(
            title = "$label (${selectedTrigger.localizedTitle()})",
            animations = appState.allAnimations,
            onDismiss = { pickingApp = null },
            onSelected = { anim ->
                GlyphRepository.upsertAppRule(selectedTrigger, pkg, label, anim.id, enabled = true)
                pickingApp = null
                Toast.makeText(context, "$label → ${anim.localizedName(context)}", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun EditorScreen(
    session: EditorSessionState,
    masterBrightness: Int,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val defaultName = stringResource(R.string.editor_default_name)

    val animId = session.animId
    val name = session.name
    val frames = session.frames
    val history = session.history
    val historyVersion = session.historyVersion
    val selectedFrameIdx = session.selectedFrameIdx

    var brushBrightness by remember { mutableIntStateOf(255) }
    var activeTool by remember { mutableStateOf(EditorTool.BRUSH) }
    var onionSkinEnabled by remember { mutableStateOf(false) }
    var mirrorDrawEnabled by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var liveOnHardware by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var pendingMediaImport by remember { mutableStateOf<DecodedMediaImport?>(null) }

    // Transient stroke state for Line/Circle live preview and single-step Brush Undo
    var strokeOrigin by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var strokeBaseFrame by remember { mutableStateOf<GlyphFrame?>(null) }
    var strokePreviewFrame by remember { mutableStateOf<GlyphFrame?>(null) }

    val safeIdx = selectedFrameIdx.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
    val currentFrame = frames[safeIdx]
    val displayedFrame = strokePreviewFrame ?: currentFrame
    val onionFrame = if (onionSkinEnabled && safeIdx > 0) frames[safeIdx - 1] else null

    val previewBridge = remember { GlyphHardwareBridge(context, GlyphHardwareBridge.Mode.APP_LIVE) }

    fun commitFrames(nextFrames: List<GlyphFrame>, nextIdx: Int = safeIdx) {
        history.push(nextFrames)
        session.frames = nextFrames
        session.selectedFrameIdx = nextIdx.coerceIn(0, (nextFrames.size - 1).coerceAtLeast(0))
        session.historyVersion++
        if (liveOnHardware) {
            previewBridge.renderFrame(nextFrames[session.selectedFrameIdx], masterBrightness)
        }
    }

    fun commitSingleFrame(nextFrame: GlyphFrame) {
        val updated = session.frames.toMutableList()
        val idx = session.selectedFrameIdx.coerceIn(0, (updated.size - 1).coerceAtLeast(0))
        updated[idx] = nextFrame
        commitFrames(updated, idx)
    }

    DisposableEffect(liveOnHardware) {
        GlyphRuntimeCoordinator.setEditorLivePreviewActive(liveOnHardware)
        if (liveOnHardware) {
            previewBridge.connect {
                previewBridge.renderFrame(currentFrame, masterBrightness)
            }
        } else {
            previewBridge.disconnect()
        }
        onDispose {
            GlyphRuntimeCoordinator.setEditorLivePreviewActive(false)
            previewBridge.disconnect()
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    AnimatedMediaImporter.decodeUri(context, uri)
                }
                decoded.onSuccess { result ->
                    pendingMediaImport = result
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.editor_image_error_toast, err.message.orEmpty()),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.editor_title),
                color = NothingColors.TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                // Read historyVersion to recompose Undo/Redo enablement
                val canUndo = remember(historyVersion) { history.canUndo }
                val canRedo = remember(historyVersion) { history.canRedo }
                IconButton(
                    onClick = {
                        history.undo()?.let { restored ->
                            session.frames = restored
                            session.selectedFrameIdx = session.selectedFrameIdx.coerceIn(0, (restored.size - 1).coerceAtLeast(0))
                            session.historyVersion++
                            if (liveOnHardware) previewBridge.renderFrame(restored[session.selectedFrameIdx], masterBrightness)
                        }
                    },
                    enabled = canUndo,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.cd_undo),
                        tint = if (canUndo) NothingColors.TextPrimary else NothingColors.Border,
                    )
                }
                IconButton(
                    onClick = {
                        history.redo()?.let { restored ->
                            session.frames = restored
                            session.selectedFrameIdx = session.selectedFrameIdx.coerceIn(0, (restored.size - 1).coerceAtLeast(0))
                            session.historyVersion++
                            if (liveOnHardware) previewBridge.renderFrame(restored[session.selectedFrameIdx], masterBrightness)
                        }
                    },
                    enabled = canRedo,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = stringResource(R.string.cd_redo),
                        tint = if (canRedo) NothingColors.TextPrimary else NothingColors.Border,
                    )
                }
                FilterChip(
                    selected = liveOnHardware,
                    onClick = { liveOnHardware = !liveOnHardware },
                    label = {
                        Text(
                            if (liveOnHardware) stringResource(R.string.editor_led_live)
                            else stringResource(R.string.editor_led_test),
                            fontSize = 11.sp,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NothingColors.Red,
                        selectedLabelColor = Color.White,
                    ),
                )
                Button(
                    onClick = {
                        val saved = GlyphAnimation(
                            id = animId,
                            name = name.ifBlank { defaultName },
                            description = context.resources.getQuantityString(R.plurals.editor_saved_desc, frames.size, frames.size),
                            frames = frames,
                            builtIn = false,
                        )
                        GlyphRepository.saveCustomAnimation(saved)
                        Toast.makeText(
                            context,
                            context.getString(R.string.editor_saved_toast, saved.name),
                            Toast.LENGTH_SHORT,
                        ).show()
                        onSaved()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.editor_save), fontSize = 12.sp)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { session.name = it },
                label = { Text(stringResource(R.string.editor_anim_name)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = {
                    isPlaying = false
                    session.resetBlank(defaultName)
                    if (liveOnHardware) previewBridge.renderFrame(session.frames.first(), masterBrightness)
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
            ) {
                Text(stringResource(R.string.editor_new_canvas), fontSize = 12.sp, color = NothingColors.TextPrimary)
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (isPlaying) {
                AnimatedGlyphPreview(
                    animation = GlyphAnimation(id = animId, name = name, frames = frames),
                    modifier = Modifier.size(285.dp),
                    playing = true,
                    onFrameChanged = { f ->
                        if (liveOnHardware) previewBridge.renderFrame(f, masterBrightness)
                    },
                )
            } else {
                GlyphMatrixCanvas(
                    frame = displayedFrame,
                    modifier = Modifier.size(285.dp),
                    interactive = true,
                    onionSkinFrame = onionFrame,
                    onStrokeStart = { x, y ->
                        strokeOrigin = Pair(x, y)
                        strokeBaseFrame = currentFrame
                        when (activeTool) {
                            EditorTool.BRUSH -> {
                                val next = PixelEditorOps.paintBrush(
                                    currentFrame,
                                    x,
                                    y,
                                    brushBrightness,
                                    mirrorDrawEnabled,
                                )
                                strokePreviewFrame = next
                                if (liveOnHardware) previewBridge.renderFrame(next, masterBrightness)
                            }
                            EditorTool.FILL -> {
                                val filled = PixelEditorOps.floodFill(currentFrame, x, y, brushBrightness)
                                strokePreviewFrame = filled
                                if (liveOnHardware) previewBridge.renderFrame(filled, masterBrightness)
                            }
                            EditorTool.LINE -> {
                                val preview = PixelEditorOps.drawLine(
                                    currentFrame,
                                    x,
                                    y,
                                    x,
                                    y,
                                    brushBrightness,
                                    mirrorDrawEnabled,
                                )
                                strokePreviewFrame = preview
                            }
                            EditorTool.CIRCLE -> {
                                val preview = PixelEditorOps.drawCircleOutline(
                                    currentFrame,
                                    x,
                                    y,
                                    x,
                                    y,
                                    brushBrightness,
                                )
                                strokePreviewFrame = preview
                            }
                        }
                    },
                    onStrokeMove = { x, y ->
                        val base = strokeBaseFrame ?: currentFrame
                        val origin = strokeOrigin ?: Pair(x, y)
                        when (activeTool) {
                            EditorTool.BRUSH -> {
                                val working = strokePreviewFrame ?: base
                                val next = PixelEditorOps.paintBrush(
                                    working,
                                    x,
                                    y,
                                    brushBrightness,
                                    mirrorDrawEnabled,
                                )
                                strokePreviewFrame = next
                                if (liveOnHardware) previewBridge.renderFrame(next, masterBrightness)
                            }
                            EditorTool.FILL -> Unit
                            EditorTool.LINE -> {
                                val preview = PixelEditorOps.drawLine(
                                    base,
                                    origin.first,
                                    origin.second,
                                    x,
                                    y,
                                    brushBrightness,
                                    mirrorDrawEnabled,
                                )
                                strokePreviewFrame = preview
                                if (liveOnHardware) previewBridge.renderFrame(preview, masterBrightness)
                            }
                            EditorTool.CIRCLE -> {
                                val preview = PixelEditorOps.drawCircleOutline(
                                    base,
                                    origin.first,
                                    origin.second,
                                    x,
                                    y,
                                    brushBrightness,
                                )
                                strokePreviewFrame = preview
                                if (liveOnHardware) previewBridge.renderFrame(preview, masterBrightness)
                            }
                        }
                    },
                    onStrokeEnd = {
                        val finished = strokePreviewFrame
                        strokeOrigin = null
                        strokeBaseFrame = null
                        strokePreviewFrame = null
                        if (finished != null && finished != currentFrame) {
                            commitSingleFrame(finished)
                        }
                    },
                )
            }
        }

        // Drawing mode selector: Brush / Fill / Line / Circle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                EditorTool.BRUSH to stringResource(R.string.tool_brush),
                EditorTool.FILL to stringResource(R.string.tool_fill),
                EditorTool.LINE to stringResource(R.string.tool_line),
                EditorTool.CIRCLE to stringResource(R.string.tool_circle),
            ).forEach { (tool, label) ->
                FilterChip(
                    selected = activeTool == tool,
                    onClick = { activeTool = tool },
                    label = { Text(label, fontSize = 11.sp) },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NothingColors.Red,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }

        // Brightness brush selector (0 / 75 / 160 / 255)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tones = listOf(
                0 to stringResource(R.string.brush_erase),
                75 to stringResource(R.string.brush_low),
                160 to stringResource(R.string.brush_mid),
                255 to stringResource(R.string.brush_full),
            )
            tones.forEach { (level, label) ->
                FilterChip(
                    selected = brushBrightness == level,
                    onClick = { brushBrightness = level },
                    label = { Text(label, fontSize = 11.sp) },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NothingColors.Red,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }

        // Assist toggles + 4-way Shift bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = onionSkinEnabled,
                onClick = { onionSkinEnabled = !onionSkinEnabled },
                label = { Text(stringResource(R.string.tool_onion_skin), fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NothingColors.Red,
                    selectedLabelColor = Color.White,
                ),
            )
            FilterChip(
                selected = mirrorDrawEnabled,
                onClick = { mirrorDrawEnabled = !mirrorDrawEnabled },
                label = { Text(stringResource(R.string.tool_symmetry), fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NothingColors.Red,
                    selectedLabelColor = Color.White,
                ),
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = { commitSingleFrame(PixelEditorOps.shift(currentFrame, -1, 0)) },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_shift_left), tint = NothingColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = { commitSingleFrame(PixelEditorOps.shift(currentFrame, 0, -1)) },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.cd_shift_up), tint = NothingColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = { commitSingleFrame(PixelEditorOps.shift(currentFrame, 0, 1)) },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.cd_shift_down), tint = NothingColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = { commitSingleFrame(PixelEditorOps.shift(currentFrame, 1, 0)) },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(R.string.cd_shift_right), tint = NothingColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
        }

        // Drawing tools row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = { isPlaying = !isPlaying }) {
                Icon(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (isPlaying) stringResource(R.string.tool_stop) else stringResource(R.string.tool_play),
                    fontSize = 12.sp,
                )
            }
            OutlinedButton(onClick = { showTextDialog = true }) {
                Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.tool_mini_text), fontSize = 12.sp)
            }
            OutlinedButton(onClick = { mediaPicker.launch("image/*") }) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.tool_from_image), fontSize = 12.sp)
            }
            OutlinedButton(onClick = { commitSingleFrame(currentFrame.mirroredHorizontal()) }) {
                Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.tool_mirror), fontSize = 12.sp)
            }
            OutlinedButton(onClick = { commitSingleFrame(currentFrame.inverted()) }) {
                Icon(Icons.Default.InvertColors, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.tool_invert), fontSize = 12.sp)
            }
            OutlinedButton(onClick = {
                commitSingleFrame(GlyphFrame(MatrixGeometry.emptyPixels(), currentFrame.durationMs))
            }) {
                Text(stringResource(R.string.tool_clear), fontSize = 12.sp)
            }
        }

        // Frame timeline card
        Card(
            colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
            shape = RoundedCornerShape(14.dp),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        stringResource(R.string.editor_frames_header, safeIdx + 1, frames.size, currentFrame.durationMs),
                        color = NothingColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Row {
                        IconButton(onClick = {
                            val updated = frames.toMutableList()
                            updated.add(safeIdx + 1, currentFrame.copy())
                            commitFrames(updated, safeIdx + 1)
                        }) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.cd_duplicate_frame),
                                tint = NothingColors.TextPrimary,
                            )
                        }
                        IconButton(onClick = {
                            val updated = frames.toMutableList()
                            updated.add(safeIdx + 1, GlyphFrame(MatrixGeometry.emptyPixels(), currentFrame.durationMs))
                            commitFrames(updated, safeIdx + 1)
                        }) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = stringResource(R.string.cd_add_frame),
                                tint = NothingColors.Red,
                            )
                        }
                        if (frames.size > 1) {
                            IconButton(onClick = {
                                val updated = frames.toMutableList()
                                updated.removeAt(safeIdx)
                                commitFrames(updated, (safeIdx - 1).coerceAtLeast(0))
                            }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.cd_delete_frame),
                                    tint = NothingColors.TextMuted,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    frames.forEachIndexed { idx, frame ->
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .border(
                                    width = if (idx == safeIdx) 2.dp else 1.dp,
                                    color = if (idx == safeIdx) NothingColors.Red else NothingColors.Border,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    isPlaying = false
                                    session.selectedFrameIdx = idx
                                    if (liveOnHardware) previewBridge.renderFrame(frame, masterBrightness)
                                },
                        ) {
                            GlyphMatrixCanvas(frame = frame, modifier = Modifier.fillMaxSize())
                        }
                    }
                }

                Slider(
                    value = currentFrame.durationMs.toFloat(),
                    onValueChange = { ms ->
                        val updated = session.frames.toMutableList()
                        updated[safeIdx] = currentFrame.copy(durationMs = ms.toInt())
                        session.frames = updated
                    },
                    onValueChangeFinished = {
                        history.push(session.frames)
                        session.historyVersion++
                    },
                    valueRange = 60f..1500f,
                    colors = SliderDefaults.colors(
                        thumbColor = NothingColors.Red,
                        activeTrackColor = NothingColors.Red,
                    ),
                )
            }
        }
    }

    if (showTextDialog) {
        CompactTextGeneratorDialog(
            onDismiss = { showTextDialog = false },
            onGenerated = { generated ->
                session.name = generated.name
                commitFrames(generated.frames, 0)
                showTextDialog = false
            },
        )
    }

    pendingMediaImport?.let { media ->
        MediaImportPreviewDialog(
            media = media,
            onDismiss = { pendingMediaImport = null },
            onImportFrames = { importedFrames, replaceAll ->
                if (replaceAll || importedFrames.size > 1) {
                    commitFrames(importedFrames, 0)
                } else {
                    commitSingleFrame(importedFrames.first().copy(durationMs = currentFrame.durationMs))
                }
                Toast.makeText(
                    context,
                    context.resources.getQuantityString(R.plurals.editor_gif_imported_toast, importedFrames.size, importedFrames.size),
                    Toast.LENGTH_SHORT,
                ).show()
                pendingMediaImport = null
            },
        )
    }
}

@Composable
private fun MediaImportPreviewDialog(
    media: DecodedMediaImport,
    onDismiss: () -> Unit,
    onImportFrames: (frames: List<GlyphFrame>, replaceAll: Boolean) -> Unit,
) {
    var threshold by remember { mutableIntStateOf(32) }
    var contrast by remember { mutableFloatStateOf(1.2f) }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var invert by remember { mutableStateOf(false) }

    val renderedFrames = remember(media, threshold, contrast, speed, invert) {
        media.renderFrames(
            threshold = threshold,
            contrast = contrast,
            invert = invert,
            speedMultiplier = speed,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NothingColors.Surface,
        title = {
            Text(
                pluralStringResource(R.plurals.import_media_title, renderedFrames.size, renderedFrames.size),
                color = NothingColors.TextPrimary,
                fontSize = 16.sp,
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedGlyphPreview(
                    animation = GlyphAnimation(
                        id = "import_preview",
                        name = "Preview",
                        frames = renderedFrames,
                    ),
                    modifier = Modifier.size(144.dp),
                    playing = true,
                )

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.import_threshold, threshold),
                        color = NothingColors.TextPrimary,
                        fontSize = 12.sp,
                    )
                    Slider(
                        value = threshold.toFloat(),
                        onValueChange = { threshold = it.toInt() },
                        valueRange = 0f..180f,
                        colors = SliderDefaults.colors(thumbColor = NothingColors.Red, activeTrackColor = NothingColors.Red),
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.import_contrast, contrast),
                        color = NothingColors.TextPrimary,
                        fontSize = 12.sp,
                    )
                    Slider(
                        value = contrast,
                        onValueChange = { contrast = it },
                        valueRange = 0.5f..2.5f,
                        colors = SliderDefaults.colors(thumbColor = NothingColors.Red, activeTrackColor = NothingColors.Red),
                    )
                }

                if (media.isAnimated) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.import_speed, speed),
                            color = NothingColors.TextPrimary,
                            fontSize = 12.sp,
                        )
                        Slider(
                            value = speed,
                            onValueChange = { speed = it },
                            valueRange = 0.5f..2.0f,
                            colors = SliderDefaults.colors(thumbColor = NothingColors.Red, activeTrackColor = NothingColors.Red),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.import_invert), color = NothingColors.TextPrimary, fontSize = 13.sp)
                    Switch(
                        checked = invert,
                        onCheckedChange = { invert = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = NothingColors.Red),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onImportFrames(renderedFrames, media.isAnimated) },
                colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
            ) {
                Text(
                    if (media.isAnimated) stringResource(R.string.import_replace_anim)
                    else stringResource(R.string.import_into_frame),
                    color = Color.White,
                    fontSize = 12.sp,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun CompactTextGeneratorDialog(
    onDismiss: () -> Unit,
    onGenerated: (GlyphAnimation) -> Unit,
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("OWOG") }
    var fontSize by remember { mutableStateOf(PixelFontSize.MICRO_3X5) }
    var border by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NothingColors.Surface,
        title = { Text(stringResource(R.string.text_dialog_title), color = NothingColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(PixelFont.MAX_TEXT_LENGTH) },
                    label = { Text(stringResource(R.string.text_dialog_label)) },
                    supportingText = {
                        Text(
                            stringResource(R.string.text_char_limit, text.length, PixelFont.MAX_TEXT_LENGTH),
                            color = NothingColors.TextMuted,
                            fontSize = 11.sp,
                        )
                    },
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = fontSize == PixelFontSize.MICRO_3X5,
                        onClick = { fontSize = PixelFontSize.MICRO_3X5 },
                        label = { Text(stringResource(R.string.text_font_3x5)) },
                    )
                    FilterChip(
                        selected = fontSize == PixelFontSize.CRISP_5X7,
                        onClick = { fontSize = PixelFontSize.CRISP_5X7 },
                        label = { Text(stringResource(R.string.text_font_5x7)) },
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = border, onCheckedChange = { border = it })
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.text_subtle_border), color = NothingColors.TextMuted, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val anim = PixelFont.buildTextAnimation(
                        id = "txt_${UUID.randomUUID().toString().take(8)}",
                        name = context.getString(R.string.text_prefix, text.take(14)),
                        text = text,
                        size = fontSize,
                        withSubtleBorder = border,
                    )
                    onGenerated(anim)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
            ) { Text(stringResource(R.string.action_create)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun GalleryScreen(
    appState: GlyphAppState,
    onEditAnimation: (GlyphAnimation) -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var showPasteImport by remember { mutableStateOf(false) }

    val fileImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching { readBoundedUtf8Text(context, uri, GlyphCodec.MAX_IMPORT_CHARS) }
                }
                readResult.onSuccess { raw ->
                    GlyphRepository.importAnimations(raw).onSuccess { count ->
                        Toast.makeText(
                            context,
                            context.resources.getQuantityString(R.plurals.gallery_import_success_toast, count, count),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.gallery_import_invalid_toast, err.message.orEmpty()),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.gallery_import_invalid_toast, err.message.orEmpty()),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching { readBoundedUtf8Text(context, uri, GlyphCodec.MAX_IMPORT_CHARS) }
                }
                readResult.onSuccess { raw ->
                    GlyphRepository.importFullBackupJson(raw).onSuccess { (anims, rules) ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.backup_restored_toast, anims, rules),
                            Toast.LENGTH_LONG,
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.backup_invalid_toast, err.message.orEmpty()),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.backup_invalid_toast, err.message.orEmpty()),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        stringResource(R.string.gallery_title),
                        color = NothingColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        pluralStringResource(R.plurals.gallery_subtitle, appState.allAnimations.size, appState.allAnimations.size),
                        color = NothingColors.TextMuted,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { fileImportLauncher.launch("*/*") },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.gallery_import_file), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { showPasteImport = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.gallery_paste_json), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                val json = withContext(Dispatchers.Default) {
                                    GlyphCodec.encodeBundle(appState.allAnimations)
                                }
                                shareJsonFileAsync(context, "owogglyph_pack.owogglyph.json", json)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.gallery_export_all), fontSize = 12.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                val json = withContext(Dispatchers.Default) {
                                    GlyphRepository.exportFullBackupJson()
                                }
                                shareJsonFileAsync(context, "owogglyph_backup.owogglyph.json", json)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.backup_export_btn), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { backupRestoreLauncher.launch("*/*") },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.backup_restore_btn), fontSize = 12.sp)
                    }
                }
            }
        }

        items(appState.allAnimations, key = { it.id }) { anim ->
            val displayName = anim.localizedName()
            val displayDesc = anim.localizedDescription()
            val displayCat = anim.localizedCategory()
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedGlyphPreview(animation = anim, modifier = Modifier.size(58.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName, color = NothingColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (anim.builtIn) {
                                pluralStringResource(R.plurals.gallery_meta_builtin, anim.frames.size, displayCat, anim.frames.size)
                            } else {
                                pluralStringResource(R.plurals.gallery_meta_custom, anim.frames.size, displayCat, anim.frames.size)
                            },
                            color = NothingColors.Red,
                            fontSize = 11.sp,
                        )
                        if (displayDesc.isNotBlank()) {
                            Text(
                                displayDesc,
                                color = NothingColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row {
                            IconButton(onClick = { onEditAnimation(anim) }) {
                                Icon(
                                    Icons.Default.Brush,
                                    contentDescription = stringResource(R.string.cd_edit),
                                    tint = NothingColors.TextPrimary,
                                )
                            }
                            IconButton(onClick = {
                                coroutineScope.launch {
                                    val json = withContext(Dispatchers.Default) {
                                        GlyphCodec.encodeAnimation(anim)
                                    }
                                    val safeName = displayName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "glyph" }
                                    shareJsonFileAsync(context, "$safeName.owogglyph.json", json)
                                }
                            }) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = stringResource(R.string.cd_share),
                                    tint = NothingColors.Red,
                                )
                            }
                            if (!anim.builtIn) {
                                IconButton(onClick = { GlyphRepository.deleteCustomAnimation(anim.id) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = NothingColors.TextMuted,
                                    )
                                }
                            }
                        }
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(GlyphCodec.encodeAnimation(anim)))
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.gallery_json_copied_toast),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        ) {
                            Text(stringResource(R.string.gallery_copy_json), fontSize = 10.sp, color = NothingColors.TextMuted)
                        }
                    }
                }
            }
        }
    }

    if (showPasteImport) {
        var raw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteImport = false },
            containerColor = NothingColors.Surface,
            title = { Text(stringResource(R.string.gallery_paste_title), color = NothingColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = raw,
                    onValueChange = { raw = it },
                    label = { Text(stringResource(R.string.gallery_paste_label)) },
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        GlyphRepository.importAnimations(raw).onSuccess { count ->
                            Toast.makeText(
                                context,
                                context.resources.getQuantityString(R.plurals.gallery_import_success_toast, count, count),
                                Toast.LENGTH_SHORT,
                            ).show()
                            showPasteImport = false
                        }.onFailure { err ->
                            Toast.makeText(
                                context,
                                context.getString(R.string.gallery_import_error_toast, err.message.orEmpty()),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
                ) { Text(stringResource(R.string.gallery_import_btn)) }
            },
            dismissButton = {
                TextButton(onClick = { showPasteImport = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun AnimationPickerDialog(
    title: String,
    animations: List<GlyphAnimation>,
    onDismiss: () -> Unit,
    onSelected: (GlyphAnimation) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NothingColors.Surface,
        title = { Text(title, color = NothingColors.TextPrimary, fontSize = 16.sp) },
        text = {
            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(animations, key = { it.id }) { anim ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(NothingColors.SurfaceAlt)
                            .clickable { onSelected(anim) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedGlyphPreview(animation = anim, modifier = Modifier.size(38.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                anim.localizedName(),
                                color = NothingColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                pluralStringResource(R.plurals.anim_frames_count, anim.frames.size, anim.localizedCategory(), anim.frames.size),
                                color = NothingColors.TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}

private suspend fun shareJsonFileAsync(context: Context, fileName: String, content: String) {
    val uriResult = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(content)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }
    uriResult.onSuccess { uri ->
        runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_subject))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share_chooser)))
        }.onFailure {
            Toast.makeText(
                context,
                context.getString(R.string.share_error_toast, it.message.orEmpty()),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }.onFailure {
        Toast.makeText(
            context,
            context.getString(R.string.share_error_toast, it.message.orEmpty()),
            Toast.LENGTH_SHORT,
        ).show()
    }
}
