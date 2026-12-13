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
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private lateinit var statusView: TextView
    private lateinit var codeView: TextView
    private lateinit var qrView: ImageView
    private lateinit var listContainer: LinearLayout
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
        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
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
            addView(listContainer)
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

        listContainer.removeAllViews()
        val items = sentItems()
        if (items.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = "Seguir viendo: sin vídeos enviados"
                textSize = 18f
                setTextColor(Color.LTGRAY)
            })
            return
        }

        listContainer.addView(TextView(this).apply {
            text = "Pulsa un vídeo para quitarlo de Seguir viendo:"
            textSize = 18f
            setTextColor(Color.LTGRAY)
        })
        for ((id, title) in items) {
            listContainer.addView(Button(this).apply {
                text = title
                setOnClickListener { removeOne(id) }
            })
        }
        listContainer.addView(Button(this).apply {
            text = "Quitar todos de Seguir viendo"
            setOnClickListener { removeAll() }
        })
    }

    private fun sentItems(): List<Pair<String, String>> {
        val arr = try {
            JSONArray(prefs.lastSentJson)
        } catch (e: Exception) {
            return emptyList()
        }
        return (0 until arr.length())
            .mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Pair(o.optString("id"), o.optString("title"))
            }
            .filter { it.first.isNotEmpty() }
    }

    private fun saveSent(list: List<Pair<String, String>>) {
        prefs.lastSentJson = JSONArray(
            list.map { JSONObject().put("id", it.first).put("title", it.second) }
        ).toString()
    }

    private fun removeOne(videoId: String) {
        scope.launch {
            withContext(Dispatchers.IO) { WatchNextManager.removeRow(this@MainActivity, videoId) }
            prefs.hiddenIds = prefs.hiddenIds + videoId
            saveSent(sentItems().filter { it.first != videoId })
            toast("Quitado de Seguir viendo")
            refresh()
        }
    }

    private fun removeAll() {
        scope.launch {
            val ids = sentItems().map { it.first }
            withContext(Dispatchers.IO) { WatchNextManager.removeAll(this@MainActivity) }
            prefs.hiddenIds = prefs.hiddenIds + ids
            saveSent(emptyList())
            toast("Seguir viendo vaciado")
            refresh()
        }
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
