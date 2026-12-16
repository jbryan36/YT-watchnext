package com.ytwatchnext.tv

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram

object WatchNextManager {
    private val PACKAGE_PRIORITY = listOf(
        "com.teamsmart.videomanager.tv",
        "com.liskovsoft.smarttubetv.beta",
        "com.google.android.youtube.tv",
        "org.smarttube.stable",
        "org.smarttube.beacon",
        "app.tubio",
        "io.github.twoarchiver.ytark",
        "io.yash.meetube.tv",
        "app.birdytv.android.youtube.tv",
        "io.gh.reisxd.tizentube.cobalt"
    )

    private const val PREFIX = "yt:"
    private const val TAG = "YTWatchNext"
    private val WN_URI: Uri = TvContractCompat.WatchNextPrograms.CONTENT_URI

    fun resolvePackage(context: Context): String? {
    val pm = context.packageManager

    fun isInstalled(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        return try {
            pm.getPackageInfo(pkg, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    val preferred = PrefsManager(context).preferredPlayerPackage
    if (isInstalled(preferred)) {
        return preferred
    }

    return PACKAGE_PRIORITY.firstOrNull { pkg -> isInstalled(pkg) }
}


        fun syncRows(
        context: Context,
        items: List<HistoryItem>,
        hidden: Set<String>,
        pinned: Set<String>
    ): List<HistoryItem> {
        val resolver = context.contentResolver
        val rows = loadRows(context)
        val sent = mutableListOf<HistoryItem>()

        for (item in items) {
            val providerId = PREFIX + item.videoId
            val wanted = item.videoId in pinned || (!item.finished && item.videoId !in hidden)

            if (!wanted) {
                // Terminado o quitado y no fijado: se borra su fila
                val rowId = rows[providerId] ?: continue
                resolver.delete(ContentUris.withAppendedId(WN_URI, rowId), null, null)
                continue
            }

            val program = buildProgram(context, item, providerId)
            val rowId = rows[providerId]
            val ok = if (rowId == null) {
                resolver.insert(WN_URI, program.toContentValues()) != null
            } else {
                resolver.update(
                    ContentUris.withAppendedId(WN_URI, rowId),
                    program.toContentValues(), null, null
                ) > 0
            }
            if (ok) sent += item
        }
        return sent
    }

    // Quita una fila de Seguir viendo (no toca el historial de YouTube).
    fun removeRow(context: Context, videoId: String): Boolean {
        val rowId = loadRows(context)[PREFIX + videoId] ?: return false
        return context.contentResolver.delete(ContentUris.withAppendedId(WN_URI, rowId), null, null) > 0
    }

        // Vuelve a escribir la fila de un vídeo que se acaba de quitar
    fun restoreRow(context: Context, item: HistoryItem): Boolean {
        val program = buildProgram(context, item, PREFIX + item.videoId)
        return context.contentResolver.insert(WN_URI, program.toContentValues()) != null
    }

    fun removeAll(context: Context): Int {
        var removed = 0
        for ((providerId, rowId) in loadRows(context)) {
            if (!providerId.startsWith(PREFIX)) continue
            if (context.contentResolver.delete(ContentUris.withAppendedId(WN_URI, rowId), null, null) > 0) {
                removed++
            }
        }
        return removed
    }

    private fun loadRows(context: Context): Map<String, Long> {
        val map = HashMap<String, Long>()
        context.contentResolver.query(
            WN_URI, arrayOf("_id", "internal_provider_id"), null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val pid = c.getString(1) ?: continue
                map[pid] = c.getLong(0)
            }
        }
        return map
    }

    private fun buildProgram(context: Context, item: HistoryItem, providerId: String): WatchNextProgram {
        val intent = Intent(context, OpenVideoActivity::class.java)
            .putExtra(OpenVideoActivity.EXTRA_VIDEO_ID, item.videoId)
            .putExtra(OpenVideoActivity.EXTRA_SECONDS, item.positionMs / 1000)

        return WatchNextProgram.Builder()
            .setType(TvContractCompat.PreviewPrograms.TYPE_CLIP)
            .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            .setTitle(item.title)
            .setInternalProviderId(providerId)
            .setLastEngagementTimeUtcMillis(System.currentTimeMillis())
            .setLastPlaybackPositionMillis(item.positionMs.toInt())
            .setDurationMillis(item.durationMs.toInt())
            .setPosterArtUri(Uri.parse(item.thumbnailUrl))
            .setIntentUri(Uri.parse(intent.toUri(Intent.URI_INTENT_SCHEME)))
            .build()
    }
}
