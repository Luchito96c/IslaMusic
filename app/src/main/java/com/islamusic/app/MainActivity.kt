package com.islamusic.app

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.core.view.*
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlin.math.abs

data class Song(
    val id: Long, val title: String, val artist: String,
    val album: String, val folder: String, val path: String,
    val uri: Uri, val art: Uri, val duration: Long, val added: Long
)

fun loadSongs(context: Context): List<Song> {
    val songs = mutableListOf<Song>()
    val volumes = if (Build.VERSION.SDK_INT >= 29)
        MediaStore.getExternalVolumeNames(context) else setOf("external")
    for (volume in volumes) {
        val collection = MediaStore.Audio.Media.getContentUri(volume)
        val projection = mutableListOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DATE_ADDED
        )
        if (Build.VERSION.SDK_INT >= 29)
            projection.add(MediaStore.Audio.Media.RELATIVE_PATH)
        try {
            context.contentResolver.query(
                collection, projection.toTypedArray(),
                "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val data = c.getString(6) ?: ""
                    val rel = if (Build.VERSION.SDK_INT >= 29) c.getString(8) ?: "" else ""
                    val fullPath = rel.trim('/').ifBlank {
                        data.substringBeforeLast('/') }
                    val folder = fullPath.substringAfterLast('/')
                        .ifBlank { "Música" }
                    songs.add(Song(
                        id, c.getString(1) ?: "Sin título",
                        c.getString(2) ?: "Artista desconocido",
                        c.getString(3) ?: "Álbum desconocido", folder,
                        fullPath.ifBlank { folder },
                        ContentUris.withAppendedId(collection, id),
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            c.getLong(4)),
                        c.getLong(5), c.getLong(7)
                    ))
                }
            }
        } catch (e: Exception) { }
    }
    return songs.distinctBy { it.uri }.sortedBy { it.title.lowercase() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { IslaMusicApp() } }
    }
}

@Composable
fun BottomBar(tab: String, onTab: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(12.dp)
        .clip(RoundedCornerShape(28.dp))
        .background(Color.Black.copy(alpha = 0.45f))
        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(28.dp))
        .padding(vertical = 8.dp),
        Arrangement.SpaceEvenly)
