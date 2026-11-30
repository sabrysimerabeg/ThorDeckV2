package com.thordeck

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import java.io.File

data class AppInfo(val label: String, val pkg: String, val icon: Drawable, val isGame: Boolean)

object AppRepo {
    @Volatile var cache: List<AppInfo> = emptyList()

    private val emuHints = listOf("emu", "retroarch", "dolphin", "ppsspp", "yuzu", "citra", "drastic",
        "duckstation", "aethersx", "nethersx", "winlator", "skyline", "melonds", "mupen", "redream",
        "flycast", "cemu", "xenia", "vita3k", "lime3ds", "sudachi", "eden", "pcsx", "snes", "gba")

    fun isEmu(a: AppInfo): Boolean {
        val s = (a.label + " " + a.pkg).lowercase()
        return emuHints.any { s.contains(it) }
    }

    fun refresh(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map {
                AppInfo(
                    it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm),
                    it.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_GAME
                )
            }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
        cache = list
        return list
    }

    fun cover(ctx: Context, pkg: String) = File(ctx.filesDir, "cover_$pkg.png")

    /** Lance une appli ; en mode gaming, demande l'ouverture dans l'autre moitié (fenêtre partagée). */
    fun launch(ctx: Context, pkg: String, adjacent: Boolean) {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (adjacent) i.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        ctx.startActivity(i)
    }
}
