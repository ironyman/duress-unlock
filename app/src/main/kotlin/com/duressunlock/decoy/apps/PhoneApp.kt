package com.duressunlock.decoy.apps

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.FloatingActionButton
import com.duressunlock.decoy.GoogleNavBar
import com.duressunlock.decoy.GoogleSearchBar
import com.duressunlock.decoy.OneUiAction
import com.duressunlock.decoy.OneUiCard
import com.duressunlock.decoy.OneUiGroupLabel
import com.duressunlock.decoy.OneUiHeader
import com.duressunlock.decoy.OneUiTabs
import com.duressunlock.decoy.SectionHeader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duressunlock.data.CallEntry
import com.duressunlock.data.FakeRepo
import com.duressunlock.data.Ids
import com.duressunlock.data.formatPhone
import com.duressunlock.decoy.AppTopBar
import com.duressunlock.decoy.Avatar
import com.duressunlock.decoy.DecoyBackHandler
import com.duressunlock.decoy.ListRow
import com.duressunlock.decoy.NavHost
import com.duressunlock.decoy.TimeFmt
import com.duressunlock.decoy.rememberNavStack
import kotlinx.coroutines.delay

private sealed interface PhoneScreen {
    data object Tabs : PhoneScreen
    data object Keypad : PhoneScreen
    data class Call(val number: String) : PhoneScreen
    data class Contact(val id: Long) : PhoneScreen
    data class Edit(val id: Long?, val prefillPhone: String) : PhoneScreen
    data class Thread(val number: String) : PhoneScreen
}

@Composable
fun PhoneApp(samsung: Boolean) {
    val nav = rememberNavStack<PhoneScreen>(PhoneScreen.Tabs)
    // Samsung Phone opens on the keypad; Google Phone opens on Recents with a dial-pad FAB.
    var tab by rememberSaveable { mutableIntStateOf(if (samsung) 0 else 1) }
    val call: (String) -> Unit = { nav.push(PhoneScreen.Call(it)) }
    NavHost(nav) { s ->
        when (s) {
            PhoneScreen.Tabs -> Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    if (samsung) {
                        when (tab) {
                            0 -> Keypad(onCall = call, onAdd = { nav.push(PhoneScreen.Edit(null, it)) })
                            1 -> RecentsList(samsung = true, onCall = call)
                            else -> ContactList(
                                samsung = true,
                                title = "Phone",
                                onOpen = { nav.push(PhoneScreen.Contact(it)) },
                                onAdd = { nav.push(PhoneScreen.Edit(null, "")) },
                                showMe = false,
                            )
                        }
                    } else {
                        when (tab) {
                            0 -> FavoritesGrid(onCall = call)
                            1 -> RecentsList(samsung = false, onCall = call)
                            else -> ContactList(
                                samsung = false,
                                title = "Contacts",
                                onOpen = { nav.push(PhoneScreen.Contact(it)) },
                                onAdd = { nav.push(PhoneScreen.Edit(null, "")) },
                                showMe = false,
                                showFab = false,
                            )
                        }
                        FloatingActionButton(
                            onClick = { nav.push(PhoneScreen.Keypad) },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).size(56.dp),
                        ) { Icon(Icons.Outlined.Dialpad, "Keypad") }
                    }
                }
                if (samsung) {
                    OneUiTabs(listOf("Keypad", "Recents", "Contacts"), tab) { tab = it }
                } else {
                    GoogleNavBar(
                        listOf("Favorites" to Icons.Outlined.StarOutline, "Recents" to Icons.Outlined.Schedule, "Contacts" to Icons.Outlined.People),
                        tab,
                    ) { tab = it }
                }
            }
            PhoneScreen.Keypad -> Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                AppTopBar("", onBack = { nav.pop() })
                Box(Modifier.weight(1f)) { Keypad(onCall = call, onAdd = { nav.push(PhoneScreen.Edit(null, it)) }) }
            }
            is PhoneScreen.Call -> InCallScreen(s.number, onEnd = { nav.pop() })
            is PhoneScreen.Contact -> ContactDetail(
                id = s.id,
                onBack = { nav.pop() },
                onCall = { nav.push(PhoneScreen.Call(it)) },
                onMessage = { nav.push(PhoneScreen.Thread(it)) },
                onEdit = { nav.push(PhoneScreen.Edit(s.id, "")) },
            )
            is PhoneScreen.Edit -> ContactEditor(s.id, s.prefillPhone, onDone = { nav.pop() })
            is PhoneScreen.Thread -> ThreadScreen(s.number, onBack = { nav.pop() }, onCall = { nav.push(PhoneScreen.Call(it)) })
        }
    }
}

