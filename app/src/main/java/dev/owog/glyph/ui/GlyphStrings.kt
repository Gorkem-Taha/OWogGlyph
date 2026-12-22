package dev.owog.glyph.ui

import android.Manifest
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dev.owog.glyph.BuildConfig
import dev.owog.glyph.R
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphTrigger
import dev.owog.glyph.core.PowerSuppressionReason
import dev.owog.glyph.core.PresetAnimations
import java.io.ByteArrayOutputStream

const val PRIVACY_POLICY_URL = "https://github.com/Gorkem-Taha/OWogGlyph/blob/main/PRIVACY.md"
const val TERMS_OF_USE_URL = "https://github.com/Gorkem-Taha/OWogGlyph/blob/main/TERMS.md"
const val GITHUB_REPO_URL = "https://github.com/Gorkem-Taha/OWogGlyph"
const val GITHUB_RELEASES_URL = "https://github.com/Gorkem-Taha/OWogGlyph/releases/latest"

fun isPlayStoreDistribution(): Boolean = BuildConfig.DISTRIBUTION_CHANNEL == "play"

fun openUpdateChannelPage(context: Context) {
    if (isPlayStoreDistribution()) {
        val marketIntent = Intent(Intent.ACTION_VIEW, "market://details?id=${context.packageName}".toUri())
        val openedMarket = runCatching { context.startActivity(marketIntent); true }.getOrDefault(false)
        if (!openedMarket) {
            openExternalUrl(context, "https://play.google.com/store/apps/details?id=${context.packageName}")
        }
    } else {
        openExternalUrl(context, GITHUB_RELEASES_URL)
    }
}

enum class PermissionDisclosureType(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
) {
    USAGE_ACCESS(R.string.disclosure_usage_title, R.string.disclosure_usage_body),
    NOTIFICATION_LISTENER(R.string.disclosure_notif_title, R.string.disclosure_notif_body),
    RECORD_AUDIO(R.string.disclosure_audio_title, R.string.disclosure_audio_body),
}

@StringRes
fun GlyphTrigger.titleRes(): Int = when (this) {
    GlyphTrigger.IN_CALL -> R.string.trigger_in_call_title
    GlyphTrigger.APP_NOTIFICATION -> R.string.trigger_app_notif_title
    GlyphTrigger.TIMER_ACTIVE -> R.string.trigger_timer_title
    GlyphTrigger.ANY_NOTIFICATION -> R.string.trigger_any_notif_title
    GlyphTrigger.NAVIGATION -> R.string.trigger_nav_title
    GlyphTrigger.DOWNLOADING -> R.string.trigger_downloading_title
    GlyphTrigger.TYPING -> R.string.trigger_typing_title
    GlyphTrigger.MUSIC_PLAYING -> R.string.trigger_music_title
    GlyphTrigger.APP_FOREGROUND -> R.string.trigger_app_fg_title
    GlyphTrigger.CHARGING -> R.string.trigger_charging_title
    GlyphTrigger.DND_NIGHT -> R.string.trigger_dnd_title
    GlyphTrigger.SCREEN_OFF_AOD -> R.string.trigger_screen_off_title
    GlyphTrigger.SCREEN_ON -> R.string.trigger_screen_on_title
}

@StringRes
fun GlyphTrigger.subtitleRes(): Int = when (this) {
    GlyphTrigger.IN_CALL -> R.string.trigger_in_call_sub
    GlyphTrigger.APP_NOTIFICATION -> R.string.trigger_app_notif_sub
    GlyphTrigger.TIMER_ACTIVE -> R.string.trigger_timer_sub
    GlyphTrigger.ANY_NOTIFICATION -> R.string.trigger_any_notif_sub
    GlyphTrigger.NAVIGATION -> R.string.trigger_nav_sub
    GlyphTrigger.DOWNLOADING -> R.string.trigger_downloading_sub
    GlyphTrigger.TYPING -> R.string.trigger_typing_sub
    GlyphTrigger.MUSIC_PLAYING -> R.string.trigger_music_sub
    GlyphTrigger.APP_FOREGROUND -> R.string.trigger_app_fg_sub
    GlyphTrigger.CHARGING -> R.string.trigger_charging_sub
    GlyphTrigger.DND_NIGHT -> R.string.trigger_dnd_sub
    GlyphTrigger.SCREEN_OFF_AOD -> R.string.trigger_screen_off_sub
    GlyphTrigger.SCREEN_ON -> R.string.trigger_screen_on_sub
}

