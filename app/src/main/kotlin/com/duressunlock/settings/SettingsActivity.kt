package com.duressunlock.settings

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duressunlock.Prefs
import com.duressunlock.data.FakeRepo
import com.duressunlock.overlay.LockButton
import com.duressunlock.service.DuressAccessibilityService
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        handlePreviewExtra(intent)
        setContent {
            val ctx = LocalContext.current
            val dark = isSystemInDarkTheme()
            val scheme = if (Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            } else if (dark) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = scheme) {
                Surface(Modifier.fillMaxSize()) {
                    var setup by remember { mutableStateOf(!prefs.setupDone) }
                    if (setup) {
                        SetupScreen(prefs, onFinish = { prefs.setupDone = true; setup = false })
                    } else {
                        SettingsScreen(prefs, onRunSetup = { setup = true })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handlePreviewExtra(intent)
    }

    /** `adb shell am start ... --ez preview true` (build.ps1 -Preview) opens the decoy. */
    private fun handlePreviewExtra(intent: Intent?) {
        if (intent?.getBooleanExtra("preview", false) == true) {
            intent.removeExtra("preview")
            // The service may still be (re)connecting right after an install; wait up to 5s.
            val handler = android.os.Handler(mainLooper)
            var tries = 0
            fun attempt() {
                val svc = DuressAccessibilityService.instance
                when {
                    svc != null -> svc.launchDecoy(preview = true)
                    ++tries < 25 -> handler.postDelayed({ attempt() }, 200)
                    else -> Toast.makeText(this, "Enable the accessibility service first", Toast.LENGTH_SHORT).show()
                }
            }
            attempt()
        }
    }
}

@Composable
private fun SettingsScreen(prefs: Prefs, onRunSetup: () -> Unit) {
    val ctx = LocalContext.current
    val running by DuressAccessibilityService.running.collectAsState()
    val data by FakeRepo.state.collectAsState()
    var confirmRegen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    // Bumped on every preference write so the button preview redraws.
    var rev by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(prefs) {
        val l = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> rev++ }
        prefs.sp.registerOnSharedPreferenceChangeListener(l)
        onDispose { prefs.sp.unregisterOnSharedPreferenceChangeListener(l) }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        Text("Duress Unlock", fontSize = 30.sp, modifier = Modifier.padding(top = 32.dp, bottom = 4.dp))
        Text(
            "A lock button on the lock screen opens a decoy home screen with fake apps and data. " +
                "Your phone stays locked underneath. Press the power button to make it disappear.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(16.dp))

        // ------------------------------------------------ service status
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(if (running) Color(0xFF2DBE60) else Color(0xFFE53935)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (running) "Accessibility service is on" else "Accessibility service is off", fontWeight = FontWeight.Medium)
                    Text(
                        if (running) "The lock button will appear on the lock screen."
                        else "Turn on \"Duress Unlock\" under Installed apps so the overlay can draw over the lock screen.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            // Equal width (weight) and equal height (intrinsic row height) for both buttons.
            Row(
                Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val btn = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                FilledTonalButton(
                    onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                    modifier = btn,
                    contentPadding = pad,
                ) { Text("Accessibility settings", textAlign = TextAlign.Center) }
                OutlinedButton(
                    enabled = running,
                    onClick = { DuressAccessibilityService.instance?.launchDecoy(preview = true) },
                    modifier = btn,
                    contentPadding = pad,
                ) { Text("Preview decoy", textAlign = TextAlign.Center) }
            }
            if (running) {
                Text(
                    "Preview: back on the home screen or the power button closes it.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        // ------------------------------------------------ lock button
        Header("Lock button")
        Card {
            SwitchRow("Show on lock screen", "Bottom-right corner, while the PIN pad (and its back button) is showing", prefs.buttonEnabled) { prefs.buttonEnabled = it }
            SwitchRow("Require long press", "Avoid opening it by accident", prefs.requireLongPress) { prefs.requireLongPress = it }
            SliderRow("Width", prefs.buttonSizeDp, 28, 96, "dp") { prefs.buttonSizeDp = it }
            SliderRow("Opacity", prefs.buttonOpacity, 10, 100, "%") { prefs.buttonOpacity = it }
            SliderRow("Distance from right edge", prefs.marginEndDp, 0, 300, "dp") { prefs.marginEndDp = it }
            SliderRow("Distance from bottom", prefs.marginBottomDp, 0, 900, "dp") { prefs.marginBottomDp = it }
            Spacer(Modifier.height(8.dp))
            Text("Preview", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ButtonPreview(prefs, rev)
        }

        // ------------------------------------------------ trigger
        Header("When the button is pressed")
        Card {
            var mode by remember { mutableStateOf(prefs.triggerMode) }
            RadioRow("Open the decoy right away", mode == Prefs.TRIGGER_IMMEDIATE) {
                mode = Prefs.TRIGGER_IMMEDIATE; prefs.triggerMode = mode
            }
            RadioRow("Wait for pretend PIN taps", mode == Prefs.TRIGGER_TAPS) {
                mode = Prefs.TRIGGER_TAPS; prefs.triggerMode = mode
            }
            if (mode == Prefs.TRIGGER_TAPS) {
                Text(
                    "After pressing the button, tap anywhere this many times (as if typing your PIN). " +
                        "The taps go through to the real lock screen as normal (enter wrong digits).",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
                SliderRow("Taps", prefs.tapCount, 1, 12, "") { prefs.tapCount = it }
                SliderRow("Give up after", prefs.armTimeoutSec, 5, 120, "s") { prefs.armTimeoutSec = it }
            }
        }

        // ------------------------------------------------ decoy
        Header("Decoy home screen")
        Card {
            SwitchRow(
                "Use the phone's real keyboard",
                "On: your normal keyboard (with its suggestions and clipboard) types in the decoy. Off: a built-in look-alike keyboard, and the real one is kept out",
                prefs.realKeyboard,
            ) { prefs.realKeyboard = it }
            SwitchRow("Keep screen on", "Stop the screen timing out while the decoy is showing", prefs.keepScreenOn) { prefs.keepScreenOn = it }
            var nav by remember { mutableStateOf(prefs.navStyle) }
            Text("Navigation bar", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
            listOf(Prefs.NAV_AUTO to "Match my phone", Prefs.NAV_GESTURE to "Gestures", Prefs.NAV_BUTTONS to "Buttons").forEach { (k, label) ->
                RadioRow(label, nav == k) { nav = k; prefs.navStyle = k }
            }
        }

        // ------------------------------------------------ wallpaper
        Header("Decoy wallpaper")
        Card {
            val picker = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
            ) { uri ->
                if (uri != null) {
                    val ok = runCatching {
                        ctx.contentResolver.openInputStream(uri)!!.use { input ->
                            com.duressunlock.decoy.DecoyPreload.wallpaperFile(ctx).outputStream().use { input.copyTo(it) }
                        }
                    }.isSuccess
                    com.duressunlock.decoy.DecoyPreload.invalidateWallpaper()
                    com.duressunlock.decoy.DecoyPreload.warm(ctx)
                    Toast.makeText(ctx, if (ok) "Wallpaper set" else "Couldn't read that image", Toast.LENGTH_SHORT).show()
                }
            }
            Text(
                "By default the decoy uses a built-in green-hill landscape. Pick any image from your gallery " +
                    "to use your own (for example your copy of the classic XP wallpaper).",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    picker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Choose wallpaper") }
                OutlinedButton(onClick = {
                    com.duressunlock.decoy.DecoyPreload.wallpaperFile(ctx).delete()
                    com.duressunlock.decoy.DecoyPreload.invalidateWallpaper()
                    com.duressunlock.decoy.DecoyPreload.warm(ctx)
                    Toast.makeText(ctx, "Using the default wallpaper", Toast.LENGTH_SHORT).show()
                }) { Text("Use default") }
            }
        }

        // ------------------------------------------------ phone calls
        Header("Phone calls")
        Card {
            val cb = com.duressunlock.service.CallBlocker
            var canEnd by remember { mutableStateOf(cb.canEndCalls(ctx) && cb.canWatchCalls(ctx)) }
            var screening by remember { mutableStateOf(cb.isScreeningApp(ctx)) }
            val perms = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
            ) { canEnd = cb.canEndCalls(ctx) && cb.canWatchCalls(ctx) }
            val role = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
            ) { screening = cb.isScreeningApp(ctx) }

            SwitchRow(
                "Reject calls while the decoy is showing",
                "Otherwise a real call rings under the decoy and its screen stays hidden. Rejected callers get voicemail; you get a missed call",
                prefs.blockCalls,
            ) { prefs.blockCalls = it }
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    canEnd && screening -> "Ready. Unknown numbers are rejected before they ring; calls from contacts are ended as they start ringing (a split second of ringtone)."
                    canEnd -> "Calls are ended as they start ringing (a split second of ringtone). Also make this the call screening app so unknown numbers never ring."
                    screening -> "Unknown numbers are rejected before they ring. Allow call control too, so calls from contacts are ended as well."
                    else -> "Needs permission to end calls."
                },
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!canEnd) {
                Spacer(Modifier.height(10.dp))
                Button(onClick = {
                    perms.launch(arrayOf(android.Manifest.permission.ANSWER_PHONE_CALLS, android.Manifest.permission.READ_PHONE_STATE))
                }) { Text("Allow call control") }
            }
            if (!screening && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = {
                    val rm = ctx.getSystemService(android.app.role.RoleManager::class.java)
                    if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)) {
                        role.launch(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING))
                    } else {
                        Toast.makeText(ctx, "Call screening isn't available on this phone", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Set as call screening app") }
            }
        }

        // ------------------------------------------------ camera & gallery
        Header("Camera & gallery")
        Card {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var camGranted by remember {
                mutableStateOf(
                    androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED,
                )
            }
            val camPerm = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
            ) { camGranted = it }
            Text(
                if (camGranted) "Decoy Camera uses the real camera. Its pictures are saved only in the decoy gallery, never in your real one."
                else "Allow the camera so the decoy Camera shows a real viewfinder. Without it, it shows a blurry fake one.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!camGranted) {
                Spacer(Modifier.height(10.dp))
                Button(onClick = { camPerm.launch(android.Manifest.permission.CAMERA) }) { Text("Allow camera") }
            }

            Spacer(Modifier.height(16.dp))
            val imported = data.photos.filter { it.imported }
            var importing by remember { mutableStateOf(false) }
            val pickPhotos = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(100),
            ) { uris ->
                if (uris.isNotEmpty()) {
                    importing = true
                    scope.launch {
                        val added = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.duressunlock.data.PhotoStore.import(ctx, uris)
                        }
                        FakeRepo.addPhotos(added)
                        importing = false
                        Toast.makeText(ctx, "Added ${added.size} photo(s) to the decoy gallery", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            Text("Real photos in the decoy gallery", fontWeight = FontWeight.Medium)
            Text(
                if (imported.isEmpty()) "Choose which of your real photos appear in the decoy gallery, mixed in with the fake ones. " +
                    "Only the ones you pick are copied in; the decoy never sees the rest."
                else "${imported.size} chosen. Tap one to remove it from the decoy (your original is untouched).",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (imported.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(imported.size, key = { imported[it].id }) { i ->
                        val ph = imported[i]
                        Box(
                            Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))
                                .clickable { FakeRepo.deletePhoto(ph.id) },
                        ) {
                            com.duressunlock.decoy.apps.PhotoThumb(ph, Modifier.fillMaxSize(), maxPx = 200)
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).clip(CircleShape)
                                    .background(Color(0x99000000)),
                                contentAlignment = Alignment.Center,
                            ) { Text("✕", color = Color.White, fontSize = 11.sp) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !importing,
                    onClick = {
                        pickPhotos.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                ) { Text(if (importing) "Adding…" else "Choose photos") }
                if (imported.isNotEmpty()) {
                    OutlinedButton(onClick = { FakeRepo.removeImported() }) { Text("Remove all") }
                }
            }
        }

        // ------------------------------------------------ data
        Header("Fake data")
        Card {
            Text(
                if (data.isEmpty) "No fake data yet. Some is generated automatically the first time the decoy opens."
                else "${data.contacts.size} contacts · ${data.threads.size} conversations · ${data.calls.size} calls · " +
                    "${data.emails.size} emails · ${data.photos.size} photos · ${data.notes.size} notes",
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(10.dp))
            var name by remember { mutableStateOf(prefs.ownerName) }
            val focus = androidx.compose.ui.platform.LocalFocusManager.current
            fun saveName() {
                focus.clearFocus()
                if (name.trim() == prefs.ownerName) return
                prefs.ownerName = name
                FakeRepo.setOwnerName(name)
                Toast.makeText(ctx, if (name.isBlank()) "Using a random name" else "Fake data now uses \"${name.trim()}\"", Toast.LENGTH_SHORT).show()
            }
            androidx.compose.material3.OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Your name") },
                placeholder = { Text("Random") },
                supportingText = { Text("Used for the owner profile and by fake friends in texts and email. Empty = random.") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { saveName() }),
                trailingIcon = {
                    if (name.trim() != prefs.ownerName) TextButton(onClick = { saveName() }) { Text("Save") }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (data.ownerName.isNotEmpty()) {
                Text("Owner profile: ${data.ownerName}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            Text(
                "Anything done inside the decoy (sent messages, calls, new contacts, notes, photos) is saved here.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { if (data.isEmpty) regenerate(ctx) else confirmRegen = true }) { Text("Generate random fake data") }
                OutlinedButton(onClick = { confirmClear = true }, enabled = !data.isEmpty) { Text("Clear") }
            }
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onRunSetup, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Run setup again") }
        Spacer(Modifier.height(40.dp))
    }

    if (confirmRegen) {
        AlertDialog(
            onDismissRequest = { confirmRegen = false },
            title = { Text("Replace fake data?") },
            text = { Text("All current fake contacts, messages, calls and anything saved inside the decoy will be replaced with a new random set.") },
            confirmButton = { TextButton(onClick = { confirmRegen = false; regenerate(ctx) }) { Text("Generate") } },
            dismissButton = { TextButton(onClick = { confirmRegen = false }) { Text("Cancel") } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear fake data?") },
            text = { Text("The decoy will generate a fresh set next time it opens.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; FakeRepo.clear() }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

private fun regenerate(ctx: android.content.Context) {
    FakeRepo.regenerate()
    Toast.makeText(ctx, "New fake data generated", Toast.LENGTH_SHORT).show()
}

@Composable
private fun ButtonPreview(prefs: Prefs, @Suppress("UNUSED_PARAMETER") rev: Int) {
    Box(
        Modifier.fillMaxWidth().height(140.dp).padding(top = 6.dp).clip(RoundedCornerShape(16.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF2B3A67), Color(0xFF7A5C8F)))),
        contentAlignment = Alignment.BottomEnd,
    ) {
        Box(Modifier.padding(end = prefs.marginEndDp.coerceAtMost(200).dp / 2, bottom = prefs.marginBottomDp.coerceAtMost(180).dp / 2)) {
            LockButton(prefs.buttonSizeDp.toFloat(), 48f, prefs.buttonOpacity / 100f, prefs.requireLongPress, onActivate = {})
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp, start = 4.dp))
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
    ) { content() }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, initial: Boolean, onChange: (Boolean) -> Unit) {
    var on by remember { mutableStateOf(initial) }
    Row(
        Modifier.fillMaxWidth().clickable { on = !on; onChange(on) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = { on = it; onChange(it) })
    }
}

@Composable
private fun RadioRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(title)
    }
}

@Composable
private fun SliderRow(title: String, initial: Int, min: Int, max: Int, unit: String, onChange: (Int) -> Unit) {
    var v by remember { mutableFloatStateOf(initial.toFloat()) }
    Column(Modifier.padding(top = 6.dp)) {
        Row {
            Text(title, Modifier.weight(1f))
            Text("${v.roundToInt()}$unit", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = v,
            onValueChange = { v = it },
            onValueChangeFinished = { onChange(v.roundToInt()) },
            valueRange = min.toFloat()..max.toFloat(),
        )
    }
}
