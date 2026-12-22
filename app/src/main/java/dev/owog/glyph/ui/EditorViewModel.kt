package dev.owog.glyph.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import dev.owog.glyph.R
import dev.owog.glyph.core.EditorHistory
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphFrame
import dev.owog.glyph.core.MatrixGeometry
import java.util.UUID

/**
 * Lifecycle-aware editor state surviving both tab switches and configuration changes
 * (screen rotation), tracking unsaved modifications and undo/redo history cleanly.
 */
class EditorViewModel : ViewModel() {
    var animId by mutableStateOf("custom_${UUID.randomUUID().toString().take(8)}")
        private set
    var name by mutableStateOf("")
        private set
    var frames by mutableStateOf(listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 200)))
        private set
    var loop by mutableStateOf(true)
        private set
    var selectedFrameIdx by mutableIntStateOf(0)
        private set
    val history = EditorHistory(listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 200)))
    var historyVersion by mutableIntStateOf(0)
        private set
    var hasUnsavedChanges by mutableStateOf(false)
        private set

    private var nameInitialized = false

    fun ensureDefaultName(defaultName: String) {
        if (!nameInitialized && name.isBlank()) {
            name = defaultName
            nameInitialized = true
        }
    }

    fun updateName(next: String) {
        if (next != name) {
            name = next
            nameInitialized = true
            hasUnsavedChanges = true
        }
    }

    fun toggleLoop() {
        loop = !loop
        hasUnsavedChanges = true
    }

    fun selectFrame(index: Int) {
        selectedFrameIdx = index.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
    }

    fun commitFrames(nextFrames: List<GlyphFrame>, nextIdx: Int = selectedFrameIdx) {
        val safe = nextFrames.ifEmpty { listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 200)) }
        history.push(safe)
        frames = safe
        selectedFrameIdx = nextIdx.coerceIn(0, safe.lastIndex)
        historyVersion++
        hasUnsavedChanges = true
    }

    fun commitSingleFrame(nextFrame: GlyphFrame) {
        val updated = frames.toMutableList()
        val idx = selectedFrameIdx.coerceIn(0, updated.lastIndex)
        updated[idx] = nextFrame
        commitFrames(updated, idx)
    }

    fun previewDuration(ms: Int) {
        val updated = frames.toMutableList()
        val idx = selectedFrameIdx.coerceIn(0, updated.lastIndex)
        updated[idx] = updated[idx].copy(durationMs = ms)
        frames = updated
        hasUnsavedChanges = true
    }

    fun commitDurationSnapshot() {
        history.push(frames)
        historyVersion++
    }

    fun undo(): GlyphFrame? {
        val restored = history.undo() ?: return null
        frames = restored
        selectedFrameIdx = selectedFrameIdx.coerceIn(0, (restored.size - 1).coerceAtLeast(0))
        historyVersion++
        hasUnsavedChanges = true
        return restored[selectedFrameIdx]
    }

    fun redo(): GlyphFrame? {
        val restored = history.redo() ?: return null
        frames = restored
        selectedFrameIdx = selectedFrameIdx.coerceIn(0, (restored.size - 1).coerceAtLeast(0))
        historyVersion++
        hasUnsavedChanges = true
        return restored[selectedFrameIdx]
    }

    fun loadAnimation(context: Context, anim: GlyphAnimation) {
        val loadedFrames = anim.frames.ifEmpty { listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 200)) }
        animId = if (!anim.builtIn) anim.id else "custom_${UUID.randomUUID().toString().take(8)}"
        name = if (anim.builtIn) {
            context.getString(R.string.editor_copy_suffix, anim.localizedName(context))
        } else {
            anim.name
        }
        nameInitialized = true
        loop = anim.loop
        frames = loadedFrames
        selectedFrameIdx = 0
        history.reset(loadedFrames)
        historyVersion++
        hasUnsavedChanges = false
    }

    fun resetBlank(defaultName: String) {
        val blank = listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 200))
        animId = "custom_${UUID.randomUUID().toString().take(8)}"
        name = defaultName
        nameInitialized = true
        loop = true
        frames = blank
        selectedFrameIdx = 0
        history.reset(blank)
        historyVersion++
        hasUnsavedChanges = false
    }

    fun buildAnimationToSave(context: Context, defaultName: String): GlyphAnimation {
        return GlyphAnimation(
            id = animId,
            name = name.ifBlank { defaultName },
            description = context.resources.getQuantityString(R.plurals.editor_saved_desc, frames.size, frames.size),
            frames = frames,
            loop = loop,
            builtIn = false,
        )
    }
}
