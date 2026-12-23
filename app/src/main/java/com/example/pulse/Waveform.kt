package com.example.pulse

import android.content.Context
import android.media.*
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import java.nio.ByteOrder
import kotlin.math.abs
import kotlinx.coroutines.*

private const val SLICE_MS = 450L   // audio covered by one bar
private val BAR_SPACING = 6.dp     // bar plus gap
private val BAR_WIDTH = 4.dp

// Decodes the whole file and keeps the loudest point of every slice.
private suspend fun readPeaks(context: Context, uri: Uri, update: (FloatArray) -> Unit) {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).first {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
        }
        val format = extractor.getTrackFormat(track)
        val peaks = FloatArray((format.getLong(MediaFormat.KEY_DURATION) / (SLICE_MS * 1000)).toInt() + 1)
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var isFloat = false
        extractor.selectTrack(track)
        val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec = decoder
        decoder.configure(format, null, null, 0)
        decoder.start()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var count = 0
        while (true) {
            currentCoroutineContext().ensureActive()   // stop if the track changes
            if (!inputDone) {
                val input = decoder.dequeueInputBuffer(10_000)
                if (input >= 0) {
                    val size = extractor.readSampleData(decoder.getInputBuffer(input)!!, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val output = decoder.dequeueOutputBuffer(info, 10_000)
            if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val out = decoder.outputFormat
                rate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                isFloat = out.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                    out.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            } else if (output >= 0) {
                val data = decoder.getOutputBuffer(output)!!
                data.position(info.offset)
                data.limit(info.offset + info.size)
                val pcm = data.slice().order(ByteOrder.nativeOrder())
                val bytes = if (isFloat) 4 else 2
                for (n in 0 until info.size / bytes step 4) {
                    val value = if (isFloat) pcm.getFloat(n * bytes) else pcm.getShort(n * bytes) / 32768f
                    val time = info.presentationTimeUs + (n / channels) * 1_000_000L / rate
                    val slot = (time / (SLICE_MS * 1000)).toInt()
                    if (slot in peaks.indices) peaks[slot] = maxOf(peaks[slot], abs(value))
                }
                decoder.releaseOutputBuffer(output, false)
                if (++count % 100 == 0) update(peaks.copyOf())
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
        update(peaks)
    } finally {
        codec?.release()
        extractor.release()
    }
}

@Composable
fun CoverOrWave(song: Song, player: Player, playing: Boolean, fullScreen: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("pulse", 0)
    var wave by remember { mutableStateOf(prefs.getBoolean("wave", false)) }
    var video by remember { mutableStateOf(prefs.getBoolean("video", false)) }
    val watching = video && song.isVideo
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f, fill = false).aspectRatio(1f)) {
            if (watching) VideoScreen(player, playing, Modifier.fillMaxSize())
            else if (wave) Wave(song, player)
            else Art(song, Modifier.fillMaxSize().shadow(28.dp, RoundedCornerShape(12.dp)))
        }
        if (song.isVideo) Row {
            TextButton({
                video = !video
                prefs.edit().putBoolean("video", video).apply()
            }) { Text(if (video) tr("Hide video", "Ocultar video") else tr("Watch video", "Ver video")) }
            if (video) TextButton(fullScreen) { Text(tr("Full screen", "Pantalla completa")) }
        }
        if (!watching) TextButton({
            wave = !wave
            prefs.edit().putBoolean("wave", wave).apply()
        }) {
            Icon(if (wave) Icons.Rounded.Image else Icons.Rounded.GraphicEq, null)
            Spacer(Modifier.width(8.dp))
            Text(if (wave) tr("Show cover", "Ver portada") else tr("Show waveform", "Ver forma de onda"))
        }
    }
}

@Composable
private fun Wave(song: Song, player: Player) {
    val context = LocalContext.current
    var peaks by remember(song.key) { mutableStateOf(FloatArray(0)) }
    var failed by remember(song.key) { mutableStateOf(false) }
    var position by remember(song.key) { mutableLongStateOf(0L) }
    LaunchedEffect(song.key) {
        withContext(Dispatchers.Default) {
            try {
                readPeaks(context, song.uri) { peaks = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            }
        }
    }
    // Follow the player every frame so the bars glide instead of jumping.
    LaunchedEffect(player, song.key) {
        while (true) withFrameMillis { position = player.currentPosition }
    }
    val color = Accent
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(shade(0.15f)),
        Alignment.Center
    ) {
        if (peaks.isEmpty()) Text(
            if (failed) tr("Waveform not available", "Forma de onda no disponible")
            else tr("Reading audio…", "Leyendo audio…"), color = Muted
        )
        else Canvas(
            Modifier.fillMaxSize().padding(vertical = 24.dp).pointerInput(song.key) {
                // Tap a bar to jump there.
                detectTapGestures { tap ->
                    val bars = (tap.x - size.width / 2f) / BAR_SPACING.toPx()
                    player.seekTo((player.currentPosition + (bars * SLICE_MS).toLong()).coerceAtLeast(0L))
                }
            }
        ) {
            val spacing = BAR_SPACING.toPx()
            val width = BAR_WIDTH.toPx()
            val middle = size.width / 2
            val now = position.toFloat() / SLICE_MS
            val loudest = maxOf(peaks.maxOrNull() ?: 0f, 0.05f)
            val half = (middle / spacing).toInt() + 1
            for (i in (now.toInt() - half)..(now.toInt() + half)) {
                if (i !in peaks.indices) continue
                val height = maxOf(peaks[i] / loudest * size.height, width)
                drawRoundRect(
                    if (i <= now) color else Color.White.copy(alpha = 0.35f),
                    Offset(middle + (i - now) * spacing - width / 2, (size.height - height) / 2),
                    Size(width, height), CornerRadius(width / 2)
                )
            }
            drawRect(Color.White, Offset(middle - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }
    }
}
