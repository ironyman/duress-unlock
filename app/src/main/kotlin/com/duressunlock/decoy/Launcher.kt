package com.duressunlock.decoy

import android.app.WallpaperManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardVoice
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Battery5Bar
import androidx.compose.material.icons.rounded.SignalCellular4Bar
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.graphics.drawable.toBitmap
import com.duressunlock.Prefs
import com.duressunlock.decoy.apps.AppContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val EmphasizedAccel = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

class OpenApp(val app: DecoyApp, val from: Rect?) {
    val progress = Animatable(0f)
    var closing by mutableStateOf(false)
    /** Where the window goes back to on close (null = no icon on screen: shrink to centre and fade). */
    var target by mutableStateOf(from)
    /** Key of the icon the window lands on, so that icon is hidden until the hand-off. */
    var targetKey by mutableStateOf<String?>(null)
}

// Material "emphasized decelerate": what Launcher3 uses for app-to-home.
private val EmphasizedDecel = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

class LauncherState(initialApps: List<DecoyApp>, workspace: Workspace) {
    /** Home-screen layout + drag-and-drop editing. */
    val editor = WorkspaceEditor(workspace)
    var screenW = 0f
    var scope: kotlinx.coroutines.CoroutineScope? = null
    var apps by mutableStateOf(initialApps)
    /** Most recently used first, like the real recents list. */
    val recentApps = androidx.compose.runtime.mutableStateListOf<DecoyApp>()
    val drawer = Animatable(0f)
    var open by mutableStateOf<OpenApp?>(null)
    var recents by mutableStateOf(false)
    var drawerQuery by mutableStateOf("")
    val bounds = mutableStateMapOf<String, Rect>()
}

/** Root of the decoy overlay: wallpaper, launcher, app windows and fake system bars. */
@Composable
fun DecoyRoot(controller: DecoyController) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val insets = remember {
        with(density) {
            DecoyInsets(
                top = systemDimen(ctx, "status_bar_height", 24).toDp(),
                bottom = systemDimen(ctx, "navigation_bar_height", 48).toDp(),
            )
        }
    }
    // Preloaded by the service before this window was added, so the first frame is complete.
    val state = remember {
        val apps = DecoyPreload.apps ?: AppCatalog.load(ctx)
        LauncherState(apps, Workspace.load(ctx, apps))
    }

    MaterialTheme(colorScheme = decoyColorScheme()) {
        CompositionLocalProvider(
            LocalDecoy provides controller,
            LocalInsets provides insets,
            LocalRealIme provides remember { com.duressunlock.Prefs(ctx).realKeyboard },
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Launcher(state)
                val openFully = state.open?.let { it.progress.value > 0.6f } ?: false
                val lightUi = !isDarkDecoy() && (openFully || state.drawer.value > 0.5f) && !state.recents
                StatusBar(dark = lightUi)
                NavBar(state, dark = lightUi)
            }
        }
    }
}

// ================================================================== launcher

