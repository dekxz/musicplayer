package com.example.pulse

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject

// Names chosen in the app. A file's built-in title tag would otherwise keep showing.
fun loadTitles(context: Context) =
    JSONObject(context.getSharedPreferences("pulse", 0).getString("titles", "{}")!!)

private fun renameFile(context: Context, song: Song, name: String): Boolean = try {
    // Keep the original extension, such as .mp3 or .mp4.
    val old = context.contentResolver.query(
        song.uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null
    )!!.use { it.moveToFirst(); it.getString(0) }
    val dot = old.lastIndexOf('.')
    val extension = if (dot >= 0) old.substring(dot) else ""
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name + extension)
    }
    val changed = context.contentResolver.update(song.uri, values, null, null) > 0
    if (changed) context.getSharedPreferences("pulse", 0).edit()
        .putString("titles", loadTitles(context).put(song.key, name).toString()).apply()
    changed
} catch (e: Exception) {
    false
}

// Returns a function that opens the rename dialog for a song or video.
@Composable
fun rememberRenamer(done: (Song, String) -> Unit): (Song) -> Unit {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Song?>(null) }
    var pending by remember { mutableStateOf<Pair<Song, String>?>(null) }
    var name by remember { mutableStateOf("") }
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val request = pending
        pending = null
        if (result.resultCode == Activity.RESULT_OK && request != null) {
            if (renameFile(context, request.first, request.second)) done(request.first, request.second)
            else Toast.makeText(context, tr("Could not rename the file", "No se pudo cambiar el nombre"),
                Toast.LENGTH_SHORT).show()
        }
    }
    editing?.let { song ->
        // Characters that are not allowed in file names are dropped.
        val clean = name.filterNot { it in "\\/:*?\"<>|" }.trim()
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(tr("Rename", "Cambiar nombre")) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton({
                    pending = song to clean
                    editing = null
                    val request = MediaStore.createWriteRequest(context.contentResolver, listOf(song.uri))
                    permission.launch(IntentSenderRequest.Builder(request.intentSender).build())
                }, enabled = clean.isNotEmpty() && !clean.startsWith(".")) { Text(tr("Save", "Guardar")) }
            },
            dismissButton = { TextButton({ editing = null }) { Text(tr("Cancel", "Cancelar")) } }
        )
    }
    return { song -> name = song.title; editing = song }
}
