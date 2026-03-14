package com.pausa.app.model

import android.graphics.drawable.Drawable

/**
 * Modelo que representa una app instalada en el dispositivo.
 */
data class AppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable
)
