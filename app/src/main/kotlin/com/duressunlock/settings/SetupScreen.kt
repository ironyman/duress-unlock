package com.duressunlock.settings

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.duressunlock.Prefs
import com.duressunlock.data.FakeRepo
import com.duressunlock.service.CallBlocker
import com.duressunlock.service.DuressAccessibilityService

/** What the app has been given so far; re-read whenever the screen comes back. */
private data class Grants(
    val camera: Boolean,
    val callControl: Boolean,
    val screening: Boolean,
) {
    companion object {
        fun read(ctx: Context) = Grants(
            camera = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
            callControl = CallBlocker.canEndCalls(ctx) && CallBlocker.canWatchCalls(ctx),
            screening = CallBlocker.isScreeningApp(ctx),
        )
    }
}

private enum class Step { WELCOME, NAME, ACCESSIBILITY, CAMERA, CALLS, DONE }

/** First-run walkthrough: name, then each permission, each one skippable. */
@Composable
fun SetupScreen(prefs: Prefs, onFinish: () -> Unit) {
    val ctx = LocalContext.current
    val steps = Step.entries
    var index by remember { mutableIntStateOf(0) }
    var grants by remember { mutableStateOf(Grants.read(ctx)) }
    LifecycleResumeEffect(Unit) {
        grants = Grants.read(ctx)
        onPauseOrDispose { }
    }
    val running by DuressAccessibilityService.running.collectAsState()
    val step = steps[index]
    fun next() { if (index < steps.lastIndex) index++ else onFinish() }

    BackHandler(enabled = index > 0) { index-- }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 24.dp)) {
        // Progress dots.
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.Center) {
            steps.indices.forEach { i ->
                Box(
                    Modifier.padding(horizontal = 3.dp).size(if (i == index) 22.dp else 8.dp, 8.dp).clip(CircleShape)
                        .background(if (i <= index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "setup",
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 40.dp)) {
                when (s) {
                    Step.WELCOME -> WelcomeStep()
                    Step.NAME -> NameStep(prefs, onDone = { next() })
                    Step.ACCESSIBILITY -> AccessibilityStep(running)
                    Step.CAMERA -> CameraStep(grants.camera) { grants = Grants.read(ctx) }
                    Step.CALLS -> CallsStep(grants) { grants = Grants.read(ctx) }
                    Step.DONE -> DoneStep(running, grants)
                }
            }
        }

        // Bottom bar: Back / Skip-or-Next.
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (index > 0) TextButton(onClick = { index-- }) { Text("Back") }
            Spacer(Modifier.weight(1f))
            val satisfied = when (step) {
                Step.ACCESSIBILITY -> running
                Step.CAMERA -> grants.camera
                Step.CALLS -> grants.callControl
                else -> true
            }
            when (step) {
                Step.WELCOME -> Button(onClick = { next() }) { Text("Get started") }
                Step.DONE -> Button(onClick = onFinish) { Text("Finish") }
                else -> if (satisfied) Button(onClick = { next() }) { Text("Next") }
                else TextButton(onClick = { next() }) { Text("Skip") }
            }
        }
    }
}

