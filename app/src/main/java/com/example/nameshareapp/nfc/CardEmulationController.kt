package com.example.nameshareapp.nfc

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log

/**
 * Turns [CardEmulationService] on and off as an Android component. While it is off, Android does
 * not route taps to NameShare at all, even after a reboot, so nothing is shared until it is
 * turned back on.
 */
object CardEmulationController {
    private const val TAG = "NFC_HCE"

    fun setEnabled(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext
        if (!enabled) NearbyPhotoTransferManager.stopAdvertising(appCtx)

        val component = ComponentName(appCtx, CardEmulationService::class.java)
        val packageManager = appCtx.packageManager
        val current = packageManager.getComponentEnabledSetting(component)
        // The manifest declares the service enabled, so DEFAULT already means on
        val isEnabled = current == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            current == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        if (isEnabled == enabled) return

        packageManager.setComponentEnabledSetting(
            component,
            if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            },
            PackageManager.DONT_KILL_APP
        )
        Log.d(TAG, "Card emulation service ${if (enabled) "enabled" else "disabled"}")
    }
}
