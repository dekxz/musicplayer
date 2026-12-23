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
import androidx.compose.ui.unit.dp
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

// Pick several songs or videos at once from inside a playlist.
@Composable
fun PickerDialog(songs: List<Song>, close: () -> Unit, done: (List<String>) -> Unit) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(emptyList<String>()) }
    val shown = songs.filter { "${it.title} ${it.artist}".contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(tr("Add items", "Agregar")) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true,
                    label = { Text(tr("Search", "Buscar")) })
                val all = shown.isNotEmpty() && shown.all { it.key in chosen }
                TextButton({
                    val keys = shown.map { it.key }
                    chosen = if (all) chosen - keys.toSet() else (chosen + keys).distinct()
                }) {
                    Text(if (all) tr("Clear all", "Quitar todo") else tr("Select all", "Seleccionar todo"))
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(shown) { song ->
                        val on = song.key in chosen
                        Row(Modifier.fillMaxWidth().clickable {
                            chosen = if (on) chosen - song.key else chosen + song.key
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, null, Modifier.padding(12.dp))
                            Column {
                                Label(song.title, 14)
                                Label(song.artist, 12, Muted)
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

// What is playing now. Tap a row to jump to it.
@Composable
fun QueueDialog(
    name: String?, queue: List<Song?>, current: Int,
    close: () -> Unit, jump: (Int) -> Unit, move: (Int, Int) -> Unit, remove: (Int) -> Unit,
    openPlaylist: () -> Unit
) {
    val state = rememberLazyListState(current.coerceAtLeast(0))
    AlertDialog(
        onDismissRequest = close,
        title = { Text(name?.let { shownName(it) } ?: tr("Current queue", "Cola actual")) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), state) {
                itemsIndexed(queue) { i, song ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { jump(i) }.padding(vertical = 8.dp)) {
                            Label(song?.title ?: tr("Unknown title", "Título desconocido"), 15,
                                if (i == current) Accent else Color.White)
                            Label(song?.artist ?: "", 12, Muted)
                        }
                        IconButton({ move(i, i - 1) }, Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowUp, tr("Move up", "Subir"))
                        }
                        IconButton({ move(i, i + 1) }, Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowDown, tr("Move down", "Bajar"))
                        }
                        IconButton({ remove(i) }, Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, tr("Remove", "Quitar"))
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (name != null) TextButton(openPlaylist) { Text(tr("Open playlist", "Abrir lista")) }
        },
        dismissButton = { TextButton(close) { Text(tr("Close", "Cerrar")) } }
    )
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
