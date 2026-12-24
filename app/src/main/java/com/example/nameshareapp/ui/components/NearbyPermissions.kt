package com.example.nameshareapp.ui.components

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.nameshareapp.nfc.NearbyPhotoTransferManager

private const val PREFS_NAME = "nearby_permissions"
private const val KEY_PROMPTED = "prompted"

class NearbyPermissions(
    val granted: Boolean,
    private val alreadyPrompted: () -> Boolean,
    /** Shows the system prompt. For an explicit user action. */
    val request: () -> Unit
) {
    /** Shows the system prompt unless this install has shown it before. Returns whether it did. */
    fun requestOnce(): Boolean {
        val shouldPrompt = !granted && !alreadyPrompted()
        if (shouldPrompt) request()
        return shouldPrompt
    }
}

/**
 * Runtime permission state for the offline full-res photo transfer.
 * [onAnswered] runs after the user has answered the system prompt.
 */
@Composable
fun rememberNearbyPermissions(onAnswered: () -> Unit = {}): NearbyPermissions {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var granted by remember { mutableStateOf(NearbyPhotoTransferManager.hasPermissions(context)) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = NearbyPhotoTransferManager.hasPermissions(context)
        NearbyPhotoTransferManager.logPermissionState(context, "prompt result")
        if (!granted) {
            // Android stops showing the prompt after repeated denials, so name the other way in
            Toast.makeText(
                context,
                "Full-res photos are off. You can allow Nearby devices in App info.",
                Toast.LENGTH_LONG
            ).show()
        }
        onAnswered()
    }

    // The user may have changed permissions in system settings
    LifecycleResumeEffect(context) {
        granted = NearbyPhotoTransferManager.hasPermissions(context)
        onPauseOrDispose { }
    }

    return NearbyPermissions(
        granted = granted,
        alreadyPrompted = { prefs.getBoolean(KEY_PROMPTED, false) },
        request = {
            prefs.edit { putBoolean(KEY_PROMPTED, true) }
            launcher.launch(NearbyPhotoTransferManager.permissionsToRequest())
        }
    )
}
