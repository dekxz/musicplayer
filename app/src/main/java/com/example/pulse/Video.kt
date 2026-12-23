package com.example.pulse

import android.content.pm.ActivityInfo
import android.view.TextureView
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

private fun Player.showPicture(show: Boolean) {
    trackSelectionParameters = trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !show).build()
}

@Composable
fun VideoScreen(player: Player, playing: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val view = remember { TextureView(context) }
    var size by remember { mutableStateOf(player.videoSize) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) { size = videoSize }
        }
        // Stop decoding the picture while the app is in the background.
        val lifecycle = (context as ComponentActivity).lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                player.setVideoTextureView(view)
                player.showPicture(true)
            }
            if (event == Lifecycle.Event.ON_STOP) player.showPicture(false)
        }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.clearVideoTextureView(view)
            player.showPicture(false)
        }
    }
    val ratio = if (size.width > 0 && size.height > 0)
        size.width * size.pixelWidthHeightRatio / size.height else 16f / 9f
    Box(modifier.background(Color.Black), Alignment.Center) {
        AndroidView({ view }, Modifier.aspectRatio(ratio), update = { it.keepScreenOn = playing })
    }
}

@Composable
fun FullVideo(player: Player, playing: Boolean, close: () -> Unit) {
    val activity = LocalContext.current as ComponentActivity
    BackHandler(onBack = close)
    DisposableEffect(Unit) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        activity.window.insetsController?.hide(WindowInsets.Type.systemBars())
        onDispose {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity.window.insetsController?.show(WindowInsets.Type.systemBars())
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).clickable {
        if (playing) player.pause() else player.play()
    }) {
        VideoScreen(player, playing, Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.TopEnd).safeDrawingPadding()) {
            Control(Icons.Rounded.FullscreenExit, tr("Exit full screen", "Salir de pantalla completa"),
                onClick = close)
        }
    }
}
