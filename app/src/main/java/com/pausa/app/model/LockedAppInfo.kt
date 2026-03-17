package com.pausa.app.model

import android.graphics.drawable.Drawable

data class LockedAppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val startTimeMs: Long,
    val durationMs: Long
) {
    /** Tiempo restante calculado en el momento de leer (no estático) */
    val remainingMs: Long
        get() = (durationMs - (System.currentTimeMillis() - startTimeMs)).coerceAtLeast(0L)

    val isActive: Boolean
        get() = remainingMs > 0
}
