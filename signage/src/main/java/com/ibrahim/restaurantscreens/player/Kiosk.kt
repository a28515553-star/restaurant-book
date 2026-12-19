package com.ibrahim.restaurantscreens.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** Settings that keep a display on the show without anyone touching it. */
object Kiosk {
    private fun homeAlias(c: Context) = ComponentName(c, "com.ibrahim.restaurantscreens.player.HomeAlias")

    fun isHome(c: Context): Boolean =
        c.packageManager.getComponentEnabledSetting(homeAlias(c)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    /** Offers the show as the device's home screen; Android then asks which one to keep. */
    fun setHome(c: Context, on: Boolean) {
        c.packageManager.setComponentEnabledSetting(
            homeAlias(c),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
        if (on) {
            runCatching {
                c.startActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    fun canStartOnBoot(c: Context): Boolean =
        Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(c) || isHome(c)

    fun askStartOnBoot(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 23) return true
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { c.startActivity(intent) }.isSuccess
    }

    fun openDeviceSettings(c: Context) {
        runCatching { c.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
