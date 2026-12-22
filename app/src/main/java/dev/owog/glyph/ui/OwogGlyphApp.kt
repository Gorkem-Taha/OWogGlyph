package dev.owog.glyph.ui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.owog.glyph.R
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.data.GlyphRepository
import dev.owog.glyph.data.GlyphStoreData
import dev.owog.glyph.service.GlyphRuntimeCoordinator

private enum class MainTab(@StringRes val labelRes: Int) {
    STATES(R.string.tab_states),
    APPS(R.string.tab_apps),
    EDITOR(R.string.tab_editor),
    GALLERY(R.string.tab_gallery),
}

@Composable
fun OwogGlyphApp(
    editorViewModel: EditorViewModel = viewModel(),
) {
    val context = LocalContext.current
    val appState by GlyphRepository.state.collectAsState()
    var activeTab by rememberSaveable { mutableStateOf(MainTab.STATES) }
    val defaultEditorName = stringResource(R.string.editor_default_name)
    var forceShowOnboarding by rememberSaveable { mutableStateOf(false) }
    var pendingEditAnimation by remember { mutableStateOf<GlyphAnimation?>(null) }
    val pendingExternalBackup by GlyphRuntimeCoordinator.pendingExternalBackupJson.collectAsState()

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
                    viewModel = editorViewModel,
                    masterBrightness = appState.data.masterBrightnessPercent,
                    onSaved = {
                        editorViewModel.resetBlank(defaultEditorName)
                        activeTab = MainTab.GALLERY
                    },
                )
                MainTab.GALLERY -> GalleryScreen(
                    appState = appState,
                    onEditAnimation = { anim ->
                        if (editorViewModel.hasUnsavedChanges) {
                            pendingEditAnimation = anim
                        } else {
                            editorViewModel.loadAnimation(context, anim)
                            activeTab = MainTab.EDITOR
                        }
                    },
                )
            }
        }
    }

    if (appState.data.legalAcceptedVersion < GlyphStoreData.CURRENT_LEGAL_VERSION) {
        LegalConsentGateDialog(
            onAccepted = { GlyphRepository.acceptLegalTerms() },
        )
    }

    pendingExternalBackup?.let { rawBackup ->
        AlertDialog(
            onDismissRequest = { GlyphRuntimeCoordinator.clearPendingExternalBackup() },
            containerColor = NothingColors.Surface,
            title = { Text(stringResource(R.string.external_backup_confirm_title), color = NothingColors.TextPrimary) },
            text = { Text(stringResource(R.string.external_backup_confirm_body), color = NothingColors.TextMuted, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        GlyphRuntimeCoordinator.clearPendingExternalBackup()
                        GlyphRepository.importFullBackupJson(rawBackup).onSuccess { (anims, rules) ->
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
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
                ) { Text(stringResource(R.string.external_backup_confirm_btn), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { GlyphRuntimeCoordinator.clearPendingExternalBackup() }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingEditAnimation?.let { anim ->
        AlertDialog(
            onDismissRequest = { pendingEditAnimation = null },
            containerColor = NothingColors.Surface,
            title = { Text(stringResource(R.string.editor_discard_title), color = NothingColors.TextPrimary) },
            text = { Text(stringResource(R.string.editor_discard_body), color = NothingColors.TextMuted, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        editorViewModel.loadAnimation(context, anim)
                        pendingEditAnimation = null
                        activeTab = MainTab.EDITOR
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
                ) { Text(stringResource(R.string.editor_discard_confirm), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { pendingEditAnimation = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
