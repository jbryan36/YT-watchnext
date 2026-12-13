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

private val COLOR_BG = 0xFF0B0D10.toInt()
private val COLOR_SURFACE = 0xFF14171D.toInt()
private val COLOR_CARD = 0xFF161920.toInt()
private val COLOR_HERO = 0xFF2A0D10.toInt()
private val COLOR_RED = 0xFFFF0000.toInt()
private val COLOR_MUTED = 0xFF9CA3AF.toInt()
private val COLOR_GOLD = 0xFFFBBF24.toInt()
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
    private lateinit var qrView: ImageView
    private lateinit var codeView: TextView
    private lateinit var retryButton: Button

    private lateinit var railSync: Button
    private lateinit var railStatus: Button
    private lateinit var railLogin: Button
    private lateinit var railLogout: Button

    private lateinit var accountBadge: TextView
    private lateinit var syncBadge: TextView
    private lateinit var playerBadge: TextView
    private lateinit var heroTitle: TextView
    private lateinit var heroMeta: TextView
    private lateinit var heroBar: ProgressBar
    private lateinit var sectionCount: TextView
    private lateinit var listContainer: LinearLayout

    private var expandedId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PrefsManager(this)

        val root = FrameLayout(this).apply { setBackgroundColor(COLOR_BG) }
        loginPanel = buildLoginPanel()
        mainPanel = buildMainPanel()
        root.addView(loginPanel, matchParent())
        root.addView(mainPanel, matchParent())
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
        if (mainPanel.visibility == View.VISIBLE && keyCode == KeyEvent.KEYCODE_MENU) {
            railSync.requestFocus()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onBackPressed() {
        if (mainPanel.visibility == View.VISIBLE && expandedId != null) {
            expandedId = null
            refreshMain()
        } else {
            super.onBackPressed()
        }
    }

    // ---------- Pantallas ----------

    private fun showLogin() {
        loginPanel.visibility = View.VISIBLE
        mainPanel.visibility = View.GONE
        startLogin()
    }

    private fun showMain() {
        loginPanel.visibility = View.GONE
        mainPanel.visibility = View.VISIBLE
        refreshMain()
        railSync.requestFocus()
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
            setBackgroundColor(COLOR_BG)
            setPadding(dp(64), dp(48), dp(64), dp(48))
            addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(right, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
    }

    private fun buildMainPanel(): LinearLayout {
        railSync = railButton("⟳  Sincronizar ahora") { syncFromRail() }
        railStatus = railButton("●  Cuenta") {
            toast(if (prefs.isLoggedIn()) "Cuenta conectada" else "Sin conectar")
        }
        railLogin = railButton("▦  Vincular con QR") { showLogin() }
        railLogout = railButton("⎋  Cerrar sesión") { logout() }

        val rail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_SURFACE)
            setPadding(dp(16), dp(32), dp(16), dp(32))
            addView(TextView(this@MainActivity).apply {
                text = "yt watchnext"
                textSize = 22f
                setTextColor(Color.WHITE)
                setPadding(dp(8), 0, 0, dp(24))
            })
            addView(railSync, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
            addView(railStatus, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
            addView(railLogin, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
            addView(View(this@MainActivity), LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(railLogout, LinearLayout.LayoutParams(MATCH, WRAP))
        }

        accountBadge = badge()
        syncBadge = badge()
        playerBadge = badge()
        val badges = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(accountBadge)
            addView(syncBadge, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(12) })
            addView(playerBadge, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(12) })
        }

        heroTitle = TextView(this).apply {
            textSize = 30f
            setTextColor(Color.WHITE)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        heroMeta = TextView(this).apply {
            textSize = 16f
            setTextColor(COLOR_MUTED)
            setPadding(0, dp(8), 0, dp(12))
        }
        heroBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(COLOR_RED)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_HERO)
            setPadding(dp(32), dp(24), dp(32), dp(24))
            addView(heroTitle)
            addView(heroMeta)
            addView(heroBar, LinearLayout.LayoutParams(MATCH, dp(6)))
        }

        sectionCount = TextView(this).apply {
            textSize = 18f
            setTextColor(COLOR_MUTED)
        }
        val sectionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = "Seguir viendo"
                textSize = 28f
                setTextColor(Color.WHITE)
            })
            addView(sectionCount, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(16) })
        }

        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(24))
        }

        val hint = TextView(this).apply {
            text = "◄ Menú   ▲ ▼ Navegar   ► Fijar o borrar   OK Reproducir"
            textSize = 14f
            setTextColor(COLOR_MUTED)
            setPadding(0, dp(12), 0, 0)
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(40), dp(24), dp(40), dp(16))
            addView(badges)
            addView(hero, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(16) })
            addView(sectionRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(24) })
            addView(
                ScrollView(this@MainActivity).apply { addView(listContainer) },
                LinearLayout.LayoutParams(MATCH, 0, 1f)
            )
            addView(hint)
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(COLOR_BG)
            addView(rail, LinearLayout.LayoutParams(dp(300), MATCH))
            addView(content, LinearLayout.LayoutParams(0, MATCH, 1f))
        }
    }

    private fun railButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        setAllCaps(false)
        setOnClickListener { onClick() }
    }

    private fun badge(): TextView = TextView(this).apply {
        textSize = 14f
        setTextColor(Color.WHITE)
        setPadding(dp(14), dp(6), dp(14), dp(6))
        background = pill()
    }

    private fun pill() = GradientDrawable().apply {
        setColor(0x33FFFFFF)
        cornerRadius = dp(20).toFloat()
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
                syncFromRail()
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
        val items = all.filter { it.id in pinned } + all.filter { it.id !in pinned }
        val connected = prefs.isLoggedIn()

        accountBadge.text = if (connected) "● Cuenta conectada" else "● Sin conectar"
        syncBadge.text = "Última sincronización: ${prefs.lastSyncTime}"
        playerBadge.text = "Reproductor: ${WatchNextManager.resolvePackage(this) ?: "automático"}"
        railStatus.text = if (connected) "●  Cuenta conectada" else "●  Sin conectar"
        sectionCount.text = "${items.size} vídeos"

        listContainer.removeAllViews()
        if (items.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = "No quedan vídeos en Seguir viendo.\nSincroniza desde la barra lateral."
                textSize = 18f
                setTextColor(COLOR_MUTED)
                setPadding(0, dp(48), 0, 0)
            })
            showHero(null)
        } else {
            items.forEach { entry ->
                listContainer.addView(
                    buildRow(entry),
                    LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(16) }
                )
            }
            showHero(items.first())
        }
    }

    private fun showHero(e: SentEntry?) {
        if (e == null) {
            heroTitle.text = "Sin vídeos"
            heroMeta.text = ""
            heroBar.progress = 0
            return
        }
        val remainingMin = ((e.durationMs - e.positionMs) / 60000).coerceAtLeast(0)
        val percent = if (e.durationMs > 0) {
            (e.positionMs * 100 / e.durationMs).toInt().coerceIn(0, 100)
        } else 0
        heroTitle.text = e.title
        heroMeta.text = "$percent% visto  •  $remainingMin min restantes"
        heroBar.progress = percent
    }

    private fun buildRow(e: SentEntry): LinearLayout {
        val pinned = e.id in prefs.pinnedIds
        val expanded = expandedId == e.id
        val remainingMin = ((e.durationMs - e.positionMs) / 60000).coerceAtLeast(0)
        val fraction = if (e.durationMs > 0) {
            (e.positionMs.toFloat() / e.durationMs).coerceIn(0f, 1f)
        } else 0f
        val hue = (e.id.hashCode() and 0x7fffffff) % 360
        val thumbColor = Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.55f, 0.42f))

        val thumbBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(View(this@MainActivity).apply { setBackgroundColor(thumbColor) },
                LinearLayout.LayoutParams(dp(200), dp(112)))
            addView(
                ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 1000
                    progress = (fraction * 1000).toInt()
                    progressTintList = ColorStateList.valueOf(COLOR_RED)
                },
                LinearLayout.LayoutParams(dp(200), dp(4))
            )
        }

        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), 0, dp(24), 0)
            addView(TextView(this@MainActivity).apply {
                text = e.title
                textSize = 20f
                setTextColor(Color.WHITE)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(this@MainActivity).apply {
                text = (if (pinned) "Fijado  •  " else "") + "$remainingMin min restantes"
                textSize = 15f
                setTextColor(if (pinned) COLOR_GOLD else COLOR_MUTED)
                setPadding(0, dp(8), 0, 0)
            })
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = if (expanded) View.VISIBLE else View.GONE
            addView(Button(this@MainActivity).apply {
                text = if (pinned) "Desfijar" else "Fijar"
                setAllCaps(false)
                setOnClickListener { togglePin(e) }
            })
            addView(Button(this@MainActivity).apply {
                text = "Borrar"
                setAllCaps(false)
                setOnClickListener { removeEntry(e) }
            })
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = cardBackground(false)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            isFocusable = true
            isClickable = true
            tag = e.id
            addView(thumbBox)
            addView(info, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(actions)

            setOnClickListener { openVideo(e) }
            setOnLongClickListener {
                expandedId = if (expandedId == e.id) null else e.id
                refreshMain()
                true
            }
            setOnFocusChangeListener { v, hasFocus ->
                v.background = cardBackground(hasFocus)
                if (hasFocus) showHero(e)
                val scale = if (hasFocus) 1.02f else 1f
                v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
            }
            setOnKeyListener { v, code, ev ->
                if (ev?.action != KeyEvent.ACTION_DOWN || !v.isFocused) return@setOnKeyListener false
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        railSync.requestFocus()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        expandedId = e.id
                        refreshMain()
                        listContainer.post { focusRow(e.id, actions = true) }
                        true
                    }
                    else -> false
                }
            }
        }
    }

    private fun focusRow(id: String, actions: Boolean = false) {
        for (i in 0 until listContainer.childCount) {
            val row = listContainer.getChildAt(i) as? LinearLayout ?: continue
            if (row.tag != id) continue
            if (actions) {
                (row.getChildAt(2) as? LinearLayout)?.getChildAt(0)?.requestFocus()
            } else {
                row.requestFocus()
            }
            return
        }
    }

    private fun cardBackground(focused: Boolean) = GradientDrawable().apply {
        setColor(COLOR_CARD)
        cornerRadius = dp(16).toFloat()
        if (focused) setStroke(dp(3), Color.WHITE)
    }

    private fun openVideo(e: SentEntry) {
        startActivity(
            Intent(this, OpenVideoActivity::class.java)
                .putExtra(OpenVideoActivity.EXTRA_VIDEO_ID, e.id)
                .putExtra(OpenVideoActivity.EXTRA_SECONDS, e.positionMs / 1000)
        )
    }

    private fun togglePin(e: SentEntry) {
        val current = prefs.pinnedIds
        prefs.pinnedIds = if (e.id in current) current - e.id else current + e.id
        expandedId = null
        refreshMain()
        listContainer.post { focusRow(e.id) }
    }

    private fun removeEntry(e: SentEntry) {
        scope.launch {
            withContext(Dispatchers.IO) { WatchNextManager.removeRow(this@MainActivity, e.id) }
            prefs.hiddenIds = prefs.hiddenIds + e.id
            prefs.pinnedIds = prefs.pinnedIds - e.id
            saveSent(sentItems().filter { it.id != e.id })
            expandedId = null
            toast("Quitado de Seguir viendo")
            refreshMain()
            listContainer.post { listContainer.getChildAt(0)?.requestFocus() }
        }
    }

    // ---------- Sincronización y sesión ----------

    private fun syncFromRail() {
        railSync.isEnabled = false
        railSync.text = "Sincronizando…"
        scope.launch {
            val result = doSync()
            railSync.isEnabled = true
            railSync.text = "⟳  Sincronizar ahora"
            toast(result)
            refreshMain()
        }
    }

    private suspend fun doSync(): String = try {
        val sent = YouTubeHistorySync.runOnce(this, prefs)
        "${sent.size} vídeos actualizados"
    } catch (e: Exception) {
        "Error: ${e.message}"
    }

    private fun logout() {
        WorkManager.getInstance(this).cancelUniqueWork("yt_history_sync")
        scope.launch {
            withContext(Dispatchers.IO) { WatchNextManager.removeAll(this@MainActivity) }
            prefs.clearSession()
            prefs.lastSentJson = "[]"
            expandedId = null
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