@Composable
private fun StepTitle(title: String, body: String) {
    Text(title, fontSize = 28.sp, lineHeight = 34.sp)
    Spacer(Modifier.height(12.dp))
    Text(body, fontSize = 15.sp, lineHeight = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun Granted(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
        Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF2DBE60), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Note(text: String) {
    Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun WelcomeStep() {
    StepTitle(
        "Duress Unlock",
        "If someone makes you unlock your phone, open a decoy instead: a normal-looking home " +
            "screen with fake contacts, messages, photos and more. Your real phone stays locked " +
            "underneath, and the power button makes the decoy vanish.\n\n" +
            "This short setup asks for your name (for the fake data) and the permissions the " +
            "decoy needs. You can skip any step and change everything later in settings.",
    )
}

@Composable
private fun NameStep(prefs: Prefs, onDone: () -> Unit) {
    StepTitle(
        "What's your name?",
        "The decoy's owner profile uses it, and fake friends use it in texts and email (\"Hey Sam, " +
            "are you still coming tonight?\"), so the phone looks like yours. Leave it empty for a random name.",
    )
    val initial = remember { prefs.ownerName }
    var name by remember { mutableStateOf(initial) }
    OutlinedTextField(
        value = name,
        onValueChange = {
            name = it
            prefs.ownerName = it
        },
        label = { Text("Your name") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onDone() }),
        modifier = Modifier.fillMaxWidth(),
    )
    // Applied to already-generated fake data when leaving the step, if it changed.
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { if (prefs.ownerName != initial) FakeRepo.setOwnerName(prefs.ownerName) }
    }
    Note("Only stored on this phone.")
}

@Composable
private fun AccessibilityStep(running: Boolean) {
    val ctx = LocalContext.current
    StepTitle(
        "Turn on the lock-screen button",
        "Duress Unlock uses an accessibility service to put a small button on the lock screen " +
            "and draw the decoy over it. It doesn't read your screen content or what you type.",
    )
    if (running) {
        Granted("Accessibility service is on")
        return
    }
    Text("1. Tap the button below.\n2. Find \"Duress Unlock\" (under Installed apps / Downloaded apps).\n3. Turn it on.", lineHeight = 22.sp)
    Spacer(Modifier.height(16.dp))
    Button(onClick = {
        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }) { Text("Open accessibility settings") }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Note(
            "If the switch is greyed out (\"Restricted setting\"), Android is blocking it because " +
                "the app wasn't installed from an app store. Open App info, tap ⋮ in the corner, " +
                "choose \"Allow restricted settings\", then try again.",
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }) { Text("Open App info") }
    }
}

@Composable
private fun CameraStep(granted: Boolean, onResult: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult() }
    StepTitle(
        "Camera",
        "The decoy's Camera app can use the real camera, so it works if someone tries it. " +
            "Pictures it takes are saved only in the decoy gallery, never in your real one. " +
            "Without this, the Camera app shows a blurry fake viewfinder.",
    )
    if (granted) Granted("Camera allowed")
    else Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
    Note("You can also put some of your real photos into the decoy gallery later, in settings.")
}

@Composable
private fun CallsStep(grants: Grants, onResult: () -> Unit) {
    val ctx = LocalContext.current
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onResult() }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onResult() }
    StepTitle(
        "Incoming calls",
        "A real call would ring hidden under the decoy and give it away. While the decoy is " +
            "showing, calls are rejected instead: the caller gets voicemail and you see a " +
            "missed call afterwards.",
    )
    if (grants.callControl) Granted("Calls can be rejected")
    else {
        Button(onClick = {
            perms.launch(arrayOf(Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_PHONE_STATE))
        }) { Text("Allow call control") }
    }
    Spacer(Modifier.height(16.dp))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        if (grants.screening) Granted("Unknown numbers won't even ring")
        else {
            Text(
                "Optional: make Duress Unlock the call screening app so numbers that aren't in your " +
                    "contacts are rejected before they ring at all. It never touches calls while the decoy is closed.",
                fontSize = 14.sp, lineHeight = 20.sp,
            )
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = {
                val rm = ctx.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                    role.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                } else {
                    Toast.makeText(ctx, "Call screening isn't available on this phone", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Set as call screening app") }
            Note("This may replace another app you use for spam-call screening.")
        }
    }
}

@Composable
private fun DoneStep(running: Boolean, grants: Grants) {
    StepTitle(
        if (running) "You're set" else "Almost there",
        if (running) "On the lock screen, the button sits in the bottom-right corner while the PIN pad is " +
            "showing. By default, press it and then tap 4 wrong PIN digits to open the decoy. Try it " +
            "safely with Preview decoy in settings first."
        else "The lock-screen button needs the accessibility service. Go back a few steps, or turn it on later from settings.",
    )
    if (running) Granted("Lock-screen button")
    if (grants.camera) Granted("Real camera in the decoy")
    if (grants.callControl) Granted("Calls rejected while the decoy is up")
    Note("Everything here can be changed later in settings, where you can also run this setup again.")
}
