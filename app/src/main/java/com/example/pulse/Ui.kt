package com.example.pulse

import android.util.Size
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.media3.common.Player
import kotlinx.coroutines.*

val Base = Color(0xFF0B0B0F)
val Raised = Color(0xFF1C1C24)
val Muted = Color(0xFFB3B3B3)

@Composable
fun PulseTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Accent, onPrimary = if (Accent.luminance() > 0.25f) Color.Black else Color.White, background = Base, surface = Base,
        surfaceContainer = Base, onSurface = Color.White, onSurfaceVariant = Muted,
        secondaryContainer = shade(0.3f)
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
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Raised), Alignment.Center) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: Icon(Icons.Rounded.MusicNote, null, tint = Muted)
    }
}

@Composable
fun Label(text: String, size: Int = 16, color: Color = Color.White, bold: Boolean = false) =
    Text(text, color = color, fontSize = size.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

@Composable
fun Control(icon: ImageVector, name: String, tint: Color = Color.White, onClick: () -> Unit) =
    IconButton(onClick, Modifier.clip(CircleShape)
        .background(if (tint == Accent) Accent.copy(alpha = 0.18f) else Color.Transparent)) {
        Icon(icon, name, Modifier.size(28.dp), tint)
    }

// Round, softly tinted button for previous and next.
@Composable
fun SkipButton(icon: ImageVector, name: String, onClick: () -> Unit) = FilledIconButton(
    onClick, Modifier.size(56.dp), colors = IconButtonDefaults.filledIconButtonColors(
        containerColor = Color.White.copy(alpha = 0.1f), contentColor = Color.White)
) { Icon(icon, name, Modifier.size(34.dp)) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(song: Song, active: Boolean, icon: ImageVector, action: String,
            onAction: () -> Unit, onHold: () -> Unit = {}, onClick: () -> Unit) = Row(
    Modifier.padding(horizontal = 10.dp, vertical = 2.dp).fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(if (active) Accent.copy(alpha = 0.12f) else Color.Transparent)
        .combinedClickable(onClick = onClick, onLongClick = onHold).padding(8.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Art(song, Modifier.size(52.dp))
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
        Label(song.title, color = if (active) Accent else Color.White)
        Label(song.artist, 13, Muted)
    }
    IconButton(onAction) { Icon(icon, action, tint = Muted) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoTile(song: Song, modifier: Modifier, active: Boolean, checked: Boolean?,
              onMenu: () -> Unit, onHold: () -> Unit, onClick: () -> Unit) = Column(
    modifier.combinedClickable(onClick = onClick,
        onLongClick = { if (checked == null) onHold() })
) {
    Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
        Art(song, Modifier.fillMaxSize())
        if (checked != null) Icon(
            if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
            tr("Select", "Seleccionar"),
            Modifier.align(Alignment.TopEnd).padding(4.dp)
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
            if (checked) Accent else Color.White
        ) else IconButton(onMenu, Modifier.align(Alignment.TopEnd).padding(2.dp).size(32.dp)
            .background(Color.Black.copy(alpha = 0.5f), CircleShape)) {
            Icon(Icons.Rounded.MoreVert, tr("Options", "Opciones"), Modifier.size(20.dp), Color.White)
        }
        if (song.duration > 0) Box(Modifier.align(Alignment.BottomEnd).padding(4.dp)
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
            .padding(horizontal = 4.dp)) {
            val seconds = song.duration / 1000
            Label(if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
                else "%d:%02d".format(seconds / 60, seconds % 60), 11)
        }
    }
    Label(song.title, 12, if (active) Accent else Color.White)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PulseApp(songs: List<Song>, player: Player?, granted: Boolean, refresh: () -> Unit,
             askAccess: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }

    val context = LocalContext.current
    var lists by remember { mutableStateOf(loadPlaylists(context)) }
    DisposableEffect(Unit) {
        val prefs = context.getSharedPreferences("pulse", 0)
        val watcher = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "playlists") lists = loadPlaylists(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(watcher)
        lists = loadPlaylists(context)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(watcher) }
    }
    var filter by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf<List<String>?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    fun endSelect() { selecting = false; selected = emptySet() }
    fun mark(key: String) { selected = if (key in selected) selected - key else selected + key }
    LaunchedEffect(tab, filter, open) { endSelect() }
    fun update(new: Map<String, List<String>>) { lists = new; savePlaylists(context, new) }

    var picking by remember { mutableStateOf(false) }
    var choosingColor by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Song?>(null) }
    var sort by remember { mutableIntStateOf(0) }
    var recents by remember { mutableStateOf(loadRecents(context)) }
    var naming by remember { mutableStateOf<String?>(null) }  // "" = new, else rename
    var deleting by remember { mutableStateOf<String?>(null) }
    var deletingMany by remember { mutableStateOf(false) }
    BackHandler(tab == 2 && open != null) { open = null }

    BackHandler(selecting) { endSelect() }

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

    // Saves a playlist and, if it is the one playing, updates the queue too.
    fun change(name: String, keys: List<String>) {
        val byKey = songs.associateBy { it.key }
        val old = lists[name].orEmpty().filter { it in byKey }.toSet()
        player?.run {
            val queue = List(mediaItemCount) { getMediaItemAt(it).mediaId }
            if (queue.isNotEmpty() && queue.toSet() == old) {
                (queue.lastIndex downTo 0).filter { queue[it] !in keys }.forEach { removeMediaItem(it) }
                addMediaItems(keys.filter { it !in queue }.mapNotNull { byKey[it]?.toItem() })
            }
        }
        update(lists + (name to keys))
    }

    if (choosingColor) ColorDialog { choosingColor = false }
    adding?.let { keys ->
        AddDialog(lists, keys, { adding = null }) { name ->
            change(name, (lists[name].orEmpty() + keys).distinct())
            adding = null
            endSelect()
        }
    }
    open?.let { name ->
        if (picking) PickerDialog(
            songs.filter { it.key !in lists[name].orEmpty() }, { picking = false }
        ) { keys ->
            change(name, lists[name].orEmpty() + keys)
            picking = false
        }
    }
    naming?.let { old ->
        NameDialog(old, lists.keys, { naming = null }) { name ->
            if (old.isEmpty()) update(lists + (name to emptyList()))
            else update(lists.entries.associate { (if (it.key == old) name else it.key) to it.value })
            open = name
            naming = null
        }
    }
    deleting?.let { name ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(tr("Delete playlist?", "¿Eliminar la lista?")) },
            text = { Text(shownName(name)) },
            confirmButton = {
                TextButton({ update(lists - name); open = null; deleting = null }) {
                    Text(tr("Delete", "Eliminar"))
                }
            },
            dismissButton = { TextButton({ deleting = null }) { Text(tr("Cancel", "Cancelar")) } }
        )
    }

    if (deletingMany) AlertDialog(
        onDismissRequest = { deletingMany = false },
        title = { Text(tr("Delete playlists?", "¿Eliminar las listas?") + " (${selected.size})") },
        text = { Text(selected.joinToString("\n") { shownName(it) } + "\n\n" +
            tr("Your files stay on the phone.", "Los archivos siguen en el teléfono."),
            Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            TextButton({ update(lists - selected); deletingMany = false; endSelect() }) {
                Text(tr("Delete", "Eliminar"))
            }
        },
        dismissButton = { TextButton({ deletingMany = false }) { Text(tr("Cancel", "Cancelar")) } }
    )

    // Deleting files: Android asks the person to confirm before removing anything.
    var doomed by remember { mutableStateOf(emptyList<String>()) }
    val confirmDelete = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            player?.run {
                (mediaItemCount - 1 downTo 0).filter { getMediaItemAt(it).mediaId in doomed }
                    .forEach { removeMediaItem(it) }
            }
            update(lists.mapValues { entry -> entry.value.filter { it !in doomed } })
            recents = recents.filter { it !in doomed }
            saveRecents(context, recents)
            endSelect()
            refresh()
        }
        doomed = emptyList()
    }
    fun delete(items: List<Song>) {
        if (items.isEmpty()) return
        doomed = items.map { it.key }
        val request = MediaStore.createDeleteRequest(context.contentResolver, items.map { it.uri })
        confirmDelete.launch(IntentSenderRequest.Builder(request.intentSender).build())
    }

    val rename = rememberRenamer { song, name ->
        player?.run {
            (0 until mediaItemCount).filter { getMediaItemAt(it).mediaId == song.key }
                .forEach { replaceMediaItem(it, song.copy(title = name).toItem()) }
        }
        endSelect()
        refresh()
    }

    // Adds items right after the current one, or at the end of the queue.
    fun enqueue(keys: List<String>, next: Boolean) {
        val byKey = songs.associateBy { it.key }
        val items = keys.mapNotNull { byKey[it]?.toItem() }
        player?.run {
            if (mediaItemCount == 0) { setMediaItems(items); prepare(); play() }
            else addMediaItems(if (next) currentMediaItemIndex + 1 else mediaItemCount, items)
        }
    }

    LaunchedEffect(current?.key, playing) {
        val key = current?.key
        if (playing && key != null) {
            recents = (listOf(key) + recents).distinct().take(10)
            saveRecents(context, recents)
        }
    }

    menu?.let { song ->
        val list = if (tab == 2 && filter == 2) open else null
        SongMenu(song, { menu = null },
            { enqueue(listOf(song.key), true); menu = null },
            { enqueue(listOf(song.key), false); menu = null },
            { adding = listOf(song.key); menu = null },
            list?.let { name -> { change(name, lists[name].orEmpty() - song.key); menu = null } },
            { share(context, listOf(song)); menu = null },
            if (song.isVideo) ({ shareToWhatsApp(context, song); menu = null }) else null,
            { delete(listOf(song)); menu = null },
            { rename(song); menu = null })
    }

    if (showQueue && player != null) {
        val queue = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }
        val byKey = songs.associateBy { it.key }
        // The saved playlist being played, if the queue matches one.
        val name = lists.entries.firstOrNull { entry ->
            entry.value.filter { it in byKey }.toSet() == queue.toSet()
        }?.key
        QueueDialog(
            name, queue.map { byKey[it] }, tick.let { player.currentMediaItemIndex },
            { showQueue = false },
            { index -> player.seekTo(index, 0L); player.play() },
            { from, to -> if (to in queue.indices) player.moveMediaItem(from, to) },
            { index -> player.removeMediaItem(index) }
        ) {
            tab = 2; filter = 2; open = name
            showQueue = false; expanded = false
        }
    }

    if (expanded && current != null && player != null) {
        BackHandler { expanded = false }
        NowPlaying(current, player, tick, playing, ::toggle, { showQueue = true }, { adding = listOf(current.key) },
            current.key in lists[FAVORITES].orEmpty(), {
                val favorites = lists[FAVORITES].orEmpty()
                change(FAVORITES,
                    if (current.key in favorites) favorites - current.key else favorites + current.key)
            }) { expanded = false }
        return
    }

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
        tab == 2 -> songs.filter { it.isVideo == (filter == 1) }.let { list ->
            when (sort) {
                1 -> list.sortedBy { it.title.lowercase() }
                2 -> list.sortedBy { it.artist.lowercase() }
                else -> list
            }
        }
        else -> songs
    }

    // Moves the selected items one place up (-1) or down (1) in a playlist.
    fun move(name: String, step: Int) {
        val keys = lists[name].orEmpty().toMutableList()
        val picked = keys.indices.filter { keys[it] in selected }
        (if (step < 0) picked else picked.reversed()).forEach { i ->
            val j = i + step
            if (j in keys.indices && keys[j] !in selected) keys[i] = keys[j].also { keys[j] = keys[i] }
        }
        change(name, keys)
    }

    Scaffold(bottomBar = {
        Column {
            // Here "selected" holds playlist names instead of files.
            if (selecting && tab == 2 && filter == 2 && open == null) Column(
                Modifier.background(Raised).padding(horizontal = 8.dp)
            ) {
                val all = selected.containsAll(lists.keys)
                val byKey = songs.associateBy { it.key }
                // Everything in the picked playlists, in the order they were picked, without repeats.
                val keys = selected.flatMap { lists[it].orEmpty() }.distinct().filter { it in byKey }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ selected = if (all) emptySet() else lists.keys.toSet() }) {
                        Text(if (all) tr("Clear all", "Quitar todo") else tr("Select all", "Seleccionar todo"))
                    }
                    Box(Modifier.weight(1f)) { Label("(${selected.size})", 14, Muted) }
                    TextButton({ endSelect() }) { Text(tr("Done", "Listo")) }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    TextButton({ play(keys.mapNotNull { byKey[it] }, 0); endSelect() },
                        enabled = keys.isNotEmpty()) { Text(tr("Play", "Reproducir")) }
                    TextButton({ enqueue(keys, false); endSelect() },
                        enabled = keys.isNotEmpty()) { Text(tr("Add to queue", "Agregar a la cola")) }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    TextButton({ adding = keys },
                        enabled = keys.isNotEmpty()) { Text(tr("Add to playlist", "Agregar a lista")) }
                    TextButton({ deletingMany = true },
                        enabled = selected.isNotEmpty()) { Text(tr("Delete", "Eliminar")) }
                }
            }
            else if (selecting) Column(Modifier.background(Raised).padding(horizontal = 8.dp)) {
                val all = shown.isNotEmpty() && shown.all { it.key in selected }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ selected = if (all) emptySet() else shown.map { it.key }.toSet() }) {
                        Text(if (all) tr("Clear all", "Quitar todo") else tr("Select all", "Seleccionar todo"))
                    }
                    Box(Modifier.weight(1f)) { Label("(${selected.size})", 14, Muted) }
                    TextButton({ endSelect() }) { Text(tr("Done", "Listo")) }
                }
                Button({ adding = selected.toList() }, Modifier.fillMaxWidth(),
                    enabled = selected.isNotEmpty()) {
                    Icon(Icons.Rounded.PlaylistAdd, null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Add to playlist", "Agregar a lista"))
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    TextButton({ enqueue(selected.toList(), true); endSelect() },
                        enabled = selected.isNotEmpty()) { Text(tr("Play next", "Reproducir después")) }
                    TextButton({ enqueue(selected.toList(), false); endSelect() },
                        enabled = selected.isNotEmpty()) { Text(tr("Add to queue", "Agregar a la cola")) }
                }
                // One compact row, so the bar doesn't cover the list.
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    TextButton({ share(context, songs.filter { it.key in selected }) },
                        enabled = selected.isNotEmpty()) { Text(tr("Share", "Compartir")) }
                    TextButton({ songs.find { it.key in selected }?.let { rename(it) } },
                        enabled = selected.size == 1) { Text(tr("Rename", "Renombrar")) }
                    TextButton({ delete(songs.filter { it.key in selected }) },
                        enabled = selected.isNotEmpty()) { Text(tr("Delete", "Eliminar")) }
                }
                if (inPlaylist != null) Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    Control(Icons.Rounded.KeyboardArrowUp, tr("Move up", "Subir")) { move(inPlaylist, -1) }
                    Control(Icons.Rounded.KeyboardArrowDown, tr("Move down", "Bajar")) { move(inPlaylist, 1) }
                    Control(Icons.Rounded.Delete, tr("Remove", "Quitar")) {
                        change(inPlaylist, lists[inPlaylist].orEmpty().filter { it !in selected })
                        endSelect()
                    }
                }
            }
            if (current != null) Column(
                Modifier.padding(10.dp).clip(RoundedCornerShape(20.dp))
                    .background(Brush.horizontalGradient(listOf(shade(0.4f), Raised)))
                    .clickable { expanded = true }
            ) {
              var progress by remember { mutableFloatStateOf(0f) }
              LaunchedEffect(current.key) {
                  while (true) {
                      val length = player?.duration ?: 0L
                      progress = if (length > 0) (player?.currentPosition ?: 0L).toFloat() / length else 0f
                      delay(500)
                  }
              }
              Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Art(current, Modifier.size(40.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Label(current.title, 14, bold = true)
                    Label(current.artist, 12, Muted)
                }
                FilledIconButton(::toggle, Modifier.size(44.dp)) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (playing) tr("Pause", "Pausa") else tr("Play", "Reproducir"),
                        Modifier.size(28.dp))
                }
              }
              LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().height(3.dp))
            }
            NavigationBar(containerColor = Color(0xFF121218)) {
                listOf(tr("Home", "Inicio") to Icons.Rounded.Home, tr("Search", "Buscar") to Icons.Rounded.Search,
                    tr("Library", "Biblioteca") to Icons.Rounded.LibraryMusic).forEachIndexed { i, (name, icon) ->
                    NavigationBarItem(tab == i, { tab = i }, { Icon(icon, name) },
                        label = { Text(name) })
                }
            }
        }
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(shade(0.25f), Base), endY = 800f))
            .padding(padding)) {
            item {
                Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Label(listOf("Music Player", tr("Search", "Buscar"),
                            tr("Your library", "Tu biblioteca"))[tab], 30, bold = true)
                    }
                    IconButton({ choosingColor = true }) {
                        Icon(Icons.Rounded.Palette, tr("Theme colour", "Color del tema"), tint = Accent)
                    }
                    TextButton({ toggleLanguage(context) }) {
                        Text(if (spanish) "English" else "Español")
                    }
                }
                if (tab == 1) OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text(tr("Songs, artists or albums", "Canciones, artistas o álbumes")) }, singleLine = true, shape = CircleShape,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton({ query = "" }) {
                            Icon(Icons.Rounded.Close, tr("Clear search", "Borrar búsqueda"))
                        }
                    }
                )
            }
            if (tab == 2) item {
                Row(Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(tr("Songs", "Canciones"), "Videos", tr("Playlists", "Listas")).forEachIndexed { i, name ->
                        FilterChip(filter == i, { filter = i; open = null }, { Text(name) })
                    }
                }
                if (filter == 1 && android.os.Build.VERSION.SDK_INT >= 34) TextButton(askAccess, Modifier.padding(horizontal = 8.dp)) {
                    Text(tr("Change video access", "Cambiar acceso a videos"))
                }
            }
            if (tab == 2 && filter == 2) {
                if (inPlaylist == null) {
                    item {
                        Button({ naming = "" }, Modifier.padding(16.dp)) {
                            Text(tr("New playlist", "Nueva lista"))
                        }
                    }
                    items(lists.keys.toList()) { name ->
                        ListItem({ Text(shownName(name)) }, Modifier.combinedClickable(
                                onClick = { if (selecting) mark(name) else open = name },
                                onLongClick = { if (!selecting) { selecting = true; selected = setOf(name) } }
                            ),
                            supportingContent = {
                                Text("${tr("Items", "Elementos")}: ${lists[name].orEmpty().size}")
                            },
                            leadingContent = {
                                Icon(if (!selecting) Icons.Rounded.QueueMusic
                                    else if (name in selected) Icons.Rounded.CheckBox
                                    else Icons.Rounded.CheckBoxOutlineBlank, null)
                            })
                    }
                } else item {
                    Column(Modifier.padding(horizontal = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Control(Icons.Rounded.ArrowBack, tr("Back", "Atrás")) { open = null }
                            Box(Modifier.weight(1f)) { Label(shownName(inPlaylist), 20, bold = true) }
                            if (inPlaylist != FAVORITES) Control(Icons.Rounded.Edit, tr("Rename", "Cambiar nombre")) { naming = inPlaylist }
                            Control(Icons.Rounded.Delete, tr("Delete", "Eliminar")) { deleting = inPlaylist }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button({ picking = true }, Modifier.padding(start = 8.dp)) {
                                Text(tr("Add from folders", "Agregar de carpetas"))
                            }
                            Spacer(Modifier.weight(1f))
                            Control(Icons.Rounded.Shuffle, tr("Shuffle play", "Reproducir al azar")) {
                                if (shown.isNotEmpty()) {
                                    player?.shuffleModeEnabled = true
                                    play(shown, shown.indices.random())
                                }
                            }
                            Control(Icons.Rounded.PlayArrow, tr("Play", "Reproducir"), Accent) {
                                if (shown.isNotEmpty()) {
                                    player?.shuffleModeEnabled = false
                                    play(shown, 0)
                                }
                            }
                        }
                    }
                }
            }
            if (!granted) item {
                Button(askAccess, Modifier.padding(16.dp)) { Text(tr("Allow access to music and videos", "Permitir acceso a música y videos")) }
            } else if (songs.isEmpty()) item {
                Box(Modifier.padding(16.dp)) { Text(tr("No music or videos found. Add files to your phone, then reopen the app.", "No hay música ni videos. Agrega archivos al teléfono y vuelve a abrir la app.")) }
            }
            if (tab == 0) item {
                val byKey = songs.associateBy { it.key }
                val played = recents.mapNotNull { byKey[it] }
                if (played.isNotEmpty()) Column {
                    Box(Modifier.padding(16.dp, 8.dp)) {
                        Label(tr("Recently played", "Escuchado recientemente"), 20, bold = true)
                    }
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(played) { i, song ->
                            Column(Modifier.width(104.dp).clickable { play(played, i) }) {
                                Art(song, Modifier.size(104.dp))
                                Label(song.title, 13)
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            if (tab == 0 && songs.isNotEmpty()) item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(songs.filter { !it.isVideo }.distinctBy { it.album }.take(12)) { song ->
                        Column(Modifier.width(164.dp).clip(RoundedCornerShape(18.dp))
                            .background(Raised).clickable {
                            play(songs.filter { !it.isVideo && it.album == song.album }, 0)
                        }.padding(10.dp)) {
                            Art(song, Modifier.size(144.dp))
                            Label(song.album, 14, bold = true)
                            Label(song.artist, 12, Muted)
                        }
                    }
                }
                Box(Modifier.padding(16.dp)) { Label(tr("Recently added", "Agregado recientemente"), 20, bold = true) }
            }
            if (tab == 2 && filter < 2) item {
                TextButton({ sort = (sort + 1) % 3 }, Modifier.padding(horizontal = 8.dp)) {
                    Text(tr("Sort: ", "Ordenar: ") + listOf(tr("Recent", "Recientes"),
                        tr("Title", "Título"), tr("Artist", "Artista"))[sort])
                }
            }
            if (tab != 0 && !selecting && shown.isNotEmpty()) item {
                TextButton({ selecting = true }, Modifier.padding(horizontal = 8.dp)) {
                    Text(tr("Select", "Seleccionar"))
                }
            }
            // Videos in the library are shown as a grid of pictures, like a gallery.
            if (tab == 2 && filter == 1) itemsIndexed(shown.chunked(3)) { row, videos ->
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    videos.forEachIndexed { i, song ->
                        VideoTile(song, Modifier.weight(1f), song.key == current?.key,
                            if (selecting) song.key in selected else null,
                            onMenu = { menu = song },
                            onHold = { selecting = true; selected = setOf(song.key) }
                        ) { if (selecting) mark(song.key) else play(shown, row * 3 + i) }
                    }
                    // Keeps the last row's tiles the same size as the others.
                    repeat(3 - videos.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            else itemsIndexed(shown) { i, song ->
                if (selecting) SongRow(song, song.key in selected,
                    if (song.key in selected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                    tr("Select", "Seleccionar"), { mark(song.key) }) { mark(song.key) }
                else
                SongRow(song, song.key == current?.key,
                    Icons.Rounded.MoreVert, tr("Options", "Opciones"), { menu = song },
                    onHold = { selecting = true; selected = setOf(song.key) }
                ) { play(shown, i) }
            }
        }
    }
}

@Composable
fun NowPlaying(song: Song, player: Player, tick: Int, playing: Boolean,
               toggle: () -> Unit, showList: () -> Unit, add: () -> Unit, liked: Boolean, like: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    var full by remember { mutableStateOf(false) }
    if (full && song.isVideo) {
        FullVideo(player, playing) { full = false }
        return
    }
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
            .background(Brush.verticalGradient(listOf(shade(0.4f), Base)))
            .systemBarsPadding().padding(24.dp)
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Control(Icons.Rounded.KeyboardArrowDown, tr("Close player", "Cerrar"), onClick = close)
            Row {
                Control(Icons.Rounded.Share, tr("Share", "Compartir")) { share(context, listOf(song)) }
                Control(Icons.Rounded.QueueMusic, tr("Current playlist", "Lista actual"), onClick = showList)
                Control(Icons.Rounded.PlaylistAdd, tr("Add to playlist", "Agregar a lista"), onClick = add)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            CoverOrWave(song, player, playing) { full = true }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(song.title, 22, bold = true)
                Label(song.artist, 16, Muted)
            }
            Control(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                tr("Favorite", "Favorito"), if (liked) Accent else Color.White, like)
        }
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
            Control(Icons.Rounded.Shuffle, tr("Shuffle", "Aleatorio"), if (shuffle) Accent else Color.White) {
                player.shuffleModeEnabled = !shuffle
            }
            SkipButton(Icons.Rounded.SkipPrevious, tr("Previous", "Anterior")) { player.seekToPrevious() }
            FilledIconButton(toggle, Modifier.size(76.dp).shadow(16.dp, CircleShape),
                shape = CircleShape) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (playing) tr("Pause", "Pausa") else tr("Play", "Reproducir"), Modifier.size(40.dp))
            }
            SkipButton(Icons.Rounded.SkipNext, tr("Next", "Siguiente")) { player.seekToNext() }
            Control(
                if (repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                tr("Repeat", "Repetir"), if (repeat == Player.REPEAT_MODE_OFF) Color.White else Accent
            ) { player.repeatMode = (repeat + 2) % 3 }  // off -> all -> one
        }
        val minutes = PlaybackService.sleepMinutes
        TextButton({
            PlaybackService.sleep(when (minutes) { 0 -> 15; 15 -> 30; 30 -> 60; else -> 0 })
        }, Modifier.align(Alignment.CenterHorizontally)) {
            Text(tr("Sleep timer: ", "Temporizador: ") +
                if (minutes == 0) tr("off", "apagado") else "$minutes min")
        }
    }
}