@Composable
private fun Launcher(state: LauncherState) {
    val scope = rememberCoroutineScope()
    val controller = LocalDecoy.current
    val kb = controller.keyboard

    fun closeApp(toHome: Boolean = false, onDone: () -> Unit = {}) {
        val o = state.open ?: return onDone()
        if (o.closing) return
        // Going home closes the drawer too, so land on the home-screen icon if there is one.
        // (Recents cards are gone once the app is up, so treat that like going home too.)
        if (toHome || o.targetKey?.startsWith("recents:") == true || o.targetKey == null) {
            val homeKey = "home:${o.app.id}"
            // Only land on an icon that is actually on screen (current page or dock).
            o.target = if (state.editor.visibleOnHome(o.app.id)) state.bounds[homeKey] else null
            o.targetKey = if (o.target != null) homeKey else null
        }
        o.closing = true
        kb.hide()
        scope.launch {
            o.progress.animateTo(0f, tween(420, easing = EmphasizedDecel))
            if (state.open === o) state.open = null
            onDone()
        }
    }

    fun setDrawer(open: Boolean) {
        if (!open) {
            kb.hide()
            state.drawerQuery = ""
        }
        scope.launch { state.drawer.animateTo(if (open) 1f else 0f, tween(if (open) 380 else 300, easing = Emphasized)) }
    }

    fun launch(app: DecoyApp, key: String?) {
        if (state.open != null) return
        kb.hide()
        val o = OpenApp(app, key?.let { state.bounds[it] })
        o.targetKey = key
        state.open = o
        state.recentApps.removeAll { it.id == app.id }
        state.recentApps.add(0, app)
        scope.launch { o.progress.animateTo(1f, tween(450, easing = Emphasized)) }
    }

    controller.goHome = {
        state.recents = false
        if (state.open != null) {
            closeApp(toHome = true)
            setDrawer(false)
        } else {
            setDrawer(false)
        }
    }
    controller.showRecents = {
        if (state.open != null) closeApp { state.recents = true } else state.recents = !state.recents
    }

    state.scope = scope
    state.editor.closeDrawer = { setDrawer(false) }

    // Lowest-priority back handler; app screens composed later take precedence.
    DecoyBackHandler {
        when {
            state.editor.menu != null -> state.editor.menu = null
            state.recents -> state.recents = false
            state.open != null -> closeApp()
            state.drawer.targetValue > 0.5f -> setDrawer(false)
            controller.preview -> controller.exit()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().workspaceDragTracker(state.editor)) {
        val heightPx = constraints.maxHeight.toFloat()
        val widthPx = constraints.maxWidth.toFloat()
        state.screenW = widthPx

        Wallpaper()

        // Home + drawer scale back slightly while an app is in front, like Launcher3.
        val appP = state.open?.progress?.value ?: 0f
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = 1f - 0.08f * appP
                    scaleX = s; scaleY = s
                    alpha = 1f - 0.4f * appP
                },
        ) {
            HomeScreen(
                state = state,
                heightPx = heightPx,
                onLaunch = { app, key -> launch(app, key) },
                onDrawerSettle = { velocity ->
                    val target = if (velocity < -600f) true else if (velocity > 600f) false else state.drawer.value > 0.35f
                    setDrawer(target)
                },
            )
            AppDrawer(
                state = state,
                heightPx = heightPx,
                onLaunch = { app, key -> launch(app, key) },
                onSettle = { velocity ->
                    val target = if (velocity > 600f) false else if (velocity < -600f) true else state.drawer.value > 0.65f
                    setDrawer(target)
                },
            )
        }

        WorkspaceOverlay(state)

        if (state.recents) {
            Recents(
                state = state,
                screenW = widthPx,
                screenH = heightPx,
                onOpen = { app ->
                    state.recents = false
                    launch(app, "recents:${app.id}")
                },
                onClose = { state.recents = false },
            )
        }

        state.open?.let { o -> AppWindow(o, widthPx, heightPx, onClose = { closeApp() }) }
    }
}

@Composable
private fun Wallpaper() {
    val wp = DecoyPreload.wallpaper
    if (wp != null) {
        Image(wp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1F5FC4), Color(0xFFA9D2F5), Color(0xFF5FA632)))))
    }
    // Slight scrim so white labels stay readable.
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color.Transparent, Color(0x40000000)))))
}

// ------------------------------------------------------------------ home

internal val HOME_COLUMNS = 5

