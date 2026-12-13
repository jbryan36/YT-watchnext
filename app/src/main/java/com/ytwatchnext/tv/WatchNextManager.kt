package com.ytwatchnext.tv

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram

object WatchNextManager {
    private val PACKAGE_PRIORITY = listOf(
        "com.teamsmart.videomanager.tv",
        "com.liskovsoft.smarttubetv.beta",
        "com.google.android.youtube.tv"
    )

    private const val PREFIX = "yt:"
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

    fun syncRows(context: Context, items: List<HistoryItem>): List<HistoryItem> {
        val resolver = context.contentResolver
        val pkg = resolvePackage(context)
        val rows = loadRows(context)
        val sent = mutableListOf<HistoryItem>()

        for (item in items) {
            val providerId = PREFIX + item.videoId
            val program = buildProgram(item, pkg, providerId)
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

        val keep = items.map { PREFIX + it.videoId }.toSet()
        rows.forEach { (providerId, rowId) ->
            if (providerId.startsWith(PREFIX) && providerId !in keep) {
                resolver.delete(ContentUris.withAppendedId(WN_URI, rowId), null, null)
            }
        }
        return sent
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

    private fun buildProgram(item: HistoryItem, pkg: String?, providerId: String): WatchNextProgram {
        val url = "https://youtube.com{item.videoId}&t=${item.positionMs / 1000}s"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (pkg != null) intent.setPackage(pkg)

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