@Composable
private fun Keypad(onCall: (String) -> Unit, onAdd: (String) -> Unit) {
    var number by rememberSaveable { mutableStateOf("") }
    val data = fakeData()
    val match = if (number.length >= 3) data.contactFor(number) ?: data.contacts.firstOrNull { it.phone.contains(number.filter { c -> c.isDigit() }) } else null
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Text(
            if (number.isEmpty()) "" else formatPhone(number),
            fontSize = 34.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        )
        Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
            if (match != null) {
                Text(match.name, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable { number = match.phone })
            } else if (number.isNotEmpty()) {
                Row(Modifier.clickable { onAdd(number) }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.PersonAdd, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Add to Contacts", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        val keys = listOf(
            "1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO",
            "7" to "PQRS", "8" to "TUV", "9" to "WXYZ", "*" to "", "0" to "+", "#" to "",
        )
        keys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 36.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { (d, letters) ->
                    Column(
                        Modifier.size(84.dp, 68.dp).clip(CircleShape).clickable { if (number.length < 20) number += d },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(d, fontSize = 30.sp)
                        // Always reserve the letters line so 1 / * / # line up with the rest.
                        Text(letters.ifEmpty { " " }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(84.dp, 64.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Videocam, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(
                Modifier.size(68.dp).clip(CircleShape).background(Color(0xFF2DBE60)).clickable {
                    if (number.isNotEmpty()) onCall(number)
                    else data.calls.firstOrNull { it.type == CallEntry.CALL_OUT }?.let { number = it.number }
                },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Call, "Call", tint = Color.White, modifier = Modifier.size(30.dp)) }
            Box(
                Modifier.size(84.dp, 64.dp).clip(CircleShape).clickable(enabled = number.isNotEmpty()) { number = number.dropLast(1) },
                contentAlignment = Alignment.Center,
            ) {
                if (number.isNotEmpty()) Icon(Icons.Outlined.Backspace, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun FavoritesGrid(onCall: (String) -> Unit) {
    val data = fakeData()
    val favs = data.contacts.filter { it.favorite }.ifEmpty { data.contacts.take(6) }
    Column(Modifier.fillMaxSize()) {
        GoogleSearchBar("Search contacts", Icons.Outlined.Search, data.ownerName)
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
        ) {
            items(favs.size) { i ->
                val c = favs[i]
                Column(
                    Modifier.padding(8.dp).clip(RoundedCornerShape(16.dp)).clickable { onCall(c.phone) }.padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Avatar(c.name, c.color, size = 72.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(c.name.substringBefore(' '), maxLines = 1)
                    Text("Mobile", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun RecentsList(samsung: Boolean, onCall: (String) -> Unit) {
    val ctx = LocalContext.current
    val data = fakeData()
    val calls = data.calls.sortedByDescending { it.time }
    val byDay = calls.groupBy { TimeFmt.dayHeader(it.time) }

    @Composable
    fun row(c: CallEntry) {
        val contact = data.contactFor(c.number)
        val (icon, tint) = when (c.type) {
            CallEntry.CALL_IN -> Icons.AutoMirrored.Filled.CallReceived to Color(0xFF2E7D32)
            CallEntry.CALL_OUT -> Icons.AutoMirrored.Filled.CallMade to Color(0xFF1E88E5)
            else -> Icons.AutoMirrored.Filled.CallMissed to Color(0xFFE53935)
        }
        ListRow(
            title = contact?.name ?: formatPhone(c.number),
            subtitle = if (contact != null) "Mobile · ${TimeFmt.clock(ctx, c.time)}" else TimeFmt.clock(ctx, c.time),
            leading = { Avatar(contact?.name, contact?.color ?: 0) },
            trailing = {
                if (samsung) Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
                else Icon(Icons.Filled.Call, "Call", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            onClick = { onCall(c.number) },
        )
    }

    if (samsung) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { OneUiHeader("Phone") { OneUiAction(Icons.Outlined.Search, "Search"); OneUiAction(Icons.Outlined.MoreVert, "More") } }
            byDay.forEach { (day, list) ->
                item(key = "h$day") { OneUiGroupLabel(day) }
                item(key = "c$day") { OneUiCard { list.forEach { row(it) } } }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        GoogleSearchBar("Search contacts", Icons.Outlined.Search, data.ownerName)
        LazyColumn(Modifier.fillMaxSize()) {
            byDay.forEach { (day, list) ->
                item(key = "h$day") { SectionHeader(day) }
                items(list, key = { it.id }) { row(it) }
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
    }
}

/**
 * Pretend outgoing call. Nothing is dialled: it rings for a while, then "fails" and is
 * written to the fake call log.
 */
@Composable
fun InCallScreen(number: String, onEnd: () -> Unit) {
    val data = fakeData()
    val contact = data.contactFor(number)
    var status by remember { mutableStateOf("Calling…") }
    var ended by remember { mutableStateOf(false) }
    val logged = remember { mutableStateOf(false) }

    fun log() {
        if (logged.value) return
        logged.value = true
        FakeRepo.update { d ->
            d.copy(calls = listOf(CallEntry(Ids.next(), number, System.currentTimeMillis(), CallEntry.CALL_OUT, 0)) + d.calls)
        }
    }

    fun hangUp() {
        if (ended) return
        ended = true
        status = "Call ended"
        log()
    }

    DecoyBackHandler { hangUp(); onEnd() }

    LaunchedEffect(Unit) {
        delay(9000 + (number.hashCode() and 0xFFF).toLong())
        if (!ended) {
            status = "No answer"
            hangUp()
        }
    }
    LaunchedEffect(ended) {
        if (ended) {
            delay(1600)
            onEnd()
        }
    }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0F1A2A)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(80.dp))
        Text(status, color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp)
        Spacer(Modifier.height(16.dp))
        Text(contact?.name ?: formatPhone(number), color = Color.White, fontSize = 32.sp, textAlign = TextAlign.Center)
        if (contact != null) Text("Mobile ${formatPhone(number)}", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp)
        Spacer(Modifier.height(40.dp))
        Avatar(contact?.name, contact?.color ?: 0, size = 110.dp)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            CallAction(Icons.AutoMirrored.Outlined.VolumeUp, "Speaker")
            CallAction(Icons.Outlined.MicOff, "Mute")
            CallAction(Icons.Outlined.Dialpad, "Keypad")
            CallAction(Icons.Outlined.Pause, "Hold")
        }
        Spacer(Modifier.height(48.dp))
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(Color(0xFFE53935)).clickable { hangUp() },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.CallEnd, "End call", tint = Color.White, modifier = Modifier.size(32.dp)) }
        Spacer(Modifier.height(56.dp))
    }
}

@Composable
private fun CallAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    var on by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(56.dp).clip(CircleShape)
                .background(if (on) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.12f))
                .clickable { on = !on },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = if (on) Color(0xFF0F1A2A) else Color.White) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
    }
}
