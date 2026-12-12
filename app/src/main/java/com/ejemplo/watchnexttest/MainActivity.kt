package com.ejemplo.watchnexttest

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val button = Button(this).apply { text = "Insertar prueba en Seguir viendo" }
        button.setOnClickListener { insertTestEntry() }
        layout.addView(button)
        setContentView(layout)
    }

    private fun insertTestEntry() {
        val program = WatchNextProgram.Builder()
            .setType(TvContractCompat.PreviewPrograms.TYPE_CLIP)
            .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            .setTitle("Prueba WatchNext")
            .setDescription("Entrada de prueba")
            .setInternalProviderId("test-video-001")
            .setLastEngagementTimeUtcMillis(System.currentTimeMillis())
            .setLastPlaybackPositionMillis(60_000)
            .setDurationMillis(600_000)
            .setIntentUri(Uri.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
            .build()

        val uri = contentResolver.insert(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            program.toContentValues()
        )
        Toast.makeText(
            this,
            if (uri != null) "Insertada" else "Error al insertar",
            Toast.LENGTH_LONG
        ).show()
    }
}
