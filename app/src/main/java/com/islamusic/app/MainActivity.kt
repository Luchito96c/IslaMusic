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
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.core.view.*
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

data class Song(
    val id: Long, val title: String, val artist: String,
    val album: String, val folder: String, val uri: Uri,
    val art: Uri, val duration: Long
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
            MediaStore.Audio.Media.DATA
        )
        if (Build.VERSION.SDK_INT >= 29) projection.add(MediaStore.Audio.Media.RELATIVE_PATH)
        try {
            context.contentResolver.query(
                collection, projection.toTypedArray(),
                "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val path = c.getString(6) ?: ""
                    val rel = if (Build.VERSION.SDK_INT >= 29) c.getString(7) ?: "" else ""
                    val folder = rel.trim('/').substringAfterLast('/')
                        .ifBlank { path.substringBeforeLast('/').substringAfterLast('/') }
                        .ifBlank { "Música" }
                    songs.add(Song(
                        id, c.getString(1) ?: "Sin título",
                        c.getString(2) ?: "Artista desconocido",
                        c.getString(3) ?: "Álbum desconocido", folder,
                        ContentUris.withAppendedId(collection, id),
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"), c.getLong(4)),
                        c.getLong(5)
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
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { IslaMusicApp() } }
    }
}

@Composable
fun IslaMusicApp() {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED)
    }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(permission) }
    LaunchedEffect(granted) { if (granted) songs = loadSongs(context) }
    DisposableEffect(granted) {
        if (!granted) return@DisposableEffect onDispose { }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { songs = loadSongs(context) }
        }
        context.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    val prefs = remember { context.getSharedPreferences("isla", Context.MODE_PRIVATE) }
    var favorites by remember {
        mutableStateOf(prefs.getStringSet("favs", emptySet())!!.map { it.toLong() }.toSet())
    }
    fun toggleFav(song: Song) {
        favorites = if (song.id in favorites) favorites - song.id else favorites + song.id
        prefs.edit().putStringSet("favs", favorites.map { it.toString() }.toSet()).apply()
    }

    val player = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }
    var queue by remember { mutableStateOf<List<Song>>(emptyList()) }
    var current by remember { mutableStateOf<Song?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var showPlayer by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("Canciones") }
    var group by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(current) {
        while (true) {
            position = player.currentPosition
            playing = player.isPlaying
            val idx = player.currentMediaItemIndex
            if (idx in queue.indices) current = queue[idx]
            delay(500)
        }
    }
    fun playList(list: List<Song>, start: Song) {
        queue = list; current = start
        player.setMediaItems(list.map { MediaItem.fromUri(it.uri) }, list.indexOf(start), 0L)
        player.prepare(); player.play(); playing = true
    }

    if (!granted) {
        Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Isla Music necesita permiso para buscar tu música",
                    color = Color.White, modifier = Modifier.padding(24.dp))
                Button(onClick = { launcher.launch(permission) }) { Text("Dar permiso") }
            }
        }
        return
    }

    if (showPlayer && current != null) {
        val song = current!!
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(song.art, null, Modifier.fillMaxSize().blur(60.dp),
                contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(0.45f)))
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                Text("⌄", color = Color.White, fontSize = 34.sp,
                    modifier = Modifier.clickable { showPlayer = false }.padding(top = 18.dp))
                AsyncImage(song.art, null,
                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                        .background(Color.DarkGray),
                    contentScale = ContentScale.Crop)
                Spacer(Modifier.height(26.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(song.title, color = Color.White, fontSize = 24.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Text(song.artist, color = Color.LightGray, maxLines = 1)
                    }
                    Text(if (song.id in favorites) "♥" else "♡",
                        color = if (song.id in favorites) Color.Red else Color.White,
                        fontSize = 30.sp, modifier = Modifier.clickable { toggleFav(song) })
                }
                Spacer(Modifier.height(14.dp))
                Slider(
                    value = if (song.duration > 0) position.toFloat() / song.duration else 0f,
                    onValueChange = { player.seekTo((it * song.duration).toLong()) },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White, activeTrackColor = Color.White))
                Row(Modifier.fillMaxWidth()) {
                    Text(formatTime(position), color = Color.LightGray)
                    Spacer(Modifier.weight(1f))
                    Text(formatTime(song.duration), color = Color.LightGray)
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth().padding(bottom = 54.dp),
                    Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    Text("⏮", color = Color.White, fontSize = 42.sp,
                        modifier = Modifier.clickable { player.seekToPreviousMediaItem() })
                    Text(if (playing) "⏸" else "▶", color = Color.White, fontSize = 58.sp,
                        modifier = Modifier.clickable {
                            if (player.isPlaying) player.pause() else player.play()
                            playing = !playing
                        })
                    Text("⏭", color = Color.White, fontSize = 42.sp,
                        modifier = Modifier.clickable { player.seekToNextMediaItem() })
                }
            }
        }
        return
    }

    val tabs = listOf("Canciones", "Carpetas", "Me gusta", "Álbumes", "Artistas")
    val visible = when {
        group != null -> songs.filter {
            it.folder == group || it.album == group || it.artist == group }
        tab == "Me gusta" -> songs.filter { it.id in favorites }
        else -> songs
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF101014)).statusBarsPadding()) {
        Text("Isla Music", color = Color.White, fontSize = 28.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.padding(18.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(tabs) { t ->
                FilterChip(selected = tab == t, onClick = { tab = t; group = null },
                    label = { Text(t) }, modifier = Modifier.padding(end = 8.dp))
            }
        }
        if (group != null) {
            Text("‹ $group", color = Color.White, fontSize = 20.sp,
                modifier = Modifier.clickable { group = null }.padding(16.dp))
        }
        Box(Modifier.weight(1f)) {
            when {
                group == null && tab == "Álbumes" -> AlbumGrid(songs) { group = it }
                group == null && (tab == "Carpetas" || tab == "Artistas") -> {
                    val groups = songs.groupBy {
                        if (tab == "Carpetas") it.folder else it.artist }
                    LazyColumn {
                        items(groups.keys.sorted()) { name ->
                            ListItem(
                                headlineContent = { Text(name, color = Color.White) },
                                supportingContent = {
                                    Text("${groups[name]!!.size} canciones",
                                        color = Color.Gray) },
                                colors = ListItemDefaults.colors(
                                    containerColor = Color.Transparent),
                                modifier = Modifier.clickable { group = name })
                        }
                    }
                }
                visible.isEmpty() -> Text("No hay canciones aquí",
                    color = Color.Gray, modifier = Modifier.padding(20.dp))
                else -> LazyColumn {
                    items(visible) { song ->
                        ListItem(
                            leadingContent = {
                                AsyncImage(song.art, null,
                                    Modifier.size(52.dp).clip(RoundedCornerShape(8.dp))
                                        .background(Color.DarkGray),
                                    contentScale = ContentScale.Crop) },
                            headlineContent = { Text(song.title, color = Color.White,
                                maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(song.artist, color = Color.Gray,
                                maxLines = 1) },
                            trailingContent = {
                                Text(if (song.id in favorites) "♥" else "♡",
                                    color = if (song.id in favorites) Color.Red else Color.Gray,
                                    fontSize = 22.sp,
                                    modifier = Modifier.clickable { toggleFav(song) }) },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent),
                            modifier = Modifier.clickable { playList(visible, song) })
                    }
                }
            }
        }
        if (current != null) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF1C1C22))
                .clickable { showPlayer = true }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(current!!.art, null,
                    Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(current!!.title, color = Color.White, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text(current!!.artist, color = Color.Gray, maxLines = 1)
                }
                Text(if (playing) "⏸" else "▶", color = Color.White, fontSize = 30.sp,
                    modifier = Modifier.clickable {
                        if (player.isPlaying) player.pause() else player.play()
                        playing = !playing
                    })
            }
        }
    }
}

@Composable
fun AlbumGrid(songs: List<Song>, onClick: (String) -> Unit) {
    val albums = songs.groupBy { it.album }
    LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(albums.keys.sorted()) { album ->
            Column(Modifier.clickable { onClick(album) }) {
                AsyncImage(albums[album]!!.first().art, null,
                    Modifier.fillMaxWidth().aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp)).background(Color.DarkGray),
                    contentScale = ContentScale.Crop)
                Text(album, color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp))
                Text(albums[album]!!.first().artist, color = Color.Gray, maxLines = 1)
            }
        }
    }
}

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
