package com.example.pulse

import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures

/** Keeps music playing in the background, with notification and lock screen controls. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val audio = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audio, true)      // pause for calls etc.
            .setHandleAudioBecomingNoisy(true)    // pause when headphones unplug
            .build()
        // Audio only: never decode the picture of a video file.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
        pause = { player.pause() }
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build()
            .apply { setSmallIcon(R.drawable.ic_notification) })
        // Tapping the notification opens the app.
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        session = MediaSession.Builder(this, player).setSessionActivity(openApp).setCallback(object : MediaSession.Callback {
            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ) = Futures.immediateFuture(mediaItems.map {
                it.buildUpon().setUri(it.requestMetadata.mediaUri).build()
            }.toMutableList())
        }).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    // Sleep timer: lives here so it still works when the screen is closed.
    companion object {
        var sleepMinutes by mutableIntStateOf(0)
            private set
        private var pause: () -> Unit = {}
        private val handler = Handler(Looper.getMainLooper())
        private val timer = Runnable { pause(); sleepMinutes = 0 }

        fun sleep(minutes: Int) {
            handler.removeCallbacks(timer)
            sleepMinutes = minutes
            if (minutes > 0) handler.postDelayed(timer, minutes * 60_000L)
        }
    }

    override fun onDestroy() {
        sleep(0)
        pause = {}
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
