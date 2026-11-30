package com.thordeck

import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.Method
import java.util.concurrent.Executors

/**
 * Injection de vraies entrées (KeyEvent / MotionEvent joystick) via Shizuku :
 * l'appli emprunte les droits "shell" accordés explicitement par l'utilisateur (ADB sans fil).
 * Sans Shizuku, Android interdit à une appli normale d'injecter dans une autre.
 */
object InputInjector {
    private const val TAG = "ThorDeck"
    private val exec = Executors.newSingleThreadExecutor()
    private var inputManager: Any? = null
    private var injectMethod: Method? = null
    private val axes = FloatArray(4) // X, Y, Z, RZ

    private fun ensure(): Boolean {
        if (injectMethod != null) return true
        return try {
            if (Build.VERSION.SDK_INT >= 28) HiddenApiBypass.addHiddenApiExemptions("L")
            val binder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("input"))
            val stub = Class.forName("android.hardware.input.IInputManager\$Stub")
            inputManager = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
            injectMethod = Class.forName("android.hardware.input.IInputManager")
                .getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
            true
        } catch (t: Throwable) { Log.e(TAG, "init injector", t); false }
    }

    private fun send(e: InputEvent) {
        exec.execute {
            if (ensure()) try { injectMethod!!.invoke(inputManager, e, 0) }
            catch (t: Throwable) { Log.e(TAG, "inject", t) }
        }
    }

    fun key(code: Int, down: Boolean) {
        val now = SystemClock.uptimeMillis()
        send(KeyEvent(now, now, if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
            code, 0, 0, -1, 0, 0, InputDevice.SOURCE_GAMEPAD))
    }

    fun stick(right: Boolean, x: Float, y: Float) {
        val o = if (right) 2 else 0
        axes[o] = x; axes[o + 1] = y
        val now = SystemClock.uptimeMillis()
        val p = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_UNKNOWN })
        val c = arrayOf(MotionEvent.PointerCoords().apply {
            setAxisValue(MotionEvent.AXIS_X, axes[0]); setAxisValue(MotionEvent.AXIS_Y, axes[1])
            setAxisValue(MotionEvent.AXIS_Z, axes[2]); setAxisValue(MotionEvent.AXIS_RZ, axes[3])
        })
        send(MotionEvent.obtain(now, now, MotionEvent.ACTION_MOVE, 1, p, c, 0, 0, 1f, 1f,
            -1, 0, InputDevice.SOURCE_JOYSTICK, 0))
    }
}
