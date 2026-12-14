package com.duressunlock.decoy.apps

import com.duressunlock.decoy.GoogleTopBar
import com.duressunlock.decoy.OneUiAction
import com.duressunlock.decoy.OneUiHeader
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.ui.graphics.Color

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duressunlock.data.FakeRepo
import com.duressunlock.data.Ids
import com.duressunlock.data.Msg
import com.duressunlock.data.MsgThread
import com.duressunlock.data.formatPhone
import com.duressunlock.data.phoneKey
import com.duressunlock.decoy.AppTopBar
import com.duressunlock.decoy.Avatar
import com.duressunlock.decoy.FakeTextField
import com.duressunlock.decoy.KbType
import com.duressunlock.decoy.ListRow
import com.duressunlock.decoy.NavHost
import com.duressunlock.decoy.TimeFmt
import com.duressunlock.decoy.rememberNavStack

private sealed interface MsgScreen {
    data object List : MsgScreen
    data object New : MsgScreen
    data class Thread(val number: String) : MsgScreen
    data class Call(val number: String) : MsgScreen
}

@Composable
fun MessagesApp(samsung: Boolean) {
    val nav = rememberNavStack<MsgScreen>(MsgScreen.List)
    NavHost(nav) { s ->
        when (s) {
            MsgScreen.List -> ConversationList(
                samsung = samsung,
                onOpen = { nav.push(MsgScreen.Thread(it)) },
                onNew = { nav.push(MsgScreen.New) },
            )
            MsgScreen.New -> NewConversation(onPick = { nav.replace(MsgScreen.Thread(it)) }, onBack = { nav.pop() })
            is MsgScreen.Thread -> ThreadScreen(s.number, onBack = { nav.pop() }, onCall = { nav.push(MsgScreen.Call(it)) })
            is MsgScreen.Call -> InCallScreen(s.number, onEnd = { nav.pop() })
        }
    }
}

@Composable
private fun ConversationList(samsung: Boolean, onOpen: (String) -> Unit, onNew: () -> Unit) {
    val ctx = LocalContext.current
    val data = fakeData()
    val threads = data.threads.filter { it.messages.isNotEmpty() }.sortedByDescending { it.last?.time ?: 0 }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (!samsung) {
                GoogleTopBar("Messages", data.ownerName) {
                    IconButton(onClick = {}) { Icon(Icons.Outlined.Search, "Search") }
                }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                if (samsung) {
                    item {
                        val unread = threads.sumOf { it.unread }
                        OneUiHeader("Messages", if (unread > 0) "$unread unread messages" else null) {
                            OneUiAction(Icons.Outlined.Search, "Search")
                            OneUiAction(Icons.Outlined.MoreVert, "More")
                        }
                    }
                }
                items(threads, key = { it.id }) { t ->
                    val contact = data.contactFor(t.address)
                    val last = t.last
                    val unread = t.unread > 0
                    ListRow(
                        title = contact?.name ?: formatPhone(t.address),
                        subtitle = last?.let { (if (it.outgoing) "You: " else "") + it.body.replace('\n', ' ') },
                        leading = { Avatar(contact?.name, contact?.color ?: 0, size = 48.dp) },
                        trailing = {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    last?.let { TimeFmt.list(ctx, it.time) } ?: "",
                                    fontSize = 12.sp,
                                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                                    color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (unread) {
                                    Box(
                                        Modifier.padding(top = 4.dp).size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center,
                                    ) { Text("${t.unread}", color = MaterialTheme.colorScheme.onPrimary, fontSize = 11.sp) }
                                }
                            }
                        },
                        bold = unread,
                        onClick = { onOpen(t.address) },
                    )
                }
            }
        }
        if (samsung) {
            androidx.compose.material3.FloatingActionButton(
                onClick = onNew,
                shape = CircleShape,
                containerColor = Color(0xFF3E91FF),
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
            ) { Icon(Icons.Outlined.Edit, "Compose") }
        } else {
            ExtendedFloatingActionButton(
                onClick = onNew,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = { Icon(Icons.Outlined.ChatBubbleOutline, null) },
                text = { Text("Start chat") },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }
}