@Composable
fun PowerSuppressionReason.localizedLabel(): String = when (this) {
    PowerSuppressionReason.USER_PAUSED -> stringResource(R.string.suppress_user_paused)
    PowerSuppressionReason.POCKET_COVERED -> stringResource(R.string.suppress_pocket)
    PowerSuppressionReason.NOT_FACE_DOWN -> stringResource(R.string.suppress_not_face_down)
    PowerSuppressionReason.NIGHT_OFF -> stringResource(R.string.suppress_night_off)
}

@Composable
fun GlyphTrigger.localizedTitle(): String = stringResource(titleRes())

@Composable
fun GlyphTrigger.localizedSubtitle(): String = stringResource(subtitleRes())

@StringRes
fun GlyphAnimation.localizedNameResOrNull(): Int? {
    if (!builtIn) return null
    return when (id) {
        PresetAnimations.ID_AWAKE_EYES -> R.string.preset_awake_eyes_name
        PresetAnimations.ID_SLEEPING_EYES -> R.string.preset_sleeping_eyes_name
        PresetAnimations.ID_PHONE_CALL -> R.string.preset_phone_call_name
        PresetAnimations.ID_TYPING -> R.string.preset_typing_name
        PresetAnimations.ID_DOWNLOADING -> R.string.preset_downloading_name
        PresetAnimations.ID_INSTAGRAM -> R.string.preset_instagram_name
        PresetAnimations.ID_WHATSAPP -> R.string.preset_whatsapp_name
        PresetAnimations.ID_TELEGRAM -> R.string.preset_telegram_name
        PresetAnimations.ID_MONEY -> R.string.preset_money_name
        PresetAnimations.ID_YOUTUBE -> R.string.preset_youtube_name
        PresetAnimations.ID_SPOTIFY -> R.string.preset_spotify_name
        PresetAnimations.ID_MAIL -> R.string.preset_mail_name
        PresetAnimations.ID_PLASMA_BATTERY -> R.string.preset_plasma_battery_name
        PresetAnimations.ID_EQUALIZER -> R.string.preset_equalizer_name
        PresetAnimations.ID_LIVE_CLOCK -> R.string.preset_live_clock_name
        PresetAnimations.ID_POMODORO -> R.string.preset_pomodoro_name
        PresetAnimations.ID_NAVIGATION -> R.string.preset_navigation_name
        PresetAnimations.ID_STARFIELD -> R.string.preset_starfield_name
        PresetAnimations.ID_OWOG_PULSE -> R.string.preset_owog_pulse_name
        PresetAnimations.ID_HEARTBEAT -> R.string.preset_heartbeat_name
        PresetAnimations.ID_RADAR -> R.string.preset_radar_name
        PresetAnimations.ID_MATRIX_RAIN -> R.string.preset_matrix_rain_name
        PresetAnimations.ID_CYBER_CAT -> R.string.preset_cyber_cat_name
        PresetAnimations.ID_GAME_INVADER -> R.string.preset_game_invader_name
        PresetAnimations.ID_CAMERA_SHUTTER -> R.string.preset_camera_shutter_name
        PresetAnimations.ID_MINI_TEXT -> R.string.preset_mini_text_name
        else -> null
    }
}

fun GlyphAnimation.localizedName(context: Context): String {
    val res = localizedNameResOrNull()
    return if (res != null) context.getString(res) else name
}

@Composable
fun GlyphAnimation.localizedName(): String {
    val res = localizedNameResOrNull()
    return if (res != null) stringResource(res) else name
}

@Composable
fun GlyphAnimation.localizedDescription(): String {
    if (!builtIn) return description
    val res = when (id) {
        PresetAnimations.ID_AWAKE_EYES -> R.string.preset_awake_eyes_desc
        PresetAnimations.ID_SLEEPING_EYES -> R.string.preset_sleeping_eyes_desc
        PresetAnimations.ID_PHONE_CALL -> R.string.preset_phone_call_desc
        PresetAnimations.ID_TYPING -> R.string.preset_typing_desc
        PresetAnimations.ID_DOWNLOADING -> R.string.preset_downloading_desc
        PresetAnimations.ID_INSTAGRAM -> R.string.preset_instagram_desc
        PresetAnimations.ID_WHATSAPP -> R.string.preset_whatsapp_desc
        PresetAnimations.ID_TELEGRAM -> R.string.preset_telegram_desc
        PresetAnimations.ID_MONEY -> R.string.preset_money_desc
        PresetAnimations.ID_YOUTUBE -> R.string.preset_youtube_desc
        PresetAnimations.ID_SPOTIFY -> R.string.preset_spotify_desc
        PresetAnimations.ID_MAIL -> R.string.preset_mail_desc
        PresetAnimations.ID_PLASMA_BATTERY -> R.string.preset_plasma_battery_desc
        PresetAnimations.ID_EQUALIZER -> R.string.preset_equalizer_desc
        PresetAnimations.ID_LIVE_CLOCK -> R.string.preset_live_clock_desc
        PresetAnimations.ID_POMODORO -> R.string.preset_pomodoro_desc
        PresetAnimations.ID_NAVIGATION -> R.string.preset_navigation_desc
        PresetAnimations.ID_STARFIELD -> R.string.preset_starfield_desc
        PresetAnimations.ID_OWOG_PULSE -> R.string.preset_owog_pulse_desc
        PresetAnimations.ID_HEARTBEAT -> R.string.preset_heartbeat_desc
        PresetAnimations.ID_RADAR -> R.string.preset_radar_desc
        PresetAnimations.ID_MATRIX_RAIN -> R.string.preset_matrix_rain_desc
        PresetAnimations.ID_CYBER_CAT -> R.string.preset_cyber_cat_desc
        PresetAnimations.ID_GAME_INVADER -> R.string.preset_game_invader_desc
        PresetAnimations.ID_CAMERA_SHUTTER -> R.string.preset_camera_shutter_desc
        PresetAnimations.ID_MINI_TEXT -> R.string.preset_mini_text_desc
        else -> null
    }
    return if (res != null) stringResource(res) else description
}

