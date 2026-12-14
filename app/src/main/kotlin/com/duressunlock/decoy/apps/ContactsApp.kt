package com.duressunlock.decoy.apps

import com.duressunlock.decoy.GoogleSearchBar
import com.duressunlock.decoy.OneUiAction
import com.duressunlock.decoy.OneUiCard
import com.duressunlock.decoy.OneUiGroupLabel
import com.duressunlock.decoy.OneUiHeader
import com.duressunlock.decoy.oneUiCard
import androidx.compose.material.icons.outlined.MoreVert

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duressunlock.data.Contact
import com.duressunlock.data.FakeRepo
import com.duressunlock.data.Ids
import com.duressunlock.data.formatPhone
import com.duressunlock.decoy.AppTopBar
import com.duressunlock.decoy.Avatar
import com.duressunlock.decoy.FakeTextField
import com.duressunlock.decoy.KbType
import com.duressunlock.decoy.LargeTitle
import com.duressunlock.decoy.ListRow
import com.duressunlock.decoy.NavHost
import com.duressunlock.decoy.SectionHeader
import com.duressunlock.decoy.rememberNavStack

private sealed interface ContactScreen {
    data object List : ContactScreen
    data class Detail(val id: Long) : ContactScreen
    data class Edit(val id: Long?) : ContactScreen
    data class Call(val number: String) : ContactScreen
    data class Thread(val number: String) : ContactScreen
}

@Composable
fun ContactsApp(samsung: Boolean) {
    val nav = rememberNavStack<ContactScreen>(ContactScreen.List)
    NavHost(nav) { s ->
        when (s) {
            ContactScreen.List -> ContactList(
                onOpen = { nav.push(ContactScreen.Detail(it)) },
                onAdd = { nav.push(ContactScreen.Edit(null)) },
                showMe = true,
                samsung = samsung,
            )
            is ContactScreen.Detail -> ContactDetail(
                id = s.id,
                onBack = { nav.pop() },
                onCall = { nav.push(ContactScreen.Call(it)) },
                onMessage = { nav.push(ContactScreen.Thread(it)) },
                onEdit = { nav.push(ContactScreen.Edit(s.id)) },
            )
            is ContactScreen.Edit -> ContactEditor(s.id, "", onDone = { nav.pop() })
            is ContactScreen.Call -> InCallScreen(s.number, onEnd = { nav.pop() })
            is ContactScreen.Thread -> ThreadScreen(s.number, onBack = { nav.pop() }, onCall = { nav.push(ContactScreen.Call(it)) })
        }
    }
}

