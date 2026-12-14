package com.duressunlock.decoy

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/*
 * Editable home screen, Launcher3 style:
 *  - long-press an icon and drag it to another cell / page / the dock (occupied cells swap),
 *    or onto "Remove" at the top;
 *  - long-press an app in the drawer to pick it up and drop it on the home screen;
 *  - hold a dragged icon at the left/right edge to flip pages; past the last page a new
 *    page appears; pages left empty disappear;
 *  - long-press empty space for "Add page" / "Remove page".
 * The layout is saved and comes back next time.
 */

const val WS_COLS = 5
const val WS_ROWS = 5
const val HOTSEAT_SIZE = 5

/** A home-screen slot. page == -1 is the dock (hotseat), using [col]. */
data class Cell(val page: Int, val row: Int, val col: Int) {
    val isHotseat get() = page < 0
}

sealed interface DragSource {
    data class FromCell(val cell: Cell) : DragSource
    data object FromDrawer : DragSource
}

class DragItem(val app: DecoyApp, val source: DragSource) {
    var pos by mutableStateOf(Offset.Zero)
}

private data class SavedWorkspace(val pages: List<List<String?>>?, val hotseat: List<String?>?)

class Workspace(private val file: File?, pages: List<List<String?>>, hotseat: List<String?>) {
    var pages by mutableStateOf(pages)
        private set
    var hotseat by mutableStateOf(hotseat)
        private set

    fun at(c: Cell): String? =
        if (c.isHotseat) hotseat.getOrNull(c.col)
        else pages.getOrNull(c.page)?.getOrNull(c.row * WS_COLS + c.col)

    fun set(c: Cell, id: String?) {
        if (c.isHotseat) {
            hotseat = hotseat.toMutableList().also { it[c.col] = id }
            return
        }
        val p = pages.toMutableList()
        while (p.size <= c.page) p += List(WS_COLS * WS_ROWS) { null }
        p[c.page] = p[c.page].toMutableList().also { it[c.row * WS_COLS + c.col] = id }
        pages = p
    }

    fun firstFree(page: Int): Cell? {
        val cells = pages.getOrNull(page) ?: return Cell(page, 0, 0)
        val i = cells.indexOfFirst { it == null }
        return if (i < 0) null else Cell(page, i / WS_COLS, i % WS_COLS)
    }

    fun addPage(): Int {
        pages = pages + listOf(List(WS_COLS * WS_ROWS) { null })
        save()
        return pages.size - 1
    }

    fun removePage(page: Int) {
        if (pages.size <= 1 || page !in pages.indices) return
        pages = pages.filterIndexed { i, _ -> i != page }
        save()
    }

    /** Pages emptied by a drag go away (never the first one). */
    fun prune() {
        val kept = pages.filterIndexed { i, cells -> i == 0 || cells.any { it != null } }
        if (kept.size != pages.size) pages = kept
    }

    fun save() {
        val f = file ?: return
        runCatching { f.writeText(Gson().toJson(SavedWorkspace(pages, hotseat))) }
    }

    companion object {
        fun load(ctx: Context, apps: List<DecoyApp>): Workspace {
            val file = File(ctx.filesDir, "decoy_workspace.json")
            val known = apps.map { it.id }.toSet()
            val saved = runCatching { Gson().fromJson(file.readText(), SavedWorkspace::class.java) }.getOrNull()
            if (saved?.pages != null && saved.hotseat != null) {
                fun clean(l: List<String?>, n: Int) = List(n) { i -> l.getOrNull(i)?.takeIf { it in known } }
                val pages = saved.pages.map { clean(it, WS_COLS * WS_ROWS) }.ifEmpty { listOf(List(WS_COLS * WS_ROWS) { null }) }
                return Workspace(file, pages, clean(saved.hotseat, HOTSEAT_SIZE))
            }
            // Default: the stock-looking layout (two rows above the dock).
            val byId = apps.associateBy { it.id }
            val hot = listOf("phone", "messages", "browser", "gallery", "camera").map { it.takeIf { id -> id in byId } }
            val stubs = apps.filter { it.kind == AppKind.STUB }.take(4).map { it.id }
            val home = (listOf("email", "calendar", "contacts", "notes", "clock", "settings").filter { it in byId } + stubs)
            val cells = MutableList<String?>(WS_COLS * WS_ROWS) { null }
            home.take(WS_COLS * 2).forEachIndexed { i, id -> cells[(WS_ROWS - 2) * WS_COLS + i] = id }
            return Workspace(file, listOf(cells), hot)
        }
    }
}

