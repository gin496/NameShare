package com.example.nameshareapp.nfc

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.nfc.cardemulation.HostApduService
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.nameshareapp.MainActivity
import com.example.nameshareapp.R
import com.example.nameshareapp.data.CardPayloadType
import com.example.nameshareapp.data.CardPhotoStorage
import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.data.ProfileRepository
import com.example.nameshareapp.data.WalletState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class CardEmulationService : HostApduService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var profileRepository: ProfileRepository
    private lateinit var keyguardManager: KeyguardManager
    private val apduHandler = Type4TagApduHandler()

    @Volatile
    private var cachedWallet: WalletState? = null

    private class CachedThumb(val cardId: String, val photoVersion: Long, val bytes: ByteArray)

    @Volatile
    private var cachedThumb: CachedThumb? = null

    override fun onCreate() {
        super.onCreate()
        profileRepository = ProfileRepository(applicationContext)
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

        serviceScope.launch {
            profileRepository.walletFlow.collect { wallet ->
                cachedWallet = wallet
                // Warm the thumbnail now so no disk read or re-encode happens during a tap
                loadThumb(wallet.activeBroadcastCard)
            }
        }
    }

    /** Returns the NFC thumbnail for [card], reading it from disk once per saved photo version. */
    private fun loadThumb(card: ContactCard?): ByteArray? {
        if (card == null || card.payloadType != CardPayloadType.VCARD || !card.hasPhoto) return null
        cachedThumb?.let { if (it.cardId == card.id && it.photoVersion == card.photoVersion) return it.bytes }
        val bytes = CardPhotoStorage.readThumbBytes(applicationContext, card.id) ?: return null
        cachedThumb = CachedThumb(card.id, card.photoVersion, bytes)
        return bytes
    }

    private fun advertisePhoto(card: ContactCard) {
        if (card.payloadType != CardPayloadType.VCARD || !card.hasPhoto) return
        serviceScope.launch {
            NearbyPhotoTransferManager.startAdvertising(
                context = applicationContext,
                token = card.id,
                highResFile = CardPhotoStorage.highResFile(applicationContext, card.id),
                fromTap = true
            )
        }
    }

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        val startNs = System.nanoTime()
        if (commandApdu == null) {
            val error = Type4TagApduHandler.SW_UNKNOWN
            Log.d(TAG, "RX: <null> -> TX: ${error.toApduHexString()}")
            return error
        }

        Log.d(TAG, "RX: ${commandApdu.toApduHexString()}")

        val wallet = cachedWallet ?: runBlocking(Dispatchers.IO) {
            profileRepository.getWalletState().also { cachedWallet = it }
        }

        val isLocked = keyguardManager.isKeyguardLocked
        // Serve temporary override only while the app is actively in the foreground;
        // in the background (or locked), always serve the Default card.
        val activeCard = if (isAppInForeground && !isLocked) {
            wallet.activeBroadcastCard
        } else {
            wallet.defaultCard
        }

        // Android can still route a tap here for a moment after the service has been disabled
        if (activeCard == null) {
            apduHandler.reset()
            _transferState.value = ApduTransferState.IDLE
            Log.d(TAG, "No active card -> TX: 69 82")
            return Type4TagApduHandler.SW_SECURITY_NOT_SATISFIED
        }

        val thumbBytes = loadThumb(activeCard)

        val result = apduHandler.processCommandWithStatus(
            commandApdu = commandApdu,
            card = activeCard,
            allowOnLockscreen = wallet.allowOnLockscreen,
            isDeviceLocked = isLocked,
            photoThumbBytes = thumbBytes,
            includeAppRecord = wallet.directOpenInApp
        )

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        _lastLatencyMs.value = elapsedMs
        val previousState = _transferState.value
        _transferState.value = result.transferState

        // Start (or extend) advertising as soon as a reader selects the NDEF file, and again on
        // completion below, so the receiver finds this phone right after the tap.
        if (result.transferState == ApduTransferState.SENDING &&
            previousState != ApduTransferState.SENDING
        ) {
            advertisePhoto(activeCard)
        }

        if (result.justCompleted) {
            val event = TransferEvent(
                cardLabel = activeCard.label,
                payloadByteCount = result.payloadByteCount,
                timestampMs = System.currentTimeMillis()
            )
            _transferEvents.tryEmit(event)
            Log.d(TAG, "TRANSFER COMPLETE: ${activeCard.label} (${result.payloadByteCount} B)")

            advertisePhoto(activeCard)

            if (!isAppInForeground && !isLocked) {
                if (wallet.hapticsEnabled) {
                    triggerBackgroundHaptic()
                }
                postSharedNotification(activeCard.label, result.payloadByteCount)
            }
        }

        // Log a prefix only: formatting 255-byte chunks slows the tap and dumps the contact to logcat
        val preview = result.response.copyOf(minOf(result.response.size, 16)).toApduHexString()
        Log.d(TAG, "TX: $preview (${result.response.size} B, ${elapsedMs}ms)")
        return result.response
    }

    override fun onDeactivated(reason: Int) {
        apduHandler.reset()
        _transferState.value = ApduTransferState.IDLE
        Log.d(TAG, "onDeactivated: reason=$reason")
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun triggerBackgroundHaptic() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.let {
                if (it.hasVibrator()) {
                    it.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun postSharedNotification(cardLabel: String, payloadBytes: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureNotificationChannel()

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Shared $cardLabel")
            .setContentText("Delivered $payloadBytes B over NFC")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "NFC Share Confirmations",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Confirms when a card is shared via NFC in the background"
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "NFC_HCE"
        private const val CHANNEL_ID = "nameshare_tap_events"
        private const val NOTIFICATION_ID = 1001

        @Volatile
        private var isAppInForeground: Boolean = false

        private val _lastLatencyMs = MutableStateFlow<Long?>(null)
        val lastLatencyMs: StateFlow<Long?> = _lastLatencyMs.asStateFlow()

        private val _transferState = MutableStateFlow(ApduTransferState.IDLE)
        val transferState: StateFlow<ApduTransferState> = _transferState.asStateFlow()

        private val _transferEvents = MutableSharedFlow<TransferEvent>(extraBufferCapacity = 8)
        val transferEvents: SharedFlow<TransferEvent> = _transferEvents.asSharedFlow()

        fun setAppInForeground(inForeground: Boolean) {
            isAppInForeground = inForeground
        }

        fun resetTransferState() {
            _transferState.value = ApduTransferState.IDLE
        }
    }
}
