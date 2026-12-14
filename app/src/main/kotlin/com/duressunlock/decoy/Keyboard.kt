package com.duressunlock.decoy

import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.awaitCancellation
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardReturn
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardCapslock
import androidx.compose.material.icons.outlined.KeyboardVoice
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * The real IME draws *below* accessibility overlays, so it would be invisible over the
 * decoy. Every text field in the mock apps therefore types through this built-in
 * keyboard, styled after the stock Samsung keyboard.
 */

enum class KbType { TEXT, PHONE }

class TextTarget(
    val scope: String,
    val type: KbType,
    val enterIsSend: Boolean,
    val onType: (String) -> Unit,
    val onBackspace: () -> Unit,
    val onEnter: () -> Unit,
)

class KeyboardState {
    var target by mutableStateOf<TextTarget?>(null)
        private set
    var focusedId by mutableStateOf<Any?>(null)
        private set

    fun focus(id: Any, t: TextTarget) {
        focusedId = id
        target = t
    }

    fun hide() {
        target = null
        focusedId = null
    }
}

/** True: text fields use the phone's real IME. False: the built-in keyboard. */
val LocalRealIme = staticCompositionLocalOf { true }

/** Which keyboard host (drawer vs app window) a text field belongs to. */
val LocalImeScope = staticCompositionLocalOf { "app" }

/**
 * A column that reserves the system-bar insets and shows the fake keyboard at the
 * bottom when one of its text fields has focus.
 */
@Composable
fun ImeScaffold(
    scope: String,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit,
) {
    val insets = LocalInsets.current
    val kb = LocalDecoy.current.keyboard
    val show = kb.target?.scope == scope
    // Overlay windows have no Surface, so give text/icons a theme-correct default colour
    // (otherwise LocalContentColor is black, unreadable in dark mode).
    CompositionLocalProvider(
        LocalImeScope provides scope,
        androidx.compose.material3.LocalContentColor provides androidx.compose.material3.contentColorFor(background)
            .takeOrElse { MaterialTheme.colorScheme.onSurface },
    ) {
        Column(
            modifier
                .fillMaxSize()
                .background(background)
                .padding(top = insets.top),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            AnimatedVisibility(
                visible = show,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                FakeKeyboard(kb)
            }
            // Real keyboard up: leave room for it (the window itself isn't resized).
            val imeBottom = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
            Spacer(Modifier.height(maxOf(insets.bottom, imeBottom)).fillMaxWidth().background(if (show) keyboardBg() else background))
        }
    }
}

