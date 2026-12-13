package com.ytwatchnext.tv

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private lateinit var statusView: TextView
    private lateinit var codeView: TextView
    private lateinit var qrView: ImageView
    private lateinit var sentView: TextView
    private lateinit var loginButton: Button
    private lateinit var syncButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PrefsManager(this)

        statusView = TextView(this).apply {
            textSize = 20f
            setTextColor(Color.WHITE)
        }
        codeView = TextView(this).apply {
            textSize = 20f
            setTextColor(Color.parseColor("#8AB4F8"))
            setPadding(0, 16, 0, 16)
        }
        qrView = ImageView(this).apply {
            visibility = View.GONE
            setPadding(0, 8, 0, 24)
        }
        sentView = TextView(this).apply {
            textSize = 18f
            setTextColor(Color.LTGRAY)
            setPadding(0, 24, 0, 0)
        }
        loginButton = Button(this).apply { text = "Iniciar sesión con QR / Código" }
        syncButton = Button(this).apply { text = "Sincronizar ahora" }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(64, 48, 64, 48)
            addView(statusView)
            addView(loginButton)
            addView(qrView)
            addView(codeView)
            addView(syncButton)
            addView(sentView)
        }
        setContentView(ScrollView(this).apply { addView(root) })

        loginButton.setOnClickListener { startLogin() }
        syncButton.setOnClickListener { syncNow() }
        loginButton.requestFocus()

        refresh()
        if (prefs.isLoggedIn()) HistorySyncWorker.schedule(this)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun refresh() {
        val account = if (prefs.isLoggedIn()) "Conectada" else "Sin conectar"
        val targetApp = WatchNextManager.resolvePackage(this) ?: "Automático (Sistema)"
        statusView.text = "Cuenta: $account  |  Reproductor: $targetApp\nÚltima sincronización: ${prefs.lastSyncTime}\n"
        val titles = sentTitles()
        sentView.text = "Últimos enviados a Seguir viendo:\n" + titles.ifEmpty { "—" }
    }

    private fun sentTitles(): String {
        val arr = try {
            JSONArray(prefs.lastSentJson)
        } catch (e: Exception) {
            return ""
        }
        return (0 until arr.length()).joinToString("\n") { "• " + arr.getString(it) }
    }

    private fun startLogin() {
        if (!OAuthDeviceAuth.isConfigured()) {
            toast("Configura CLIENT_ID y CLIENT_SECRET en OAuthDeviceAuth.kt")
            return
        }
        scope.launch {
            try {
                val dc = OAuthDeviceAuth.requestDeviceCode()
                val qrUrl = "${dc.verificationUrl}?user_code=${dc.userCode}"
                qrView.setImageBitmap(makeQrBitmap(qrUrl, 360))
                qrView.visibility = View.VISIBLE
                codeView.text = "Escanea el QR con tu móvil o entra a ${dc.verificationUrl}\nCódigo: ${dc.userCode}"

                val t = OAuthDeviceAuth.pollForTokens(dc)
                prefs.accessToken = t.accessToken
                prefs.refreshToken = t.refreshToken ?: prefs.refreshToken
                prefs.tokenExpiry = System.currentTimeMillis() + t.expiresInSec * 1000

                qrView.visibility = View.GONE
                codeView.text = "¡Sesión iniciada correctamente!"
                HistorySyncWorker.schedule(this@MainActivity)
                syncNow()
            } catch (e: Exception) {
                qrView.visibility = View.GONE
                codeView.text = "Error: ${e.message}"
            } finally {
                refresh()
            }
        }
    }

    private fun syncNow() {
        scope.launch {
            syncButton.isEnabled = false
            try {
                val sent = YouTubeHistorySync.runOnce(this@MainActivity, prefs)
                toast("Enviados ${sent.size} vídeos a Seguir viendo")
            } catch (e: Exception) {
                toast("Error: ${e.message}")
            } finally {
                syncButton.isEnabled = true
                refresh()
            }
        }
    }

    private fun makeQrBitmap(text: String, size: Int): Bitmap {
        val matrix = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
