package com.thordeck

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class LauncherActivity : AppCompatActivity() {
    private lateinit var root: LinearLayout
    private lateinit var top: LinearLayout
    private lateinit var grid: RecyclerView
    private lateinit var gridAdapter: GridAdapter
    private lateinit var gamingChip: TextView
    private lateinit var console: ConsoleView
    private var coverTarget: String? = null
    private var crashed = false

    private val pickCover = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val pkg = coverTarget
        if (uri != null && pkg != null) {
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bmp != null) {
                val k = 512f / maxOf(bmp.width, bmp.height)
                val out = if (k < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true) else bmp
                AppRepo.cover(this, pkg).outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 90, it) }
                console.reload()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crashFile = java.io.File(filesDir, "crash.txt")
        if (crashFile.exists()) { crashed = true; showCrash(crashFile); return }
        window.setBackgroundDrawable(ColorDrawable(0xFF0B0B0F.toInt()))
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(buildUi())
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom); insets
        }

        // Détection du mode Flex (Jetpack WindowManager : prend en charge le Galaxy Z Fold)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WindowInfoTracker.getOrCreate(this@LauncherActivity)
                    .windowLayoutInfo(this@LauncherActivity)
                    .collect { AppState.updateFold(it); applyMode() }
            }
        }
        lifecycleScope.launch { AppState.rev.collect { console.build(); applyMode() } }
        onBackPressedDispatcher.addCallback(this) { if (Prefs.manual) setManual(false) }
    }

    override fun onStart() { super.onStart(); if (crashed) return; AppState.launcherVisible.value = true; refreshApps() }
    override fun onStop() { super.onStop(); AppState.launcherVisible.value = false }

    /** Affiche l'erreur du dernier plantage pour pouvoir la corriger. */
    private fun showCrash(f: java.io.File) {
        val tv = TextView(this).apply {
            text = f.readText().take(5000); textSize = 11f; setTextColor(Color.WHITE)
            setPadding(dp(12), dp(12), dp(12), dp(12)); setTextIsSelectable(true)
        }
        val btn = Button(this).apply {
            text = "Effacer l'erreur et relancer"
            setOnClickListener { f.delete(); recreate() }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF101014.toInt()); setPadding(dp(8), dp(40), dp(8), dp(8))
            addView(btn); addView(ScrollView(this@LauncherActivity).apply { addView(tv) })
        })
    }

    // ---------- UI ----------
    private fun buildUi(): View {
        val title = TextView(this).apply {
            text = "ThorDeck"; textSize = 20f; setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        gamingChip = chip(this, "🎮 Mode gaming") { setManual(!Prefs.manual) }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(12), dp(4))
            addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(gamingChip); addView(chip(this@LauncherActivity, "⚙") { openSettings() })
        }
        gridAdapter = GridAdapter(emptyList(), { launchApp(it.pkg) }, { appMenu(it) })
        grid = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@LauncherActivity, spanCount())
            adapter = gridAdapter
            setPadding(dp(8), 0, dp(8), dp(8)); clipToPadding = false
        }
        top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header); addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        console = ConsoleView(this, onLaunch = { launchApp(it) }, onLong = { libraryMenu(it) },
            onManage = { manage(null) }, onQuick = { manage { a -> a.isGame || AppRepo.isEmu(a) } },
            onSettings = { openSettings() })
        console.visibility = View.GONE
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(this@LauncherActivity.top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(console, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        return root
    }

    private fun spanCount() = maxOf(4, resources.displayMetrics.widthPixels / dp(100))

    /** Bascule entre launcher classique (plein écran) et mode gaming (haut = apps, bas = manette). */
    private fun applyMode() {
        val g = AppState.gaming()
        val lp = top.layoutParams as LinearLayout.LayoutParams
        if (g) {
            val h = root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
            val ft = AppState.foldTop.value ?: (h / 2)
            lp.height = ft.coerceIn(dp(220), (h - dp(260)).coerceAtLeast(dp(220))); lp.weight = 0f
        } else { lp.height = 0; lp.weight = 1f }
        top.layoutParams = lp
        (grid.layoutManager as GridLayoutManager).spanCount = spanCount()
        if (g && console.visibility != View.VISIBLE) {
            console.alpha = 0f; console.visibility = View.VISIBLE
            console.animate().alpha(1f).setDuration(220).start()
        } else if (!g) console.visibility = View.GONE
        val ctl = WindowCompat.getInsetsController(window, window.decorView)
        if (g) {
            ctl.hide(WindowInsetsCompat.Type.systemBars())
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else ctl.show(WindowInsetsCompat.Type.systemBars())
        gamingChip.text = when {
            Prefs.manual -> "🎮 Manuel : ON"
            g -> "🎮 Auto (Flex)"
            else -> "🎮 Mode gaming"
        }
    }

    private fun setManual(v: Boolean) { Prefs.manual = v; AppState.manual.value = v; applyMode() }

    private fun refreshApps() {
        lifecycleScope.launch {
            val list = withContext(Dispatchers.Default) { AppRepo.refresh(this@LauncherActivity) }
            if (!Prefs.seeded && Prefs.library.isEmpty()) {   // 1er lancement : jeux et émulateurs détectés
                Prefs.library = list.filter { it.isGame || AppRepo.isEmu(it) }.map { it.pkg }
                Prefs.seeded = true
            }
            gridAdapter.items = list; gridAdapter.notifyDataSetChanged()
            console.reload()
        }
    }

    // ---------- Actions ----------
    private fun launchApp(pkg: String) {
        val g = AppState.gaming()
        if (g && Settings.canDrawOverlays(this))
            ContextCompat.startForegroundService(this, Intent(this, ControllerOverlayService::class.java))
        AppRepo.launch(this, pkg, g)
    }

    private fun appMenu(a: AppInfo) {
        val inLib = a.pkg in Prefs.library
        AlertDialog.Builder(this).setTitle(a.label).setItems(arrayOf(
            if (inLib) "Retirer de la bibliothèque" else "Ajouter à la bibliothèque", "Infos de l'application")) { _, i ->
            if (i == 0) toggleLib(a.pkg)
            else startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
        }.show()
    }

    private fun libraryMenu(a: AppInfo) {
        AlertDialog.Builder(this).setTitle(a.label).setItems(arrayOf(
            "Choisir une jaquette", "Retirer la jaquette perso", "Retirer de la bibliothèque")) { _, i ->
            when (i) {
                0 -> { coverTarget = a.pkg; pickCover.launch("image/*") }
                1 -> { AppRepo.cover(this, a.pkg).delete(); console.reload() }
                2 -> toggleLib(a.pkg)
            }
        }.show()
    }

    private fun toggleLib(pkg: String) {
        val l = Prefs.library
        Prefs.library = if (pkg in l) l - pkg else l + pkg
        AppState.refresh()
    }

    /** Choix des applis de la bibliothèque (filtre optionnel : jeux & émulateurs). */
    private fun manage(filter: ((AppInfo) -> Boolean)?) {
        val list = (if (filter == null) AppRepo.cache else AppRepo.cache.filter(filter))
            .sortedWith(compareByDescending<AppInfo> { it.isGame || AppRepo.isEmu(it) }.thenBy { it.label.lowercase() })
        if (list.isEmpty()) { Toast.makeText(this, "Aucune appli trouvée", Toast.LENGTH_SHORT).show(); return }
        val sel = Prefs.library.toMutableSet()
        AlertDialog.Builder(this).setTitle("Bibliothèque")
            .setMultiChoiceItems(list.map { (if (it.isGame) "🎮 " else "") + it.label }.toTypedArray(),
                BooleanArray(list.size) { list[it].pkg in sel }) { _, i, on ->
                if (on) sel.add(list[i].pkg) else sel.remove(list[i].pkg)
            }
            .setPositiveButton("OK") { _, _ ->
                val old = Prefs.library
                Prefs.library = old.filter { it in sel } + list.map { it.pkg }.filter { it in sel && it !in old }
                AppState.refresh()
            }.setNegativeButton("Annuler", null).show()
    }

    private fun openSettings() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(10), dp(20), 0) }
        fun label(t: String) = TextView(this).apply { text = t; setPadding(0, dp(10), 0, dp(2)) }
        val sizeLbl = label("Taille des commandes : ${(Prefs.scale * 100).toInt()} %")
        val sb = SeekBar(this).apply {
            max = 80; progress = ((Prefs.scale - 0.6f) * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    Prefs.scale = 0.6f + p / 100f; sizeLbl.text = "Taille des commandes : ${(Prefs.scale * 100).toInt()} %"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { AppState.refresh() }
            })
        }
        val swap = CheckBox(this).apply { text = "Inverser les côtés (A/B/X/Y à gauche)"; isChecked = Prefs.swap
            setOnCheckedChangeListener { _, v -> Prefs.swap = v; AppState.refresh() } }
        val auto = CheckBox(this).apply { text = "Activer automatiquement en mode Flex"; isChecked = Prefs.autoFlex
            setOnCheckedChangeListener { _, v -> Prefs.autoFlex = v; AppState.refresh() } }
        val shz = TextView(this).apply { text = "Entrées manette : " + shizukuStatus() }
        box.addView(label("Taille")); box.addView(sizeLbl); box.addView(sb); box.addView(swap); box.addView(auto)
        box.addView(shz)
        box.addView(chip(this, "Autoriser Shizuku (entrées réelles)") {
            if (Shizuku.pingBinder()) Shizuku.requestPermission(1)
            else Toast.makeText(this, "Lancez d'abord l'appli Shizuku", Toast.LENGTH_LONG).show()
        }.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = 0; (layoutParams as LinearLayout.LayoutParams).topMargin = dp(8) })
        box.addView(chip(this, "Autoriser l'affichage par-dessus les applis") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = 0; (layoutParams as LinearLayout.LayoutParams).topMargin = dp(8) })
        box.addView(chip(this, "Définir comme launcher par défaut") {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = 0; (layoutParams as LinearLayout.LayoutParams).topMargin = dp(8) })
        AlertDialog.Builder(this).setTitle("Réglages ThorDeck").setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("OK", null).show()
    }

    private fun shizukuStatus() = when {
        !Shizuku.pingBinder() -> "Shizuku non lancé"
        Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> "à autoriser"
        else -> "actives"
    }
}
