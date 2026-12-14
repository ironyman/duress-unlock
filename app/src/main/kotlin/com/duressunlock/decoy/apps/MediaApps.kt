package com.duressunlock.decoy.apps

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoLibrary

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duressunlock.data.FakeRepo
import com.duressunlock.data.Ids
import com.duressunlock.data.Photo
import com.duressunlock.data.PhotoStore
import com.duressunlock.decoy.LocalPassive
import com.duressunlock.decoy.AppTopBar
import com.duressunlock.decoy.NavHost
import com.duressunlock.decoy.rememberNavStack
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// ------------------------------------------------------------------ procedural photos

private val skies = listOf(
    listOf(Color(0xFF7EC8F2), Color(0xFFDDF1FB)),
    listOf(Color(0xFFFF9A62), Color(0xFFFFD9A0)),
    listOf(Color(0xFF2B3A67), Color(0xFFE88D72)),
    listOf(Color(0xFF9AD0EC), Color(0xFFF4F1DE)),
    listOf(Color(0xFF5B7DB1), Color(0xFFC6D8EE)),
    listOf(Color(0xFFB5838D), Color(0xFFFFCDB2)),
)
private val lands = listOf(
    listOf(Color(0xFF4F7A55), Color(0xFF2F5233), Color(0xFF1D3520)),
    listOf(Color(0xFF8C7C68), Color(0xFF5E5448), Color(0xFF3B342D)),
    listOf(Color(0xFF6C8EAD), Color(0xFF4A6B8A), Color(0xFF2E4A63)),
    listOf(Color(0xFFA3B18A), Color(0xFF588157), Color(0xFF3A5A40)),
)

/** A landscape-ish "photo" drawn deterministically from a seed. */
@Composable
fun PhotoArt(seed: Long, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = Random(seed)
        val sky = skies[r.nextInt(skies.size)]
        val land = lands[r.nextInt(lands.size)]
        drawRect(Brush.verticalGradient(sky))
        val w = size.width
        val h = size.height
        // Sun / moon.
        if (r.nextFloat() < 0.75f) {
            drawCircle(
                Color.White.copy(alpha = 0.85f),
                radius = w * (0.05f + r.nextFloat() * 0.06f),
                center = Offset(w * (0.15f + r.nextFloat() * 0.7f), h * (0.12f + r.nextFloat() * 0.25f)),
            )
        }
        // Clouds.
        repeat(r.nextInt(0, 4)) {
            val cx = w * r.nextFloat()
            val cy = h * (0.08f + r.nextFloat() * 0.3f)
            val cr = w * (0.04f + r.nextFloat() * 0.05f)
            for (k in 0..2) drawCircle(Color.White.copy(alpha = 0.55f), cr * (1f - k * 0.15f), Offset(cx + k * cr * 0.9f, cy + (k % 2) * cr * 0.2f))
        }
        // Hills, back to front.
        land.forEachIndexed { i, color ->
            val base = h * (0.45f + i * 0.14f + r.nextFloat() * 0.06f)
            val amp = h * (0.04f + r.nextFloat() * 0.08f)
            val freq = 1f + r.nextFloat() * 2.5f
            val phase = r.nextFloat() * 6f
            val path = Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w) {
                    lineTo(x, base - amp * sin((x / w) * freq * PI.toFloat() + phase) - amp * 0.3f * sin((x / w) * freq * 5f + phase))
                    x += w / 40f
                }
                lineTo(w, h)
                close()
            }
            drawPath(path, color)
        }
        // Optional lake.
        if (r.nextFloat() < 0.35f) {
            drawRect(
                Brush.verticalGradient(listOf(lerp(sky[0], Color(0xFF1B4965), 0.5f), Color(0xFF1B4965))),
                topLeft = Offset(0f, h * 0.82f),
            )
        }
    }
}

// ------------------------------------------------------------------ gallery

private sealed interface GalleryScreen {
    data object Grid : GalleryScreen
    data class View(val photoId: Long) : GalleryScreen
}

