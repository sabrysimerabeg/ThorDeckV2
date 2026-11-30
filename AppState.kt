package com.thordeck

import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowLayoutInfo
import kotlinx.coroutines.flow.MutableStateFlow

/** État partagé entre le launcher et le service de surimpression. */
object AppState {
    val flex = MutableStateFlow(false)             // Fold à ~90° (HALF_OPENED, charnière horizontale)
    val foldTop = MutableStateFlow<Int?>(null)     // position Y de la charnière (px)
    val manual = MutableStateFlow(false)           // mode gaming forcé
    val launcherVisible = MutableStateFlow(false)
    val rev = MutableStateFlow(0)                  // incrémenté quand un réglage change

    fun refresh() { rev.value = rev.value + 1 }

    fun gaming(): Boolean = (Prefs.autoFlex && flex.value) || manual.value

    fun updateFold(info: WindowLayoutInfo) {
        val f = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
        val horizontal = f != null && f.orientation == FoldingFeature.Orientation.HORIZONTAL
        flex.value = horizontal && f!!.state == FoldingFeature.State.HALF_OPENED
        foldTop.value = if (horizontal) f!!.bounds.top else null
    }
}
