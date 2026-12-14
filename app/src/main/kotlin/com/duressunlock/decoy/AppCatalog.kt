package com.duressunlock.decoy

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.graphics.drawable.toBitmap

enum class AppKind { PHONE, MESSAGES, CONTACTS, CAMERA, GALLERY, BROWSER, EMAIL, CALENDAR, CLOCK, CALCULATOR, SETTINGS, NOTES, STUB }

data class DecoyApp(
    val id: String,
    val kind: AppKind,
    val label: String,
    val icon: ImageBitmap?,
    val fallbackColor: Color,
    val glyph: ImageVector,
    /** Package of the real app whose icon we borrowed ("" if none). */
    val pkg: String = "",
) {
    /** Samsung-made app: mock it in One UI style, otherwise Google Material 3. */
    val samsung: Boolean get() = pkg.startsWith("com.samsung") || pkg.startsWith("com.sec.")
}

private class Spec(
    val id: String,
    val kind: AppKind,
    val label: String,
    val color: Long,
    val glyph: ImageVector,
    val packages: List<String> = emptyList(),
    val intents: List<Intent> = emptyList(),
    /** Core apps always appear (with a drawn icon if the real one can't be found). */
    val always: Boolean = false,
)

/**
 * Builds the decoy's app list, borrowing the label and icon of the matching app that is
 * really installed (Samsung Phone, Google Messages...), so the fake home screen looks
 * like the user's own phone.
 */
