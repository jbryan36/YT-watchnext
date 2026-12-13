package com.ytwatchnext.tv

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistoryItem(
    val videoId: String,
    val title: String,
    val thumbnailUrl: String,
    val durationMs: Long,
    val positionMs: Long,
    val finished: Boolean
)

object YouTubeHistorySync {
    private const val BROWSE_URL = "https://www.youtube.com/youtubei/v1/browse"
    private const val FINISHED_PERCENT = 95
    private const val MAX_ITEMS = 20

    private val http = OkHttpClient()
    private val JSON_TYPE = "application/json".toMediaType()

    suspend fun ensureAccessToken(prefs: PrefsManager): String {
        val valid = prefs.accessToken.isNotEmpty() &&
            System.currentTimeMillis() < prefs.tokenExpiry - 60_000L
        if (valid) return prefs.accessToken
        val refresh = prefs.refreshToken
        require(refresh.isNotEmpty()) { "Sin sesión. Inicia sesión primero." }
        val t = OAuthDeviceAuth.refresh(refresh)
        prefs.accessToken = t.accessToken
        prefs.tokenExpiry = System.currentTimeMillis() + t.expiresInSec * 1000
        return t.accessToken
    }

        suspend fun fetchHistory(accessToken: String): List<HistoryItem> = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "TVHTML5")
                        .put("clientVersion", "7.20240101.00.00")
                )
            )
            .put("browseId", "FEhistory")
            .toString()

        val req = Request.Builder()
            .url(BROWSE_URL)
            .header("Authorization", "Bearer $accessToken")
            .header("X-YouTube-Client-Name", "7")
            .header("X-YouTube-Client-Version", "7.20240101.00.00")
            .post(payload.toRequestBody(JSON_TYPE))
            .build()

        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${text.take(120)}")
            }
            if (text.trimStart().startsWith("<")) {
                throw IllegalStateException("HTTP ${resp.code}, respuesta HTML: ${text.take(120)}")
            }
            parse(JSONObject(text))
        }
    }

        suspend fun runOnce(context: Context, prefs: PrefsManager): List<HistoryItem> {
        val token = ensureAccessToken(prefs)
        val fetched = fetchHistory(token)
        val pinned = prefs.pinnedIds
        val fetchedIds = fetched.map { it.videoId }.toSet()
        // Vídeos fijados que YouTube ya no devuelve: se mantienen con sus últimos datos
        val kept = loadPrevious(prefs).filter { it.videoId in pinned && it.videoId !in fetchedIds }
        val sent = WatchNextManager.syncRows(context, fetched + kept, prefs.hiddenIds, pinned)
        prefs.lastSyncTime = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())
        prefs.lastSentJson = JSONArray(
            sent.map {
                JSONObject()
                    .put("id", it.videoId)
                    .put("title", it.title)
                    .put("pos", it.positionMs)
                    .put("dur", it.durationMs)
            }
        ).toString()
        return sent
    }

    private fun loadPrevious(prefs: PrefsManager): List<HistoryItem> {
        val arr = try {
            JSONArray(prefs.lastSentJson)
        } catch (e: Exception) {
            return emptyList()
        }
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            if (id.isEmpty()) null
            else HistoryItem(
                videoId = id,
                title = o.optString("title"),
                thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                durationMs = o.optLong("dur"),
                positionMs = o.optLong("pos"),
                finished = false
            )
        }
    }

    internal fun parse(root: JSONObject): List<HistoryItem> {
        val found = LinkedHashMap<String, HistoryItem>()
        walk(root) { obj ->
            val id = obj.optString("videoId").ifEmpty { obj.optString("contentId") }
            if (id.length != 11 || found.containsKey(id)) return@walk
            val title = textOf(findKey(obj, "title")) ?: return@walk
            val durationMs = parseDurationMs(
                textOf(findKey(obj, "thumbnailOverlayTimeStatusRenderer")?.optJSONObject("text"))
            )
            if (durationMs <= 0L) return@walk
            val percent = findKey(obj, "thumbnailOverlayResumePlaybackRenderer")
                ?.optInt("percentDurationWatched", 0) ?: 0
            found[id] = HistoryItem(
                videoId = id,
                title = title,
                thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                durationMs = durationMs,
                positionMs = durationMs * percent / 100,
                finished = percent >= FINISHED_PERCENT
            )
        }
        return found.values.filter { !it.finished }.take(MAX_ITEMS)
    }

    private fun walk(node: Any?, visit: (JSONObject) -> Unit) {
        when (node) {
            is JSONObject -> {
                visit(node)
                val keys = node.keys()
                while (keys.hasNext()) walk(node.opt(keys.next()), visit)
            }
            is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), visit)
        }
    }

    private fun findKey(node: Any?, key: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(key)?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findKey(node.opt(keys.next()), key)?.let { return it }
                }
            }
            is JSONArray -> for (i in 0 until node.length()) {
                findKey(node.opt(i), key)?.let { return it }
            }
        }
        return null
    }

    private fun textOf(o: JSONObject?): String? {
        if (o == null) return null
        val simple = o.optString("simpleText")
        if (simple.isNotEmpty()) return simple
        val runs = o.optJSONArray("runs") ?: return null
        return (0 until runs.length()).joinToString("") { runs.getJSONObject(it).optString("text") }
    }

    private fun parseDurationMs(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val parts = text.trim().split(":").map { it.toLongOrNull() ?: return 0L }
        val seconds = parts.fold(0L) { acc, p -> acc * 60 + p }
        return seconds * 1000
    }
}
