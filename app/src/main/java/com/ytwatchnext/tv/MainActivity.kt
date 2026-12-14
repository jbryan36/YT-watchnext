package com.ytwatchnext.tv

import android.animation.ObjectAnimator
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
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
private val COLOR_OK = 0xFF34D399.toInt()
private val COLOR_BAD = 0xFFFF4D4D.toInt()
private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

private data class SentEntry(
    val id: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long
)

private class RailItem(val view: LinearLayout, val icon: TextView, val label: TextView)

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private lateinit var root: FrameLayout
    private lateinit var loginPanel: LinearLayout
    private lateinit var mainPanel: LinearLayout
    private lateinit var qrView: ImageView
    private lateinit var codeView: TextView
    private lateinit var retryButton: Button

    private lateinit var railRoot: LinearLayout
    private lateinit var railTitle: TextView
    private lateinit var railSyncItem: RailItem
    private lateinit var railStatusItem: RailItem
    private lateinit var railLoginItem: RailItem
    private lateinit var railLogoutItem: RailItem
    private val railItems = mutableListOf<RailItem>()
    private var railExpanded = false
    private var syncing = false
    private var spinner: ObjectAnimator? = null

    private lateinit var accountBadge: TextView
    private lateinit var syncBadge: TextView
    private lateinit var playerBadge: TextView
    private lateinit var heroTitle: TextView
    private lateinit var heroMeta: TextView
    private lateinit var heroBar: ProgressBar
    private lateinit var heroThumbView: ImageView
    private var heroRequestId = 0
    private lateinit var sectionCount: TextView
    private lateinit var listContainer: LinearLayout

    private var expandedId: String? = null
    private var drawerOpen = false
    private var pendingVideo: SentEntry? = null
    private lateinit var railPinItem: RailItem
    private lateinit var railDeleteItem: RailItem
    private val drawerWidth by lazy { dp(320) }
    private val heroHeight by lazy { dp(215) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PrefsManager(this)

        root = FrameLayout(this).apply { setBackgroundColor(COLOR_BG) }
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
        spinner?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (mainPanel.visibility == View.VISIBLE && keyCode == KeyEvent.KEYCODE_MENU) {
            if (drawerOpen) closeDrawer() else openDrawer(null)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onBackPressed() {
        if (drawerOpen) closeDrawer() else super.onBackPressed()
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
        openDrawer(null)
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
        railSyncItem = addRailItem("⟳", "Sincronizar ahora") { syncFromRail() }
        railPinItem = addRailItem("☆", "Fijar") {
            val v = pendingVideo
            closeDrawer()
            v?.let { togglePin(it) }
        }
        railDeleteItem = addRailItem("✕", "Borrar") {
            val v = pendingVideo
            closeDrawer()
            v?.let { removeEntry(it) }
        }
        railSyncItem = addRailItem("⟳", "Sincronizar ahora") {
            closeDrawer()
            syncFromRail()
        }
        railStatusItem = addRailItem("●", "Cuenta") {
            showPopup(if (prefs.isLoggedIn()) "Cuenta conectada" else "Sin conectar")
        }
        railLoginItem = addRailItem("▦", "Vincular con QR") {
            closeDrawer()
            showLogin()
        }
        railLogoutItem = addRailItem("⎋", "Cerrar sesión") {
            closeDrawer()
            logout()
        }

        railTitle = TextView(this).apply {
            text = "yt watchnext"
            textSize = 22f
            setTextColor(Color.WHITE)
            setPadding(dp(8), 0, 0, dp(24))
        }

        railRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_SURFACE)
            setPadding(dp(16), dp(32), dp(16), dp(32))
            addView(railTitle)
            addView(railPinItem.view, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
            addView(railDeleteItem.view, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
            addView(railSyncItem.view, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
            addView(railStatusItem.view, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
            addView(railLoginItem.view, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
            addView(View(this@MainActivity), LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(railLogoutItem.view, LinearLayout.LayoutParams(MATCH, WRAP))
            visibility = View.GONE
            translationX = -drawerWidth.toFloat()
        }

        railScrim = View(this).apply {
            setBackgroundColor(0x88000000.toInt())
            visibility = View.GONE
            setOnClickListener { closeDrawer() }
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
        heroThumbView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(COLOR_HERO)
        }

        val heroScrim = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xE614080A.toInt(), 0xB814080A.toInt(), 0x6614080A.toInt())
            )
        }

        val heroTextBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(24), dp(32), dp(24))
            addView(heroTitle)
private fun buildMainPanel(): FrameLayout {
        // ----- Menú lateral (oculto por defecto) -----
        railPinItem = addRailItem("☆", "Fijar") {
            val v = pendingVideo
            closeDrawer()
            if (v != null) togglePin(v)
        }
        railDeleteItem = addRailItem("✕", "Borrar") {
            val v = pendingVideo
            closeDrawer()
            if (v != null) removeEntry(v)
        }
        railSyncItem = addRailItem("⟳", "Sincronizar ahora") {
            closeDrawer()
            syncFromRail()
        }
        railStatusItem = addRailItem("●", "Cuenta") {
            showPopup(if (prefs.isLoggedIn()) "Cuenta conectada" else "Sin conectar")
        }
        railLoginItem = addRailItem("▦", "Vincular con QR") {
            closeDrawer()
            showLogin()
        }
        railLogoutItem = addRailItem("⎋", "Cerrar sesión") {
            closeDrawer()
            logout()
        }

        railTitle = TextView(this).apply {
            text = "yt watchnext"
            textSize = 22f
            setTextColor(Color.WHITE)
            setPadding(dp(8), 0, 0, dp(24))
        }

        railScrim = View(this).apply {
            setBackgroundColor(0x88000000.toInt())
            visibility = View.GONE
            setOnClickListener { closeDrawer() }
        }

        railRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(COLOR_SURFACE)
                cornerRadius = dp(24).toFloat()
            }
            clipToOutline = true
            setPadding(dp(16), dp(32), dp(16), dp(32))
            addView(railTitle)
            addView(railPinItem.view, itemParams())
            addView(railDeleteItem.view, itemParams())
            addView(railSyncItem.view, itemParams())
            addView(railStatusItem.view, itemParams())
            addView(railLoginItem.view, itemParams())
            addView(View(this@MainActivity), LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(railLogoutItem.view, LinearLayout.LayoutParams(MATCH, WRAP))
            visibility = View.GONE
            translationX = -drawerWidth.toFloat()
        }

        // ----- Cabecera de estado -----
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

        // ----- Hero -----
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
        heroThumbView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(COLOR_HERO)
        }
        val heroScrim = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xF014080A.toInt(), 0xC814080A.toInt(), 0x7314080A.toInt())
            )
        }
        val heroTextBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(28), dp(18), dp(28), dp(18))
            addView(heroTitle)
            addView(heroMeta)
            addView(heroBar, LinearLayout.LayoutParams(MATCH, dp(6)))
        }
        val hero = FrameLayout(this).apply {
            clipToOutline = true
            background = GradientDrawable().apply {
                setColor(COLOR_HERO)
                cornerRadius = dp(16).toFloat()
            }
            addView(heroThumbView, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(heroScrim, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(heroTextBox, FrameLayout.LayoutParams(MATCH, MATCH))
        }

        // ----- Lista -----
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
            clipChildren = false
        }

        val listScroll = ScrollView(this).apply {
            clipChildren = false
            clipToPadding = false
            addView(listContainer)
        }

        val hint = TextView(this).apply {
            text = "◄ Menú   ▲ ▼ Navegar   OK Reproducir   Mantener OK: fijar o borrar"
            textSize = 14f
            setTextColor(COLOR_MUTED)
            setPadding(dp(20), dp(10), dp(20), dp(10))
            background = GradientDrawable().apply {
                setColor(0xE60B0D10.toInt())
                cornerRadius = dp(20).toFloat()
            }
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(40), dp(24), dp(40), dp(16))
            addView(badges)
            addView(hero, LinearLayout.LayoutParams(MATCH, heroHeight).apply { topMargin = dp(12) })
            addView(sectionRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(24) })
            addView(listScroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(hint, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(12) })
        }

        return FrameLayout(this).apply {
            setBackgroundColor(COLOR_BG)
            addView(content, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(railScrim, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(railRoot, FrameLayout.LayoutParams(drawerWidth, MATCH, Gravity.START))
        }
    }

    // ---------- Barra lateral ----------

        private fun addRailItem(icon: String, label: String, onClick: () -> Unit): RailItem {
        val iconView = TextView(this).apply {
            text = icon
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val labelView = TextView(this).apply {
            text = label
            textSize = 20f
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(14), 0, 0, 0)
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = railBackground(false)
            isFocusable = true
            isClickable = true
            addView(iconView, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(labelView, LinearLayout.LayoutParams(WRAP, WRAP))
            setOnClickListener { onClick() }
            setOnFocusChangeListener { v, hasFocus -> v.background = railBackground(hasFocus) }
        }
        val item = RailItem(row, iconView, labelView)
        railItems.add(item)
        return item
    }

    private fun railBackground(focused: Boolean) = GradientDrawable().apply {
        setColor(if (focused) 0xFF2A2F3A.toInt() else 0xFF1C2029.toInt())
        cornerRadius = dp(16).toFloat()
        if (focused) setStroke(dp(3), Color.WHITE)
    }

    private fun openDrawer(video: SentEntry? = null) {
        pendingVideo = video
        val show = if (video != null) View.VISIBLE else View.GONE
        railPinItem.view.visibility = show
        railDeleteItem.view.visibility = show
        if (video != null) {
            railPinItem.label.text = if (video.id in prefs.pinnedIds) "Desfijar" else "Fijar"
        }
        drawerOpen = true
        railRoot.animate().cancel()
        railScrim.visibility = View.VISIBLE
        railRoot.visibility = View.VISIBLE
        railRoot.animate().translationX(0f).setDuration(220).start()
        railRoot.post {
            (if (video != null) railPinItem else railSyncItem).view.requestFocus()
        }
    }

    private fun closeDrawer() {
        if (!drawerOpen) return
        drawerOpen = false
        railRoot.animate().cancel()
        railRoot.animate().translationX(-drawerWidth.toFloat()).setDuration(200).withEndAction {
            railRoot.visibility = View.GONE
            railScrim.visibility = View.GONE
        }.start()
        listContainer.post {
            val id = lastFocusedVideoId
            if (id == null || !focusRow(id)) focusFirstRow()
        }
    }

    private fun setSyncing(on: Boolean) {
        val icon = railSyncItem.icon
        if (on) {
            if (spinner == null) {
                spinner = ObjectAnimator.ofFloat(icon, View.ROTATION, 0f, 360f).apply {
                    duration = 900
                    repeatCount = ObjectAnimator.INFINITE
                    interpolator = LinearInterpolator()
                }
            }
            spinner?.start()
        } else {
            spinner?.cancel()
            icon.rotation = 0f
        }
    }

    private fun updateStatusIcon() {
        val connected = prefs.isLoggedIn()
        val color = if (connected) COLOR_OK else COLOR_BAD
        railStatusItem.icon.setTextColor(color)
        railStatusItem.label.text = if (connected) "Conectada" else "Desconectada"
        railStatusItem.label.setTextColor(color)
    }

    private fun badge(): TextView = TextView(this).apply {
        textSize = 14f
        setTextColor(Color.WHITE)
        setPadding(dp(14), dp(6), dp(14), dp(6))
        background = pill()
    }

        // Muestra el nombre y el icono de la app que reproduce, en lugar del paquete
    private fun applyPlayerBadge() {
        val pkg = WatchNextManager.resolvePackage(this)
        if (pkg == null) {
            playerBadge.text = "Reproductor: automático"
            playerBadge.setCompoundDrawables(null, null, null, null)
            return
        }
        try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            playerBadge.text = "Reproductor: " + packageManager.getApplicationLabel(ai)
            val icon = packageManager.getApplicationIcon(ai)
            icon.setBounds(0, 0, dp(24), dp(24))
            playerBadge.setCompoundDrawables(icon, null, null, null)
            playerBadge.compoundDrawablePadding = dp(8)
        } catch (e: Exception) {
            playerBadge.text = "Reproductor: automático"
        }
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
        applyPlayerBadge()
        updateStatusIcon()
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
        val reqId = ++heroRequestId
        if (e == null) {
            heroTitle.text = "Sin vídeos"
            heroMeta.text = ""
            heroBar.progress = 0
            heroThumbView.setImageDrawable(null)
            heroThumbView.setBackgroundColor(COLOR_HERO)
            return
        }

        val remainingMin = ((e.durationMs - e.positionMs) / 60000).coerceAtLeast(0)
        val percent = if (e.durationMs > 0) {
            (e.positionMs * 100 / e.durationMs).toInt().coerceIn(0, 100)
        } else 0

        heroTitle.text = e.title
        heroMeta.text = "$percent% visto  •  $remainingMin min restantes"
        heroBar.progress = percent

        val hue = (e.id.hashCode() and 0x7fffffff) % 360
        heroThumbView.setBackgroundColor(Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.55f, 0.25f)))
        heroThumbView.setImageDrawable(null)

        scope.launch {
            val bmp = ThumbLoader.load(e.id)
            if (reqId == heroRequestId && bmp != null) {
                heroThumbView.setImageBitmap(bmp)
            }
        }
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

        val thumb = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(thumbColor)
        }
        scope.launch {
            ThumbLoader.load(e.id)?.let { thumb.setImageBitmap(it) }
        }
        
        val thumbBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
            addView(thumb, LinearLayout.LayoutParams(dp(200), dp(112)))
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
            isFocusable = false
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

            setOnClickListener { openVideo(e) }
            setOnLongClickListener {
                openDrawer(e)
                true
            }
            setOnFocusChangeListener { v, hasFocus ->
                v.background = cardBackground(hasFocus)
                if (hasFocus) {
                    lastFocusedVideoId = e.id
                    showHero(e)
                }
            }
        }
            setOnKeyListener { v, code, ev ->
                if (ev?.action != KeyEvent.ACTION_DOWN || !v.isFocused) return@setOnKeyListener false
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        railSyncItem.view.requestFocus()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        expandRow(e.id)
                        true
                    }
                    else -> false
                }
            }
        }
    }

    

    private fun focusRow(id: String) {
        for (i in 0 until listContainer.childCount) {
            val row = listContainer.getChildAt(i) as? LinearLayout ?: continue
            if (row.tag == id) {
                row.requestFocus()
                return
            }
        }
    }

    private fun focusFirstRow() {
        (listContainer.getChildAt(0) as? LinearLayout)?.requestFocus()
    }

    private fun cardBackground(focused: Boolean): Drawable {
        val shape = GradientDrawable().apply {
            setColor(COLOR_CARD)
            cornerRadius = dp(16).toFloat()
            if (focused) setStroke(dp(3), Color.WHITE)
        }
        return InsetDrawable(shape, dp(3))
    }

    private fun roundedButtonBg(): StateListDrawable {
        fun shape(fill: Int, focused: Boolean) = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(16).toFloat()
            if (focused) setStroke(dp(3), Color.WHITE)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(0xFF3A4150.toInt(), true))
            addState(intArrayOf(), shape(0xFF2A2F3A.toInt(), false))
        }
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
        refreshMain()
        listContainer.post { focusRow(e.id) }
    }

    // ---------- Quitar y deshacer ----------

    private fun removeEntry(e: SentEntry) {
        val wasPinned = e.id in prefs.pinnedIds
        val index = sentItems().indexOfFirst { it.id == e.id }
        scope.launch {
            withContext(Dispatchers.IO) { WatchNextManager.removeRow(this@MainActivity, e.id) }
            prefs.hiddenIds = prefs.hiddenIds + e.id
            prefs.pinnedIds = prefs.pinnedIds - e.id
            saveSent(sentItems().filter { it.id != e.id })
            refreshMain()
            listContainer.post { focusFirstRow() }
            showUndoPopup("Quitado de Seguir viendo") { undoRemove(e, wasPinned, index) }
        }
    }

    private fun undoRemove(e: SentEntry, wasPinned: Boolean, index: Int) {
        scope.launch {
            prefs.hiddenIds = prefs.hiddenIds - e.id
            if (wasPinned) prefs.pinnedIds = prefs.pinnedIds + e.id
            val list = sentItems().toMutableList()
            list.add(index.coerceIn(0, list.size), e)
            saveSent(list)
            withContext(Dispatchers.IO) {
                WatchNextManager.restoreRow(
                    this@MainActivity,
                    HistoryItem(
                        videoId = e.id,
                        title = e.title,
                        thumbnailUrl = "https://i.ytimg.com/vi/${e.id}/hqdefault.jpg",
                        durationMs = e.durationMs,
                        positionMs = e.positionMs,
                        finished = false
                    )
                )
            }
            refreshMain()
            listContainer.post { focusRow(e.id) }
            showPopup("Vídeo restaurado")
        }
    }

    // Aviso con botón Deshacer; se oculta solo a los 5 segundos
    private fun showUndoPopup(msg: String, onUndo: () -> Unit) {
        val label = TextView(this).apply {
            text = msg
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(dp(16), 0, dp(16), 0)
        }
        val undoBtn = Button(this).apply {
            text = "Deshacer"
            setAllCaps(false)
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(10))
            background = GradientDrawable().apply {
                setColor(0xF0202634.toInt())
                cornerRadius = dp(16).toFloat()
            }
            addView(label)
            addView(undoBtn)
        }
        val lp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply {
            setMargins(dp(40), dp(40), dp(40), dp(64))
        }
        root.addView(box, lp)

        var finished = false
        val dismiss = Runnable {
            if (!finished) {
                finished = true
                box.animate().alpha(0f).setDuration(300).withEndAction { root.removeView(box) }.start()
            }
        }
        undoBtn.setOnClickListener {
            if (!finished) {
                finished = true
                root.removeView(box)
                onUndo()
            }
        }
        box.postDelayed(dismiss, 5000)
        undoBtn.requestFocus()
    }

    // ---------- Sincronización y sesión ----------

    private fun syncFromRail() {
        if (syncing) return
        syncing = true
        railSyncItem.label.text = "Sincronizando…"
        setSyncing(true)
        scope.launch {
            val result = doSync()
            syncing = false
            setSyncing(false)
            railSyncItem.label.text = "Sincronizar ahora"
            showPopup(result)
            refreshMain()
            listContainer.post { focusFirstRow() }
        }
    }

    private suspend fun doSync(): String = try {
        YouTubeHistorySync.runOnce(this, prefs)
        "Sincronizado con YouTube TV (${prefs.lastSyncTime.substringAfter(' ')})"
    } catch (e: Exception) {
        "Error al sincronizar: ${e.message}"
    }

    private fun logout() {
        WorkManager.getInstance(this).cancelUniqueWork("yt_history_sync")
        scope.launch {
            withContext(Dispatchers.IO) { WatchNextManager.removeAll(this@MainActivity) }
            prefs.clearSession()
            prefs.lastSentJson = "[]"
            showLogin()
        }
    }

    // Aviso flotante abajo a la derecha, se oculta solo a los 3 segundos
    private fun showPopup(msg: String) {
        val view = TextView(this).apply {
            text = msg
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(dp(24), dp(14), dp(24), dp(14))
            background = GradientDrawable().apply {
                setColor(0xF0202634.toInt())
                cornerRadius = dp(16).toFloat()
            }
            alpha = 0f
        }
        val lp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply {
            setMargins(dp(40), dp(40), dp(40), dp(64))
        }
        root.addView(view, lp)
        view.animate().alpha(1f).setDuration(200).start()
        view.postDelayed({
            view.animate().alpha(0f).setDuration(300).withEndAction {
                root.removeView(view)
            }.start()
        }, 3000)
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
}
