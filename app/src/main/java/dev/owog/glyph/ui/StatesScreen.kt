package dev.owog.glyph.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.owog.glyph.R
import dev.owog.glyph.core.AudioGlyphRenderer
import dev.owog.glyph.core.AudioWaveMode
import dev.owog.glyph.core.DynamicGlyphRenderer
import dev.owog.glyph.core.DynamicModesRenderer
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphTrigger
import dev.owog.glyph.core.NightScheduleMode
import dev.owog.glyph.core.PresetAnimations
import dev.owog.glyph.core.SmartPowerPolicy
import dev.owog.glyph.data.GlyphAppState
import dev.owog.glyph.data.GlyphRepository
import dev.owog.glyph.service.GlyphRuntimeCoordinator
import dev.owog.glyph.service.LiveGlyphMonitorService
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

@Composable
internal fun StatesScreen(
    appState: GlyphAppState,
    onOpenSetupGuide: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pickerTrigger by remember { mutableStateOf<GlyphTrigger?>(null) }
    var permRefreshTick by remember { mutableIntStateOf(0) }
    var pendingDisclosure by remember { mutableStateOf<PermissionDisclosureType?>(null) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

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
    var liveTick by remember { mutableIntStateOf(0) }

    val needsLiveTick = activeTimer != null ||
        liveStatus.activeAnimationId == PresetAnimations.ID_LIVE_CLOCK ||
        liveStatus.activeAnimationId == PresetAnimations.ID_PLASMA_BATTERY
    LaunchedEffect(needsLiveTick) {
        while (needsLiveTick) {
            liveTick++
            delay(1_000L)
        }
    }
    val timerSnap = remember(activeTimer, liveTick) {
        GlyphRuntimeCoordinator.readTimerSnapshot()
    }

    val hasUsage = remember(appState, permRefreshTick) { hasUsageStatsPermission(context) }
    val hasNotif = remember(appState, permRefreshTick) { hasNotificationListenerPermission(context) }
    val hasAudio = remember(appState, permRefreshTick) { hasRecordAudioPermission(context) }
    val batteryUnrestricted = remember(permRefreshTick) { isBatteryOptimizationIgnored(context) }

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

    val dynamicHeroFrame = remember(liveStatus, timerSnap, liveTick) {
        when (liveStatus.activeAnimationId) {
            PresetAnimations.ID_LIVE_CLOCK -> {
                val cal = Calendar.getInstance()
                DynamicModesRenderer.renderLiveClockFrame(
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    cal.get(Calendar.SECOND),
                )
            }
            PresetAnimations.ID_POMODORO -> timerSnap?.let { (rem, total) ->
                DynamicModesRenderer.renderLiveTimerFrame(rem, total, liveTick)
            }
            PresetAnimations.ID_PLASMA_BATTERY -> if (liveStatus.charging) {
                DynamicGlyphRenderer.renderLiveChargingFrame(liveStatus.batteryPercent, liveTick)
            } else {
                null
            }
            else -> null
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
                if (dynamicHeroFrame != null) {
                    GlyphMatrixCanvas(frame = dynamicHeroFrame, modifier = Modifier.size(64.dp))
                } else {
                    AnimatedGlyphPreview(animation = previewAnim, modifier = Modifier.size(64.dp))
                }
            }
        }

        if (!hardwareSupported) {
            item {
                Card(
                    colors = nothingCardColors(elevated = true),
                    border = NothingCardBorder,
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

        // Live status hero card
        item {
            val isEngineActive = liveRunning || toyBound
            val isPaused = appState.data.glyphPaused
            val suppression = liveStatus.suppressionReason
            Card(
                colors = nothingCardColors(elevated = true),
                border = NothingCardBorder,
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dynamicHeroFrame != null && !isPaused && suppression == null) {
                        GlyphMatrixCanvas(frame = dynamicHeroFrame, modifier = Modifier.size(54.dp))
                    } else {
                        AnimatedGlyphPreview(
                            animation = previewAnim,
                            modifier = Modifier.size(54.dp),
                            playing = !isPaused && suppression == null,
                        )
                    }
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
                colors = nothingCardColors(),
                border = NothingCardBorder,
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
                colors = nothingCardColors(),
                border = NothingCardBorder,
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
                colors = nothingCardColors(),
                border = NothingCardBorder,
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
                colors = nothingCardColors(),
                border = NothingCardBorder,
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

        // Permissions & Battery helper card (2x2 clean grid)
        item {
            Card(
                colors = nothingCardColors(),
                border = NothingCardBorder,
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (hasAudio) {
                                    GlyphRepository.setAudioWaveMode(AudioWaveMode.AUTO_SYNC)
                                } else {
                                    pendingDisclosure = PermissionDisclosureType.RECORD_AUDIO
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                if (hasAudio) stringResource(R.string.perm_audio_on) else stringResource(R.string.perm_audio_off),
                                fontSize = 11.sp,
                                color = if (hasAudio) Color(0xFF4ADE80) else NothingColors.TextPrimary,
                            )
                        }
                        OutlinedButton(
                            onClick = { openBatteryOptimizationSettings(context) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                if (batteryUnrestricted) stringResource(R.string.perm_battery_on) else stringResource(R.string.perm_battery_off),
                                fontSize = 11.sp,
                                color = if (batteryUnrestricted) Color(0xFF4ADE80) else NothingColors.TextPrimary,
                            )
                        }
                    }
                }
            }
        }

        // State rules header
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
                colors = nothingCardColors(),
                border = NothingCardBorder,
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

        // About, Legal & Updates card
        item {
            val versionName = remember {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                }.getOrDefault("")
            }
            val channelLabel = if (isPlayStoreDistribution()) {
                stringResource(R.string.about_channel_play)
            } else {
                stringResource(R.string.about_channel_github)
            }
            Card(
                colors = nothingCardColors(),
                border = NothingCardBorder,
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
                                stringResource(R.string.about_version_label, versionName, channelLabel),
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
                    Button(
                        onClick = { openUpdateChannelPage(context) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NothingColors.SurfaceAlt),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = if (isPlayStoreDistribution()) {
                                stringResource(R.string.about_check_updates_play)
                            } else {
                                stringResource(R.string.about_check_updates_github)
                            },
                            fontSize = 12.sp,
                            color = NothingColors.TextPrimary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showPrivacyDialog = true },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.about_privacy_btn), fontSize = 11.sp, color = NothingColors.TextPrimary)
                        }
                        OutlinedButton(
                            onClick = { showTermsDialog = true },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.about_terms_btn), fontSize = 11.sp, color = NothingColors.TextPrimary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showLicensesDialog = true },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.about_licenses_btn), fontSize = 11.sp, color = NothingColors.TextPrimary)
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

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(
            onDismiss = { showPrivacyDialog = false },
            onOpenWeb = {
                showPrivacyDialog = false
                openExternalUrl(context, PRIVACY_POLICY_URL)
            },
        )
    }
    if (showTermsDialog) {
        TermsOfUseDialog(
            onDismiss = { showTermsDialog = false },
            onOpenWeb = {
                showTermsDialog = false
                openExternalUrl(context, TERMS_OF_USE_URL)
            },
        )
    }
    if (showLicensesDialog) {
        OpenSourceLicensesDialog(onDismiss = { showLicensesDialog = false })
    }
}