/** Drag-and-drop bookkeeping, held by [LauncherState]. */
class WorkspaceEditor(val ws: Workspace) {
    var drag by mutableStateOf<DragItem?>(null)
        private set
    var hover by mutableStateOf<Cell?>(null)
        private set
    var overRemove by mutableStateOf(false)
        private set
    var removeRect: Rect = Rect.Zero
    internal var rootCoords: LayoutCoordinates? = null
    /** Live coordinates of every slot; bounds are read at use time, so transforms on the
     *  home layer (drawer slide, app scale-back) never leave stale rects behind. */
    val cellCoords = HashMap<Cell, LayoutCoordinates>()

    fun cellRect(c: Cell): Rect? = cellCoords[c]?.takeIf { it.isAttached }?.boundsInRoot()
    var pager: PagerState? = null
    /** Long-press menu on empty space: page and where (root coordinates). */
    var menu by mutableStateOf<Pair<Int, Offset>?>(null)
    /** Set by the launcher: closes the drawer when an app is picked up from it. */
    var closeDrawer: () -> Unit = {}

    fun start(app: DecoyApp, source: DragSource, at: Offset) {
        menu = null
        drag = DragItem(app, source).also { it.pos = at }
        if (source is DragSource.FromDrawer) closeDrawer()
        move(at)
    }

    fun move(at: Offset) {
        val d = drag ?: return
        d.pos = at
        overRemove = removeRect.contains(at)
        val page = pager?.currentPage ?: 0
        hover = if (overRemove) null else cellCoords.keys.firstOrNull { c ->
            (c.isHotseat || c.page == page) && cellRect(c)?.contains(at) == true
        }
    }

    fun end() {
        val d = drag ?: return
        val target = hover
        when {
            overRemove -> (d.source as? DragSource.FromCell)?.let { ws.set(it.cell, null) }
            target != null -> when (val src = d.source) {
                is DragSource.FromCell -> if (src.cell != target) {
                    val other = ws.at(target)
                    ws.set(target, d.app.id)
                    ws.set(src.cell, other)
                }
                DragSource.FromDrawer -> {
                    val occupant = ws.at(target)
                    if (occupant == null) ws.set(target, d.app.id)
                    else if (!target.isHotseat) ws.firstFree(target.page)?.let { free ->
                        ws.set(free, occupant)
                        ws.set(target, d.app.id)
                    }
                }
            }
        }
        drag = null
        hover = null
        overRemove = false
        ws.prune()
        ws.save()
    }

    fun cancel() {
        drag = null
        hover = null
        overRemove = false
        ws.prune()
    }

    /** Is this app's icon on screen right now (current page or dock)? */
    fun visibleOnHome(id: String): Boolean {
        val page = pager?.currentPage ?: 0
        return ws.hotseat.contains(id) || ws.pages.getOrNull(page)?.contains(id) == true
    }
}

