package com.thordeck

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Affiche la manette en surimpression (fenêtre non focalisable, donc sans voler le focus)
 * dans la moitié basse quand une appli est ouverte en haut. Disparaît dès que le launcher
 * (qui a sa propre manette) redevient visible, ou quand on quitte le mode Flex.
 */
class ControllerOverlayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var winCtx: Context
    private lateinit var wm: WindowManager
    private var overlay: View? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == "STOP") { removeOverlay(); stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        startFg()
        val dm = getSystemService(DisplayManager::class.java)
        val display = dm.getDisplay(Display.DEFAULT_DISPLAY)
        winCtx = createDisplayContext(display)
            .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        wm = winCtx.getSystemService(WindowManager::class.java)

        scope.launch {
            withContext(Dispatchers.Default) { AppRepo.refresh(this@ControllerOverlayService) }
            launch { WindowInfoTracker.getOrCreate(winCtx).windowLayoutInfo(winCtx).collect { AppState.updateFold(it) } }
            combine(AppState.flex, AppState.manual, AppState.launcherVisible, AppState.foldTop, AppState.rev) { flex, man, vis, _, _ ->
                ((Prefs.autoFlex && flex) || man) && !vis
            }.collect { show -> render(show && Settings.canDrawOverlays(this@ControllerOverlayService)) }
        }
    }

    private fun render(show: Boolean) {
        removeOverlay()
        if (!show) return
        val b = wm.currentWindowMetrics.bounds
        val top = (AppState.foldTop.value ?: (b.height() / 2)).coerceIn(b.height() / 4, b.height() * 3 / 4)
        val view = ConsoleView(winCtx,
            onLaunch = { AppRepo.launch(this, it, true) },
            onHome = { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
        val lp = WindowManager.LayoutParams(
            b.width(), b.height() - top,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.START }
        wm.addView(view, lp)
        overlay = view
    }

    private fun removeOverlay() {
        overlay?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        overlay = null
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("deck", "ThorDeck", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0,
            Intent(this, ControllerOverlayService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "deck")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Manette ThorDeck")
            .setContentText("Surimpression active en mode gaming")
            .addAction(Notification.Action.Builder(
                Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "Arrêter", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
    }

    override fun onDestroy() { removeOverlay(); scope.cancel(); super.onDestroy() }
}
