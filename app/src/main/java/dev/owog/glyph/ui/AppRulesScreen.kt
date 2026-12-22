package dev.owog.glyph.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import dev.owog.glyph.R
import dev.owog.glyph.core.GlyphTrigger
import dev.owog.glyph.data.GlyphAppState
import dev.owog.glyph.data.GlyphRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private object AppIconBitmapCache {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    suspend fun load(context: Context, packageName: String): ImageBitmap? {
        cache[packageName]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val bmp = drawable.toBitmap(width = 72, height = 72).asImageBitmap()
                cache[packageName] = bmp
                bmp
            }.getOrNull()
        }
    }
}

@Composable
private fun AppIconThumb(packageName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = packageName) {
        value = AppIconBitmapCache.load(context, packageName)
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = null,
            modifier = modifier.clip(RoundedCornerShape(8.dp)),
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .background(NothingColors.SurfaceAlt),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Apps,
                contentDescription = null,
                tint = NothingColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun AppRulesScreen(appState: GlyphAppState) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var selectedTrigger by remember { mutableStateOf(GlyphTrigger.APP_FOREGROUND) }
    var pickingTarget by remember { mutableStateOf<Triple<GlyphTrigger, String, String>?>(null) }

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
                    val pkg = rule.targetPackage.orEmpty()
                    val label = rule.targetAppLabel ?: pkg
                    Card(
                        colors = nothingCardColors(elevated = true),
                        border = NothingCardBorder,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.clickable {
                            pickingTarget = Triple(rule.trigger, pkg, label)
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (anim != null) {
                                AnimatedGlyphPreview(animation = anim, modifier = Modifier.size(38.dp))
                            } else {
                                AppIconThumb(packageName = pkg, modifier = Modifier.size(34.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    label,
                                    color = NothingColors.TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${rule.trigger.localizedTitle()} → ${anim?.localizedName() ?: "?"}",
                                    color = if (rule.enabled) NothingColors.TextMuted else NothingColors.Border,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { GlyphRepository.toggleRule(rule.id, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = NothingColors.Red),
                            )
                            IconButton(
                                onClick = { GlyphRepository.removeRule(rule.id) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = NothingColors.TextMuted,
                                    modifier = Modifier.size(18.dp),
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
                    colors = nothingCardColors(),
                    border = NothingCardBorder,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.clickable { pickingTarget = Triple(selectedTrigger, pkg, label) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIconThumb(packageName = pkg, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                label,
                                color = NothingColors.TextPrimary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                pkg,
                                color = NothingColors.TextMuted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = anim?.localizedName() ?: stringResource(R.string.assign_animation_cta),
                            color = if (anim != null) NothingColors.Red else NothingColors.TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    pickingTarget?.let { (trig, pkg, label) ->
        AnimationPickerDialog(
            title = "$label (${trig.localizedTitle()})",
            animations = appState.allAnimations,
            onDismiss = { pickingTarget = null },
            onSelected = { anim ->
                GlyphRepository.upsertAppRule(trig, pkg, label, anim.id, enabled = true)
                pickingTarget = null
                Toast.makeText(context, "$label → ${anim.localizedName(context)}", Toast.LENGTH_SHORT).show()
            },
        )
    }
}
