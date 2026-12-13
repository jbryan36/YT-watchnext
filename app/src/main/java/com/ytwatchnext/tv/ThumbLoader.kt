package com.ytwatchnext.tv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object ThumbLoader {
    private const val TAG = "ThumbLoader"

    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    // Caché por videoId (o URL) para no repetir descargas
    private val cache = LruCache<String, Bitmap>(60)

    /**
     * Acepta tanto un videoId ("dQw4w9WgXcQ") como una URL completa de YouTube/ytimg.
     * Aplica la misma cascada de calidades que SmartTube / NewPipe.
     */
    suspend fun load(videoIdOrUrl: String): Bitmap? = withContext(Dispatchers.IO) {
        val videoId = extractVideoId(videoIdOrUrl)
        val cacheKey = videoId ?: videoIdOrUrl

        cache.get(cacheKey)?.let { return@withContext it }

        val candidates = if (videoId != null) {
            buildSmartTubeCandidates(videoId)
        } else {
            listOf(videoIdOrUrl)
        }

        for (candidateUrl in candidates) {
            val bmp = fetchBitmap(candidateUrl)
            if (bmp != null) {
                cache.put(cacheKey, bmp)
                return@withContext bmp
            }
        }

        Log.w(TAG, "No se pudo obtener miniatura para: $videoIdOrUrl")
        null
    }

    /**
     * Cascada de URLs idéntica a la estrategia de SmartTube / NewPipe:
     * 1. WebP alta resolución (más rápido de descargar en TV)
     * 2. JPEG estándar en cascada (maxres -> sd -> hq -> mq)
     * 3. Respaldo Piped / Invidious por si hay bloqueo de red
     */
    private fun buildSmartTubeCandidates(id: String): List<String> = listOf(
        "https://i.ytimg.com/vi_webp/$id/maxresdefault.webp",
        "https://i.ytimg.com/vi/$id/maxresdefault.jpg",
        "https://i.ytimg.com/vi_webp/$id/sddefault.webp",
        "https://i.ytimg.com/vi/$id/sddefault.jpg",
        "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        "https://i.ytimg.com/vi/$id/mqdefault.jpg",
        // Respaldo estilo NewPipe/Piped proxy si i.ytimg.com falla
        "https://pipedproxy.kavin.rocks/vi/$id/hqdefault.jpg"
    )

    private fun fetchBitmap(url: String): Bitmap? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 12; Chromecast) AppleWebKit/537.36")
                .build()

            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.d(TAG, "HTTP ${resp.code} en $url -> probando siguiente fallback")
                    return null
                }
                val bytes = resp.body?.bytes() ?: return null
                // Descartar el placeholder gris de 120x90 (~1KB) que devuelve YouTube a veces
                if (bytes.size < 2048) return null

                val opts = BitmapFactory.Options().apply {
                    // RGB_565 ahorra 50% de RAM en Android TV sin pérdida visible en miniaturas
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Error en $url: ${e.message}")
            null
        }
    }

    private fun extractVideoId(input: String): String? {
        if (!input.contains("/") && input.length == 11) return input
        val regex = Regex("""(?:v=|youtu\.be/|/vi/|/vi_webp/|/embed/|/shorts/)([a-zA-Z0-9_-]{11})""")
        return regex.find(input)?.groupValues?.getOrNull(1)
    }
}
