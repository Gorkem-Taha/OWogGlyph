package dev.owog.glyph

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.lifecycle.lifecycleScope
import dev.owog.glyph.core.GlyphCodec
import dev.owog.glyph.data.GlyphRepository
import dev.owog.glyph.service.GlyphHardwareBridge
import dev.owog.glyph.ui.NothingColors
import dev.owog.glyph.ui.OwogGlyphApp
import dev.owog.glyph.ui.readBoundedUtf8Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        GlyphRepository.init(this)
        GlyphHardwareBridge.isHardwareSupported(this)
        if (savedInstanceState == null) {
            handleIncomingImport(intent)
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = NothingColors.Red,
                    background = NothingColors.Bg,
                    surface = NothingColors.Surface,
                    onBackground = NothingColors.TextPrimary,
                    onSurface = NothingColors.TextPrimary,
                ),
            ) {
                OwogGlyphApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingImport(intent)
    }

    private fun handleIncomingImport(intent: Intent?) {
        val uri = intent?.data ?: return
        // Prevent re-importing the same URI across configuration changes
        intent.data = null
        lifecycleScope.launch {
            val rawResult = withContext(Dispatchers.IO) {
                runCatching {
                    readBoundedUtf8Text(this@MainActivity, uri, GlyphCodec.MAX_IMPORT_CHARS)
                }
            }
            rawResult.onSuccess { raw ->
                val animImport = GlyphRepository.importAnimations(raw)
                if (animImport.isSuccess) {
                    val count = animImport.getOrDefault(0)
                    Toast.makeText(
                        this@MainActivity,
                        resources.getQuantityString(R.plurals.gallery_import_success_toast, count, count),
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    val backupImport = GlyphRepository.importFullBackupJson(raw)
                    backupImport.onSuccess { (anims, rules) ->
                        Toast.makeText(
                            this@MainActivity,
                            getString(R.string.backup_restored_toast, anims, rules),
                            Toast.LENGTH_LONG,
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            this@MainActivity,
                            getString(R.string.gallery_import_invalid_toast, err.message.orEmpty()),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }.onFailure { err ->
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.gallery_import_invalid_toast, err.message.orEmpty()),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
}
