package dev.owog.glyph.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import dev.owog.glyph.R
import dev.owog.glyph.core.GlyphAnimation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal val NothingCardBorder = BorderStroke(1.dp, NothingColors.Border)

@Composable
internal fun nothingCardColors(elevated: Boolean = false) = CardDefaults.cardColors(
    containerColor = if (elevated) NothingColors.SurfaceAlt else NothingColors.Surface,
)

@Composable
fun PermissionDisclosureDialog(
    type: PermissionDisclosureType,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NothingColors.Surface,
        title = {
            Text(
                text = stringResource(type.titleRes),
                color = NothingColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(
                text = stringResource(type.bodyRes),
                color = NothingColors.TextMuted,
                fontSize = 13.sp,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
            ) {
                Text(stringResource(R.string.disclosure_continue), color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = NothingColors.TextMuted)
            }
        },
    )
}

@Composable
fun PrivacyPolicyDialog(
    onDismiss: () -> Unit,
    onOpenWeb: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NothingColors.Surface,
        title = {
            Text(
                text = stringResource(R.string.privacy_dialog_title),
                color = NothingColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.privacy_dialog_body),
                    color = NothingColors.TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
            ) {
                Text(stringResource(R.string.action_close), color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenWeb) {
                Text(stringResource(R.string.privacy_open_web), color = NothingColors.TextPrimary)
            }
        },
    )
}

@Composable
fun TermsOfUseDialog(
    onDismiss: () -> Unit,
    onOpenWeb: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NothingColors.Surface,
        title = {
            Text(
                text = stringResource(R.string.terms_dialog_title),
                color = NothingColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.terms_dialog_body),
                    color = NothingColors.TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
            ) {
                Text(stringResource(R.string.action_close), color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenWeb) {
                Text(stringResource(R.string.terms_open_web), color = NothingColors.TextPrimary)
            }
        },
    )
}

@Composable
fun OpenSourceLicensesDialog(
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NothingColors.Surface,
        title = {
            Text(
                text = stringResource(R.string.licenses_dialog_title),
                color = NothingColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.licenses_dialog_body),
                    color = NothingColors.TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
            ) {
                Text(stringResource(R.string.action_close), color = Color.White)
            }
        },
    )
}

@Composable
fun LegalConsentCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = nothingCardColors(elevated = true),
        border = NothingCardBorder,
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCheckedChange(!checked) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    colors = CheckboxDefaults.colors(
                        checkedColor = NothingColors.Red,
                        checkmarkColor = Color.White,
                        uncheckedColor = NothingColors.TextMuted,
                    ),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.legal_consent_checkbox),
                    color = NothingColors.TextPrimary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenPrivacy,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(R.string.about_privacy_btn), fontSize = 10.sp, color = NothingColors.TextPrimary)
                }
                OutlinedButton(
                    onClick = onOpenTerms,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(R.string.about_terms_btn), fontSize = 10.sp, color = NothingColors.TextPrimary)
                }
                OutlinedButton(
                    onClick = onOpenLicenses,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(R.string.about_licenses_btn), fontSize = 10.sp, color = NothingColors.TextPrimary)
                }
            }
        }
    }
}

@Composable
fun LegalConsentGateDialog(
    onAccepted: () -> Unit,
) {
    val context = LocalContext.current
    var checked by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showTerms by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {},
        containerColor = NothingColors.Surface,
        title = {
            Text(
                text = stringResource(R.string.legal_gate_title),
                color = NothingColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.legal_gate_body),
                    color = NothingColors.TextMuted,
                    fontSize = 12.sp,
                )
                LegalConsentCard(
                    checked = checked,
                    onCheckedChange = { checked = it },
                    onOpenPrivacy = { showPrivacy = true },
                    onOpenTerms = { showTerms = true },
                    onOpenLicenses = { showLicenses = true },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAccepted,
                enabled = checked,
                colors = ButtonDefaults.buttonColors(containerColor = NothingColors.Red),
            ) {
                Text(stringResource(R.string.legal_gate_accept), color = Color.White)
            }
        },
    )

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
fun AnimationPickerDialog(
    title: String,
    animations: List<GlyphAnimation>,
    onDismiss: () -> Unit,
    onSelected: (GlyphAnimation) -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(animations, query) {
        val q = query.trim()
        if (q.isEmpty()) animations
        else animations.filter { anim ->
            anim.localizedName(context).contains(q, ignoreCase = true) ||
                anim.name.contains(q, ignoreCase = true) ||
                anim.category.contains(q, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NothingColors.Surface,
        title = { Text(title, color = NothingColors.TextPrimary, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.picker_search_placeholder), fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    modifier = Modifier.height(310.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered, key = { it.id }) { anim ->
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
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}

suspend fun shareJsonFileAsync(context: Context, fileName: String, content: String) {
    val uriResult = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            // Remove previous temporary export/backup files so stale backups do not accumulate in cache
            dir.listFiles()?.forEach { old -> runCatching { old.delete() } }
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
