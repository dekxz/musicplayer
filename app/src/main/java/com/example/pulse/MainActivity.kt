package com.example.pulse

import android.content.res.Configuration
import android.content.Context
import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media as AudioMedia
import android.provider.MediaStore.Video.Media as VideoMedia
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

data class Song(
    val id: Long, val title: String, val artist: String, val album: String,
    val isVideo: Boolean, val added: Long,
    // Where the file sits on the phone, for picking by folder.
    val volume: String = "", val path: String = "", val fileName: String = "", val duration: Long = 0L
) {
    val uri get() = ContentUris.withAppendedId(
        if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    val key get() = uri.toString()

    fun toItem(): MediaItem = MediaItem.Builder()
        .setMediaId(key)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album).build()
        ).build()
}

fun loadSongs(context: Context): List<Song> {
    val result = mutableListOf<Song>()
    context.contentResolver.query(
        AudioMedia.EXTERNAL_CONTENT_URI, arrayOf(AudioMedia._ID, AudioMedia.TITLE, AudioMedia.ARTIST, AudioMedia.ALBUM, AudioMedia.DATE_ADDED,
            AudioMedia.VOLUME_NAME, AudioMedia.RELATIVE_PATH, AudioMedia.DISPLAY_NAME),
        "${AudioMedia.IS_MUSIC} != 0", null, null
    )?.use {
        while (it.moveToNext()) result += Song(
            it.getLong(0), it.getString(1) ?: tr("Unknown title", "Título desconocido"),
            it.getString(2) ?: tr("Unknown artist", "Artista desconocido"), it.getString(3) ?: tr("Unknown album", "Álbum desconocido"),
            false, it.getLong(4), it.getString(5) ?: "", it.getString(6) ?: "", it.getString(7) ?: ""
        )
    }
    context.contentResolver.query(
        VideoMedia.EXTERNAL_CONTENT_URI, arrayOf(VideoMedia._ID, VideoMedia.TITLE, VideoMedia.BUCKET_DISPLAY_NAME, VideoMedia.DATE_ADDED,
            VideoMedia.VOLUME_NAME, VideoMedia.RELATIVE_PATH, VideoMedia.DISPLAY_NAME,
            VideoMedia.DURATION),
        null, null, null
    )?.use {
        while (it.moveToNext()) result += Song(
            it.getLong(0), it.getString(1) ?: tr("Untitled video", "Video sin título"),
            "Video, " + (it.getString(2) ?: tr("phone", "teléfono")), "Videos", true, it.getLong(3),
            it.getString(4) ?: "", it.getString(5) ?: "", it.getString(6) ?: "", it.getLong(7)
        )
    }
    val titles = loadTitles(context)
    return result.map { it.copy(title = titles.optString(it.key, it.title)) }
        .sortedByDescending { it.added }
}

class MainActivity : ComponentActivity() {
    // Keep the app's text at its normal size, whatever the phone's font size setting is.
    // Done here so that dialogs and menus get it too.
    override fun attachBaseContext(base: Context) {
        val config = Configuration(base.resources.configuration)
        config.fontScale = 1f
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        loadLanguage(this)
        loadColor(this)
        setContent { PulseTheme { Root() } }
    }

    @Composable
    private fun Root() {
        // Android 12 has one storage permission; 13+ splits it by media type.
        val permissions = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                Manifest.permission.POST_NOTIFICATIONS)
            Build.VERSION.SDK_INT == 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.POST_NOTIFICATIONS)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        fun allowed(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        // Notification permission alone does not give access to any media.
        fun hasAccess() = permissions.any {
            it != Manifest.permission.POST_NOTIFICATIONS && allowed(it)
        }
        var granted by remember { mutableStateOf(hasAccess()) }
        var reload by remember { mutableIntStateOf(0) }
        val ask = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { granted = hasAccess(); reload++ }
        var songs by remember { mutableStateOf(emptyList<Song>()) }
        var player by remember { mutableStateOf<MediaController?>(null) }

        // Ask once on launch if either kind of access is missing.
        LaunchedEffect(Unit) {
            val needed = permissions.filter {
                it != "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
            }
            if (needed.any { !allowed(it) }) ask.launch(permissions)
        }
        LaunchedEffect(reload, spanish) {
            if (granted) songs = withContext(Dispatchers.IO) { loadSongs(this@MainActivity) }
        }
        DisposableEffect(Unit) {
            val token = SessionToken(this@MainActivity,
                ComponentName(this@MainActivity, PlaybackService::class.java))
            val future = MediaController.Builder(this@MainActivity, token).buildAsync()
            future.addListener({ if (!future.isCancelled) player = future.get() }, mainExecutor)
            onDispose { MediaController.releaseFuture(future) }
        }
        PulseApp(songs, player, granted, { reload++ }) { ask.launch(permissions) }
    }
}
