package com.ytwatchnext.tv

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

class OpenVideoActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val videoId = intent.getStringExtra(EXTRA_VIDEO_ID)
        val seconds = intent.getLongExtra(EXTRA_SECONDS, 0L)
        if (videoId.isNullOrEmpty()) {
            finish()
            return
        }

        val url = "https://www.youtube.com/watch?v=$videoId&t=${seconds}s"
        val pkg = WatchNextManager.resolvePackage(this)

        var opened = false
        if (pkg != null) {
            try {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        .setPackage(pkg)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                opened = true
            } catch (e: ActivityNotFoundException) {
                // el paquete no tiene actividad para este enlace; se prueba sin paquete fijo
            }
        }
        if (!opened) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, "No hay reproductor para abrir el vídeo", Toast.LENGTH_LONG).show()
            }
        }
        finish()
    }

    companion object {
        const val EXTRA_VIDEO_ID = "video_id"
        const val EXTRA_SECONDS = "seconds"
    }
}
