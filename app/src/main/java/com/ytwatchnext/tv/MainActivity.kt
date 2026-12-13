package com.ytwatchnext.tv

import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PrefsManager(this)

        val status = TextView(this).apply {
            textSize = 24f
            gravity = Gravity.CENTER
            text = buildStatus()
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(status)
        })
    }

    private fun buildStatus(): String {
        val login = if (prefs.isLoggedIn()) "Sesión iniciada" else "Sin sesión"
        return "YouTube Watch Next\n$login\nÚltima sincronización: ${prefs.lastSyncTime}"
    }
}
