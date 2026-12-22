package dev.owog.glyph.ui

import android.content.ClipData
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.owog.glyph.R
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphCodec
import dev.owog.glyph.data.GlyphAppState
import dev.owog.glyph.data.GlyphRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class GalleryFilter {
    ALL,
    CUSTOM,
    BUILTIN,
}

@Composable
internal fun GalleryScreen(
    appState: GlyphAppState,
    onEditAnimation: (GlyphAnimation) -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    var showPasteImport by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(GalleryFilter.ALL) }
    var deletingAnim by remember { mutableStateOf<GlyphAnimation?>(null) }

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

    val filteredAnimations = remember(appState.allAnimations, search, filter) {
        val q = search.trim()
        appState.allAnimations.filter { anim ->
            val matchesFilter = when (filter) {
                GalleryFilter.ALL -> true
                GalleryFilter.CUSTOM -> !anim.builtIn
                GalleryFilter.BUILTIN -> anim.builtIn
            }
            val matchesQuery = q.isEmpty() ||
                anim.localizedName(context).contains(q, ignoreCase = true) ||
                anim.name.contains(q, ignoreCase = true) ||
                anim.description.contains(q, ignoreCase = true) ||
                anim.category.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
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

        // Search + filter chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(stringResource(R.string.gallery_search_placeholder), fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val customCount = appState.data.customAnimations.size
                    val builtInCount = appState.allAnimations.size - customCount
                    listOf(
                        GalleryFilter.ALL to "${stringResource(R.string.gallery_filter_all)} (${appState.allAnimations.size})",
                        GalleryFilter.CUSTOM to "${stringResource(R.string.cat_custom)} ($customCount)",
                        GalleryFilter.BUILTIN to "${stringResource(R.string.app_name)} ($builtInCount)",
                    ).forEach { (itemFilter, label) ->
                        FilterChip(
                            selected = filter == itemFilter,
                            onClick = { filter = itemFilter },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NothingColors.Red,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }
        }

        if (filteredAnimations.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.gallery_empty_search),
                    color = NothingColors.TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }

        items(filteredAnimations, key = { it.id }) { anim ->
            val displayName = anim.localizedName()
            val displayDesc = anim.localizedDescription()
            val displayCat = anim.localizedCategory()
            Card(
                colors = nothingCardColors(),
                border = NothingCardBorder,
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
                                IconButton(onClick = { deletingAnim = anim }) {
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
                                coroutineScope.launch {
                                    val encoded = withContext(Dispatchers.Default) {
                                        GlyphCodec.encodeAnimation(anim)
                                    }
                                    clipboard.setClipEntry(
                                        ClipEntry(ClipData.newPlainText("OWogGlyph", encoded)),
                                    )
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.gallery_json_copied_toast),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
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

    deletingAnim?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingAnim = null },
            containerColor = NothingColors.Surface,
            title = { Text(stringResource(R.string.gallery_delete_title), color = NothingColors.TextPrimary) },
            text = {
                Text(
                    stringResource(R.string.gallery_delete_body, target.localizedName()),
                    color = NothingColors.TextMuted,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        GlyphRepository.deleteCustomAnimation(target.id)
                        deletingAnim = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
                ) { Text(stringResource(R.string.action_delete), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { deletingAnim = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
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
