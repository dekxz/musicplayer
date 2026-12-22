package com.example.pulse

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.media3.common.*
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Song(val id: Long, val title: String, val artist: String, val album: String) {
    val uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

    fun toItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album).build()
        ).build()
}

fun loadSongs(context: Context): List<Song> {
    val m = MediaStore.Audio.Media
    val columns = arrayOf(m._ID, m.TITLE, m.ARTIST, m.ALBUM)
    val result = mutableListOf<Song>()
    context.contentResolver.query(
        m.EXTERNAL_CONTENT_URI, columns, "${m.IS_MUSIC} != 0", null, "${m.DATE_ADDED} DESC"
    )?.use {
        while (it.moveToNext()) result += Song(
            it.getLong(0), it.getString(1) ?: "Unknown title",
            it.getString(2) ?: "Unknown artist", it.getString(3) ?: "Unknown album"
        )
    }
    return result
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent { PulseTheme { Root() } }
    }

    @Composable
    private fun Root() {
        val permission = Manifest.permission.READ_MEDIA_AUDIO
        var granted by remember {
            mutableStateOf(checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED)
        }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            granted = it
        }
        var songs by remember { mutableStateOf(emptyList<Song>()) }
        var player by remember { mutableStateOf<MediaController?>(null) }

        LaunchedEffect(granted) {
            if (granted) songs = withContext(Dispatchers.IO) { loadSongs(this@MainActivity) }
            else ask.launch(permission)
        }
        DisposableEffect(Unit) {
            val token = SessionToken(this@MainActivity,
                ComponentName(this@MainActivity, PlaybackService::class.java))
            val future = MediaController.Builder(this@MainActivity, token).buildAsync()
            future.addListener({ if (!future.isCancelled) player = future.get() }, mainExecutor)
            onDispose { MediaController.releaseFuture(future) }
        }
        PulseApp(songs, player, granted) { ask.launch(permission) }
    }
}
