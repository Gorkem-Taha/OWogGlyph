package dev.owog.glyph.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.owog.glyph.R
import dev.owog.glyph.core.AudioGlyphRenderer
import dev.owog.glyph.core.AudioWaveMode
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.PresetAnimations
import dev.owog.glyph.data.GlyphRepository
import dev.owog.glyph.data.GlyphStoreData
import dev.owog.glyph.service.GlyphRuntimeCoordinator
import dev.owog.glyph.service.LiveGlyphMonitorService

private const val TOTAL_STEPS = 4

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val appState by GlyphRepository.state.collectAsState()
    val liveRunning by GlyphRuntimeCoordinator.liveServiceRunning.collectAsState()
    val hardwareSupported by GlyphRuntimeCoordinator.hardwareSupported.collectAsState()

    var step by remember { mutableIntStateOf(0) }
    var permTick by remember { mutableIntStateOf(0) }
    var pendingDisclosure by remember { mutableStateOf<PermissionDisclosureType?>(null) }
    var legalAccepted by remember(appState.data.legalAcceptedVersion) {
        mutableStateOf(appState.data.legalAcceptedVersion >= GlyphStoreData.CURRENT_LEGAL_VERSION)
    }
    var showPrivacy by remember { mutableStateOf(false) }
    var showTerms by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val recordAudioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permTick++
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

    val hasUsage = remember(permTick) { hasUsageStatsPermission(context) }
    val hasNotif = remember(permTick) { hasNotificationListenerPermission(context) }
    val hasAudio = remember(permTick) { hasRecordAudioPermission(context) }

    val heroAnim = remember(step) {
        when (step) {
            0 -> PresetAnimations.all().first { it.id == PresetAnimations.ID_AWAKE_EYES }
            1 -> GlyphAnimation(
                id = "onb_yt_eq",
                name = "YouTube",
                frames = (0 until 12).map { t ->
                    AudioGlyphRenderer.renderAudioWaveFrame(
                        packageName = "com.google.android.youtube",
                        bands = AudioGlyphRenderer.syntheticBands(t * 2, 0.9f),
                        tick = t * 2,
                        durationMs = 95,
                    )
                },
            )
            2 -> PresetAnimations.all().first { it.id == PresetAnimations.ID_PLASMA_BATTERY }
            else -> PresetAnimations.all().first { it.id == PresetAnimations.ID_OWOG_PULSE }
        }
    }

    Scaffold(
        containerColor = NothingColors.Bg,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.onboarding_step_label, step + 1, TOTAL_STEPS),
                    color = NothingColors.Red,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(
                    onClick = {
                        if (legalAccepted) {
                            GlyphRepository.acceptLegalTerms()
                            onFinished()
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.legal_consent_required_hint),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ) {
                    Text(
                        stringResource(R.string.onboarding_skip),
                        color = if (legalAccepted) NothingColors.TextMuted else NothingColors.Border,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(Modifier.height(4.dp))
                AnimatedGlyphPreview(
                    animation = heroAnim,
                    modifier = Modifier.size(132.dp),
                )

                when (step) {
                    0 -> {
                        Text(
                            text = stringResource(R.string.onboarding_step1_title),
                            color = NothingColors.TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.onboarding_step1_body),
                            color = NothingColors.TextMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                        if (!hardwareSupported) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = NothingColors.SurfaceAlt),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.preview_mode_banner_title),
                                        color = NothingColors.Red,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                    Text(
                                        text = stringResource(R.string.preview_mode_banner_body),
                                        color = NothingColors.TextMuted,
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        BadgeCard(stringResource(R.string.onboarding_badge_rootless))
                        BadgeCard(stringResource(R.string.onboarding_badge_privacy))
                        BadgeCard(stringResource(R.string.onboarding_badge_share))
                        Spacer(Modifier.height(2.dp))
                        LegalConsentCard(
                            checked = legalAccepted,
                            onCheckedChange = { legalAccepted = it },
                            onOpenPrivacy = { showPrivacy = true },
                            onOpenTerms = { showTerms = true },
                            onOpenLicenses = { showLicenses = true },
                        )
                        if (!legalAccepted) {
                            Text(
                                text = stringResource(R.string.legal_consent_required_hint),
                                color = NothingColors.Red,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    1 -> {
                        Text(
                            text = stringResource(R.string.onboarding_step2_title),
                            color = NothingColors.TextPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.onboarding_step2_body),
                            color = NothingColors.TextMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                        )
                        PermissionRowCard(
                            title = if (hasUsage) stringResource(R.string.perm_usage_on) else stringResource(R.string.perm_usage_off),
                            description = stringResource(R.string.onboarding_perm_usage_desc),
                            granted = hasUsage,
                            onClick = {
                                if (hasUsage) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                                } else {
                                    pendingDisclosure = PermissionDisclosureType.USAGE_ACCESS
                                }
                            },
                        )
                        PermissionRowCard(
                            title = if (hasNotif) stringResource(R.string.perm_notif_on) else stringResource(R.string.perm_notif_off),
                            description = stringResource(R.string.onboarding_perm_notif_desc),
                            granted = hasNotif,
                            onClick = {
                                if (hasNotif) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                                } else {
                                    pendingDisclosure = PermissionDisclosureType.NOTIFICATION_LISTENER
                                }
                            },
                        )
                        PermissionRowCard(
                            title = if (hasAudio) stringResource(R.string.perm_audio_on) else stringResource(R.string.perm_audio_off),
                            description = stringResource(R.string.onboarding_perm_audio_desc),
                            granted = hasAudio,
                            onClick = {
                                if (hasAudio) {
                                    GlyphRepository.setAudioWaveMode(AudioWaveMode.AUTO_SYNC)
                                } else {
                                    pendingDisclosure = PermissionDisclosureType.RECORD_AUDIO
                                }
                            },
                        )
                    }

                    2 -> {
                        Text(
                            text = stringResource(R.string.onboarding_step3_title),
                            color = NothingColors.TextPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.onboarding_step3_body),
                            color = NothingColors.TextMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                        )
                        Card(
                            colors = CardDefaults.cardColors(containerColor = NothingColors.Surface),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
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
                                            fontSize = 14.sp,
                                        )
                                        Text(
                                            stringResource(R.string.live_mode_desc_default),
                                            color = NothingColors.TextMuted,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Switch(
                                        checked = liveRunning,
                                        onCheckedChange = { enable ->
                                            if (enable) {
                                                val hasPost = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.POST_NOTIFICATIONS,
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (hasPost) {
                                                    if (!LiveGlyphMonitorService.start(context)) {
                                                        Toast.makeText(context, context.getString(R.string.toast_live_service_failed), Toast.LENGTH_LONG).show()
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
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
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

                                Button(
                                    onClick = { openNothingToysManager(context) },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(stringResource(R.string.open_toys_manager), color = Color.White, fontSize = 12.sp)
                                }

                                OutlinedButton(
                                    onClick = { openBatteryOptimizationSettings(context) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.onboarding_battery_opt_btn),
                                        color = NothingColors.TextPrimary,
                                        fontSize = 12.sp,
                                    )
                                }
                                Text(
                                    stringResource(R.string.onboarding_battery_opt_hint),
                                    color = NothingColors.TextMuted,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = stringResource(R.string.onboarding_step4_title),
                            color = NothingColors.TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.onboarding_step4_body),
                            color = NothingColors.TextMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(TOTAL_STEPS) { i ->
                        Box(
                            modifier = Modifier
                                .size(if (i == step) 10.dp else 7.dp)
                                .clip(CircleShape)
                                .background(if (i == step) NothingColors.Red else NothingColors.Border),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (step > 0) {
                        OutlinedButton(
                            onClick = { step-- },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.onboarding_back), color = NothingColors.TextPrimary)
                        }
                    }
                    Button(
                        onClick = {
                            if (step == 0) {
                                GlyphRepository.acceptLegalTerms()
                            }
                            if (step < TOTAL_STEPS - 1) step++ else onFinished()
                        },
                        enabled = step > 0 || legalAccepted,
                        modifier = Modifier.weight(1.4f),
                        colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = if (step < TOTAL_STEPS - 1) {
                                stringResource(R.string.onboarding_next)
                            } else {
                                stringResource(R.string.onboarding_finish)
                            },
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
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

    if (showPrivacy) {
        PrivacyPolicyDialog(
            onDismiss = { showPrivacy = false },
            onOpenWeb = {
                showPrivacy = false
                openExternalUrl(context, PRIVACY_POLICY_URL)
            },
        )
    }
    if (showTerms) {
        TermsOfUseDialog(
            onDismiss = { showTerms = false },
            onOpenWeb = {
                showTerms = false
                openExternalUrl(context, TERMS_OF_USE_URL)
            },
        )
    }
    if (showLicenses) {
        OpenSourceLicensesDialog(onDismiss = { showLicenses = false })
    }
}

@Composable
private fun BadgeCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = nothingCardColors(),
        border = NothingCardBorder,
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(
            text = text,
            color = NothingColors.TextPrimary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun PermissionRowCard(
    title: String,
    description: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = nothingCardColors(),
        border = NothingCardBorder,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (granted) Color(0xFF4ADE80) else NothingColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
                Text(
                    text = description,
                    color = NothingColors.TextMuted,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onClick,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = if (granted) "✓" else "+",
                    color = if (granted) Color(0xFF4ADE80) else NothingColors.Red,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