@Composable
fun GalleryApp(samsung: Boolean) {
    val nav = rememberNavStack<GalleryScreen>(GalleryScreen.Grid)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val data = fakeData()
    val photos = data.photos.sortedByDescending { it.time }
    NavHost(nav) { s ->
        when (s) {
            GalleryScreen.Grid -> Column(Modifier.fillMaxSize()) {
                AppTopBar(if (tab == 0) "Pictures" else "Albums") {
                    IconButton(onClick = {}) { Icon(Icons.Outlined.Search, "Search") }
                    IconButton(onClick = {}) { Icon(Icons.Outlined.MoreVert, "More") }
                }
                Box(Modifier.weight(1f)) {
                    if (tab == 0) PhotoGrid(photos) { nav.push(GalleryScreen.View(it)) }
                    else Albums(photos) { tab = 0 }
                }
                if (samsung) {
                    com.duressunlock.decoy.OneUiTabs(listOf("Pictures", "Albums", "Stories"), tab) { if (it < 2) tab = it }
                } else {
                    com.duressunlock.decoy.GoogleNavBar(
                        listOf("Photos" to Icons.Outlined.Photo, "Collections" to Icons.Outlined.PhotoLibrary),
                        tab,
                    ) { tab = it }
                }
            }
            is GalleryScreen.View -> PhotoViewer(photos, s.photoId, onBack = { nav.pop() })
        }
    }
}

@Composable
private fun PhotoGrid(photos: List<Photo>, onOpen: (Long) -> Unit) {
    if (photos.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No pictures or videos", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        return
    }
    val fmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxSize()) {
        var month = ""
        photos.forEach { p ->
            val m = fmt.format(Date(p.time))
            if (m != month) {
                month = m
                item(key = "m$m", span = { GridItemSpan(maxLineSpan) }) {
                    Text(m, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp))
                }
            }
            item(key = p.id) {
                PhotoThumb(p, Modifier.aspectRatio(1f).padding(1.dp).clickable { onOpen(p.id) })
            }
        }
    }
}

@Composable
private fun Albums(photos: List<Photo>, onOpen: () -> Unit) {
    val albums = listOfNotNull(
        "Camera" to photos.filterNot { it.imported },
        "Pictures" to photos.filter { it.imported },
        "Favorites" to emptyList(),
    )
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().padding(8.dp)) {
        items(albums, key = { it.first }) { (name, list) ->
            Column(Modifier.padding(8.dp).clickable(onClick = onOpen)) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    list.firstOrNull()?.let { PhotoThumb(it, Modifier.fillMaxSize()) }
                }
                Text(name, modifier = Modifier.padding(top = 6.dp))
                Text("${list.size}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PhotoViewer(photos: List<Photo>, startId: Long, onBack: () -> Unit) {
    val start = photos.indexOfFirst { it.id == startId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { photos.size }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val p = photos[page]
                if (p.file != null) PhotoThumb(p, Modifier.fillMaxSize(), maxPx = 2048, crop = false)
                else PhotoArt(p.seed, Modifier.fillMaxWidth().aspectRatio(3f / 4f))
            }
        }
        val current = photos.getOrNull(pager.currentPage)
        Column(Modifier.fillMaxWidth().background(Color(0x66000000))) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) }
                Text(
                    current?.let { SimpleDateFormat("MMM d, yyyy  h:mm a", Locale.getDefault()).format(Date(it.time)) } ?: "",
                    color = Color.White, fontSize = 15.sp,
                )
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x66000000)).padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Icon(Icons.Outlined.FavoriteBorder, null, tint = Color.White)
            Icon(Icons.Outlined.Share, null, tint = Color.White)
            Icon(Icons.Outlined.Delete, null, tint = Color.White, modifier = Modifier.clickable {
                current?.let { p -> FakeRepo.deletePhoto(p.id) }
                if (photos.size <= 1) onBack()
            })
            Icon(Icons.Outlined.MoreVert, null, tint = Color.White)
        }
    }
}

// ------------------------------------------------------------------ photo thumbs

/** A gallery item: procedural art for generated photos, a downsampled real JPEG otherwise. */
@Composable
fun PhotoThumb(photo: Photo, modifier: Modifier = Modifier, maxPx: Int = 360, crop: Boolean = true) {
    val path = photo.file ?: return PhotoArt(photo.seed, modifier)
    val bmp by produceState(PhotoStore.cached(path, maxPx), path, maxPx) {
        if (value == null) value = withContext(Dispatchers.IO) { PhotoStore.load(path, maxPx) }
    }
    Box(modifier.background(Color(0xFF202020))) {
        bmp?.let {
            Image(
                it.asImageBitmap(), null, Modifier.fillMaxSize(),
                contentScale = if (crop) ContentScale.Crop else ContentScale.Fit,
            )
        }
    }
}

// ------------------------------------------------------------------ camera

