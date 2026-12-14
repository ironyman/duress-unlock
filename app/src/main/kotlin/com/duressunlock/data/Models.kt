package com.duressunlock.data

import java.util.concurrent.atomic.AtomicLong

data class FakeData(
    val ownerName: String = "",
    val ownerPhone: String = "",
    val contacts: List<Contact> = emptyList(),
    val threads: List<MsgThread> = emptyList(),
    val calls: List<CallEntry> = emptyList(),
    val emails: List<Email> = emptyList(),
    val events: List<CalEvent> = emptyList(),
    val photos: List<Photo> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val notes: List<Note> = emptyList(),
    val alarms: List<Alarm> = emptyList(),
) {
    val isEmpty: Boolean get() = contacts.isEmpty() && threads.isEmpty()

    fun contactFor(number: String): Contact? {
        val key = phoneKey(number)
        if (key.isEmpty()) return null
        return contacts.firstOrNull { phoneKey(it.phone) == key }
    }

    fun displayName(number: String): String = contactFor(number)?.name ?: formatPhone(number)

    fun threadFor(number: String): MsgThread? {
        val key = phoneKey(number)
        return threads.firstOrNull { phoneKey(it.address) == key }
    }
}

data class Contact(
    val id: Long,
    val name: String,
    val phone: String,
    val email: String = "",
    val company: String = "",
    val favorite: Boolean = false,
    val color: Int = 0,
)

data class MsgThread(
    val id: Long,
    val address: String,
    val messages: List<Msg>,
) {
    val last: Msg? get() = messages.maxByOrNull { it.time }
    val unread: Int get() = messages.count { !it.read && !it.outgoing }
}

data class Msg(
    val id: Long,
    val body: String,
    val time: Long,
    val outgoing: Boolean,
    val read: Boolean = true,
)

data class CallEntry(
    val id: Long,
    val number: String,
    val time: Long,
    /** CALL_IN / CALL_OUT / CALL_MISSED */
    val type: Int,
    val durationSec: Int,
) {
    companion object {
        const val CALL_IN = 1
        const val CALL_OUT = 2
        const val CALL_MISSED = 3
    }
}

data class Email(
    val id: Long,
    val fromName: String,
    val fromAddr: String,
    val subject: String,
    val body: String,
    val time: Long,
    val read: Boolean,
    val starred: Boolean = false,
)

data class CalEvent(
    val id: Long,
    val title: String,
    val start: Long,
    val end: Long,
    val location: String = "",
    val color: Int = 0,
)

/**
 * A gallery item. Generated ones are procedural art from [seed]; [file] points at a real
 * JPEG (decoy camera shot, or a real photo the user [imported] from settings).
 */
data class Photo(
    val id: Long,
    val seed: Long,
    val time: Long,
    val file: String? = null,
    val imported: Boolean = false,
)

data class HistoryEntry(val id: Long, val title: String, val url: String, val time: Long)

data class Note(val id: Long, val title: String, val body: String, val time: Long)

data class Alarm(
    val id: Long,
    val hour: Int,
    val minute: Int,
    val label: String,
    val enabled: Boolean,
    /** Bit 0 = Sunday ... bit 6 = Saturday. 0 = one-off. */
    val days: Int,
)

object Ids {
    private val counter = AtomicLong(System.currentTimeMillis() * 1000)
    fun next(): Long = counter.incrementAndGet()
}

fun phoneKey(number: String): String {
    val digits = number.filter { it.isDigit() }
    return if (digits.length > 10) digits.takeLast(10) else digits
}

fun formatPhone(number: String): String {
    val d = number.filter { it.isDigit() }
    return when {
        d.length == 10 -> "(${d.substring(0, 3)}) ${d.substring(3, 6)}-${d.substring(6)}"
        d.length == 11 && d.startsWith("1") -> "+1 (${d.substring(1, 4)}) ${d.substring(4, 7)}-${d.substring(7)}"
        d.length == 7 -> "${d.substring(0, 3)}-${d.substring(3)}"
        number.isBlank() -> "Unknown"
        else -> number
    }
}
