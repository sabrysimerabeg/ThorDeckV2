package com.thordeck

import android.app.Application
import android.util.Log
import java.io.File

class DeckApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { File(filesDir, "crash.txt").writeText(Log.getStackTraceString(e)) } catch (_: Throwable) {}
            previous?.uncaughtException(t, e)
        }
        Prefs.init(this)
        AppState.manual.value = Prefs.manual
    }
}