/**
 * Camera. With the camera permission it is a real viewfinder (CameraX) and the shutter
 * saves a real JPEG into the decoy gallery only. Without it (or in a Recents thumbnail)
 * it falls back to a soft, drifting fake viewfinder whose shots are generated pictures.
 */
@Composable
fun CameraApp() {
    val ctx = LocalContext.current
    val data = fakeData()
    val scope = rememberCoroutineScope()
    val flash = remember { Animatable(0f) }
    val passive = LocalPassive.current
    val live = !passive && ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var front by rememberSaveable { mutableStateOf(false) }
    var cameraFailed by remember { mutableStateOf(false) }
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(ratio43())
            .build()
    }
    val last = data.photos.maxByOrNull { it.time }

    fun shoot() {
        scope.launch {
            flash.snapTo(1f)
            flash.animateTo(0f, tween(260))
        }
        if (!live || cameraFailed) return   // no camera: just the shutter flash
        val id = Ids.next()
        val file = PhotoStore.newFile(id)
        val opts = ImageCapture.OutputFileOptions.Builder(file)
            .setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = front })
            .build()
        capture.takePicture(opts, ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                FakeRepo.addPhotos(listOf(Photo(id, 0L, System.currentTimeMillis(), file.absolutePath)))
            }
            override fun onError(e: ImageCaptureException) {
                Log.w("DecoyCamera", "capture failed", e)
                file.delete()
            }
        })
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Settings, null, tint = Color.White)
                Icon(Icons.Outlined.FlashOff, null, tint = Color.White)
                Text("3:4", color = Color.White, fontSize = 13.sp)
            }
            val vf = Modifier.fillMaxWidth().aspectRatio(3f / 4f)
            if (live && !cameraFailed) LiveViewfinder(front, capture, vf) { cameraFailed = true }
            else FakeViewfinder(vf)
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                listOf("PORTRAIT", "PHOTO", "VIDEO", "MORE").forEach {
                    Text(it, color = if (it == "PHOTO") Color(0xFFFFC107) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 12.dp))
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(Color.DarkGray)) {
                    last?.let { PhotoThumb(it, Modifier.fillMaxSize(), maxPx = 160) }
                }
                Box(
                    Modifier.size(76.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape).background(Color.White)
                        .clickable { shoot() },
                )
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable { front = !front },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Cameraswitch, null, tint = Color.White)
                }
            }
        }
        if (flash.value > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = flash.value)))
    }
}

private fun ratio43() = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .build()

@Composable
private fun LiveViewfinder(front: Boolean, capture: ImageCapture, modifier: Modifier, onFailed: () -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val failed by rememberUpdatedState(onFailed)
    val previewView = remember {
        PreviewView(ctx).apply {
            // TextureView, so the viewfinder scales/clips with the launch animation.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    DisposableEffect(front, owner) {
        var disposed = false
        var provider: ProcessCameraProvider? = null
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            if (disposed) return@addListener
            runCatching {
                val p = future.get().also { provider = it }
                val preview = Preview.Builder().setResolutionSelector(ratio43()).build()
                preview.surfaceProvider = previewView.surfaceProvider
                p.unbindAll()
                val cam = p.bindToLifecycle(
                    owner,
                    if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                    preview, capture,
                )
                cam.cameraInfo.cameraState.observe(owner) { st ->
                    if (st.error != null && st.error?.type == CameraState.ErrorType.CRITICAL) {
                        Log.w("DecoyCamera", "camera error ${st.error?.code}")
                        failed()
                    }
                }
            }.onFailure {
                Log.w("DecoyCamera", "bind failed", it)
                failed()
            }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose {
            disposed = true
            provider?.unbindAll()
        }
    }
    AndroidView({ previewView }, modifier)
}

@Composable
private fun FakeViewfinder(modifier: Modifier) {
    val drift = rememberInfiniteTransition(label = "vf")
    val t by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(7000), RepeatMode.Reverse), label = "t")
    // Blurry, slowly shifting "scene" so the viewfinder looks alive but out of focus.
    Box(
        modifier.background(
            Brush.linearGradient(
                listOf(lerp(Color(0xFF3A4A5A), Color(0xFF5A4A3A), t), Color(0xFF26303A), lerp(Color(0xFF1C2228), Color(0xFF34404C), 1f - t)),
                start = Offset(0f, 300f * t), end = Offset(900f, 1400f),
            ),
        ),
    )
}