@Composable
fun GlyphAnimation.localizedCategory(): String {
    if (!builtIn) return stringResource(R.string.cat_custom)
    val res = when (id) {
        PresetAnimations.ID_AWAKE_EYES, PresetAnimations.ID_OWOG_PULSE, PresetAnimations.ID_LIVE_CLOCK -> R.string.cat_screen_on
        PresetAnimations.ID_SLEEPING_EYES -> R.string.cat_screen_off
        PresetAnimations.ID_POMODORO -> R.string.cat_timer
        PresetAnimations.ID_NAVIGATION -> R.string.cat_nav
        PresetAnimations.ID_PHONE_CALL -> R.string.cat_call
        PresetAnimations.ID_TYPING -> R.string.cat_typing
        PresetAnimations.ID_DOWNLOADING -> R.string.cat_download
        PresetAnimations.ID_INSTAGRAM,
        PresetAnimations.ID_WHATSAPP,
        PresetAnimations.ID_TELEGRAM,
        PresetAnimations.ID_YOUTUBE,
        -> R.string.cat_app
        PresetAnimations.ID_MONEY -> R.string.cat_bank
        PresetAnimations.ID_SPOTIFY, PresetAnimations.ID_EQUALIZER -> R.string.cat_music
        PresetAnimations.ID_MAIL, PresetAnimations.ID_HEARTBEAT, PresetAnimations.ID_RADAR -> R.string.cat_notif
        PresetAnimations.ID_PLASMA_BATTERY -> R.string.cat_charging
        PresetAnimations.ID_STARFIELD -> R.string.cat_night
        PresetAnimations.ID_MATRIX_RAIN, PresetAnimations.ID_CYBER_CAT -> R.string.cat_fun
        PresetAnimations.ID_GAME_INVADER -> R.string.cat_game
        PresetAnimations.ID_CAMERA_SHUTTER -> R.string.cat_camera
        PresetAnimations.ID_MINI_TEXT -> R.string.cat_text
        else -> R.string.cat_custom
    }
    return stringResource(res)
}

fun hasUsageStatsPermission(context: Context): Boolean {
    return runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 36) {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
                null,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
}

fun isBatteryOptimizationIgnored(context: Context): Boolean {
    return runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)
}

fun hasNotificationListenerPermission(context: Context): Boolean {
    return runCatching {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            ?: return false
        enabled.split(':').any { entry ->
            ComponentName.unflattenFromString(entry)?.packageName == context.packageName
        }
    }.getOrDefault(false)
}

fun hasRecordAudioPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
}

fun readBoundedUtf8Text(context: Context, uri: Uri, maxBytes: Int): String {
    val stream = context.contentResolver.openInputStream(uri)
        ?: error(context.getString(R.string.gallery_file_read_error))
    stream.use { input ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            require(total <= maxBytes) { "File exceeds ${maxBytes / (1024 * 1024)} MB limit" }
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }
}

fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }
}

fun openNothingToysManager(context: Context) {
    runCatching {
        val intent = Intent().apply {
            component = ComponentName(
                "com.nothing.thirdparty",
                "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity",
            )
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(
            context,
            context.getString(R.string.open_toys_fallback_toast),
            Toast.LENGTH_LONG,
        ).show()
    }
}

fun openBatteryOptimizationSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }.onFailure {
        runCatching {
            val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
            context.startActivity(appInfo)
        }
    }
}
