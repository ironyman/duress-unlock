package com.duressunlock.decoy.apps

import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duressunlock.data.FakeRepo
import com.duressunlock.data.HistoryEntry
import com.duressunlock.data.Ids
import com.duressunlock.data.Note
import com.duressunlock.decoy.AppIconImage
import com.duressunlock.decoy.AppTopBar
import com.duressunlock.decoy.Avatar
import com.duressunlock.decoy.DecoyApp
import com.duressunlock.decoy.FakeTextField
import com.duressunlock.decoy.LargeTitle
import com.duressunlock.decoy.ListRow
import com.duressunlock.decoy.NavHost
import com.duressunlock.decoy.SectionHeader
import com.duressunlock.decoy.ThinDivider
import com.duressunlock.decoy.TimeFmt
import com.duressunlock.decoy.rememberNavStack
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// ================================================================== email

@Composable
fun EmailApp(label: String) {
    val nav = rememberNavStack<Long?>(null)
    val ctx = LocalContext.current
    val data = fakeData()
    NavHost(nav) { id ->
        if (id == null) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.padding(12.dp).fillMaxWidth().height(52.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Menu, null)
                        Spacer(Modifier.width(14.dp))
                        Text("Search in mail", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Avatar(data.ownerName, 0xFF5C6BC0.toInt(), size = 32.dp)
                    }
                    Text("Inbox", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(data.emails.sortedByDescending { it.time }, key = { it.id }) { e ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    if (!e.read) FakeRepo.update { d -> d.copy(emails = d.emails.map { if (it.id == e.id) it.copy(read = true) else it }) }
                                    nav.push(e.id)
                                }.padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Avatar(e.fromName, (e.fromName.hashCode() or 0xFF000000.toInt()) and 0xFF7F7F7F.toInt() or 0xFF404040.toInt())
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Row {
                                        Text(e.fromName, fontWeight = if (e.read) FontWeight.Normal else FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                                        Text(TimeFmt.list(ctx, e.time), fontSize = 12.sp, fontWeight = if (e.read) FontWeight.Normal else FontWeight.Bold)
                                    }
                                    Text(e.subject, fontWeight = if (e.read) FontWeight.Normal else FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(e.body.replace('\n', ' '), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        Icon(if (e.starred) Icons.Outlined.Star else Icons.Outlined.StarBorder, null, Modifier.size(20.dp), tint = if (e.starred) Color(0xFFF4B400) else MaterialTheme.colorScheme.outline)
                                    }
                                }
                            }
                        }
                    }
                }
                ExtendedFloatingActionButton(
                    onClick = {}, icon = { Icon(Icons.Outlined.Edit, null) }, text = { Text("Compose") },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
                )
            }
        } else {
            val e = data.emails.firstOrNull { it.id == id }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                AppTopBar("", onBack = { nav.pop() })
                if (e != null) {
                    Text(e.subject, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 16.dp))
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(e.fromName, 0xFF7E57C2.toInt())
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.fromName, fontWeight = FontWeight.Medium)
                            Text("to me · ${TimeFmt.list(ctx, e.time)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(e.body, modifier = Modifier.padding(horizontal = 16.dp), lineHeight = 22.sp)
                }
            }
        }
    }
}

// ================================================================== calendar