@Composable
private fun NewConversation(onPick: (String) -> Unit, onBack: () -> Unit) {
    val data = fakeData()
    var query by rememberSaveable { mutableStateOf("") }
    val digits = query.filter { it.isDigit() }
    val matches = data.contacts.filter {
        query.isBlank() || it.name.contains(query, ignoreCase = true) || (digits.isNotEmpty() && it.phone.contains(digits))
    }
    Column(Modifier.fillMaxSize()) {
        AppTopBar("New conversation", onBack = onBack)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("To", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(16.dp))
            FakeTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Type a name, phone number",
                autoFocus = true,
                modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                onDone = { if (digits.length >= 3) onPick(digits) else matches.firstOrNull()?.let { onPick(it.phone) } },
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (digits.length >= 3 && matches.isEmpty()) {
                item {
                    ListRow(title = "Send to ${formatPhone(digits)}", leading = { Avatar(null, 0) }, onClick = { onPick(digits) })
                }
            }
            items(matches, key = { it.id }) { c ->
                ListRow(
                    title = c.name, subtitle = formatPhone(c.phone),
                    leading = { Avatar(c.name, c.color) },
                    onClick = { onPick(c.phone) },
                )
            }
        }
    }
}

/** A conversation. Sent messages are stored in the fake data and survive restarts. */
@Composable
fun ThreadScreen(number: String, onBack: () -> Unit, onCall: (String) -> Unit) {
    val ctx = LocalContext.current
    val data = fakeData()
    val contact = data.contactFor(number)
    val thread = data.threadFor(number)
    val messages = thread?.messages?.sortedBy { it.time } ?: emptyList()
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(thread?.id) {
        if (thread != null && thread.unread > 0) {
            FakeRepo.update { d ->
                d.copy(threads = d.threads.map { t ->
                    if (t.id == thread.id) t.copy(messages = t.messages.map { it.copy(read = true) }) else t
                })
            }
        }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }

    fun send() {
        val body = draft.trim()
        if (body.isEmpty()) return
        draft = ""
        val msg = Msg(Ids.next(), body, System.currentTimeMillis(), outgoing = true, read = true)
        FakeRepo.update { d ->
            val key = phoneKey(number)
            val existing = d.threads.firstOrNull { phoneKey(it.address) == key }
            if (existing != null) {
                d.copy(threads = d.threads.map { if (it.id == existing.id) it.copy(messages = it.messages + msg) else it })
            } else {
                d.copy(threads = d.threads + MsgThread(Ids.next(), number, listOf(msg)))
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(contact?.name ?: formatPhone(number), onBack = onBack) {
            IconButton(onClick = { onCall(number) }) { Icon(Icons.Filled.Call, "Call") }
            IconButton(onClick = {}) { Icon(Icons.Outlined.MoreVert, "More") }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            var lastDay = ""
            messages.forEach { m ->
                val day = TimeFmt.dayHeader(m.time)
                if (day != lastDay) {
                    lastDay = day
                    item(key = "d${m.id}") {
                        Text(
                            day, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
                item(key = m.id) { Bubble(m, TimeFmt.clock(ctx, m.time)) }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.AddCircleOutline, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                FakeTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = "Text message",
                    singleLine = false,
                    enterIsSend = true,
                    modifier = Modifier.fillMaxWidth(),
                    onDone = { send() },
                )
            }
            IconButton(onClick = { send() }, enabled = draft.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@Composable
private fun Bubble(m: Msg, time: String) {
    val out = m.outgoing
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = if (out) Arrangement.End else Arrangement.Start,
    ) {
        Column(horizontalAlignment = if (out) Alignment.End else Alignment.Start) {
            Box(
                Modifier
                    .widthIn(max = 290.dp)
                    .clip(RoundedCornerShape(20.dp, 20.dp, if (out) 4.dp else 20.dp, if (out) 20.dp else 4.dp))
                    .background(if (out) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable { }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    m.body,
                    color = if (out) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                )
            }
            if (out) Text(time, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
        }
    }
}
