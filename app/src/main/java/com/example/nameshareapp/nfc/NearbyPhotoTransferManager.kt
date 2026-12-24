package com.example.nameshareapp.nfc

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Offline peer-to-peer high-res profile photo transfer powered by Google Nearby Connections
 * (`Strategy.P2P_POINT_TO_POINT`). Zero internet required.
 *
 * The sender advertises a hash of the card's `X-NAMESHARE-TOKEN` and only accepts a receiver that
 * presents the token itself, which it learns over NFC. This matters because advertising starts
 * before the tap: broadcasting the token would let anyone in Bluetooth range request the photo.
 */
object NearbyPhotoTransferManager {
    const val SERVICE_ID = "com.example.nameshareapp.photo"
    private const val TAG = "NFC_NEARBY"
    private const val ADVERTISE_IDLE_TIMEOUT_MS = 30_000L
    private const val RECEIVE_TIMEOUT_MS = 30_000L
    private const val MAX_CONNECT_ATTEMPTS = 3
    private const val CONNECT_RETRY_DELAY_MS = 600L
    private const val ACCESS_LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

    private val STRATEGY = Strategy.P2P_POINT_TO_POINT
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var advertisingTimeoutJob: Job? = null
    private var advertisedToken: String? = null
    private var tappedSinceStart = false
    private var receiveSession: ReceiveSession? = null