@Composable
fun CalendarApp() {
    val data = fakeData()
    val ctx = LocalContext.current
    val today = remember { Calendar.getInstance() }
    var monthOffset by rememberSaveable { mutableIntStateOf(0) }
    var selectedDay by rememberSaveable { mutableIntStateOf(today.get(Calendar.DAY_OF_MONTH)) }
    val month = (today.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, monthOffset) }
    val daysInMonth = month.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDow = month.get(Calendar.DAY_OF_WEEK) - 1

    fun eventsOn(day: Int) = data.events.filter {
        val c = Calendar.getInstance().apply { timeInMillis = it.start }
        c.get(Calendar.YEAR) == month.get(Calendar.YEAR) && c.get(Calendar.MONTH) == month.get(Calendar.MONTH) && c.get(Calendar.DAY_OF_MONTH) == day
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(month.time), fontSize = 24.sp, modifier = Modifier.weight(1f))
            Text("‹", fontSize = 28.sp, modifier = Modifier.clickable { monthOffset-- }.padding(horizontal = 12.dp))
            Text("›", fontSize = 28.sp, modifier = Modifier.clickable { monthOffset++ }.padding(horizontal = 12.dp))
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEachIndexed { i, d ->
                Text(d, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp,
                    color = when (i) { 0 -> Color(0xFFE53935); 6 -> Color(0xFF1E88E5); else -> MaterialTheme.colorScheme.onSurfaceVariant })
            }
        }
        val cells = firstDow + daysInMonth
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth().height(52.dp)) {
                for (c in 0 until 7) {
                    val day = r * 7 + c - firstDow + 1
                    Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = day in 1..daysInMonth) { selectedDay = day }, contentAlignment = Alignment.TopCenter) {
                        if (day in 1..daysInMonth) {
                            val isToday = monthOffset == 0 && day == today.get(Calendar.DAY_OF_MONTH)
                            val sel = day == selectedDay
                            Box(
                                Modifier.padding(top = 4.dp).size(30.dp).clip(CircleShape).background(
                                    when { isToday -> MaterialTheme.colorScheme.primary; sel -> MaterialTheme.colorScheme.primaryContainer; else -> Color.Transparent },
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("$day", fontSize = 14.sp, color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                            }
                            val evs = eventsOn(day)
                            if (evs.isNotEmpty()) {
                                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) {
                                    evs.take(3).forEach { Box(Modifier.padding(1.dp).size(5.dp).clip(CircleShape).background(Color(it.color))) }
                                }
                            }
                        }
                    }
                }
            }
        }
        ThinDivider()
        val list = eventsOn(selectedDay)
        LazyColumn(Modifier.fillMaxSize()) {
            if (list.isEmpty()) item { Text("No events", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp)) }
            items(list, key = { it.id }) { e ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(4.dp).height(40.dp).clip(RoundedCornerShape(2.dp)).background(Color(e.color)))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(e.title, fontWeight = FontWeight.Medium)
                        Text("${TimeFmt.clock(ctx, e.start)} – ${TimeFmt.clock(ctx, e.end)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ================================================================== clock

@Composable
fun ClockApp(samsung: Boolean) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> AlarmsTab()
                1 -> WorldClockTab()
                else -> StopwatchTab()
            }
        }
        if (samsung) {
            com.duressunlock.decoy.OneUiTabs(listOf("Alarm", "World clock", "Stopwatch"), tab) { tab = it }
        } else {
            com.duressunlock.decoy.GoogleNavBar(
                listOf("Alarm" to Icons.Outlined.Alarm, "Clock" to Icons.Outlined.Schedule, "Stopwatch" to Icons.Outlined.Timer),
                tab,
            ) { tab = it }
        }
    }
}

