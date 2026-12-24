package com.example.nameshareapp.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.edit

private const val PREFS_NAME = "notification_permission"
private const val KEY_PROMPTED = "prompted"

/**
 * Returns a function that asks to show the "Shared" notification, at most once per install.
 * It does nothing before Android 13, where notifications need no runtime permission.
 */
@Composable
fun rememberNotificationPermissionPrompt(): () -> Unit {
    val context = LocalContext.current
    // Sharing works the same either way, so the answer needs no follow-up
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    return prompt@{
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@prompt
        val permission = Manifest.permission.POST_NOTIFICATIONS
        val granted = ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (granted || prefs.getBoolean(KEY_PROMPTED, false)) return@prompt
        prefs.edit { putBoolean(KEY_PROMPTED, true) }
        launcher.launch(permission)
    }
}
