package com.thordeck

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView

fun Context.dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()
fun Context.dp(v: Int): Int = dp(v.toFloat())

fun chip(c: Context, t: String, f: () -> Unit) = TextView(c).apply {
    text = t; textSize = 12f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
    setPadding(c.dp(12), c.dp(6), c.dp(12), c.dp(6))
    background = GradientDrawable().apply { cornerRadius = c.dp(14f).toFloat(); setColor(0xFF2A2A34.toInt()) }
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { marginStart = c.dp(6) }
    setOnClickListener { f() }
}

class GameButton(
    ctx: Context, private val label: String, private val key: Int, private val round: Boolean = true
) : View(ctx) {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tx = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER }
    private var down = false

    override fun onDraw(c: Canvas) {
        bg.color = if (down) 0xFF5C7CFA.toInt() else 0xFF2B2B33.toInt()
        val w = width.toFloat(); val h = height.toFloat()
        if (round) c.drawCircle(w / 2, h / 2, minOf(w, h) / 2 - 2, bg)
        else c.drawRoundRect(RectF(2f, 2f, w - 2, h - 2), h / 3, h / 3, bg)
        tx.textSize = h * 0.40f
        c.drawText(label, w / 2, h / 2 - (tx.descent() + tx.ascent()) / 2, tx)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                down = true; InputInjector.key(key, true)
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (down) {
                down = false; InputInjector.key(key, false)
            }
        }
        invalidate()
        return true
    }
}

class StickView(ctx: Context, private val right: Boolean) : View(ctx) {
    private val base = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E1E26.toInt() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3A3A45.toInt(); style = Paint.Style.STROKE; strokeWidth = 4f
    }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5C7CFA.toInt() }
    private var nx = 0f
    private var ny = 0f

    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f; val r = minOf(cx, cy) - 4
        c.drawCircle(cx, cy, r, base); c.drawCircle(cx, cy, r, ring)
        c.drawCircle(cx + nx * r * 0.6f, cy + ny * r * 0.6f, r * 0.4f, knob)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val cx = width / 2f; val cy = height / 2f; val r = minOf(cx, cy) * 0.6f
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                var dx = (e.x - cx) / r; var dy = (e.y - cy) / r
                val len = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                if (len > 1f) { dx /= len; dy /= len }
                // zone morte 8 % : évite les dérives au repos
                nx = if (len < 0.08f) 0f else dx; ny = if (len < 0.08f) 0f else dy
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { nx = 0f; ny = 0f }
        }
        InputInjector.stick(right, nx, ny)
        invalidate()
        return true
    }
}

/** Panneaux de commandes gauche/droite, dimensionnés par un facteur d'échelle s. */
object ControllerUi {
    private fun <T : View> T.box(c: Context, w: Float, h: Float, s: Float, m: Float = 2f): T {
        layoutParams = LinearLayout.LayoutParams(c.dp(w * s), c.dp(h * s)).apply {
            val mm = c.dp(m * s); setMargins(mm, mm, mm, mm)
        }
        return this
    }
    private fun col(c: Context, vararg v: View) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; v.forEach { addView(it) }
    }
    private fun row(c: Context, vararg v: View) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; v.forEach { addView(it) }
    }
    private fun round(c: Context, s: Float, l: String, k: Int) = GameButton(c, l, k).box(c, 44f, 44f, s, 0f)
    private fun shoulder(c: Context, s: Float, l: String, k: Int) = GameButton(c, l, k, false).box(c, 60f, 32f, s, 3f)
    private fun cross(c: Context, s: Float, t: View, l: View, r: View, b: View): View {
        fun gap() = Space(c).box(c, 44f, 44f, s, 0f)
        return col(c, row(c, gap(), t, gap()), row(c, l, gap(), r), row(c, gap(), b, gap()))
    }

    fun left(c: Context, s: Float): View = col(c,
        row(c, shoulder(c, s, "L2", KeyEvent.KEYCODE_BUTTON_L2), shoulder(c, s, "L1", KeyEvent.KEYCODE_BUTTON_L1)),
        StickView(c, false).box(c, 112f, 112f, s, 6f),
        cross(c, s, round(c, s, "▲", KeyEvent.KEYCODE_DPAD_UP), round(c, s, "◀", KeyEvent.KEYCODE_DPAD_LEFT),
            round(c, s, "▶", KeyEvent.KEYCODE_DPAD_RIGHT), round(c, s, "▼", KeyEvent.KEYCODE_DPAD_DOWN))
    )

    fun right(c: Context, s: Float): View = col(c,
        row(c, shoulder(c, s, "R1", KeyEvent.KEYCODE_BUTTON_R1), shoulder(c, s, "R2", KeyEvent.KEYCODE_BUTTON_R2)),
        cross(c, s, round(c, s, "Y", KeyEvent.KEYCODE_BUTTON_Y), round(c, s, "X", KeyEvent.KEYCODE_BUTTON_X),
            round(c, s, "B", KeyEvent.KEYCODE_BUTTON_B), round(c, s, "A", KeyEvent.KEYCODE_BUTTON_A)),
        StickView(c, true).box(c, 112f, 112f, s, 6f)
    )

    fun system(c: Context, s: Float): View = row(c,
        GameButton(c, "Select", KeyEvent.KEYCODE_BUTTON_SELECT, false).box(c, 70f, 30f, s, 3f),
        GameButton(c, "Menu", KeyEvent.KEYCODE_BUTTON_MODE, false).box(c, 70f, 30f, s, 3f),
        GameButton(c, "Start", KeyEvent.KEYCODE_BUTTON_START, false).box(c, 70f, 30f, s, 3f)
    )
}