@Composable
fun AppIconImage(app: DecoyApp, size: androidx.compose.ui.unit.Dp) {
    val icon = app.icon
    if (icon != null) {
        Image(icon, app.label, Modifier.size(size))
    } else {
        Box(
            Modifier.size(size).clip(CircleShape).background(app.fallbackColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(app.glyph, app.label, tint = Color.White, modifier = Modifier.size(size * 0.5f))
        }
    }
}

@Composable
internal fun AppIcon(
    app: DecoyApp,
    key: String,
    state: LauncherState,
    modifier: Modifier,
    onDrawer: Boolean,
    showLabel: Boolean = true,
    dragSource: DragSource? = null,
    onClick: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    var coords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(
        modifier
            .onGloballyPositioned { coords = it }
            .graphicsLayer {
                val s = if (pressed) 0.92f else 1f
                scaleX = s; scaleY = s
                // The icon "becomes" the window during launch; a picked-up icon leaves its slot.
                val o = state.open
                val hidden = (o != null && o.app.id == app.id && o.targetKey == key) ||
                    (dragSource is DragSource.FromCell && state.editor.drag?.source == dragSource)
                alpha = if (hidden) 0f else 1f
            }
            .pointerInput(app.id) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    // A long press is a pick-up, never a launch.
                    onLongPress = { if (dragSource == null) Unit },
                    onTap = { onClick() },
                )
            }
            .dragToWorkspace(state, app, dragSource, { coords }) {
                pressed = false
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.onGloballyPositioned {
                // Only record positions at rest: while an app is open the home layer is
                // scaled back, and those transformed bounds would make the close
                // animation land in the wrong place. Drawer icons are read at tap time.
                val atRest = state.open == null && (onDrawer || state.drawer.value <= 0.001f)
                if (atRest) state.bounds[key] = it.boundsInRoot()
            },
        ) {
            AppIconImage(app, 56.dp)
        }
        if (showLabel) {
            Spacer(Modifier.height(6.dp))
            Text(
                app.label,
                color = if (onDrawer) MaterialTheme.colorScheme.onSurface else Color.White,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = if (onDrawer) TextStyle.Default else TextStyle(shadow = Shadow(Color(0x88000000), Offset(0f, 1f), 4f)),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ drawer

@Composable
private fun AppDrawer(
    state: LauncherState,
    heightPx: Float,
    onLaunch: (DecoyApp, String) -> Unit,
    onSettle: (Float) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val p = state.drawer.value
    if (p <= 0.001f && state.drawer.targetValue == 0f) return

    val travel = heightPx * 0.85f
    val dragState = rememberDraggableState { delta ->
        scope.launch { state.drawer.snapTo((state.drawer.value - delta / travel).coerceIn(0f, 1f)) }
    }
    // Pull down at the top of the list to close; pull up while half open to finish opening.
    val nested = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0 && state.drawer.value < 1f) {
                    scope.launch { state.drawer.snapTo((state.drawer.value - available.y / travel).coerceIn(0f, 1f)) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0 && source == NestedScrollSource.UserInput) {
                    scope.launch { state.drawer.snapTo((state.drawer.value - available.y / travel).coerceIn(0f, 1f)) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (state.drawer.value < 1f) {
                    onSettle(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val query = state.drawerQuery
    val list = state.apps.sortedBy { it.label.lowercase() }
        .filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = (1f - p) * travel
                alpha = (p * 2.2f).coerceAtMost(1f)
            }
            // The open drawer is opaque to touch (no taps through to home icons).
            .then(if (p > 0.01f) Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } } else Modifier),
    ) {
        ImeScaffold(
            scope = "drawer",
            background = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        ) {
            Column(Modifier.fillMaxSize()) {
                // Search bar doubles as the drag handle.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .draggable(dragState, Orientation.Vertical, onDragStopped = { v -> onSettle(v) })
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        FakeTextField(
                            value = query,
                            onValueChange = { state.drawerQuery = it },
                            placeholder = "Search apps",
                            modifier = Modifier.weight(1f).height(50.dp),
                            onDone = { list.firstOrNull()?.let { onLaunch(it, "drawer:${it.id}") } },
                        )

                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(HOME_COLUMNS),
                    state = gridState,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize().nestedScroll(nested),
                ) {
                    items(list, key = { it.id }) { app ->
                        AppIcon(app, "drawer:${app.id}", state, Modifier, onDrawer = true, dragSource = DragSource.FromDrawer) {
                            onLaunch(app, "drawer:${app.id}")
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ app window

/**
 * The app "window". Opening: grows out of the icon with a splash (Android 12+). Closing
 * (AOSP app-to-home): the live window shrinks onto its icon, corners rounding up to the
 * icon shape, and only in the last stretch cross-fades into the icon itself, at the
 * icon's exact position and size, so handing back to the real icon is seamless.
 */
@Composable
private fun AppWindow(o: OpenApp, screenW: Float, screenH: Float, onClose: () -> Unit) {
    val density = LocalDensity.current
    val p = o.progress.value
    val closing = o.closing
    val iconSizePx = with(density) { 56.dp.toPx() }
    val screenRadius = with(density) { 28.dp.toPx() }
    val anchor = (if (closing) o.target else o.from)
    // No icon to land on: AOSP shrinks the window toward the middle and fades it.
    val fallback = Rect(
        Offset(screenW * 0.3f, screenH * 0.3f),
        Size(screenW * 0.4f, screenH * 0.4f),
    )
    val to = anchor ?: if (closing) fallback else Rect(Offset(screenW / 2f - iconSizePx / 2f, screenH / 2f - iconSizePx / 2f), Size(iconSizePx, iconSizePx))

    val left = lerp(to.left, 0f, p)
    val top = lerp(to.top, 0f, p)
    val w = lerp(to.width, screenW, p)
    val h = lerp(to.height, screenH, p)
    // Icon squircle radius at the icon end, display-corner radius at the full-screen end.
    val radius = lerp(to.width * 0.3f, if (closing) screenRadius else 0f, p)

    val contentAlpha: Float
    val iconAlpha: Float
    val windowAlpha: Float
    if (closing) {
        contentAlpha = ((p - 0.22f) / 0.38f).coerceIn(0f, 1f)          // stays fully visible until ~60% done
        iconAlpha = if (anchor != null) 1f - ((p - 0.12f) / 0.36f).coerceIn(0f, 1f) else 0f
        windowAlpha = if (anchor != null) 1f else (p / 0.6f).coerceIn(0f, 1f)
    } else {
        contentAlpha = ((p - 0.3f) / 0.45f).coerceIn(0f, 1f)
        iconAlpha = 1f - ((p - 0.55f) / 0.35f).coerceIn(0f, 1f)
        windowAlpha = 1f
    }
    val surface = MaterialTheme.colorScheme.surface

    with(density) {
        Box(
            Modifier
                .offset { IntOffset(left.toInt(), top.toInt()) }
                .size(w.toDp(), h.toDp())
                .graphicsLayer {
                    clip = true
                    shape = RoundedCornerShape(radius.coerceAtLeast(0f))
                    alpha = windowAlpha
                }
                // The window is opaque to touch: a tap on an empty spot of the app must
                // never fall through to the home-screen icons underneath. (Observes only,
                // consumes nothing, so the app's own handlers work as normal.)
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } },
            contentAlignment = Alignment.Center,
        ) {
            // Window background fades with the content while closing, leaving just the icon.
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (closing) contentAlpha else 1f }.background(surface))
            Box(
                Modifier
                    .requiredSize(screenW.toDp(), screenH.toDp())
                    .graphicsLayer {
                        // Uniform scale to the window's width; the crop handles the height.
                        val s = (w / screenW).coerceAtLeast(0.01f)
                        scaleX = s; scaleY = s
                        alpha = contentAlpha
                    },
            ) {
                AppContent(o.app, onClose)
            }
            if (iconAlpha > 0f) {
                Box(Modifier.graphicsLayer { alpha = iconAlpha }, contentAlignment = Alignment.Center) {
                    if (closing) {
                        // Fill the window exactly, so at p=0 it *is* the home icon.
                        AppIconImage(o.app, minOf(w, h).toDp())
                    } else {
                        AppIconImage(o.app, (lerp(56f, 96f, p)).dp)
                    }
                }
            }
            // Swallow touches while animating.
            if (p < 0.999f || closing) {
                Box(
                    Modifier
                        .requiredSize(screenW.toDp(), screenH.toDp())
                        .pointerInput(Unit) { detectTapGestures { } },
                )
            }
        }
    }
}
@Composable
private fun Recents(
    state: LauncherState,
    screenW: Float,
    screenH: Float,
    onOpen: (DecoyApp) -> Unit,
    onClose: () -> Unit,
) {
    val density = LocalDensity.current
    val insets = LocalInsets.current
    // Oldest on the left, most recent on the right and centred (Launcher3 / Quickstep).
    val items = state.recentApps.reversed()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .padding(top = insets.top, bottom = insets.bottom),
    ) {
        if (items.isEmpty()) {
            Text("No recent items", color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp, modifier = Modifier.align(Alignment.Center))
            return@Box
        }
        val cardScale = 0.66f
        val cardW = with(density) { (screenW * cardScale).toDp() }
        val cardH = with(density) { (screenH * cardScale).toDp() }
        val screenWdp = with(density) { screenW.toDp() }
        // Index 0 is the "Clear all" slot, then the apps.
        val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = items.size) { items.size + 1 }
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager,
            pageSize = androidx.compose.foundation.pager.PageSize.Fixed(cardW),
            pageSpacing = 16.dp,
            contentPadding = PaddingValues(horizontal = (screenWdp - cardW) / 2),
            modifier = Modifier.fillMaxWidth().align(Alignment.Center),
        ) { page ->
            if (page == 0) {
                Box(Modifier.size(cardW, cardH), contentAlignment = Alignment.CenterEnd) {
                    Text(
                        "Clear all",
                        color = Color.White,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .clickable {
                                state.recentApps.clear()
                                onClose()
                            }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            } else {
                val app = items[page - 1]
                RecentCard(app, state, cardW, cardH, screenW, screenH, cardScale, onOpen = { onOpen(app) }, onDismiss = {
                    state.recentApps.removeAll { it.id == app.id }
                })
            }
        }
    }
}

@Composable
private fun RecentCard(
    app: DecoyApp,
    state: LauncherState,
    cardW: androidx.compose.ui.unit.Dp,
    cardH: androidx.compose.ui.unit.Dp,
    screenW: Float,
    screenH: Float,
    scale: Float,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val offsetY = remember { Animatable(0f) }
    val density = LocalDensity.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .graphicsLayer {
                translationY = offsetY.value
                alpha = 1f - (-offsetY.value / 1400f).coerceIn(0f, 1f)
            }
            .pointerInput(app.id) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, d -> scope.launch { offsetY.snapTo((offsetY.value + d).coerceAtMost(0f)) } },
                    onDragEnd = {
                        scope.launch {
                            if (offsetY.value < -300f) {
                                offsetY.animateTo(-2400f, tween(220))
                                onDismiss()
                            } else {
                                offsetY.animateTo(0f, tween(200))
                            }
                        }
                    },
                )
            },
    ) {
        Box(Modifier.padding(bottom = 10.dp)) { AppIconImage(app, 40.dp) }
        Box(
            Modifier
                .size(cardW, cardH)
                .onGloballyPositioned { state.bounds["recents:${app.id}"] = it.boundsInRoot() }
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onOpen),
            contentAlignment = Alignment.Center,
        ) {
            // A live, non-interactive render of the app as its "screenshot".
            with(density) {
                Box(
                    Modifier
                        .requiredSize(screenW.toDp(), screenH.toDp())
                        .graphicsLayer { scaleX = scale; scaleY = scale },
                ) {
                    CompositionLocalProvider(LocalPassive provides true) { AppContent(app, close = {}) }
                }
            }
            Box(Modifier.size(cardW, cardH).pointerInput(Unit) { detectTapGestures { onOpen() } })
        }
    }
}

