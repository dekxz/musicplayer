package com.example.pulse

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONArray
import org.json.JSONObject

const val FAVORITES = "★ Favorites"

fun shownName(name: String) = if (name == FAVORITES) tr(FAVORITES, "★ Favoritos") else name

// Playlists are saved on the phone as: name -> list of media addresses.
fun loadPlaylists(context: Context): Map<String, List<String>> {
    val json = JSONObject(
        context.getSharedPreferences("pulse", 0).getString("playlists", null) ?: "{}")
    return json.keys().asSequence().associateWith { name ->
        val array = json.getJSONArray(name)
        List(array.length()) { array.getString(it) }
    }
}

fun savePlaylists(context: Context, lists: Map<String, List<String>>) {
    val json = JSONObject()
    lists.forEach { (name, keys) -> json.put(name, JSONArray(keys)) }
    context.getSharedPreferences("pulse", 0).edit()
        .putString("playlists", json.toString()).apply()
}

@Composable
fun AddDialog(lists: Map<String, List<String>>, added: List<String>, close: () -> Unit, pick: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(tr("Add to playlist", "Agregar a lista")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (lists.isNotEmpty()) Text(tr("Choose a playlist", "Elige una lista"))
                lists.forEach { (list, keys) ->
                    val there = keys.containsAll(added)
                    TextButton({ pick(list) }, Modifier.fillMaxWidth(), enabled = !there) {
                        Text(if (there) "✓ ${shownName(list)}" else shownName(list), Modifier.fillMaxWidth())
                    }
                }
                OutlinedTextField(name, { name = it }, singleLine = true,
                    label = { Text(tr("Or a new playlist", "O una lista nueva")) })
            }
        },
        confirmButton = {
            TextButton({ pick(name.trim()) }, enabled = name.isNotBlank()) {
                Text(tr("Create and add", "Crear y agregar"))
            }
        },
        dismissButton = { TextButton(close) { Text(tr("Cancel", "Cancelar")) } }
    )
}

@Composable
fun NameDialog(old: String, taken: Set<String>, close: () -> Unit, done: (String) -> Unit) {
    var name by remember { mutableStateOf(old) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(tr("Playlist name", "Nombre de la lista")) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true) },
        confirmButton = {
            TextButton({ done(name.trim()) },
                enabled = name.isNotBlank() && name.trim() !in taken) { Text(tr("Save", "Guardar")) }
        },
        dismissButton = { TextButton(close) { Text(tr("Cancel", "Cancelar")) } }
    )
}

// One folder on the phone or SD card. Subfolders are listed on their own.
private data class Folder(val name: String, val where: String, val files: List<Song>)

private fun foldersOf(songs: List<Song>): List<Folder> =
    songs.groupBy { it.volume to it.path }.map { (place, files) ->
        val (volume, path) = place
        val clean = path.trim('/')
        val card = if (volume == "external_primary") "" else tr("SD card", "Tarjeta SD")
        Folder(
            clean.substringAfterLast('/').ifEmpty { card.ifEmpty { tr("Main storage", "Almacenamiento principal") } },
            listOf(card, clean.substringBeforeLast('/', "")).filter { it.isNotEmpty() }.joinToString(" · "),
            files.sortedBy { it.fileName.lowercase() }
        )
    }.sortedWith(compareBy({ it.name.lowercase() }, { it.where.lowercase() }))

// Pick whole folders or single files, from as many folders as you like, then add them together.
@Composable
fun PickerDialog(songs: List<Song>, close: () -> Unit, done: (List<String>) -> Unit) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(emptyList<String>()) }  // kept in the order picked
    var opened by remember { mutableStateOf<Pair<String, String>?>(null) }
    val folders = remember(songs, spanish) { foldersOf(songs) }
    val folder = folders.find { it.files.first().let { s -> s.volume to s.path } == opened }
    val text = query.trim()
    // At the top level, searching looks through every folder.
    val files = (folder?.files ?: if (text.isEmpty()) emptyList() else folders.flatMap { it.files })
        .filter { "${it.title} ${it.artist} ${it.fileName}".contains(text, ignoreCase = true) }
    fun back() { opened = null; query = "" }
    fun setAll(keys: List<String>, on: Boolean) {
        chosen = if (on) (chosen + keys).distinct() else chosen - keys.toSet()
    }
    AlertDialog(
        // The back button leaves the folder first. Tapping outside does not throw away your picks.
        onDismissRequest = { if (folder != null) back() else close() },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = {
            if (folder == null) Text(tr("Add from folders", "Agregar de carpetas"))
            else Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ back() }) { Icon(Icons.Rounded.ArrowBack, tr("Back", "Atrás")) }
                Label(folder.name, 20)
            }
        },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true,
                    label = { Text(tr("Search", "Buscar")) })
                if (files.isNotEmpty()) {
                    val all = files.all { it.key in chosen }
                    TextButton({ setAll(files.map { it.key }, !all) }) {
                        Text(if (all) tr("Clear all", "Quitar todo") else tr("Select all", "Seleccionar todo"))
                    }
                }
                // A new list for each folder, so each one starts at the top.
                key(opened) {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        if (folder == null && text.isEmpty()) items(folders) { item ->
                            val keys = item.files.map { it.key }
                            val count = keys.count { it in chosen }
                            val videos = item.files.count { it.isVideo }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TriStateCheckbox(
                                    when (count) {
                                        0 -> ToggleableState.Off
                                        keys.size -> ToggleableState.On
                                        else -> ToggleableState.Indeterminate
                                    },
                                    { setAll(keys, count < keys.size) }
                                )
                                Column(Modifier.weight(1f).clickable {
                                    opened = item.files.first().let { it.volume to it.path }
                                }.padding(8.dp)) {
                                    Label(item.name, 15)
                                    Label(listOfNotNull(
                                        (keys.size - videos).takeIf { it > 0 }?.let { "$it audio" },
                                        videos.takeIf { it > 0 }?.let { "$it video" },
                                        item.where.ifEmpty { null }
                                    ).joinToString(" · "), 12, Muted)
                                }
                                Icon(Icons.Rounded.KeyboardArrowRight, null, tint = Muted)
                            }
                        } else items(files) { song ->
                            val on = song.key in chosen
                            Row(Modifier.fillMaxWidth().clickable { setAll(listOf(song.key), !on) },
                                verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(on, null, Modifier.padding(12.dp))
                                if (song.isVideo) Art(song, Modifier.padding(end = 8.dp).size(56.dp))
                                Column {
                                    Label(song.title, 14)
                                    Label(song.artist, 12, Muted)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ done(chosen) }, enabled = chosen.isNotEmpty()) {
                Text("${tr("Add", "Agregar")} (${chosen.size})")
            }
        },
        dismissButton = { TextButton(close) { Text(tr("Cancel", "Cancelar")) } }
    )
}