/**
 * A real Compose editor (BasicTextField): tap to place the cursor, drag selection
 * handles, magnifier, blinking cursor, select-all/copy/paste - the same widget behaviour
 * as a stock text field. Only the platform IME is intercepted (it would draw *under* this
 * overlay); the built-in keyboard edits the text at the cursor instead.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FakeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    type: KbType = KbType.TEXT,
    enterIsSend: Boolean = false,
    autoFocus: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    onDone: (() -> Unit)? = null,
) {
    val kb = LocalDecoy.current.keyboard
    val scope = LocalImeScope.current
    val passive = LocalPassive.current
    val id = remember { Any() }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    var tfv by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    // Follow outside changes (e.g. the field being cleared after sending).
    if (tfv.text != value) tfv = TextFieldValue(value, TextRange(value.length))
    val change by rememberUpdatedState(onValueChange)
    val done by rememberUpdatedState(onDone)
    val current by rememberUpdatedState(tfv)

    fun commit(next: TextFieldValue) {
        tfv = next
        if (next.text != value) change(next.text)
    }
    val commitState by rememberUpdatedState(::commit)

    val target = remember(scope, type, singleLine, enterIsSend) {
        fun insert(str: String) {
            val v = current
            val start = minOf(v.selection.start, v.selection.end)
            val end = maxOf(v.selection.start, v.selection.end)
            val text = v.text.replaceRange(start, end, str)
            commitState(TextFieldValue(text, TextRange(start + str.length)))
        }
        TextTarget(
            scope = scope,
            type = type,
            enterIsSend = enterIsSend,
            onType = { insert(it) },
            onBackspace = {
                val v = current
                val start = minOf(v.selection.start, v.selection.end)
                val end = maxOf(v.selection.start, v.selection.end)
                when {
                    start != end -> commitState(TextFieldValue(v.text.removeRange(start, end), TextRange(start)))
                    start > 0 -> {
                        // Delete a whole surrogate pair (emoji) at once.
                        val from = if (start >= 2 && Character.isLowSurrogate(v.text[start - 1]) &&
                            Character.isHighSurrogate(v.text[start - 2])) start - 2 else start - 1
                        commitState(TextFieldValue(v.text.removeRange(from, start), TextRange(from)))
                    }
                }
            },
            onEnter = {
                val d = done
                if (d != null) d() else if (!singleLine) insert("\n")
            },
        )
    }

    val focused = kb.focusedId === id
    // The keyboard was dismissed (or another field took it): drop focus here too.
    LaunchedEffect(focused) { if (!focused && current.selection.collapsed) runCatching { focusRequester.freeFocus() } }
    LaunchedEffect(kb.focusedId) { if (kb.focusedId == null) focusManager.clearFocus() }
    LaunchedEffect(autoFocus) { if (autoFocus && !passive) runCatching { focusRequester.requestFocus() } }

    val onSurface = MaterialTheme.colorScheme.onSurface
    val hint = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val selection = remember(primary) { TextSelectionColors(handleColor = primary, backgroundColor = primary.copy(alpha = 0.35f)) }

    val realIme = LocalRealIme.current
    val field: @Composable () -> Unit = {
        CompositionLocalProvider(LocalTextSelectionColors provides selection) {
            BasicTextField(
                value = tfv,
                onValueChange = { commit(it) },   // cursor moves, selection, paste
                modifier = modifier
                    .focusRequester(focusRequester)
                    .onFocusChanged { if (it.isFocused && !passive && !realIme) kb.focus(id, target) },
                enabled = !passive,
                singleLine = singleLine,
                textStyle = textStyle.merge(TextStyle(color = onSurface)),
                cursorBrush = SolidColor(primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (type == KbType.PHONE) KeyboardType.Phone else KeyboardType.Text,
                    imeAction = when {
                        done == null && !singleLine -> ImeAction.Default
                        enterIsSend -> ImeAction.Send
                        done != null -> ImeAction.Go
                        else -> ImeAction.Done
                    },
                ),
                keyboardActions = KeyboardActions(onAny = { done?.invoke() ?: focusManager.clearFocus() }),
                decorationBox = { inner ->
                    Box(contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                        if (tfv.text.isEmpty() && placeholder.isNotEmpty()) {
                            Text(placeholder, style = textStyle, color = hint, maxLines = 1)
                        }
                        inner()
                    }
                },
            )
        }
    }
    if (realIme) field()
    else InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }) { field() }
}

@Composable
fun keyboardBg(): Color = if (isDarkDecoy()) Color(0xFF1B1B1D) else Color(0xFFEEF0F3)

@Composable
private fun keyColor(): Color = if (isDarkDecoy()) Color(0xFF3A3A3C) else Color.White

@Composable
private fun modKeyColor(): Color = if (isDarkDecoy()) Color(0xFF2A2A2C) else Color(0xFFD9DCE1)

@Composable
private fun keyText(): Color = if (isDarkDecoy()) Color(0xFFF2F2F2) else Color(0xFF1C1C1E)

private enum class Layer { LETTERS, SYMBOLS, SYMBOLS2 }

@Composable
fun FakeKeyboard(kb: KeyboardState) {
    val target = kb.target ?: return
    var shift by remember { mutableStateOf(1) } // 0 off, 1 once, 2 caps lock
    var layer by remember { mutableStateOf(Layer.LETTERS) }

    Column(
        Modifier
            .fillMaxWidth()
            // Gaps between keys must not pass taps through to whatever is underneath.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
            .background(keyboardBg())
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        // Toolbar strip, like the Samsung keyboard's.
        Row(
            Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf(Icons.Outlined.EmojiEmotions, Icons.Outlined.ContentPaste, Icons.Outlined.KeyboardVoice, Icons.Outlined.Settings, Icons.Outlined.MoreHoriz).forEach {
                Icon(it, null, tint = keyText().copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
            }
            Icon(
                Icons.Outlined.KeyboardArrowUp, null, tint = keyText().copy(alpha = 0.7f),
                modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).clickable { kb.hide() },
            )
        }

        if (target.type == KbType.PHONE) {
            PhonePad(target)
            return@Column
        }

        fun typeChar(s: String) {
            target.onType(s)
            if (shift == 1) shift = 0
        }

        val rows: List<String> = when (layer) {
            Layer.LETTERS -> listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
            Layer.SYMBOLS -> listOf("1234567890", "@#\$_&-+()/", "*\"':;!?")
            Layer.SYMBOLS2 -> listOf("~`|•√π÷×¶∆", "£¢€¥^°={}\\", "%©®™✓[]")
        }
        // Number row on the letters layer, Samsung style.
        if (layer == Layer.LETTERS) {
            KeyRow { "1234567890".forEach { c -> CharKey(c.toString(), small = true) { typeChar(c.toString()) } } }
        }
        KeyRow {
            rows[0].forEach { c ->
                val s = if (layer == Layer.LETTERS && shift > 0) c.uppercase() else c.toString()
                CharKey(s) { typeChar(s) }
            }
        }
        KeyRow(sidePad = if (layer == Layer.LETTERS) 0.5f else 0f) {
            rows[1].forEach { c ->
                val s = if (layer == Layer.LETTERS && shift > 0) c.uppercase() else c.toString()
                CharKey(s) { typeChar(s) }
            }
        }
        KeyRow {
            if (layer == Layer.LETTERS) {
                ModKey(weight = 1.5f, icon = if (shift == 2) Icons.Outlined.KeyboardCapslock else Icons.Outlined.KeyboardArrowUp, active = shift > 0, onClick = { shift = (shift + 1) % 3 })
            } else {
                ModKey(weight = 1.5f, label = if (layer == Layer.SYMBOLS) "1/2" else "2/2", onClick = {
                    layer = if (layer == Layer.SYMBOLS) Layer.SYMBOLS2 else Layer.SYMBOLS
                })
            }
            rows[2].forEach { c ->
                val s = if (layer == Layer.LETTERS && shift > 0) c.uppercase() else c.toString()
                CharKey(s) { typeChar(s) }
            }
            RepeatKey(weight = 1.5f, icon = Icons.Outlined.Backspace) { target.onBackspace() }
        }
        KeyRow {
            ModKey(weight = 1.5f, label = if (layer == Layer.LETTERS) "!#1" else "ABC", onClick = {
                layer = if (layer == Layer.LETTERS) Layer.SYMBOLS else Layer.LETTERS
            })
            CharKey(",") { typeChar(",") }
            CharKey("English (US)", weight = 4.5f, small = true, dim = true) { typeChar(" ") }
            CharKey(".") { typeChar(".") }
            ModKey(
                weight = 1.5f,
                icon = if (target.enterIsSend) Icons.AutoMirrored.Outlined.Send else Icons.AutoMirrored.Outlined.KeyboardReturn,
                accent = true,
                onClick = { target.onEnter() },
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun PhonePad(target: TextTarget) {
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")
    keys.chunked(3).forEach { row ->
        KeyRow(height = 54.dp) { row.forEach { k -> CharKey(k) { target.onType(k) } } }
    }
    KeyRow(height = 54.dp) {
        CharKey("+") { target.onType("+") }
        RepeatKey(weight = 1f, icon = Icons.Outlined.Backspace) { target.onBackspace() }
        ModKey(weight = 1f, icon = Icons.AutoMirrored.Outlined.KeyboardReturn, accent = true, onClick = { target.onEnter() })
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun KeyRow(height: androidx.compose.ui.unit.Dp = 48.dp, sidePad: Float = 0f, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(height).padding(vertical = 3.dp)) {
        if (sidePad > 0f) Spacer(Modifier.weight(sidePad))
        content()
        if (sidePad > 0f) Spacer(Modifier.weight(sidePad))
    }
}

@Composable
private fun RowScope.CharKey(label: String, weight: Float = 1f, small: Boolean = false, dim: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .padding(horizontal = 2.5.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(keyColor())
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = androidx.compose.material3.ripple(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = keyText().copy(alpha = if (dim) 0.55f else 1f),
            fontSize = if (small) 13.sp else 20.sp,
        )
    }
}

@Composable
private fun RowScope.ModKey(
    weight: Float,
    label: String? = null,
    icon: ImageVector? = null,
    active: Boolean = false,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = when {
        accent -> MaterialTheme.colorScheme.primary
        active -> MaterialTheme.colorScheme.primaryContainer
        else -> modKeyColor()
    }
    val fg = if (accent) MaterialTheme.colorScheme.onPrimary else keyText()
    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .padding(horizontal = 2.5.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        if (label != null) Text(label, color = fg, fontSize = 14.sp)
    }
}

/** Fires once on press, then repeats while held (backspace). */
@Composable
private fun RowScope.RepeatKey(weight: Float, icon: ImageVector, onRepeat: () -> Unit) {
    val action by rememberUpdatedState(onRepeat)
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .padding(horizontal = 2.5.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (pressed) keyColor() else modKeyColor())
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pressed = true
                    action()
                    val job: Job = scope.launch {
                        delay(420)
                        while (true) {
                            action()
                            delay(55)
                        }
                    }
                    tryAwaitRelease()
                    job.cancel()
                    pressed = false
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = keyText(), modifier = Modifier.size(22.dp))
    }
}
