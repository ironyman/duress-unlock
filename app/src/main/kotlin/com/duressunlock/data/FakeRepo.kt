package com.duressunlock.data

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import java.io.File
import java.util.concurrent.Executors

/**
 * Process-wide store for the decoy launcher's fake data. Every mutation made inside the
 * mock apps (sent messages, dialled numbers, new contacts, notes...) is written straight
 * back to disk so it is still there the next time the decoy opens.
 */
object FakeRepo {
    private const val TAG = "FakeRepo"
    private val gson = Gson()
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var file: File
    private lateinit var appCtx: Context

    private val _state = MutableStateFlow(FakeData())
    val state: StateFlow<FakeData> = _state.asStateFlow()

    fun init(context: Context) {
        appCtx = context.applicationContext
        file = File(context.filesDir, "fake_data.json")
        PhotoStore.init(context)
        _state.value = load()
    }

    fun update(transform: (FakeData) -> FakeData) {
        val next = _state.updateAndGet(transform)
        save(next)
    }

    fun regenerate() {
        // Real pictures (decoy camera shots and imported photos) survive a regenerate.
        val real = _state.value.photos.filter { it.file != null }
        val gen = FakeDataGenerator.generate(ownerName = com.duressunlock.Prefs(appCtx).ownerName)
        val data = gen.copy(photos = (real + gen.photos).sortedByDescending { it.time })
        _state.value = data
        save(data)
    }

    /** Wipe fake data. Imported real photos are a setting, so they are kept; camera shots go. */
    fun clear() {
        val (keep, drop) = _state.value.photos.filter { it.file != null }.partition { it.imported }
        PhotoStore.deleteAll(drop)
        val data = FakeData(photos = keep)
        _state.value = data
        save(data)
    }

    /**
     * The user's name changed in settings: rename the owner profile and swap the old first
     * name for the new one in generated messages and email ("Hey Emma" -> "Hey Sam").
     * Blank = back to a random name.
     */
    fun setOwnerName(name: String) {
        val d = _state.value
        if (d.isEmpty) return     // generated with the name when the decoy first opens
        val new = name.trim().ifEmpty { FakeDataGenerator.randomOwnerName() }
        val oldFirst = FakeDataGenerator.firstNameOf(d.ownerName)
        val newFirst = FakeDataGenerator.firstNameOf(new)
        val re = if (oldFirst.isNotEmpty() && oldFirst != newFirst) Regex("\\b" + Regex.escape(oldFirst) + "\\b") else null
        fun fix(s: String) = re?.replace(s, Regex.escapeReplacement(newFirst)) ?: s
        update { cur ->
            cur.copy(
                ownerName = new,
                threads = cur.threads.map { t -> t.copy(messages = t.messages.map { it.copy(body = fix(it.body)) }) },
                emails = cur.emails.map { it.copy(body = fix(it.body)) },
            )
        }
    }

    fun addPhotos(photos: List<Photo>) = update { d -> d.copy(photos = (photos + d.photos).sortedByDescending { it.time }) }

    fun removeImported() {
        val imported = _state.value.photos.filter { it.imported }
        PhotoStore.deleteAll(imported)
        update { d -> d.copy(photos = d.photos.filterNot { it.imported }) }
    }

    fun deletePhoto(id: Long) {
        _state.value.photos.firstOrNull { it.id == id }?.let(PhotoStore::delete)
        update { d -> d.copy(photos = d.photos.filterNot { it.id == id }) }
    }

    /** Generate a data set the first time the decoy is opened, so it is never empty. */
    fun ensureData() {
        if (_state.value.isEmpty) regenerate()
    }

    private fun load(): FakeData {
        if (!file.exists()) return FakeData()
        return try {
            sanitize(gson.fromJson(file.readText(), FakeData::class.java) ?: FakeData())
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read fake data; starting fresh", t)
            FakeData()
        }
    }

    private fun save(data: FakeData) {
        val json = gson.toJson(data)
        io.execute {
            try {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(json)
                if (!tmp.renameTo(file)) {
                    file.delete()
                    tmp.renameTo(file)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Could not save fake data", t)
            }
        }
    }

    /** Gson bypasses Kotlin defaults, so lists missing from the JSON come back as null. */
    @Suppress("SENSELESS_COMPARISON", "USELESS_ELVIS")
    private fun sanitize(d: FakeData): FakeData = FakeData(
        ownerName = d.ownerName ?: "",
        ownerPhone = d.ownerPhone ?: "",
        contacts = d.contacts ?: emptyList(),
        threads = (d.threads ?: emptyList()).map { it.copy(messages = it.messages ?: emptyList()) },
        calls = d.calls ?: emptyList(),
        emails = d.emails ?: emptyList(),
        events = d.events ?: emptyList(),
        // Generated (procedural) photos from older versions are dropped: only real files.
        photos = (d.photos ?: emptyList()).filter { it.file != null },
        history = d.history ?: emptyList(),
        notes = d.notes ?: emptyList(),
        alarms = d.alarms ?: emptyList(),
    )
}
