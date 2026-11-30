package com.thordeck

import android.content.Context
import android.content.SharedPreferences

/** Réglages persistants (conservés après redémarrage). */
object Prefs {
    private lateinit var sp: SharedPreferences
    fun init(ctx: Context) {
        if (!::sp.isInitialized) sp = ctx.applicationContext.getSharedPreferences("thordeck", Context.MODE_PRIVATE)
    }
    var scale: Float
        get() = sp.getFloat("scale", 1f)
        set(v) = sp.edit().putFloat("scale", v).apply()
    var swap: Boolean
        get() = sp.getBoolean("swap", false)
        set(v) = sp.edit().putBoolean("swap", v).apply()
    var autoFlex: Boolean
        get() = sp.getBoolean("autoFlex", true)
        set(v) = sp.edit().putBoolean("autoFlex", v).apply()
    var manual: Boolean
        get() = sp.getBoolean("manual", false)
        set(v) = sp.edit().putBoolean("manual", v).apply()
    var seeded: Boolean
        get() = sp.getBoolean("seeded", false)
        set(v) = sp.edit().putBoolean("seeded", v).apply()
    var library: List<String>
        get() = sp.getString("lib", "")!!.split(",").filter { it.isNotBlank() }
        set(v) = sp.edit().putString("lib", v.joinToString(",")).apply()
}
