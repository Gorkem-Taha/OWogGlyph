package dev.owog.glyph

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import dev.owog.glyph.data.GlyphRepository
import dev.owog.glyph.ui.NothingColors
import dev.owog.glyph.ui.OwogGlyphApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        GlyphRepository.init(this)
        handleIncomingImport(intent)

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
        handleIncomingImport(intent)
    }

    private fun handleIncomingImport(intent: Intent?) {
        val uri = intent?.data ?: return
        runCatching {
            val raw = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: return
            GlyphRepository.importAnimations(raw).onSuccess { count ->
                Toast.makeText(
                    this,
                    getString(R.string.gallery_import_success_toast, count),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
}
