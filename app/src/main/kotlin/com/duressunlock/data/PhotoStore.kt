package com.duressunlock.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Real image files shown in the decoy gallery: pictures taken with the decoy camera and
 * real photos the user picked in settings. All are private copies in filesDir, so the
 * decoy never reads the real gallery and deleting one in the decoy deletes only the copy.
 */
object PhotoStore {
    private lateinit var dir: File

    fun init(context: Context) {
        dir = File(context.filesDir, "decoy_photos").apply { mkdirs() }
    }

    fun newFile(id: Long): File = File(dir, "$id.jpg")

    /** Copy picked images in. Returns the new Photo entries (dated from EXIF when present). */
    fun import(context: Context, uris: List<Uri>): List<Photo> = uris.mapNotNull { uri ->
        runCatching {
            val id = Ids.next()
            val out = newFile(id)
            context.contentResolver.openInputStream(uri)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
            Photo(id, 0L, takenAt(out) ?: System.currentTimeMillis(), out.absolutePath, imported = true)
        }.getOrNull()
    }

    fun delete(photo: Photo) {
        photo.file?.let { File(it).delete() }
        cache.snapshot().keys.filter { it.startsWith("${photo.file}@") }.forEach { cache.remove(it) }
    }

    fun deleteAll(photos: List<Photo>) = photos.forEach(::delete)

    private fun takenAt(f: File): Long? = runCatching {
        val exif = ExifInterface(f.absolutePath)
        val s = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
        s?.let { SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(it)?.time }
    }.getOrNull()

    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun cached(path: String, maxPx: Int): Bitmap? = cache.get("$path@$maxPx")

    /** Decode downsampled to about [maxPx] on the long edge, upright per EXIF. Call off the main thread. */
    fun load(path: String, maxPx: Int): Bitmap? {
        cache.get("$path@$maxPx")?.let { return it }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        var bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val rotation = runCatching {
            when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (rotation != 0f) {
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
        }
        cache.put("$path@$maxPx", bmp)
        return bmp
    }
}