    /** Permissions Nearby cannot work without on this Android version. */
    fun requiredPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> arrayOf(
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        else -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    /** [requiredPermissions] plus companions that must be, or are better, asked for together. */
    fun permissionsToRequest(): Array<String> = when {
        // Only speeds up same-Wi-Fi transfers, so a denial must not block Bluetooth
        Build.VERSION.SDK_INT >= 37 -> requiredPermissions() + ACCESS_LOCAL_NETWORK_PERMISSION
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> requiredPermissions()
        // Android 12+ ignores a FINE location request that does not include COARSE
        else -> requiredPermissions() + Manifest.permission.ACCESS_COARSE_LOCATION
    }

    fun missingPermissions(context: Context): List<String> = requiredPermissions().filter { perm ->
        ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
    }

    fun hasPermissions(context: Context): Boolean = missingPermissions(context).isEmpty()

    fun logPermissionState(context: Context, reason: String) {
        val missing = missingPermissions(context)
        Log.d(TAG, "Permissions ($reason): " + if (missing.isEmpty()) "all granted" else "missing $missing")
    }

    // --- Sender ---

    /**
     * Starts advertising, or only restarts the idle timeout if [token] is already advertised.
     * [fromTap] marks that a reader has seen the token, see [stopAdvertisingUnlessTapped].
     */
    @Synchronized
    fun startAdvertising(
        context: Context,
        token: String,
        highResFile: File,
        fromTap: Boolean = false
    ) {
        if (token.isBlank() || !highResFile.exists()) {
            Log.d(TAG, "Advertise skipped: no token or high-res photo")
            return
        }
        val appCtx = context.applicationContext
        if (!hasPermissions(appCtx)) {
            logPermissionState(appCtx, "advertise skipped")
            return
        }

        if (advertisedToken == token) {
            if (fromTap) tappedSinceStart = true
            restartAdvertisingTimeout(appCtx)
            Log.d(TAG, "Already advertising; idle timeout reset (fromTap=$fromTap)")
            return
        }

        stopAdvertising(appCtx)
        advertisedToken = token
        tappedSinceStart = fromTap
        restartAdvertisingTimeout(appCtx)

        val client = Nearby.getConnectionsClient(appCtx)
        Log.d(TAG, "Advertising starting (fromTap=$fromTap)")
        client.startAdvertising(
            endpointNameFor(token),
            SERVICE_ID,
            SenderCallback(appCtx, client, token, highResFile),
            AdvertisingOptions.Builder().setStrategy(STRATEGY).build()
        )
            .addOnSuccessListener { Log.d(TAG, "Advertising active") }
            .addOnFailureListener { e ->
                Log.w(TAG, "Advertising failed: ${e.message}")
                clearAdvertisedToken(token)
            }
    }

    @Synchronized
    fun stopAdvertising(context: Context) {
        advertisingTimeoutJob?.cancel()
        advertisingTimeoutJob = null
        if (advertisedToken == null) return
        advertisedToken = null
        tappedSinceStart = false
        // Stops new connections only; a transfer that is already running continues
        runCatching { Nearby.getConnectionsClient(context.applicationContext).stopAdvertising() }
        Log.d(TAG, "Advertising stopped")
    }

    /**
     * For closing the share screen. After a tap the receiver may still be searching for this
     * phone, so advertising is then left to the idle timeout.
     */
    @Synchronized
    fun stopAdvertisingUnlessTapped(context: Context) {
        if (tappedSinceStart) {
            Log.d(TAG, "Share screen closed after a tap; advertising until idle timeout")
        } else {
            stopAdvertising(context)
        }
    }

    @Synchronized
    private fun clearAdvertisedToken(token: String) {
        if (advertisedToken != token) return
        advertisedToken = null
        tappedSinceStart = false
        advertisingTimeoutJob?.cancel()
        advertisingTimeoutJob = null
    }

    @Synchronized
    private fun restartAdvertisingTimeout(appCtx: Context) {
        advertisingTimeoutJob?.cancel()
        advertisingTimeoutJob = scope.launch {
            delay(ADVERTISE_IDLE_TIMEOUT_MS)
            Log.d(TAG, "Advertising idle timeout reached")
            stopAdvertising(appCtx)
        }
    }

    private class SenderCallback(
        private val appCtx: Context,
        private val client: ConnectionsClient,
        private val token: String,
        private val highResFile: File
    ) : ConnectionLifecycleCallback() {

        private val payloadCallback = object : PayloadCallback() {
            override fun onPayloadReceived(endpointId: String, payload: Payload) {
                // Sender only transmits the photo file.
            }

            override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
                when (update.status) {
                    PayloadTransferUpdate.Status.SUCCESS -> {
                        Log.d(TAG, "Photo sent to $endpointId")
                        stopAdvertising(appCtx)
                    }
                    PayloadTransferUpdate.Status.FAILURE,
                    PayloadTransferUpdate.Status.CANCELED -> {
                        Log.w(TAG, "Photo send to $endpointId ended with status=${update.status}")
                        // Point-to-point allows one peer, so a dead link would block a retry
                        client.disconnectFromEndpoint(endpointId)
                    }
                    else -> Unit
                }
            }
        }

        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (info.endpointName == token) {
                Log.d(TAG, "Accepting receiver $endpointId")
                client.acceptConnection(endpointId, payloadCallback)
                    .addOnFailureListener { e -> Log.w(TAG, "acceptConnection failed: ${e.message}") }
            } else {
                Log.w(TAG, "Rejecting $endpointId: wrong token")
                client.rejectConnection(endpointId)
            }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.statusCode != ConnectionsStatusCodes.STATUS_OK) {
                Log.w(TAG, "Connection to $endpointId failed: ${statusName(result)}")
                return
            }
            try {
                Log.d(TAG, "Connected; sending photo (${highResFile.length()} B) to $endpointId")
                client.sendPayload(endpointId, Payload.fromFile(highResFile))
                    .addOnFailureListener { e ->
                        Log.w(TAG, "sendPayload failed: ${e.message}")
                        client.disconnectFromEndpoint(endpointId)
                    }
            } catch (e: Exception) {
                Log.w(TAG, "Could not open photo for sending: ${e.message}")
                client.disconnectFromEndpoint(endpointId)
            }
        }

        override fun onDisconnected(endpointId: String) {
            Log.d(TAG, "Receiver $endpointId disconnected")
        }
    }

    // --- Receiver ---

    /**
     * Finds the sender of [token] and downloads its photo. [onFinished] is called exactly once,
     * after [onHighResReceived] on success, unless [stopDiscovery] cancels the session first.
     */
    @Synchronized
    fun startDiscoveryAndReceive(
        context: Context,
        token: String,
        onHighResReceived: (ByteArray) -> Unit,
        onFinished: () -> Unit
    ) {
        val appCtx = context.applicationContext
        if (token.isBlank() || !hasPermissions(appCtx)) {
            logPermissionState(appCtx, "discovery skipped")
            onFinished()
            return
        }
        stopDiscovery(appCtx)
        receiveSession = ReceiveSession(
            client = Nearby.getConnectionsClient(appCtx),
            token = token,
            onHighResReceived = onHighResReceived,
            onFinished = onFinished
        ).also { it.start() }
    }

    @Synchronized
    fun stopDiscovery(@Suppress("UNUSED_PARAMETER") context: Context) {
        receiveSession?.cancel()
        receiveSession = null
    }

    private class ReceiveSession(
        private val client: ConnectionsClient,
        private val token: String,
        private val onHighResReceived: (ByteArray) -> Unit,
        private val onFinished: () -> Unit
    ) {
        private val lock = Any()
        private var ended = false
        private var timeoutJob: Job? = null
        private var endpointId: String? = null
        private var connectAttempts = 0
        private var filePayload: Payload? = null

        fun start() {
            restartTimeout()
            Log.d(TAG, "Discovery starting")
            client.startDiscovery(
                SERVICE_ID,
                discoveryCallback,
                DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
            )
                .addOnSuccessListener { Log.d(TAG, "Discovery active") }
                .addOnFailureListener { e -> finish("startDiscovery failed: ${e.message}") }
        }

        fun cancel() {
            if (end()) Log.d(TAG, "Receive session cancelled")
        }

        private fun finish(reason: String, photo: ByteArray? = null) {
            if (!end()) return
            Log.d(TAG, "Receive session finished: $reason")
            if (photo != null) onHighResReceived(photo)
            onFinished()
        }

        /** Releases the radio. Returns false if the session had already ended. */
        private fun end(): Boolean {
            val connectedEndpoint = synchronized(lock) {
                if (ended) return false
                ended = true
                timeoutJob?.cancel()
                endpointId
            }
            runCatching { client.stopDiscovery() }
            if (connectedEndpoint != null) {
                runCatching { client.disconnectFromEndpoint(connectedEndpoint) }
            }
            return true
        }

        private fun restartTimeout() = synchronized(lock) {
            if (ended) return@synchronized
            timeoutJob?.cancel()
            timeoutJob = scope.launch {
                delay(RECEIVE_TIMEOUT_MS)
                finish("timed out")
            }
        }

        private fun connect(target: String) {
            val attempt = synchronized(lock) {
                if (ended) return
                ++connectAttempts
            }
            Log.d(TAG, "Requesting connection to $target (attempt $attempt)")
            client.requestConnection(token, target, connectionCallback)
                .addOnFailureListener { e -> retryOrFinish(target, "requestConnection failed: ${e.message}") }
        }

        /** The first request often fails while the Bluetooth radio is switching from scanning. */
        private fun retryOrFinish(target: String, reason: String) {
            val canRetry = synchronized(lock) { !ended && connectAttempts < MAX_CONNECT_ATTEMPTS }
            if (!canRetry) {
                finish(reason)
                return
            }
            Log.w(TAG, "$reason; retrying")
            scope.launch {
                delay(CONNECT_RETRY_DELAY_MS)
                connect(target)
            }
        }

        private val discoveryCallback = object : EndpointDiscoveryCallback() {
            override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
                if (info.endpointName != endpointNameFor(token)) {
                    Log.d(TAG, "Ignoring unrelated endpoint $endpointId")
                    return
                }
                synchronized(lock) {
                    if (ended || this@ReceiveSession.endpointId != null) return
                    this@ReceiveSession.endpointId = endpointId
                }
                Log.d(TAG, "Found sender $endpointId")
                client.stopDiscovery()
                restartTimeout()
                connect(endpointId)
            }

            override fun onEndpointLost(endpointId: String) {
                Log.d(TAG, "Lost endpoint $endpointId")
            }
        }

        private val connectionCallback = object : ConnectionLifecycleCallback() {
            override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
                client.acceptConnection(endpointId, payloadCallback)
                    .addOnFailureListener { e -> Log.w(TAG, "acceptConnection failed: ${e.message}") }
            }

            override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
                when (result.status.statusCode) {
                    ConnectionsStatusCodes.STATUS_OK -> {
                        Log.d(TAG, "Connected to sender $endpointId")
                        restartTimeout()
                    }
                    ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> finish("rejected by sender")
                    else -> retryOrFinish(endpointId, "connection failed: ${statusName(result)}")
                }
            }

            override fun onDisconnected(endpointId: String) {
                finish("sender $endpointId disconnected")
            }
        }

        private val payloadCallback = object : PayloadCallback() {
            override fun onPayloadReceived(endpointId: String, payload: Payload) {
                if (payload.type == Payload.Type.FILE) {
                    synchronized(lock) { filePayload = payload }
                }
            }

            override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
                val payload = synchronized(lock) { filePayload } ?: return
                if (update.payloadId != payload.id) return
                when (update.status) {
                    PayloadTransferUpdate.Status.SUCCESS -> {
                        val bytes = readBytesFromPfd(payload.asFile()?.asParcelFileDescriptor())
                        if (bytes != null && bytes.isNotEmpty()) {
                            finish("received photo (${bytes.size} B)", bytes)
                        } else {
                            finish("received photo was unreadable")
                        }
                    }
                    PayloadTransferUpdate.Status.FAILURE,
                    PayloadTransferUpdate.Status.CANCELED -> finish("transfer status=${update.status}")
                    else -> Unit
                }
            }
        }
    }

    // --- Helpers ---

    private fun endpointNameFor(token: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(token.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }

    private fun statusName(result: ConnectionResolution): String =
        ConnectionsStatusCodes.getStatusCodeString(result.status.statusCode)

    private fun readBytesFromPfd(pfd: ParcelFileDescriptor?): ByteArray? {
        if (pfd == null) return null
        return try {
            pfd.use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { it.readBytes() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading received file payload: ${e.message}")
            null
        }
    }
}
