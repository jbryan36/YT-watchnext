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
        "com.google.android.youtube.tv"
    )

    private const val PREFIX = "yt:"
    private const val TAG = "YTWatchNext"
    private val WN_URI: Uri = TvContractCompat.WatchNextPrograms.CONTENT_URI

    fun resolvePackage(context: Context): String? {
        val pm = context.packageManager
        return PACKAGE_PRIORITY.firstOrNull { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    fun syncRows(context: Context, items: List<HistoryItem>, hidden: Set<String>): List<HistoryItem> {
        val resolver = context.contentResolver
        val rows = loadRows(context)
        Log.d(TAG, "sync: ${items.size} items, ${rows.size} filas previas")
        for (item in items) {
            Log.d(TAG, "item ${item.videoId} finished=${item.finished} pos=${item.positionMs} dur=${item.durationMs}")
        }

        val sent = mutableListOf<HistoryItem>()

        for (item in items.filter { !it.finished && it.videoId !in hidden }) {
            val providerId = PREFIX + item.videoId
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

        // Solo se borran las filas de vídeos que YouTube marca como terminados.
        for (item in items.filter { it.finished }) {
            val rowId = rows[PREFIX + item.videoId] ?: continue
            Log.d(TAG, "borrando ${item.videoId} porque está terminado")
            resolver.delete(ContentUris.withAppendedId(WN_URI, rowId), null, null)
        }
        return sent
    }

    // Quita una fila de Seguir viendo (no toca el historial de YouTube).
    fun removeRow(context: Context, videoId: String): Boolean {
        val rowId = loadRows(context)[PREFIX + videoId] ?: return false
        return context.contentResolver.delete(ContentUris.withAppendedId(WN_URI, rowId), null, null) > 0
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
