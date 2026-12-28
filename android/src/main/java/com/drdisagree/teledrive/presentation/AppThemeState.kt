package com.drdisagree.teledrive.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Shared reactive theme state across Gallery, Drive, Profile, Chat, and Dialogs.
 * Supported values: "Dark" (default) and "Light".
 */
object AppThemeState {
    var mode by mutableStateOf("Dark")
    val isLight: Boolean get() = mode == "Light"

    fun setTheme(newMode: String) {
        mode = if (newMode == "Light") "Light" else "Dark"
    }
}