// ================================================================== system bars

@Composable
private fun StatusBar(dark: Boolean) {
    val ctx = LocalContext.current
    val insets = LocalInsets.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var battery by remember { mutableStateOf(batteryLevel(ctx)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L * (60 - (System.currentTimeMillis() / 1000L) % 60))
            now = System.currentTimeMillis()
            battery = batteryLevel(ctx)
        }
    }
    val color = if (dark) Color(0xFF1C1B1F) else Color.White
    Row(
        Modifier
            .fillMaxWidth()
            .height(insets.top)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(TimeFmt.clockShort(ctx, now), color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        Icon(Icons.Rounded.Wifi, null, tint = color, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(3.dp))
        Icon(Icons.Rounded.SignalCellular4Bar, null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text("$battery%", color = color, fontSize = 12.sp)
        Icon(Icons.Rounded.Battery5Bar, null, tint = color, modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = 90f })
    }
}

private fun batteryLevel(ctx: Context): Int = runCatching {
    (ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
}.getOrDefault(80).coerceIn(1, 100)

@Composable
private fun NavBar(state: LauncherState, dark: Boolean) {
    val ctx = LocalContext.current
    val controller = LocalDecoy.current
    val insets = LocalInsets.current
    val gesture = remember {
        when (controller.navStyle) {
            Prefs.NAV_GESTURE -> true
            Prefs.NAV_BUTTONS -> false
            else -> runCatching { Settings.Secure.getInt(ctx.contentResolver, "navigation_mode") == 2 }.getOrDefault(false)
        }
    }
    val color = if (dark) Color(0xFF1C1B1F) else Color.White
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        if (gesture) {
            var dragged by remember { mutableStateOf(0f) }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(insets.bottom.coerceAtLeast(28.dp))
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { dragged = 0f },
                            onVerticalDrag = { _, d -> dragged += d },
                            onDragEnd = { if (dragged < -40f) controller.onSystemKey(android.view.KeyEvent.KEYCODE_HOME) },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(width = 108.dp, height = 4.dp).clip(CircleShape).background(color.copy(alpha = 0.85f)))
            }
        } else {
            // Pixel order: Back, Home, Recents.
            val buttons = listOf(NavKey.BACK, NavKey.HOME, NavKey.RECENTS)
            Row(
                Modifier.fillMaxWidth().height(insets.bottom),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                buttons.forEach { key ->
                    Box(
                        Modifier
                            .size(width = 72.dp, height = insets.bottom)
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                when (key) {
                                    NavKey.BACK -> controller.back()
                                    NavKey.HOME -> controller.onSystemKey(android.view.KeyEvent.KEYCODE_HOME)
                                    NavKey.RECENTS -> controller.onSystemKey(android.view.KeyEvent.KEYCODE_APP_SWITCH)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        NavGlyph(key, color)
                    }
                }
            }
        }
    }
    // keep the state referenced so recomposition tracks drawer/app changes
    state.open
}

private enum class NavKey { BACK, HOME, RECENTS }

/** Pixel (AOSP SystemUI) navigation glyphs: solid triangle, circle and square. */
@Composable
private fun NavGlyph(key: NavKey, color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val s = size.minDimension
        when (key) {
            NavKey.BACK -> {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.74f, s * 0.20f)
                    lineTo(s * 0.74f, s * 0.80f)
                    lineTo(s * 0.22f, s * 0.50f)
                    close()
                }
                drawPath(path, color, style = Stroke(width = s * 0.06f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                drawPath(path, color)
            }
            NavKey.HOME -> drawCircle(color, radius = s * 0.30f)
            NavKey.RECENTS -> drawRoundRect(
                color, topLeft = Offset(s * 0.24f, s * 0.24f), size = Size(s * 0.52f, s * 0.52f),
                cornerRadius = CornerRadius(s * 0.07f),
            )
        }
    }
}

@Suppress("unused")
private fun absf(v: Float) = abs(v)
