package com.drdisagree.teledrive.presentation.platform

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.drdisagree.teledrive.domain.model.LauncherIcon
import com.drdisagree.teledrive.presentation.MainActivity

object LauncherIconSwitcher {

    val supportedIcons: List<LauncherIcon>
        get() = LauncherIcon.entries.filter { it != LauncherIcon.MONET || supportsMonet }

    fun apply(context: Context, icon: LauncherIcon) {
        val target = if (icon in supportedIcons) icon else LauncherIcon.CLASSIC
        val packageManager = context.packageManager
        val ordered = listOf(target) + LauncherIcon.entries.filter { it != target }
        ordered.forEach { entry ->
            val component = ComponentName(context, aliasName(entry))
            val desired = if (entry == target) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val current = when (val state = runCatching { packageManager.getComponentEnabledSetting(component) }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> if (entry == LauncherIcon.CLASSIC) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                else -> state
            }
            if (current != desired) {
                runCatching {
                    packageManager.setComponentEnabledSetting(
                        component,
                        desired,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        }
    }

    private val supportsMonet: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private fun aliasName(icon: LauncherIcon): String {
        val suffix = icon.name.lowercase().replaceFirstChar { it.uppercase() }
        val pkg = MainActivity::class.java.`package`?.name ?: "com.drdisagree.teledrive.presentation"
        return "$pkg.LauncherIcon$suffix"
    }
}
