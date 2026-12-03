package com.example.kilo.ui.help

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

fun openAndroidAutoSettings(context: Context) {
    // 1. Direct Android Auto companion settings
    try {
        val intent = Intent().apply {
            component = ComponentName(
                "com.google.android.projection.gearhead",
                "com.google.android.projection.gearhead.companion.settings.MainSettingsActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return
    } catch (_: Throwable) {
    }

    // 2. Fallback: launch Android Auto package
    try {
        val launchIntent = context.packageManager
            .getLaunchIntentForPackage("com.google.android.projection.gearhead")
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launchIntent != null) {
            context.startActivity(launchIntent)
            return
        }
    } catch (_: Throwable) {
    }

    // 3. Fallback: App details for Android Auto
    try {
        val appDetails = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", "com.google.android.projection.gearhead", null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(appDetails)
        return
    } catch (_: Throwable) {
    }

    // 4. Final fallback: System Settings
    try {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Toast.makeText(context, "Open Settings and search Android Auto", Toast.LENGTH_LONG).show()
    } catch (_: Throwable) {
    }
}

fun openKiloAppSettings(context: Context) {
    try {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return
    } catch (_: Throwable) {
    }

    try {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Throwable) {
    }
}