// What is playing now, full screen with the same rows as a playlist. Tap a row to jump to it.
@Composable
fun QueueDialog(
    name: String?, queue: List<Song?>, current: Int,
    close: () -> Unit, jump: (Int) -> Unit, move: (Int, Int) -> Unit, remove: (Int) -> Unit,
    openPlaylist: () -> Unit
) {
    val state = rememberLazyListState(current.coerceAtLeast(0))
    var menuAt by remember { mutableStateOf<Int?>(null) }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(close) { Icon(Icons.Rounded.ArrowBack, tr("Close", "Cerrar")) }
                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                        Label(name?.let { shownName(it) } ?: tr("Current queue", "Cola actual"), 20)
                        Label("${current + 1} / ${queue.size}", 13, Muted)
                    }
                    if (name != null) TextButton(openPlaylist) { Text(tr("Open playlist", "Abrir lista")) }
                }
                LazyColumn(Modifier.weight(1f), state) {
                    itemsIndexed(queue) { i, song ->
                        Box {
                            if (song != null) SongRow(song, i == current, Icons.Rounded.MoreVert,
                                tr("Options", "Opciones"), { menuAt = i }, { menuAt = i }) { jump(i) }
                            else Row(Modifier.fillMaxWidth().clickable { jump(i) }.padding(start = 18.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { Label(tr("Unknown title", "Título desconocido")) }
                                IconButton({ menuAt = i }) {
                                    Icon(Icons.Rounded.MoreVert, tr("Options", "Opciones"), tint = Muted)
                                }
                            }
                            // Anchored on the right, next to the three dots.
                            Box(Modifier.align(Alignment.CenterEnd)) {
                                DropdownMenu(menuAt == i, { menuAt = null }) {
                                    if (i > 0) DropdownMenuItem({ Text(tr("Move up", "Subir")) },
                                        { menuAt = null; move(i, i - 1) })
                                    if (i < queue.lastIndex) DropdownMenuItem({ Text(tr("Move down", "Bajar")) },
                                        { menuAt = null; move(i, i + 1) })
                                    DropdownMenuItem({ Text(tr("Remove from queue", "Quitar de la cola")) },
                                        { menuAt = null; remove(i) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun loadRecents(context: Context): List<String> =
    context.getSharedPreferences("pulse", 0).getString("recents", "")!!
        .split("\n").filter { it.isNotEmpty() }

fun saveRecents(context: Context, keys: List<String>) {
    context.getSharedPreferences("pulse", 0).edit()
        .putString("recents", keys.joinToString("\n")).apply()
}

// The menu behind the three dots on each row.
@Composable
fun SongMenu(
    song: Song, close: () -> Unit, next: () -> Unit, queue: () -> Unit,
    add: () -> Unit, remove: (() -> Unit)?, shareIt: () -> Unit, status: (() -> Unit)?, delete: () -> Unit, rename: () -> Unit
) = AlertDialog(
    onDismissRequest = close,
    title = { Label(song.title, 18) },
    text = {
        Column {
            val options = listOfNotNull(
                tr("Play next", "Reproducir después") to next,
                tr("Add to queue", "Agregar a la cola") to queue,
                tr("Add to playlist", "Agregar a lista") to add,
                tr("Share", "Compartir") to shareIt,
                status?.let { tr("WhatsApp / Status", "WhatsApp / Estados") to it },
                tr("Rename", "Cambiar nombre") to rename,
                tr("Delete from phone", "Eliminar del teléfono") to delete,
                remove?.let { tr("Remove from playlist", "Quitar de la lista") to it }
            )
            options.forEach { (label, action) ->
                TextButton(action, Modifier.fillMaxWidth()) { Text(label, Modifier.fillMaxWidth()) }
            }
        }
    },
    confirmButton = { TextButton(close) { Text(tr("Close", "Cerrar")) } }
)
