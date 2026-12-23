package com.example.pulse

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast

private fun shareIntent(context: Context, songs: List<Song>): Intent {
    val uris = ArrayList(songs.map { it.uri })
    val intent = if (uris.size == 1)
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    else
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    intent.type = when {
        uris.size == 1 -> context.contentResolver.getType(uris[0]) ?: "*/*"
        songs.all { it.isVideo } -> "video/*"
        songs.none { it.isVideo } -> "audio/*"
        else -> "*/*"
    }
    // Lets the receiving app read exactly these files.
    val clip = ClipData.newUri(context.contentResolver, "media", uris[0])
    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
    intent.clipData = clip
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return intent
}

// Android's share sheet: WhatsApp, Telegram, Bluetooth, Drive and so on.
fun share(context: Context, songs: List<Song>) {
    if (songs.isEmpty()) return
    context.startActivity(
        Intent.createChooser(shareIntent(context, songs), tr("Share", "Compartir")))
}

// Opens WhatsApp directly, where "My status" can be picked for a video.
fun shareToWhatsApp(context: Context, song: Song) {
    for (app in listOf("com.whatsapp", "com.whatsapp.w4b")) {
        try {
            context.startActivity(shareIntent(context, listOf(song)).setPackage(app))
            return
        } catch (e: ActivityNotFoundException) {
            // Try the next one.
        }
    }
    Toast.makeText(context, tr("WhatsApp is not installed", "WhatsApp no está instalado"),
        Toast.LENGTH_SHORT).show()
}
