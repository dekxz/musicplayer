package com.example.pulse

import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.media3.common.Player
import kotlinx.coroutines.*

val Accent = Color(0xFF3DE0C5)
val Base = Color(0xFF121212)
val Raised = Color(0xFF242424)
val Muted = Color(0xFFB3B3B3)

@Composable
fun PulseTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Accent, onPrimary = Color.Black, background = Base, surface = Base,
        surfaceContainer = Base, onSurface = Color.White, onSurfaceVariant = Muted,
        secondaryContainer = Raised
    ), content = content
)

@Composable
fun Art(song: Song?, modifier: Modifier) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, song?.id) {
        value = withContext(Dispatchers.IO) {
            song?.let { runCatching {
                context.contentResolver.loadThumbnail(it.uri, Size(600, 600), null).asImageBitmap()
            }.getOrNull() }
        }
    }
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(Raised), Alignment.Center) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: Icon(Icons.Default.MusicNote, null, tint = Muted)
    }
}

@Composable
fun Label(text: String, size: Int = 16, color: Color = Color.White, bold: Boolean = false) =
    Text(text, color = color, fontSize = size.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

@Composable
fun Control(icon: ImageVector, name: String, tint: Color = Color.White, onClick: () -> Unit) =
    IconButton(onClick) { Icon(icon, name, Modifier.size(32.dp), tint) }

@Composable
fun SongRow(song: Song, active: Boolean, icon: ImageVector, action: String,
            onAction: () -> Unit, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp, 8.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Art(song, Modifier.size(52.dp))
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
        Label(song.title, color = if (active) Accent else Color.White)
        Label(song.artist, 13, Muted)
    }
    IconButton(onAction) { Icon(icon, action, tint = Muted) }
}

@Composable
fun PulseApp(songs: List<Song>, player: Player?, granted: Boolean, askAccess: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }

    val context = LocalContext.current
    var lists by remember { mutableStateOf(loadPlaylists(context)) }
    var filter by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf<Song?>(null) }
    fun update(new: Map<String, List<String>>) { lists = new; savePlaylists(context, new) }

    adding?.let { song ->
        AddDialog(lists.keys.toList(), { adding = null }) { name ->
            update(lists + (name to (lists[name].orEmpty() + song.key).distinct()))
            adding = null
        }
    }
    BackHandler(tab == 2 && open != null) { open = null }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) { tick++ }
        }
        player?.addListener(listener)
        tick++
        onDispose { player?.removeListener(listener) }
    }
    // Reading tick makes the values below refresh when the player changes.
    val currentId = tick.let { player?.currentMediaItem?.mediaId }
    val current = songs.find { it.key == currentId }
    val playing = tick.let { player?.isPlaying == true }

    fun play(list: List<Song>, index: Int) {
        player?.run { setMediaItems(list.map { it.toItem() }, index, 0L); prepare(); play() }
    }
    fun toggle() { player?.run { if (isPlaying) pause() else play() } }

    if (expanded && current != null && player != null) {
        BackHandler { expanded = false }
        NowPlaying(current, player, tick, playing, ::toggle) { expanded = false }
        return
    }

    Scaffold(bottomBar = {
        Column {
            if (current != null) Row(
                Modifier.padding(8.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF17463F))
                    .clickable { expanded = true }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Art(current, Modifier.size(40.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Label(current.title, 14, bold = true)
                    Label(current.artist, 12, Muted)
                }
                Control(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (playing) "Pause" else "Play", onClick = ::toggle)
            }
            NavigationBar {
                listOf("Home" to Icons.Default.Home, "Search" to Icons.Default.Search,
                    "Library" to Icons.Default.LibraryMusic).forEachIndexed { i, (name, icon) ->
                    NavigationBarItem(tab == i, { tab = i }, { Icon(icon, name) },
                        label = { Text(name) })
                }
            }
        }
    }) { padding ->
        val inPlaylist = if (tab == 2 && filter == 2) open else null
        val shown = when {
            tab == 1 -> songs.filter {
                "${it.title} ${it.artist} ${it.album}".contains(query.trim(), ignoreCase = true)
            }
            inPlaylist != null -> {
                val byKey = songs.associateBy { it.key }
                lists[inPlaylist].orEmpty().mapNotNull { byKey[it] }
            }
            tab == 2 && filter == 2 -> emptyList()
            tab == 2 -> songs.filter { it.isVideo == (filter == 1) }
            else -> songs
        }

        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Box(Modifier.padding(16.dp)) {
                    Label(listOf("Good listening", "Search", "Your library")[tab], 26, bold = true)
                }
                if (tab == 1) OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text("Songs, artists or albums") }, singleLine = true
                )
            }
            if (tab == 2) item {
                Row(Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Songs", "Videos", "Playlists").forEachIndexed { i, name ->
                        FilterChip(filter == i, { filter = i; open = null }, { Text(name) })
                    }
                }
                if (filter == 1 && android.os.Build.VERSION.SDK_INT >= 34) TextButton(askAccess, Modifier.padding(horizontal = 8.dp)) {
                    Text("Change video access")
                }
            }
            if (tab == 2 && filter == 2) {
                if (inPlaylist == null) {
                    if (lists.isEmpty()) item {
                        Box(Modifier.padding(16.dp)) { Text("Tap + on a song or video to start a playlist.") }
                    }
                    items(lists.keys.toList()) { name ->
                        ListItem({ Text(name) }, Modifier.clickable { open = name },
                            supportingContent = { Text("Items: ${lists[name].orEmpty().size}") },
                            leadingContent = { Icon(Icons.Default.QueueMusic, null) })
                    }
                } else item {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Control(Icons.Default.ArrowBack, "Back to playlists") { open = null }
                        Box(Modifier.weight(1f)) { Label(inPlaylist, 20, bold = true) }
                        Control(Icons.Default.Delete, "Delete playlist") {
                            update(lists - inPlaylist); open = null
                        }
                        Control(Icons.Default.PlayArrow, "Play playlist", Accent) {
                            if (shown.isNotEmpty()) play(shown, 0)
                        }
                    }
                }
            }
            if (!granted) item {
                Button(askAccess, Modifier.padding(16.dp)) { Text("Allow access to music and videos") }
            } else if (songs.isEmpty()) item {
                Box(Modifier.padding(16.dp)) { Text("No music or videos found. Add files to your phone, then reopen Pulse.") }
            }
            if (tab == 0 && songs.isNotEmpty()) item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(songs.filter { !it.isVideo }.distinctBy { it.album }.take(12)) { song ->
                        Column(Modifier.width(140.dp).clickable {
                            play(songs.filter { !it.isVideo && it.album == song.album }, 0)
                        }) {
                            Art(song, Modifier.size(140.dp))
                            Label(song.album, 14, bold = true)
                            Label(song.artist, 12, Muted)
                        }
                    }
                }
                Box(Modifier.padding(16.dp)) { Label("Recently added", 20, bold = true) }
            }
            itemsIndexed(shown) { i, song ->
                SongRow(song, song.key == current?.key,
                    if (inPlaylist == null) Icons.Default.Add else Icons.Default.Close,
                    if (inPlaylist == null) "Add to playlist" else "Remove from playlist",
                    {
                        if (inPlaylist == null) adding = song
                        else update(lists + (inPlaylist to (lists[inPlaylist].orEmpty() - song.key)))
                    }
                ) { play(shown, i) }
            }
        }
    }
}