// ------------------------------------------------------------------ UI

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeScreen(
    state: LauncherState,
    heightPx: Float,
    onLaunch: (DecoyApp, String) -> Unit,
    onDrawerSettle: (Float) -> Unit,
) {
    val insets = LocalInsets.current
    val scope = rememberCoroutineScope()
    val ed = state.editor
    val ws = ed.ws
    val byId = state.apps.associateBy { it.id }
    val dragging = ed.drag != null
    // While dragging, one extra empty page waits at the end for "new page" drops.
    val pageCount = ws.pages.size + if (dragging) 1 else 0
    val pager = rememberPagerState { pageCount }
    ed.pager = pager

    // Hold a dragged icon at a side edge to flip pages.
    val edgePx = with(LocalDensity.current) { 36.dp.toPx() }
    LaunchedEffect(dragging) {
        if (!dragging) {
            // Pages may have been pruned under the pager.
            if (pager.currentPage >= ws.pages.size) pager.scrollToPage(ws.pages.size - 1)
            return@LaunchedEffect
        }
        var dwell = 0L
        var lastDir = 0
        while (ed.drag != null) {
            val d = ed.drag ?: break
            val w = (state.screenW.takeIf { it > 0f } ?: 1080f)
            val dir = when {
                d.pos.x < edgePx -> -1
                d.pos.x > w - edgePx -> 1
                else -> 0
            }
            if (dir != 0 && dir == lastDir) dwell += 100 else dwell = 0
            lastDir = dir
            if (dir != 0 && dwell >= 600) {
                val target = (pager.currentPage + dir).coerceIn(0, pager.pageCount - 1)
                if (target != pager.currentPage) {
                    pager.animateScrollToPage(target)
                    ed.move(d.pos)
                }
                dwell = -400   // a bit longer before the next flip
            }
            delay(100)
        }
    }

    val dragState = rememberDraggableState { delta ->
        scope.launch { state.drawer.snapTo((state.drawer.value - delta / (heightPx * 0.85f)).coerceIn(0f, 1f)) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val d = state.drawer.value
                alpha = 1f - d
                translationY = -d * 120f
            }
            .draggable(
                dragState,
                Orientation.Vertical,
                enabled = state.open == null && !dragging,
                onDragStopped = { v -> onDrawerSettle(v) },
            )
            .padding(top = insets.top, bottom = insets.bottom),
    ) {
        HorizontalPager(
            pager,
            Modifier.weight(1f).fillMaxWidth(),
            beyondViewportPageCount = 8,      // keep pages composed so a drag survives page flips
            userScrollEnabled = !dragging,
            key = { it },
        ) { page ->
            WorkspacePage(state, page, byId, onLaunch)
        }

        // Page indicator.
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pageCount) { i ->
                val current = i == pager.currentPage
                Box(
                    Modifier.padding(horizontal = 3.dp)
                        .size(width = if (current) 18.dp else 6.dp, height = if (current) 3.dp else 6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (current) 0.9f else 0.45f)),
                )
            }
        }

        // Hotseat.
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            repeat(HOTSEAT_SIZE) { i ->
                val cell = Cell(-1, 0, i)
                CellSlot(state, cell, Modifier.weight(1f).height(72.dp)) {
                    ws.at(cell)?.let { byId[it] }?.let { app ->
                        AppIcon(
                            app, "home:${app.id}", state, Modifier, onDrawer = false, showLabel = false,
                            dragSource = DragSource.FromCell(cell),
                        ) { onLaunch(app, "home:${app.id}") }
                    }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun WorkspacePage(state: LauncherState, page: Int, byId: Map<String, DecoyApp>, onLaunch: (DecoyApp, String) -> Unit) {
    val ed = state.editor
    var coords: LayoutCoordinates? = null
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords = it }
            .pointerInput(page) {
                detectTapGestures(onLongPress = { off ->
                    val root = coords?.localToRoot(off) ?: return@detectTapGestures
                    // Only on empty space: icons have their own long-press (drag).
                    val onIcon = ed.cellCoords.keys.any { c -> c.page == page && ed.ws.at(c) != null && ed.cellRect(c)?.contains(root) == true }
                    if (!onIcon && ed.drag == null) ed.menu = page to root
                })
            },
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp)) {
            repeat(WS_ROWS) { r ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    repeat(WS_COLS) { c ->
                        val cell = Cell(page, r, c)
                        CellSlot(state, cell, Modifier.weight(1f).fillMaxHeight()) {
                            ed.ws.at(cell)?.let { byId[it] }?.let { app ->
                                AppIcon(
                                    app, "home:${app.id}", state, Modifier, onDrawer = false,
                                    dragSource = DragSource.FromCell(cell),
                                ) { onLaunch(app, "home:${app.id}") }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One grid slot: records its bounds for drop targeting and highlights while hovered. */
@Composable
private fun CellSlot(state: LauncherState, cell: Cell, modifier: Modifier, content: @Composable () -> Unit) {
    val ed = state.editor
    val hovered = ed.drag != null && ed.hover == cell
    Box(
        modifier
            .onGloballyPositioned { ed.cellCoords[cell] = it }
            .padding(4.dp)
            .then(
                if (hovered) Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.18f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Floating icon under the finger, the Remove/Cancel target, and the empty-space menu. */
@Composable
internal fun WorkspaceOverlay(state: LauncherState) {
    val ed = state.editor
    val insets = LocalInsets.current
    val density = LocalDensity.current
    val d = ed.drag

    if (d != null) {
        val fromCell = d.source is DragSource.FromCell
        Box(Modifier.fillMaxWidth().padding(top = insets.top + 12.dp), contentAlignment = Alignment.TopCenter) {
            Row(
                Modifier
                    .onGloballyPositioned { ed.removeRect = it.boundsInRoot().inflate(with(density) { 24.dp.toPx() }) }
                    .clip(CircleShape)
                    .background(if (ed.overRemove) Color(0xCCE5484D) else Color(0x66000000))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (fromCell) Icons.Outlined.DeleteOutline else Icons.Outlined.Close, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (fromCell) "Remove" else "Cancel", color = Color.White, fontSize = 15.sp)
            }
        }
        val half = with(density) { 32.dp.toPx() }
        Box(
            Modifier
                .offset { IntOffset((d.pos.x - half).toInt(), (d.pos.y - half * 1.4f).toInt()) }
                .graphicsLayer { scaleX = 1.12f; scaleY = 1.12f; alpha = 0.95f },
        ) {
            AppIconImage(d.app, 64.dp)
        }
    }

    ed.menu?.let { (page, at) ->
        // Tap anywhere else to dismiss.
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { ed.menu = null } })
        val x = with(density) { (at.x - 90.dp.toPx()).coerceIn(8.dp.toPx(), state.screenW - 188.dp.toPx()) }
        val y = with(density) { (at.y - 40.dp.toPx()) }
        Surface(
            modifier = Modifier.offset { IntOffset(x.toInt(), y.toInt()) }.width(180.dp).shadow(8.dp, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                MenuRow(Icons.Outlined.AddBox, "Add page") {
                    ed.menu = null
                    val newPage = ed.ws.addPage()
                    state.scope?.launch { ed.pager?.animateScrollToPage(newPage) }
                }
                if (ed.ws.pages.size > 1) {
                    MenuRow(Icons.Outlined.DeleteOutline, "Remove page") {
                        ed.menu = null
                        ed.ws.removePage(page)
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 15.sp)
    }
}

/** Long-press-and-drag on an icon (home cell or drawer). */
internal fun Modifier.dragToWorkspace(
    state: LauncherState,
    app: DecoyApp,
    source: DragSource?,
    coords: () -> LayoutCoordinates?,
    onPickUp: () -> Unit,
): Modifier = if (source == null) this else pointerInput(app.id, source) {
    detectDragGesturesAfterLongPress(
        onDragStart = { off ->
            coords()?.let {
                onPickUp()
                state.editor.start(app, source, it.localToRoot(off))
            }
        },
        // Moving and dropping are tracked at the launcher root (see [workspaceDragTracker]):
        // a drawer icon is torn down when the drawer closes under the finger, which would
        // cancel a drag followed from here.
        onDrag = { change, _ -> change.consume() },
        onDragEnd = {},
        onDragCancel = {},
    )
}

/** On the launcher's full-screen root: follows the finger of an active drag and drops on lift. */
internal fun Modifier.workspaceDragTracker(ed: WorkspaceEditor): Modifier {
    return onGloballyPositioned { ed.rootCoords = it }.pointerInput(ed) {
    awaitPointerEventScope {
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            if (ed.drag == null) continue
            val ch = ev.changes.firstOrNull() ?: continue
            val at = ed.rootCoords?.takeIf { it.isAttached }?.localToRoot(ch.position) ?: ch.position
            if (ch.pressed) ed.move(at) else ed.end()
        }
    }
    }
}
