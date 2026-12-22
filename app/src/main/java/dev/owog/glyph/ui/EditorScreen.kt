package dev.owog.glyph.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.owog.glyph.R
import dev.owog.glyph.core.EditorTool
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphFrame
import dev.owog.glyph.core.MatrixGeometry
import dev.owog.glyph.core.PixelEditorOps
import dev.owog.glyph.core.PixelFont
import dev.owog.glyph.core.PixelFontSize
import dev.owog.glyph.data.AnimatedMediaImporter
import dev.owog.glyph.data.DecodedMediaImport
import dev.owog.glyph.data.GlyphRepository
import dev.owog.glyph.service.GlyphHardwareBridge
import dev.owog.glyph.service.GlyphRuntimeCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
internal fun EditorScreen(
    viewModel: EditorViewModel,
    masterBrightness: Int,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val defaultName = stringResource(R.string.editor_default_name)

    LaunchedEffect(defaultName) {
        viewModel.ensureDefaultName(defaultName)
    }

    val animId = viewModel.animId
    val name = viewModel.name
    val frames = viewModel.frames
    val historyVersion = viewModel.historyVersion
    val selectedFrameIdx = viewModel.selectedFrameIdx

    var brushBrightness by remember { mutableIntStateOf(255) }
    var activeTool by remember { mutableStateOf(EditorTool.BRUSH) }
    var onionSkinEnabled by remember { mutableStateOf(false) }
    var mirrorDrawEnabled by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var liveOnHardware by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var confirmResetBlank by remember { mutableStateOf(false) }
    var pendingMediaImport by remember { mutableStateOf<DecodedMediaImport?>(null) }

    var strokeOrigin by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var strokeBaseFrame by remember { mutableStateOf<GlyphFrame?>(null) }
    var strokePreviewFrame by remember { mutableStateOf<GlyphFrame?>(null) }

    val safeIdx = selectedFrameIdx.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
    val currentFrame = frames[safeIdx]
    val displayedFrame = strokePreviewFrame ?: currentFrame
    val onionFrame = if (onionSkinEnabled && safeIdx > 0) frames[safeIdx - 1] else null

    val previewBridge = remember { GlyphHardwareBridge(context, GlyphHardwareBridge.Mode.APP_LIVE) }

    fun pushToHardware(frame: GlyphFrame) {
        if (liveOnHardware) previewBridge.renderFrame(frame, masterBrightness)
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.editor_title),
                    color = NothingColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
                if (viewModel.hasUnsavedChanges) {
                    Text(
                        text = "• ${stringResource(R.string.editor_unsaved_badge)}",
                        color = NothingColors.Red,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                val canUndo = remember(historyVersion) { viewModel.history.canUndo }
                val canRedo = remember(historyVersion) { viewModel.history.canRedo }
                IconButton(
                    onClick = { viewModel.undo()?.let(::pushToHardware) },
                    enabled = canUndo,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.cd_undo),
                        tint = if (canUndo) NothingColors.TextPrimary else NothingColors.Border,
                    )
                }
                IconButton(
                    onClick = { viewModel.redo()?.let(::pushToHardware) },
                    enabled = canRedo,
                    modifier = Modifier.size(34.dp),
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
                        val saved = viewModel.buildAnimationToSave(context, defaultName)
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
                onValueChange = { viewModel.updateName(it) },
                label = { Text(stringResource(R.string.editor_anim_name)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = {
                    if (viewModel.hasUnsavedChanges) {
                        confirmResetBlank = true
                    } else {
                        isPlaying = false
                        viewModel.resetBlank(defaultName)
                        pushToHardware(viewModel.frames.first())
                    }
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
            val canvasMod = Modifier
                .fillMaxWidth(0.84f)
                .widthIn(max = 300.dp)
            if (isPlaying) {
                AnimatedGlyphPreview(
                    animation = GlyphAnimation(id = animId, name = name, frames = frames, loop = viewModel.loop),
                    modifier = canvasMod,
                    playing = true,
                    onFrameChanged = { f -> pushToHardware(f) },
                )
            } else {
                GlyphMatrixCanvas(
                    frame = displayedFrame,
                    modifier = canvasMod,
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
                                pushToHardware(next)
                            }
                            EditorTool.FILL -> {
                                val filled = PixelEditorOps.floodFill(currentFrame, x, y, brushBrightness)
                                strokePreviewFrame = filled
                                pushToHardware(filled)
                            }
                            EditorTool.LINE -> {
                                strokePreviewFrame = PixelEditorOps.drawLine(
                                    currentFrame,
                                    x,
                                    y,
                                    x,
                                    y,
                                    brushBrightness,
                                    mirrorDrawEnabled,
                                )
                            }
                            EditorTool.CIRCLE -> {
                                strokePreviewFrame = PixelEditorOps.drawCircleOutline(
                                    currentFrame,
                                    x,
                                    y,
                                    x,
                                    y,
                                    brushBrightness,
                                )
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
                                pushToHardware(next)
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
                                pushToHardware(preview)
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
                                pushToHardware(preview)
                            }
                        }
                    },
                    onStrokeEnd = {
                        val finished = strokePreviewFrame
                        strokeOrigin = null
                        strokeBaseFrame = null
                        strokePreviewFrame = null
                        if (finished != null && finished != currentFrame) {
                            viewModel.commitSingleFrame(finished)
                            pushToHardware(finished)
                        }
                    },
                )
            }
        }

        // Drawing mode selector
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

        // Brightness brush selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                0 to stringResource(R.string.brush_erase),
                75 to stringResource(R.string.brush_low),
                160 to stringResource(R.string.brush_mid),
                255 to stringResource(R.string.brush_full),
            ).forEach { (level, label) ->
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

        // Assist toggles + Loop + 4-way Shift bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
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
            FilterChip(
                selected = viewModel.loop,
                onClick = { viewModel.toggleLoop() },
                label = {
                    Text(
                        if (viewModel.loop) stringResource(R.string.editor_loop_on)
                        else stringResource(R.string.editor_loop_once),
                        fontSize = 11.sp,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NothingColors.Red,
                    selectedLabelColor = Color.White,
                ),
            )
            IconButton(
                onClick = {
                    val shifted = PixelEditorOps.shift(currentFrame, -1, 0)
                    viewModel.commitSingleFrame(shifted)
                    pushToHardware(shifted)
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_shift_left), tint = NothingColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = {
                    val shifted = PixelEditorOps.shift(currentFrame, 0, -1)
                    viewModel.commitSingleFrame(shifted)
                    pushToHardware(shifted)
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.cd_shift_up), tint = NothingColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = {
                    val shifted = PixelEditorOps.shift(currentFrame, 0, 1)
                    viewModel.commitSingleFrame(shifted)
                    pushToHardware(shifted)
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.cd_shift_down), tint = NothingColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = {
                    val shifted = PixelEditorOps.shift(currentFrame, 1, 0)
                    viewModel.commitSingleFrame(shifted)
                    pushToHardware(shifted)
                },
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
            OutlinedButton(onClick = {
                val mirrored = currentFrame.mirroredHorizontal()
                viewModel.commitSingleFrame(mirrored)
                pushToHardware(mirrored)
            }) {
                Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.tool_mirror), fontSize = 12.sp)
            }
            OutlinedButton(onClick = {
                val inverted = currentFrame.inverted()
                viewModel.commitSingleFrame(inverted)
                pushToHardware(inverted)
            }) {
                Icon(Icons.Default.InvertColors, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.tool_invert), fontSize = 12.sp)
            }
            OutlinedButton(onClick = {
                val empty = GlyphFrame(MatrixGeometry.emptyPixels(), currentFrame.durationMs)
                viewModel.commitSingleFrame(empty)
                pushToHardware(empty)
            }) {
                Text(stringResource(R.string.tool_clear), fontSize = 12.sp)
            }
        }

        // Frame timeline card
        Card(
            colors = nothingCardColors(),
            border = NothingCardBorder,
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
                            viewModel.commitFrames(updated, safeIdx + 1)
                            pushToHardware(updated[safeIdx + 1])
                        }) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.cd_duplicate_frame),
                                tint = NothingColors.TextPrimary,
                            )
                        }
                        IconButton(onClick = {
                            val updated = frames.toMutableList()
                            val blank = GlyphFrame(MatrixGeometry.emptyPixels(), currentFrame.durationMs)
                            updated.add(safeIdx + 1, blank)
                            viewModel.commitFrames(updated, safeIdx + 1)
                            pushToHardware(blank)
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
                                val nextIdx = (safeIdx - 1).coerceAtLeast(0)
                                viewModel.commitFrames(updated, nextIdx)
                                pushToHardware(updated[nextIdx])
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
                                    viewModel.selectFrame(idx)
                                    pushToHardware(frame)
                                },
                        ) {
                            GlyphMatrixCanvas(frame = frame, modifier = Modifier.fillMaxSize())
                        }
                    }
                }

                Slider(
                    value = currentFrame.durationMs.toFloat(),
                    onValueChange = { ms -> viewModel.previewDuration(ms.toInt()) },
                    onValueChangeFinished = { viewModel.commitDurationSnapshot() },
                    valueRange = 60f..1500f,
                    colors = SliderDefaults.colors(
                        thumbColor = NothingColors.Red,
                        activeTrackColor = NothingColors.Red,
                    ),
                )
            }
        }
    }

    if (confirmResetBlank) {
        AlertDialog(
            onDismissRequest = { confirmResetBlank = false },
            containerColor = NothingColors.Surface,
            title = { Text(stringResource(R.string.editor_discard_title), color = NothingColors.TextPrimary) },
            text = { Text(stringResource(R.string.editor_discard_body), color = NothingColors.TextMuted, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmResetBlank = false
                        isPlaying = false
                        viewModel.resetBlank(defaultName)
                        pushToHardware(viewModel.frames.first())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
                ) { Text(stringResource(R.string.editor_discard_confirm), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetBlank = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (showTextDialog) {
        CompactTextGeneratorDialog(
            onDismiss = { showTextDialog = false },
            onGenerated = { generated ->
                viewModel.updateName(generated.name)
                viewModel.commitFrames(generated.frames, 0)
                pushToHardware(generated.frames.first())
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
                    viewModel.commitFrames(importedFrames, 0)
                    pushToHardware(importedFrames.first())
                } else {
                    val frame = importedFrames.first().copy(durationMs = currentFrame.durationMs)
                    viewModel.commitSingleFrame(frame)
                    pushToHardware(frame)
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