@Composable
fun NowPlaying(song: Song, player: Player, tick: Int, playing: Boolean,
               toggle: () -> Unit, close: () -> Unit) {
    var position by remember { mutableLongStateOf(0L) }
    var drag by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(player, song.id) {
        while (true) { position = player.currentPosition; delay(500) }
    }
    val duration = tick.let { player.duration }.coerceAtLeast(1L)
    val shuffle = tick.let { player.shuffleModeEnabled }
    val repeat = tick.let { player.repeatMode }
    fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1E5C52), Base)))
            .systemBarsPadding().padding(24.dp)
    ) {
        Control(Icons.Default.KeyboardArrowDown, "Close player", onClick = close)
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            Art(song, Modifier.aspectRatio(1f))
        }
        Label(song.title, 22, bold = true)
        Label(song.artist, 16, Muted)
        Slider(
            value = drag ?: (position.toFloat() / duration).coerceIn(0f, 1f),
            onValueChange = { drag = it },
            onValueChangeFinished = {
                drag?.let { position = (it * duration).toLong(); player.seekTo(position) }
                drag = null
            }
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Label(time(position), 12, Muted)
            Label(time(duration), 12, Muted)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Control(Icons.Default.Shuffle, "Shuffle", if (shuffle) Accent else Color.White) {
                player.shuffleModeEnabled = !shuffle
            }
            Control(Icons.Default.SkipPrevious, "Previous") { player.seekToPrevious() }
            FilledIconButton(toggle, Modifier.size(68.dp), colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = Color.White, contentColor = Color.Black)) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (playing) "Pause" else "Play", Modifier.size(40.dp))
            }
            Control(Icons.Default.SkipNext, "Next") { player.seekToNext() }
            Control(
                if (repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                "Repeat", if (repeat == Player.REPEAT_MODE_OFF) Color.White else Accent
            ) { player.repeatMode = (repeat + 2) % 3 }  // off -> all -> one
        }
    }
}