object AppCatalog {
    private fun selector(category: String) = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category)

    private fun specs(ctx: Context): List<Spec> = listOf(
        Spec("phone", AppKind.PHONE, "Phone", 0xFF34A853, Icons.Filled.Phone,
            listOf("com.samsung.android.dialer", "com.google.android.dialer", "com.android.dialer"),
            listOf(Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))), always = true),
        Spec("messages", AppKind.MESSAGES, "Messages", 0xFF1A73E8, Icons.Filled.Chat,
            listOfNotNull(runCatching { Telephony.Sms.getDefaultSmsPackage(ctx) }.getOrNull(),
                "com.samsung.android.messaging", "com.google.android.apps.messaging"),
            listOf(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))), always = true),
        Spec("contacts", AppKind.CONTACTS, "Contacts", 0xFFF57C00, Icons.Filled.Contacts,
            listOf("com.samsung.android.app.contacts", "com.google.android.contacts", "com.android.contacts"),
            listOf(selector(Intent.CATEGORY_APP_CONTACTS), Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)), always = true),
        Spec("camera", AppKind.CAMERA, "Camera", 0xFFE53935, Icons.Filled.CameraAlt,
            listOf("com.sec.android.app.camera", "com.google.android.GoogleCamera"),
            listOf(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)), always = true),
        Spec("gallery", AppKind.GALLERY, "Gallery", 0xFFD81B60, Icons.Filled.Photo,
            listOf("com.sec.android.gallery3d", "com.google.android.apps.photos"),
            listOf(selector(Intent.CATEGORY_APP_GALLERY)), always = true),
        Spec("browser", AppKind.BROWSER, "Chrome", 0xFF4285F4, Icons.Filled.Language,
            listOf("com.android.chrome", "com.sec.android.app.sbrowser"),
            listOf(selector(Intent.CATEGORY_APP_BROWSER), Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))), always = true),
        Spec("email", AppKind.EMAIL, "Gmail", 0xFFEA4335, Icons.Filled.Mail,
            listOf("com.google.android.gm", "com.samsung.android.email.provider"),
            listOf(selector(Intent.CATEGORY_APP_EMAIL)), always = true),
        Spec("calendar", AppKind.CALENDAR, "Calendar", 0xFF1E88E5, Icons.Filled.CalendarMonth,
            listOf("com.samsung.android.calendar", "com.google.android.calendar"),
            listOf(selector(Intent.CATEGORY_APP_CALENDAR)), always = true),
        Spec("clock", AppKind.CLOCK, "Clock", 0xFF3949AB, Icons.Filled.Schedule,
            listOf("com.sec.android.app.clockpackage", "com.google.android.deskclock"),
            listOf(Intent(AlarmClock.ACTION_SHOW_ALARMS)), always = true),
        Spec("calculator", AppKind.CALCULATOR, "Calculator", 0xFF43A047, Icons.Filled.Calculate,
            listOf("com.sec.android.app.popupcalculator", "com.google.android.calculator"),
            listOf(selector(Intent.CATEGORY_APP_CALCULATOR)), always = true),
        Spec("settings", AppKind.SETTINGS, "Settings", 0xFF607D8B, Icons.Filled.Settings,
            listOf("com.android.settings"),
            listOf(Intent(Settings.ACTION_SETTINGS)), always = true),
        Spec("notes", AppKind.NOTES, "Notes", 0xFFFBC02D, Icons.Filled.StickyNote2,
            listOf("com.samsung.android.app.notes", "com.google.android.keep"), always = true),
    ) + stubPackages.map { (pkg, label) ->
        Spec("stub:$pkg", AppKind.STUB, label, 0xFF757575, Icons.Filled.Apps, listOf(pkg))
    }

    /** Other apps a snoop would expect to see; shown only if really installed. They open to a "no connection" screen. */
    private val stubPackages = listOf(
        "com.android.vending" to "Play Store",
        "com.sec.android.app.samsungapps" to "Galaxy Store",
        "com.google.android.apps.maps" to "Maps",
        "com.google.android.youtube" to "YouTube",
        "com.sec.android.app.myfiles" to "My Files",
        "com.google.android.apps.nbu.files" to "Files",
        "com.sec.android.daemonapp" to "Weather",
        "com.google.android.apps.docs" to "Drive",
        "com.whatsapp" to "WhatsApp",
        "com.instagram.android" to "Instagram",
        "com.facebook.katana" to "Facebook",
        "com.facebook.orca" to "Messenger",
        "com.snapchat.android" to "Snapchat",
        "org.telegram.messenger" to "Telegram",
        "org.thoughtcrime.securesms" to "Signal",
        "com.discord" to "Discord",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.twitter.android" to "X",
        "com.reddit.frontpage" to "Reddit",
        "com.spotify.music" to "Spotify",
        "com.netflix.mediaclient" to "Netflix",
        "com.amazon.mShop.android.shopping" to "Amazon",
        "com.microsoft.office.outlook" to "Outlook",
        "com.microsoft.teams" to "Teams",
        "com.Slack" to "Slack",
        "us.zoom.videomeetings" to "Zoom",
    )

    fun load(ctx: Context): List<DecoyApp> {
        val pm = ctx.packageManager
        val iconPx = (64 * ctx.resources.displayMetrics.density).toInt()
        return specs(ctx).mapNotNull { spec ->
            val found = resolve(pm, spec)
            if (found == null && !spec.always) return@mapNotNull null
            val label = found?.label?.takeIf { it.isNotBlank() } ?: spec.label
            val icon = found?.icon?.let { runCatching { it.toBitmap(iconPx, iconPx).asImageBitmap() }.getOrNull() }
            DecoyApp(spec.id, spec.kind, label, icon, Color(spec.color), spec.glyph, found?.pkg ?: "")
        }
    }

    private class Found(val icon: Drawable, val label: String, val pkg: String)

    private fun resolve(pm: PackageManager, spec: Spec): Found? {
        for (intent in spec.intents) {
            val ri = runCatching { pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) }.getOrNull()
            val usable = ri?.takeIf { isRealApp(it) }
                ?: runCatching { pm.queryIntentActivities(intent, 0) }.getOrNull()?.firstOrNull { isRealApp(it) }
            if (usable != null) {
                val launch = pm.getLaunchIntentForPackage(usable.activityInfo.packageName)
                val fromLauncher = launch?.component?.let { activityIconLabel(pm, it) }
                return fromLauncher ?: Found(usable.loadIcon(pm), usable.loadLabel(pm).toString(), usable.activityInfo.packageName)
            }
        }
        for (pkg in spec.packages) {
            val launch = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull() ?: continue
            val comp = launch.component ?: continue
            activityIconLabel(pm, comp)?.let { return it }
        }
        return null
    }

    private fun activityIconLabel(pm: PackageManager, comp: ComponentName): Found? = runCatching {
        val info = pm.getActivityInfo(comp, 0)
        Found(info.loadIcon(pm), info.loadLabel(pm).toString(), comp.packageName)
    }.getOrNull()

    private fun isRealApp(ri: ResolveInfo): Boolean {
        val ai = ri.activityInfo ?: return false
        if (ai.packageName == "android") return false
        if (ai.name.contains("ResolverActivity") || ai.name.contains("ChooserActivity")) return false
        return true
    }
}
