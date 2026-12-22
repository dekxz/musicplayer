package com.example.pulse

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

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
fun AddDialog(names: List<String>, close: () -> Unit, pick: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Add to playlist") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                names.forEach {
                    Text(it, Modifier.fillMaxWidth().clickable { pick(it) }.padding(vertical = 12.dp))
                }
                OutlinedTextField(name, { name = it }, singleLine = true,
                    label = { Text("New playlist name") })
            }
        },
        confirmButton = {
            TextButton({ pick(name.trim()) }, enabled = name.isNotBlank()) { Text("Create and add") }
        },
        dismissButton = { TextButton(close) { Text("Cancel") } }
    )
}
