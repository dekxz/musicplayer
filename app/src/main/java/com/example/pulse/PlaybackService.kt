package com.example.pulse

import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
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

            // Allow the extra notification buttons.
            override fun onConnect(
                session: MediaSession, controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                listOf("like", "shuffle", "repeat").forEach { commands.add(SessionCommand(it, Bundle.EMPTY)) }
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(commands.build()).build()
            }

            override fun onCustomCommand(
                session: MediaSession, controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand, args: Bundle
            ): ListenableFuture<SessionResult> {
                val p = session.player
                when (customCommand.customAction) {
                    "shuffle" -> p.shuffleModeEnabled = !p.shuffleModeEnabled
                    "repeat" -> p.repeatMode = (p.repeatMode + 2) % 3
                    "like" -> p.currentMediaItem?.mediaId?.let { toggleFavorite(it) }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }).build()
        loadLanguage(this)
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = showButtons()
        })
        getSharedPreferences("pulse", 0).registerOnSharedPreferenceChangeListener(saved)
        showButtons()
    }

    // Keeps the buttons right when favorites or the language change in the app.
    private val saved = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> showButtons() }

    private fun toggleFavorite(key: String) {
        val lists = loadPlaylists(this)
        val old = lists[FAVORITES].orEmpty()
        savePlaylists(this, lists + (FAVORITES to if (key in old) old - key else old + key))
    }

    private fun button(action: String, label: String, icon: Int) = CommandButton.Builder()
        .setSessionCommand(SessionCommand(action, Bundle.EMPTY))
        .setDisplayName(label).setIconResId(icon).build()

    private fun showButtons() {
        val current = session ?: return
        val player = current.player
        val key = player.currentMediaItem?.mediaId
        val liked = key != null && key in loadPlaylists(this)[FAVORITES].orEmpty()
        current.setCustomLayout(ImmutableList.of(
            button("like", tr("Favorite", "Favorito"),
                if (liked) R.drawable.n_liked else R.drawable.n_like),
            button("shuffle", tr("Shuffle", "Aleatorio"),
                if (player.shuffleModeEnabled) R.drawable.n_shuffle_on else R.drawable.n_shuffle),
            button("repeat", tr("Repeat", "Repetir"), when (player.repeatMode) {
                Player.REPEAT_MODE_ALL -> R.drawable.n_repeat_all
                Player.REPEAT_MODE_ONE -> R.drawable.n_repeat_one
                else -> R.drawable.n_repeat
            })
        ))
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
        getSharedPreferences("pulse", 0).unregisterOnSharedPreferenceChangeListener(saved)
        sleep(0)
        pause = {}
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
