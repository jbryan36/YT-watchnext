package com.ytwatchnext.tv

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.work.WorkManager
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

private val COLOR_BG = 0xFF0F0F0F.toInt()
private val COLOR_CARD = 0xFF1C1C1C.toInt()
private val COLOR_RED = 0xFFFF0000.toInt()
private val COLOR_MUTED = 0xFFAAAAAA.toInt()
private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

private data class SentEntry(
    val id: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long
)

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private lateinit var loginPanel: LinearLayout
    private lateinit var mainPanel: LinearLayout
    private lateinit var drawer: FrameLayout

    private lateinit var qrView: ImageView
    private lateinit var codeView: TextView
    private lateinit var retryButton: Button

    private lateinit var menuButton: Button
    private lateinit var countView: TextView
    private lateinit var grid: LinearLayout
    private lateinit var emptyView: TextView

    private lateinit var drawerStatus: TextView
    private lateinit var drawerSync: Button
    private lateinit var drawerResult: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PrefsManager(this)

        val root = FrameLayout(this).apply { setBackgroundColor(COLOR_BG) }
        loginPanel = buildLoginPanel()
        mainPanel = buildMainPanel()
        drawer = buildDrawer()
        root.addView(loginPanel, matchParent())
        root.addView(mainPanel, matchParent())
        root.addView(drawer, matchParent())
        setContentView(root)

        if (prefs.isLoggedIn()) showMain() else showLogin()
    }

    override fun onResume() {
        super.onResume()
        if (mainPanel.visibility == View.VISIBLE) refreshMain()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (mainPanel.visibility == View.VISIBLE) {
            if (keyCode == KeyEvent.KEYCODE_MENU) {
                if (drawer.visibility == View.VISIBLE) closeDrawer() else openDrawer()
                return true
            }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && drawer.visibility != View.VISIBLE) {
            val entry = currentFocus?.tag as? SentEntry
                if (entry != null) {
                showOptions(entry)
                return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
        }

    override fun onBackPressed() {
        if (drawer.visibility == View.VISIBLE) closeDrawer() else super.onBackPressed()
    }

    // ---------- Pantallas ----------

    private fun showLogin() {
        loginPanel.visibility = View.VISIBLE
        mainPanel.visibility = View.GONE
        drawer.visibility = View.GONE
        startLogin()
    }

    private fun showMain() {
        loginPanel.visibility = View.GONE
        mainPanel.visibility = View.VISIBLE
        drawer.visibility = View.GONE
        refreshMain()
        menuButton.requestFocus()
    }

    private fun buildLoginPanel(): LinearLayout {
        qrView = ImageView(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.WHITE)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        codeView = TextView(this).apply {
            textSize = 28f
            setTextColor(Color.parseColor("#8AB4F8"))
        }
        retryButton = Button(this).apply {
            text = "Reintentar"
            visibility = View.GONE
            setOnClickListener { startLogin() }
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = "Inicia sesión en yt watchnext"
                textSize = 36f
                setTextColor(Color.WHITE)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Escanea el QR con tu móvil o entra en youtube.com/activate y escribe el código."
                textSize = 18f
                setTextColor(COLOR_MUTED)
                setPadding(0, dp(12), 0, 0)
            })
            addView(codeView, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(32) })
            addView(retryButton, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(16) })
        }

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(qrView, LinearLayout.LayoutParams(dp(260), dp(260)))
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(64), dp(48), dp(64), dp(48))
            addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(right, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
    }

    private fun buildMainPanel(): LinearLayout {
        menuButton = Button(this).apply {
            text = "☰  Menú"
            setOnClickListener { openDrawer() }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(48), dp(24), dp(48), dp(16))
            addView(menuButton)
            addView(TextView(this@MainActivity).apply {
                text = "yt watchnext"
                textSize = 26f
                setTextColor(Color.WHITE)
                setPadding(dp(24), 0, 0, 0)
            })
        }

        countView = TextView(this).apply {
            textSize = 16f
            setTextColor(COLOR_MUTED)
            setPadding(dp(16), 0, 0, 0)
        }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(48), 0, dp(48), dp(16))
            addView(TextView(this@MainActivity).apply {
                text = "Seguir viendo"
                textSize = 30f
                setTextColor(Color.WHITE)
            })
            addView(countView)
        }

        grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(40), 0, dp(40), dp(40))
        }
        emptyView = TextView(this).apply {
            text = "No quedan vídeos en Seguir viendo.\nAbre el menú para sincronizar o restaurar."
            textSize = 18f
            setTextColor(COLOR_MUTED)
            gravity = Gravity.CENTER
            setPadding(0, dp(80), 0, 0)
            visibility = View.GONE
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(grid)
            addView(emptyView)
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BG)
            addView(header)
            addView(titleRow)
            addView(
                ScrollView(this@MainActivity).apply { addView(content) },
                LinearLayout.LayoutParams(MATCH, 0, 1f)
            )
        }
    }

    private fun buildDrawer(): FrameLayout {
        drawerStatus = TextView(this).apply {
            textSize = 18f
            setTextColor(Color.WHITE)
        }
        drawerSync = Button(this).apply {
            text = "Sincronizar ahora"
            setOnClickListener { syncFromDrawer() }
        }
        drawerResult = TextView(this).apply {
            textSize = 16f
            setTextColor(COLOR_MUTED)
            setPadding(0, dp(8), 0, dp(8))
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_CARD)
            setPadding(dp(32), dp(40), dp(32), dp(40))
            addView(TextView(this@MainActivity).apply {
                text = "Menú"
                textSize = 26f
                setTextColor(Color.WHITE)
            })
            addView(drawerStatus, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(20) })
            addView(drawerSync)
            addView(drawerResult)
            addView(Button(this@MainActivity).apply {
                text = "Restaurar vídeos quitados"
                setOnClickListener { restoreHidden() }
            })
            addView(Button(this@MainActivity).apply {
                text = "Cerrar sesión"
                setOnClickListener { logout() }
            })
            addView(Button(this@MainActivity).apply {
                text = "Cerrar menú"
                setOnClickListener { closeDrawer() }
            })
        }

        val scrim = View(this).apply {
            setBackgroundColor(0xB3000000.toInt())
            setOnClickListener { closeDrawer() }
        }

        return FrameLayout(this).apply {
            visibility = View.GONE
            addView(scrim, matchParent())
            addView(panel, FrameLayout.LayoutParams(dp(420), MATCH, Gravity.START))
        }
    }

    // ---------- Inicio de sesión ----------

    private fun startLogin() {
        if (!OAuthDeviceAuth.isConfigured()) {
            codeView.text = "Falta configurar CLIENT_ID y CLIENT_SECRET"
            return
        }
        retryButton.visibility = View.GONE
        qrView.visibility = View.GONE
        codeView.text = "Preparando código…"

        scope.launch {
            try {
                val dc = OAuthDeviceAuth.requestDeviceCode()
                val bmp = withContext(Dispatchers.Default) {
                    makeQrBitmap("${dc.verificationUrl}?user_code=${dc.userCode}", 600)
                }
                qrView.setImageBitmap(bmp)
                qrView.visibility = View.VISIBLE
                codeView.text = dc.userCode

                val t = OAuthDeviceAuth.pollForTokens(dc)
                prefs.accessToken = t.accessToken
                prefs.refreshToken = t.refreshToken ?: prefs.refreshToken
                prefs.tokenExpiry = System.currentTimeMillis() + t.expiresInSec * 1000

                HistorySyncWorker.schedule(this@MainActivity)
                showMain()
                syncFromDrawer()
            } catch (e: Exception) {
                qrView.visibility = View.GONE
                codeView.text = "Error: ${e.message}"
                retryButton.visibility = View.VISIBLE
            }
        }
    }

    // ---------- Pantalla principal ----------

        private fun refreshMain() {
        val pinned = prefs.pinnedIds
        val all = sentItems()
        // Fijados primero, en su orden original; el resto después
        val items = all.filter { it.id in pinned } + all.filter { it.id !in pinned }
        countView.text = "${items.size} vídeos"
        emptyView.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE

        grid.removeAllViews()
        items.chunked(3).forEach { chunk ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dp(16))
            }
            chunk.forEach { entry ->
                row.addView(
                    buildCard(entry),
                    LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(8), 0, dp(8), 0) }
                )
            }
            repeat(3 - chunk.size) {
                row.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f))
            }
            grid.addView(row)
        }
    }

    private fun buildCard(e: SentEntry): LinearLayout {
        val hue = (e.id.hashCode() and 0x7fffffff) % 360
        val thumbColor = Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.6f, 0.45f))
        val remainingMin = ((e.durationMs - e.positionMs) / 60000).coerceAtLeast(0)
        val fraction = if (e.durationMs > 0) {
            (e.positionMs.toFloat() / e.durationMs).coerceIn(0f, 1f)
        } else 0f

        val thumb = View(this).apply { setBackgroundColor(thumbColor) }
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = (fraction * 1000).toInt()
            progressTintList = ColorStateList.valueOf(COLOR_RED)
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBackground(false)
            setPadding(0, 0, 0, dp(12))
            isFocusable = true
            isClickable = true
            addView(thumb, LinearLayout.LayoutParams(MATCH, dp(160)))
            addView(bar, LinearLayout.LayoutParams(MATCH, dp(4)))
            addView(TextView(this@MainActivity).apply {
                text = e.title
                textSize = 18f
                setTextColor(Color.WHITE)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(16), dp(12), dp(16), 0)
            })
            addView(TextView(this@MainActivity).apply {
                text = "$remainingMin min restantes"
                textSize = 14f
                setTextColor(COLOR_MUTED)
                setPadding(dp(16), dp(4), dp(16), 0)
            })
            setOnClickListener { openVideo(e) }
            setOnLongClickListener {
                removeEntry(e)
                true
            }
            setOnFocusChangeListener { v, hasFocus ->
                background = cardBackground(hasFocus)
                val scale = if (hasFocus) 1.04f else 1f
                v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
            }
        }
    }

    private fun cardBackground(focused: Boolean) = GradientDrawable().apply {
        setColor(COLOR_CARD)
        cornerRadius = dp(12).toFloat()
        if (focused) setStroke(dp(3), Color.WHITE)
    }

    private fun openVideo(e: SentEntry) {
        startActivity(
            Intent(this, OpenVideoActivity::class.java)
                .putExtra(OpenVideoActivity.EXTRA_VIDEO_ID, e.id)
                .putExtra(OpenVideoActivity.EXTRA_SECONDS, e.positionMs / 1000)
        )
    }

    private fun removeEntry(e: SentEntry) {
        scope.launch {
            withContext(Dispatchers.IO) { WatchNextManager.removeRow(this@MainActivity, e.id) }
            prefs.hiddenIds = prefs.hiddenIds + e.id
            prefs.pinnedIds = prefs.pinnedIds - e.id
            saveSent(sentItems().filter { it.id != e.id })
            toast("Quitado de Seguir viendo")
            refreshMain()
        }
    }

    private fun showOptions(e: SentEntry) {
        val pinLabel = if (e.id in prefs.pinnedIds) "Quitar fijado" else "Fijar (no se borrará al terminarlo)"
        android.app.AlertDialog.Builder(this)
            .setTitle(e.title)
            .setItems(arrayOf(pinLabel, "Quitar de Seguir viendo", "Cancelar")) { _, which ->
                when (which) {
                    0 -> togglePin(e)
                    1 -> removeEntry(e)
                }
            }
            .show()
    }

    private fun togglePin(e: SentEntry) {
        val current = prefs.pinnedIds
        prefs.pinnedIds = if (e.id in current) current - e.id else current + e.id
        toast(if (e.id in prefs.pinnedIds) "Fijado" else "Ya no está fijado")
        refreshMain()
    }

    // ---------- Menú lateral ----------

    private fun openDrawer() {
        refreshDrawer()
        drawer.visibility = View.VISIBLE
        drawerSync.requestFocus()
    }

    private fun closeDrawer() {
        drawer.visibility = View.GONE
        menuButton.requestFocus()
    }

    private fun refreshDrawer() {
        val player = WatchNextManager.resolvePackage(this) ?: "automático"
        drawerStatus.text =
            "Cuenta: ${if (prefs.isLoggedIn()) "conectada" else "sin conectar"}\n" +
            "Reproductor: $player\n" +
            "Última sincronización: ${prefs.lastSyncTime}"
    }

    private fun syncFromDrawer() {
        drawerSync.isEnabled = false
        drawerSync.text = "Sincronizando…"
        drawerResult.text = "Conectando con YouTube, espera un momento…"
        scope.launch {
            drawerResult.text = doSync()
            drawerSync.isEnabled = true
            drawerSync.text = "Sincronizar ahora"
            refreshDrawer()
            refreshMain()
        }
    }

    private suspend fun doSync(): String = try {
        val sent = YouTubeHistorySync.runOnce(this, prefs)
        "${sent.size} vídeos actualizados"
    } catch (e: Exception) {
        "Error: ${e.message}"
    }

    private fun restoreHidden() {
        prefs.hiddenIds = emptySet()
        syncFromDrawer()
    }

    private fun logout() {
        WorkManager.getInstance(this).cancelUniqueWork("yt_history_sync")
        scope.launch {
            withContext(Dispatchers.IO) { WatchNextManager.removeAll(this@MainActivity) }
            prefs.clearSession()
            prefs.lastSentJson = "[]"
            closeDrawer()
            showLogin()
        }
    }

    // ---------- Datos y utilidades ----------

    private fun sentItems(): List<SentEntry> {
        val arr = try {
            JSONArray(prefs.lastSentJson)
        } catch (e: Exception) {
            return emptyList()
        }
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            if (id.isEmpty()) null
            else SentEntry(id, o.optString("title"), o.optLong("pos"), o.optLong("dur"))
        }
    }

    private fun saveSent(list: List<SentEntry>) {
        prefs.lastSentJson = JSONArray(
            list.map {
                JSONObject()
                    .put("id", it.id)
                    .put("title", it.title)
                    .put("pos", it.positionMs)
                    .put("dur", it.durationMs)
            }
        ).toString()
    }

    private fun matchParent() = FrameLayout.LayoutParams(MATCH, MATCH)

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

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