@Composable
private fun AlarmsTab() {
    val data = fakeData()
    val ctx = LocalContext.current
    val is24 = TimeFmt.is24(ctx)
    LazyColumn(Modifier.fillMaxSize()) {
        item { com.duressunlock.decoy.OneUiHeader("Alarm") { com.duressunlock.decoy.OneUiAction(Icons.Outlined.Add, "Add alarm"); com.duressunlock.decoy.OneUiAction(Icons.Outlined.MoreVert, "More") } }
        items(data.alarms, key = { it.id }) { a ->
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(com.duressunlock.decoy.oneUiCard()).padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(a.label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val h = if (is24) a.hour else ((a.hour + 11) % 12 + 1)
                    Row(verticalAlignment = Alignment.Bottom) {
                        if (!is24) Text(if (a.hour < 12) "AM " else "PM ", fontSize = 16.sp)
                        Text("%d:%02d".format(h, a.minute), fontSize = 38.sp, color = if (a.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                    }
                    Text(
                        listOf("S", "M", "T", "W", "T", "F", "S").filterIndexed { i, _ -> a.days and (1 shl i) != 0 }.joinToString(" ").ifEmpty { "Once" },
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = a.enabled, onCheckedChange = { on ->
                    FakeRepo.update { d -> d.copy(alarms = d.alarms.map { if (it.id == a.id) it.copy(enabled = on) else it }) }
                })
            }
        }
    }
}

@Composable
private fun WorldClockTab() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val zones = listOf("Local" to TimeZone.getDefault().id, "London" to "Europe/London", "New York" to "America/New_York", "Tokyo" to "Asia/Tokyo")
    Column(Modifier.fillMaxSize()) {
        Text(SimpleDateFormat("h:mm:ss", Locale.getDefault()).format(Date(now)), fontSize = 56.sp, modifier = Modifier.fillMaxWidth().padding(top = 56.dp, bottom = 24.dp), textAlign = TextAlign.Center)
        zones.drop(1).forEach { (city, id) ->
            val f = SimpleDateFormat("h:mm a", Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone(id) }
            ListRow(city, TimeZone.getTimeZone(id).displayName, trailing = { Text(f.format(Date(now)), fontSize = 22.sp) })
        }
    }
}

@Composable
private fun StopwatchTab() {
    var running by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(running) {
        var last = System.currentTimeMillis()
        while (running) {
            delay(30)
            val n = System.currentTimeMillis()
            elapsed += n - last
            last = n
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("%02d:%02d.%02d".format(elapsed / 60000, (elapsed / 1000) % 60, (elapsed / 10) % 100), fontSize = 60.sp)
        Spacer(Modifier.height(48.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            OutlinedButton(onClick = { running = false; elapsed = 0 }) { Text("Reset") }
            FloatingActionButton(onClick = { running = !running }) { Text(if (running) "Stop" else "Start", modifier = Modifier.padding(horizontal = 20.dp)) }
        }
    }
}

// ================================================================== calculator

@Composable
fun CalculatorApp() {
    var expr by rememberSaveable { mutableStateOf("") }
    var result by rememberSaveable { mutableStateOf("") }
    fun preview(e: String) { result = evalExpr(e)?.let { formatNum(it) } ?: "" }
    val keys = listOf(
        listOf("C", "()", "%", "÷"), listOf("7", "8", "9", "×"), listOf("4", "5", "6", "−"),
        listOf("1", "2", "3", "+"), listOf("+/-", "0", ".", "="),
    )
    var openParen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.End) {
            Text(expr.ifEmpty { "0" }, fontSize = 44.sp, textAlign = TextAlign.End, maxLines = 2)
            Text(result, fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
        }
        keys.forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { k ->
                    val op = k in listOf("÷", "×", "−", "+", "%", "()")
                    val bg = when {
                        k == "=" -> Color(0xFF2DBE60)
                        k == "C" -> MaterialTheme.colorScheme.errorContainer
                        op -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    Box(
                        Modifier.weight(1f).aspectRatio(1.1f).padding(6.dp).clip(CircleShape).background(bg).clickable {
                            when (k) {
                                "C" -> { expr = ""; result = ""; openParen = false }
                                "=" -> { evalExpr(expr)?.let { expr = formatNum(it); result = "" } }
                                "()" -> { expr += if (openParen) ")" else "("; openParen = !openParen }
                                "+/-" -> { expr = if (expr.startsWith("-")) expr.drop(1) else "-$expr"; preview(expr) }
                                else -> { expr += k; preview(expr) }
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(k, fontSize = 28.sp, color = if (k == "=") Color.White else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

private fun formatNum(v: BigDecimal): String {
    val s = v.round(MathContext(12, RoundingMode.HALF_UP)).stripTrailingZeros()
    return if (s.scale() <= 0) s.toBigInteger().toString() else s.toPlainString()
}

/** Tiny recursive-descent evaluator for + − × ÷ % and parentheses. */
private fun evalExpr(src: String): BigDecimal? = runCatching {
    val s = src.replace('×', '*').replace('÷', '/').replace('−', '-').filter { !it.isWhitespace() }
    if (s.isEmpty()) return@runCatching null
    var pos = 0
    fun peek() = if (pos < s.length) s[pos] else '\u0000'
    lateinit var expr: () -> BigDecimal
    fun factor(): BigDecimal {
        if (peek() == '-') { pos++; return factor().negate() }
        if (peek() == '(') {
            pos++
            val v = expr()
            if (peek() == ')') pos++
            return v
        }
        val start = pos
        while (peek().isDigit() || peek() == '.') pos++
        var v = BigDecimal(s.substring(start, pos))
        if (peek() == '%') { pos++; v = v.divide(BigDecimal(100)) }
        return v
    }
    fun term(): BigDecimal {
        var v = factor()
        while (peek() == '*' || peek() == '/') {
            val op = s[pos++]
            val r = factor()
            v = if (op == '*') v.multiply(r) else v.divide(r, MathContext(16))
        }
        return v
    }
    expr = {
        var v = term()
        while (peek() == '+' || peek() == '-') {
            val op = s[pos++]
            val r = term()
            v = if (op == '+') v.add(r) else v.subtract(r)
        }
        v
    }
    val v = expr()
    if (pos != s.length) null else v
}.getOrNull()

// ================================================================== settings

private val settingsPages = listOf(
    "Connections" to listOf("Wi-Fi", "Bluetooth", "Airplane mode", "NFC and contactless payments", "Mobile hotspot"),
    "Sounds and vibration" to listOf("Silent", "Vibrate while ringing", "Touch sounds", "Dialing keypad tone"),
    "Notifications" to listOf("Show notification icons", "Do not disturb", "Show badges"),
    "Display" to listOf("Dark mode", "Adaptive brightness", "Eye comfort shield", "Edge panels"),
    "Battery" to listOf("Power saving", "Adaptive battery", "Show battery percentage"),
    "Wallpaper and style" to listOf("Color palette", "Apply palette to app icons"),
    "Accounts and backup" to listOf("Auto sync data", "Back up data"),
    "General management" to listOf("Auto restart", "Show keyboard button"),
    "About phone" to emptyList(),
)

@Composable
fun SettingsApp(samsung: Boolean) {
    val nav = rememberNavStack<Int>(-1)
    val data = fakeData()
    NavHost(nav) { page ->
        if (page < 0) {
            LazyColumn(Modifier.fillMaxSize()) {
                item { if (samsung) com.duressunlock.decoy.OneUiHeader("Settings") else LargeTitle("Settings") }
                item {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
                            .background(com.duressunlock.decoy.oneUiCard()).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(data.ownerName, 0xFF5C6BC0.toInt(), size = 52.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(data.ownerName, fontWeight = FontWeight.Medium)
                            Text("Account", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item {
                    Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(14.dp)) {
                        Icon(Icons.Outlined.Search, null)
                        Spacer(Modifier.width(10.dp))
                        Text("Search settings", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // One UI groups the entries into rounded cards.
                settingsPages.indices.chunked(3).forEach { group ->
                    item {
                        com.duressunlock.decoy.OneUiCard {
                            group.forEach { i ->
                                ListRow(settingsPages[i].first, settingsPages[i].second.take(3).joinToString("  •  ").ifEmpty { "Status • Software information" }, onClick = { nav.push(i) })
                            }
                        }
                    }
                }
            }
        } else {
            val (title, toggles) = settingsPages[page]
            val state = remember { mutableStateMapOf<String, Boolean>() }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                AppTopBar(title, onBack = { nav.pop() })
                if (toggles.isEmpty()) {
                    ListRow("Phone name", "Galaxy")
                    ListRow("Phone number", data.ownerPhone.let { com.duressunlock.data.formatPhone(it) })
                    ListRow("Model name", android.os.Build.MODEL)
                    ListRow("Android version", android.os.Build.VERSION.RELEASE)
                }
                toggles.forEachIndexed { i, t ->
                    ListRow(t, trailing = {
                        Switch(checked = state[t] ?: (i % 2 == 0), onCheckedChange = { state[t] = it })
                    })
                }
            }
        }
    }
}

// ================================================================== notes

@Composable
fun NotesApp(label: String, samsung: Boolean) {
    val nav = rememberNavStack<Long?>(null)
    val ctx = LocalContext.current
    val data = fakeData()
    NavHost(nav) { id ->
        if (id == null) {
            Box(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        if (samsung) com.duressunlock.decoy.OneUiHeader(label.ifBlank { "Notes" }, "${data.notes.size} notes") {
                            com.duressunlock.decoy.OneUiAction(Icons.Outlined.Search, "Search"); com.duressunlock.decoy.OneUiAction(Icons.Outlined.MoreVert, "More")
                        } else com.duressunlock.decoy.GoogleSearchBar("Search your notes", Icons.Outlined.Menu, data.ownerName)
                    }
                    items(data.notes.sortedByDescending { it.time }, key = { it.id }) { n ->
                        Column(
                            Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                .background(if (samsung) com.duressunlock.decoy.oneUiCard() else MaterialTheme.colorScheme.surfaceContainer).clickable { nav.push(n.id) }.padding(16.dp),
                        ) {
                            Text(n.title.ifEmpty { "Untitled" }, fontWeight = FontWeight.Medium)
                            Text(n.body, maxLines = 3, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(TimeFmt.list(ctx, n.time), fontSize = 12.sp, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
                FloatingActionButton(
                    onClick = {
                        val n = Note(Ids.next(), "", "", System.currentTimeMillis())
                        FakeRepo.update { d -> d.copy(notes = listOf(n) + d.notes) }
                        nav.push(n.id)
                    },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
                ) { Icon(Icons.Outlined.Add, "New note") }
            }
        } else {
            NoteEditor(id, onBack = { nav.pop() })
        }
    }
}

@Composable
private fun NoteEditor(id: Long, onBack: () -> Unit) {
    val data = fakeData()
    val note = data.notes.firstOrNull { it.id == id } ?: return
    fun save(title: String = note.title, body: String = note.body) = FakeRepo.update { d ->
        d.copy(notes = d.notes.map { if (it.id == id) it.copy(title = title, body = body, time = System.currentTimeMillis()) else it })
    }
    Column(Modifier.fillMaxSize()) {
        AppTopBar("", onBack = {
            if (note.title.isBlank() && note.body.isBlank()) FakeRepo.update { d -> d.copy(notes = d.notes.filterNot { it.id == id }) }
            onBack()
        })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            FakeTextField(note.title, { save(title = it) }, placeholder = "Title", textStyle = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            FakeTextField(
                note.body, { save(body = it) }, placeholder = "Note", singleLine = false,
                autoFocus = note.body.isEmpty() && note.title.isEmpty(),
                modifier = Modifier.fillMaxWidth().height(400.dp).padding(vertical = 8.dp),
            )
        }
    }
}

// ================================================================== everything else

/** Apps we don't mock: splash, spinner, then a believable connection error. */
@Composable
fun StubApp(app: DecoyApp) {
    var attempt by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(attempt) {
        loading = true
        delay(2200)
        loading = false
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        AppIconImage(app, 72.dp)
        Spacer(Modifier.height(28.dp))
        if (loading) {
            CircularProgressIndicator(Modifier.size(32.dp))
        } else {
            Icon(Icons.Outlined.WifiOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Text("Couldn't connect", fontSize = 20.sp)
            Text(
                "Check your connection and try again.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 40.dp, vertical = 8.dp),
            )
            OutlinedButton(onClick = { attempt++ }) { Text("Retry") }
        }
    }
}

