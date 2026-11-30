package com.thordeck

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.RecyclerView

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Toute la moitié basse : commande gauche | bibliothèque centrale | commande droite. */
class ConsoleView(
    ctx: Context,
    onLaunch: (String) -> Unit,
    onLong: ((AppInfo) -> Unit)? = null,
    private val onManage: (() -> Unit)? = null,
    private val onQuick: (() -> Unit)? = null,
    private val onSettings: (() -> Unit)? = null,
    private val onHome: (() -> Unit)? = null
) : LinearLayout(ctx) {
    private val rv = RecyclerView(ctx)
    private val empty = TextView(ctx)
    private val lib = LibAdapter(onLaunch, onLong)

    init {
        orientation = HORIZONTAL
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFF1A1A22.toInt(), 0xFF0B0B0F.toInt())).apply {
            val r = ctx.dp(28f).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        setPadding(ctx.dp(10), ctx.dp(8), ctx.dp(10), ctx.dp(8))
        rv.layoutManager = LinearLayoutManager(ctx, HORIZONTAL, false)
        rv.adapter = lib
        rv.clipToPadding = false
        rv.overScrollMode = OVER_SCROLL_NEVER
        rv.setPadding(ctx.dp(12), 0, ctx.dp(12), 0)
        LinearSnapHelper().attachToRecyclerView(rv)
        empty.text = "Bibliothèque vide : touchez « Gérer »"
        empty.setTextColor(0xFF8A8AA0.toInt())
        build()
    }

    /** (Re)construit les panneaux selon les réglages (échelle, côtés inversés). */
    fun build() {
        removeAllViews()
        val s = Prefs.scale
        val l = ControllerUi.left(context, s)
        val r = ControllerUi.right(context, s)
        addView(if (Prefs.swap) r else l, LayoutParams(WRAP, MATCH))
        addView(center(s), LayoutParams(0, MATCH, 1f))
        addView(if (Prefs.swap) l else r, LayoutParams(WRAP, MATCH))
        reload()
    }

    fun reload() {
        val by = AppRepo.cache.associateBy { it.pkg }
        lib.items = Prefs.library.mapNotNull { by[it] }
        lib.notifyDataSetChanged()
        empty.visibility = if (lib.items.isEmpty()) VISIBLE else GONE
    }

    private fun center(s: Float): android.view.View {
        val c = context
        (rv.parent as? ViewGroup)?.removeView(rv)
        (empty.parent as? ViewGroup)?.removeView(empty)
        val title = TextView(c).apply {
            text = "BIBLIOTHÈQUE"; textSize = 12f; letterSpacing = 0.2f; setTextColor(0xFF8A8AA0.toInt())
        }
        val head = LinearLayout(c).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(c.dp(8), c.dp(4), c.dp(8), c.dp(4))
            addView(title, LayoutParams(0, WRAP, 1f))
            onQuick?.let { addView(chip(c, "Jeux & émus", it)) }
            onManage?.let { addView(chip(c, "Gérer", it)) }
            onSettings?.let { addView(chip(c, "⚙", it)) }
            onHome?.let { addView(chip(c, "Accueil", it)) }
        }
        val frame = FrameLayout(c).apply {
            addView(rv, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_VERTICAL))
            addView(empty, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        }
        return LinearLayout(c).apply {
            orientation = VERTICAL
            addView(head)
            addView(frame, LayoutParams(MATCH, 0, 1f))
            addView(ControllerUi.system(c, s))
        }
    }
}

/** Jaquettes (image perso ou icône de l'appli), défilement horizontal avec accroche. */
class LibAdapter(
    private val onLaunch: (String) -> Unit,
    private val onLong: ((AppInfo) -> Unit)?
) : RecyclerView.Adapter<LibAdapter.VH>() {
    var items: List<AppInfo> = emptyList()

    class VH(val card: FrameLayout, val cover: ImageView, val label: TextView) : RecyclerView.ViewHolder(card)

    override fun onCreateViewHolder(p: ViewGroup, t: Int): VH {
        val c = p.context
        val cover = ImageView(c)
        val label = TextView(c).apply {
            setTextColor(Color.WHITE); textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER; setPadding(c.dp(6), c.dp(6), c.dp(6), c.dp(6))
            setBackgroundColor(0xAA000000.toInt())
        }
        val card = FrameLayout(c).apply {
            layoutParams = RecyclerView.LayoutParams(c.dp(140), c.dp(196)).apply {
                setMargins(c.dp(6), c.dp(8), c.dp(6), c.dp(8))
            }
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF3B3B52.toInt(), 0xFF1C1C28.toInt())).apply { cornerRadius = c.dp(16f).toFloat() }
            clipToOutline = true; outlineProvider = ViewOutlineProvider.BACKGROUND
            elevation = c.dp(4f).toFloat()
            addView(cover, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(label, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
        }
        return VH(card, cover, label)
    }

    override fun onBindViewHolder(h: VH, pos: Int) {
        val a = items[pos]; val c = h.card.context
        val f = AppRepo.cover(c, a.pkg)
        if (f.exists()) {
            h.cover.scaleType = ImageView.ScaleType.CENTER_CROP; h.cover.setPadding(0, 0, 0, 0)
            h.cover.setImageBitmap(BitmapFactory.decodeFile(f.path))
        } else {
            h.cover.scaleType = ImageView.ScaleType.FIT_CENTER
            h.cover.setPadding(c.dp(28), c.dp(28), c.dp(28), c.dp(52))
            h.cover.setImageDrawable(a.icon)
        }
        h.label.text = a.label
        h.card.setOnClickListener { onLaunch(a.pkg) }
        h.card.setOnLongClickListener { onLong?.invoke(a); onLong != null }
        h.card.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
    }

    override fun getItemCount() = items.size
}

/** Grille d'icônes de la moitié haute (écran Android classique). */
class GridAdapter(
    var items: List<AppInfo>,
    private val onClick: (AppInfo) -> Unit,
    private val onLong: (AppInfo) -> Unit
) : RecyclerView.Adapter<GridAdapter.VH>() {
    class VH(val box: LinearLayout, val icon: ImageView, val label: TextView) : RecyclerView.ViewHolder(box)

    override fun onCreateViewHolder(p: ViewGroup, t: Int): VH {
        val c = p.context
        val icon = ImageView(c).apply { layoutParams = LinearLayout.LayoutParams(c.dp(56), c.dp(56)) }
        val label = TextView(c).apply {
            setTextColor(Color.WHITE); textSize = 11f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER; setPadding(0, c.dp(4), 0, 0)
        }
        val box = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(c.dp(4), c.dp(10), c.dp(4), c.dp(10))
            layoutParams = RecyclerView.LayoutParams(MATCH, WRAP)
            addView(icon); addView(label, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        return VH(box, icon, label)
    }

    override fun onBindViewHolder(h: VH, pos: Int) {
        val a = items[pos]
        h.icon.setImageDrawable(a.icon); h.label.text = a.label
        h.box.setOnClickListener { onClick(a) }
        h.box.setOnLongClickListener { onLong(a); true }
    }

    override fun getItemCount() = items.size
}
