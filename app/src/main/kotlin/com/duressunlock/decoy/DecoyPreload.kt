package com.duressunlock.decoy

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.concurrent.Executors

/**
 * Everything the decoy's first frame needs: the app list (with real icons) and the
 * wallpaper. Loaded ahead of time by the service so the overlay appears fully drawn,
 * with no blank frame while icons load.
 */
object DecoyPreload {
    private val worker = Executors.newSingleThreadExecutor()

    @Volatile var apps: List<DecoyApp>? = null
        private set
    @Volatile var wallpaper: ImageBitmap? = null
        private set

    fun wallpaperFile(ctx: Context) = File(ctx.filesDir, "wallpaper_custom")

    /** Refresh in the background (cheap to call often). */
    fun warm(ctx: Context) {
        val app = ctx.applicationContext
        worker.execute { loadNow(app) }
    }

    /** Make sure both are loaded, then run [then] on the caller's handler thread. */
    fun ensure(ctx: Context, then: () -> Unit) {
        val app = ctx.applicationContext
        if (apps != null && wallpaper != null) { then(); return }
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        worker.execute {
            if (apps == null || wallpaper == null) loadNow(app)
            main.post(then)
        }
    }

    fun invalidateWallpaper() { wallpaper = null }

    private fun loadNow(ctx: Context) {
        runCatching { apps = AppCatalog.load(ctx) }
        runCatching { wallpaper = loadWallpaper(ctx) }
    }

    private fun loadWallpaper(ctx: Context): ImageBitmap {
        val dm = ctx.resources.displayMetrics
        val w = minOf(dm.widthPixels, dm.heightPixels)
        val h = maxOf(dm.widthPixels, dm.heightPixels)
        val custom = wallpaperFile(ctx)
        if (custom.exists()) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(custom.path, opts)
            var sample = 1
            while (opts.outWidth / (sample * 2) >= w && opts.outHeight / (sample * 2) >= h) sample *= 2
            BitmapFactory.decodeFile(custom.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?.let { return it.asImageBitmap() }
        }
        return drawHillWallpaper(w, h).asImageBitmap()
    }

    /** Original "green hill under a blue sky" wallpaper, drawn procedurally. */
    private fun drawHillWallpaper(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val horizon = h * 0.62f

        // Sky: deep blue at the top fading to pale blue at the horizon.
        p.shader = LinearGradient(0f, 0f, 0f, horizon, intArrayOf(0xFF1F5FC4.toInt(), 0xFF4A8FE0.toInt(), 0xFFA9D2F5.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

        // Soft clouds: clusters of radial blobs.
        fun cloud(cx: Float, cy: Float, s: Float) {
            val blobs = listOf(0f to 0f, -0.9f to 0.15f, 0.9f to 0.12f, -0.4f to -0.35f, 0.45f to -0.3f, 1.6f to 0.25f, -1.6f to 0.28f)
            for ((dx, dy) in blobs) {
                val x = cx + dx * s
                val y = cy + dy * s
                val r = s * 0.95f
                p.shader = RadialGradient(x, y, r, intArrayOf(0xEEFFFFFF.toInt(), 0x88FFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(x, y, r, p)
            }
        }
        cloud(w * 0.22f, h * 0.16f, w * 0.10f)
        cloud(w * 0.70f, h * 0.10f, w * 0.08f)
        cloud(w * 0.85f, h * 0.30f, w * 0.11f)
        cloud(w * 0.40f, h * 0.36f, w * 0.07f)

        // Back hill.
        val back = Path().apply {
            moveTo(0f, horizon + h * 0.02f)
            cubicTo(w * 0.35f, horizon - h * 0.05f, w * 0.7f, horizon - h * 0.02f, w.toFloat(), horizon - h * 0.04f)
            lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close()
        }
        p.shader = LinearGradient(0f, horizon - h * 0.05f, 0f, h.toFloat(), 0xFF5E9E3A.toInt(), 0xFF2F6A1E.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(back, p)

        // Front hill: one broad swell, lit from the upper left.
        val front = Path().apply {
            moveTo(0f, horizon + h * 0.10f)
            cubicTo(w * 0.25f, horizon - h * 0.08f, w * 0.62f, horizon - h * 0.06f, w.toFloat(), horizon + h * 0.08f)
            lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close()
        }
        p.shader = LinearGradient(w * 0.2f, horizon - h * 0.06f, w * 0.8f, h.toFloat(), intArrayOf(0xFF8CCB4E.toInt(), 0xFF5FA632.toInt(), 0xFF336F1C.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(front, p)
        return bmp
    }
}