@Composable
fun ContactList(
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    showMe: Boolean,
    samsung: Boolean = true,
    title: String = "Contacts",
    showFab: Boolean = true,
) {
    val data = fakeData()
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    val digits = query.filter { c -> c.isDigit() }
    val contacts = data.contacts
        .filter { query.isBlank() || it.name.contains(query, true) || (digits.isNotEmpty() && it.phone.contains(digits)) }
        .sortedBy { it.name.lowercase() }
    val favorites = contacts.filter { it.favorite }
    val byLetter = contacts.groupBy { it.name.firstOrNull()?.uppercaseChar()?.takeIf { ch -> ch.isLetter() } ?: '#' }

    @Composable
    fun searchField() {
        Row(
            Modifier.fillMaxWidth().padding(16.dp).height(56.dp).clip(CircleShape)
                .background(if (samsung) oneUiCard() else MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null)
            Spacer(Modifier.size(12.dp))
            FakeTextField(query, { query = it }, placeholder = "Search contacts", autoFocus = true, modifier = Modifier.weight(1f))
        }
    }

    if (samsung) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                if (searching) searchField()
                else OneUiHeader(title, "${data.contacts.size} contacts with phone numbers") {
                    OneUiAction(Icons.Outlined.Add, "Add contact", onAdd)
                    OneUiAction(Icons.Outlined.Search, "Search") { searching = true }
                    OneUiAction(Icons.Outlined.MoreVert, "More")
                }
            }
            if (showMe && query.isBlank() && data.ownerName.isNotEmpty()) {
                item {
                    OneUiCard {
                        ListRow(data.ownerName, "My profile", leading = { Avatar(data.ownerName, 0xFF5C6BC0.toInt(), size = 52.dp) })
                    }
                }
            }
            if (favorites.isNotEmpty() && query.isBlank()) {
                item { OneUiGroupLabel("Favorites") }
                item { OneUiCard { favorites.forEach { c -> ListRow(c.name, leading = { Avatar(c.name, c.color) }, onClick = { onOpen(c.id) }) } } }
            }
            byLetter.forEach { (letter, list) ->
                item(key = "h$letter") { OneUiGroupLabel(letter.toString()) }
                item(key = "g$letter") {
                    OneUiCard { list.forEach { c -> ListRow(c.name, leading = { Avatar(c.name, c.color) }, onClick = { onOpen(c.id) }) } }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        return
    }

    // Google Contacts: search pill with avatar, letters in a column on the left, "+" FAB.
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                if (searching) searchField()
                else GoogleSearchBar("Search contacts", Icons.Outlined.Search, data.ownerName, onClick = { searching = true })
            }
            if (favorites.isNotEmpty() && query.isBlank()) {
                item { SectionHeader("Favorites") }
                items(favorites, key = { "f${it.id}" }) { c ->
                    ListRow(c.name, leading = { Avatar(c.name, c.color, size = 40.dp) }, onClick = { onOpen(c.id) })
                }
            }
            byLetter.forEach { (letter, list) ->
                list.forEachIndexed { i, c ->
                    item(key = c.id) {
                        Row(Modifier.fillMaxWidth().clickable { onOpen(c.id) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (i == 0) letter.toString() else "",
                                color = MaterialTheme.colorScheme.primary, fontSize = 16.sp,
                                modifier = Modifier.size(width = 52.dp, height = 24.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            Avatar(c.name, c.color, size = 40.dp)
                            Spacer(Modifier.size(16.dp))
                            Text(c.name, fontSize = 16.sp)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(96.dp)) }
        }
        if (showFab) {
            FloatingActionButton(
                onClick = onAdd,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            ) { Icon(Icons.Outlined.Add, "Create contact") }
        }
    }
}
@Composable
fun ContactDetail(
    id: Long,
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onMessage: (String) -> Unit,
    onEdit: () -> Unit,
) {
    val data = fakeData()
    val c = data.contacts.firstOrNull { it.id == id }
    if (c == null) {
        Column { AppTopBar("", onBack = onBack) }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        AppTopBar("", onBack = onBack) {
            IconButton(onClick = {
                FakeRepo.update { d -> d.copy(contacts = d.contacts.map { if (it.id == id) it.copy(favorite = !it.favorite) else it }) }
            }) { Icon(if (c.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder, "Favorite") }
            IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, "Edit") }
            IconButton(onClick = {
                FakeRepo.update { d -> d.copy(contacts = d.contacts.filterNot { it.id == id }) }
                onBack()
            }) { Icon(Icons.Outlined.Delete, "Delete") }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(12.dp))
            Avatar(c.name, c.color, size = 110.dp)
            Spacer(Modifier.height(16.dp))
            Text(c.name, fontSize = 28.sp)
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                RoundAction(Icons.Filled.Call, "Call") { onCall(c.phone) }
                RoundAction(Icons.Outlined.Chat, "Message") { onMessage(c.phone) }
                RoundAction(Icons.Outlined.Videocam, "Video") { onCall(c.phone) }
            }
        }
        Spacer(Modifier.height(20.dp))
        Column(
            Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            ListRow(formatPhone(c.phone), "Mobile", leading = { Icon(Icons.Outlined.Phone, null) }, onClick = { onCall(c.phone) })
            if (c.email.isNotEmpty()) ListRow(c.email, "Email", leading = { Icon(Icons.Outlined.Email, null) })
            if (c.company.isNotEmpty()) ListRow(c.company, "Company", leading = { Icon(Icons.Outlined.Business, null) })
        }
    }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 13.sp)
    }
}

/** Add / edit a contact. Saving writes it to the fake data permanently. */
@Composable
fun ContactEditor(id: Long?, prefillPhone: String, onDone: () -> Unit) {
    val data = fakeData()
    val existing = id?.let { i -> data.contacts.firstOrNull { it.id == i } }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var phone by rememberSaveable { mutableStateOf(existing?.phone ?: prefillPhone) }
    var email by rememberSaveable { mutableStateOf(existing?.email ?: "") }
    var company by rememberSaveable { mutableStateOf(existing?.company ?: "") }
    val canSave = name.isNotBlank() || phone.isNotBlank()

    fun save() {
        if (!canSave) return
        FakeRepo.update { d ->
            if (existing != null) {
                d.copy(contacts = d.contacts.map {
                    if (it.id == existing.id) it.copy(name = name.trim().ifEmpty { phone }, phone = phone, email = email.trim(), company = company.trim()) else it
                })
            } else {
                val colors = listOf(0xFF5C6BC0, 0xFF26A69A, 0xFFEF5350, 0xFFAB47BC, 0xFFFFA726, 0xFF42A5F5).map { it.toInt() }
                d.copy(contacts = d.contacts + Contact(
                    id = Ids.next(),
                    name = name.trim().ifEmpty { formatPhone(phone) },
                    phone = phone,
                    email = email.trim(),
                    company = company.trim(),
                    color = colors.random(),
                ))
            }
        }
        onDone()
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDone) { Text("Cancel") }
            Text(
                if (existing == null) "New contact" else "Edit contact",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            TextButton(onClick = { save() }, enabled = canSave) { Text("Save") }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Avatar(name.ifEmpty { null }, 0xFF78909C.toInt(), size = 96.dp) }
            Spacer(Modifier.height(20.dp))
            EditField("Name", name, { name = it }, autoFocus = existing == null && prefillPhone.isEmpty())
            EditField("Phone", phone, { phone = it }, type = KbType.PHONE)
            EditField("Email", email, { email = it })
            EditField("Company", company, { company = it })
        }
    }
}

@Composable
private fun EditField(label: String, value: String, onChange: (String) -> Unit, type: KbType = KbType.TEXT, autoFocus: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            FakeTextField(value, onChange, placeholder = label, type = type, autoFocus = autoFocus, modifier = Modifier.fillMaxWidth())
        }
    }
}
