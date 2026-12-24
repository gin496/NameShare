package com.example.nameshareapp

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.cardemulation.CardEmulation
import android.nfc.tech.IsoDep
import android.nfc.tech.Ndef
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.example.nameshareapp.data.AddressLabel
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.nameshareapp.nfc.CardEmulationController
import com.example.nameshareapp.nfc.CardEmulationService
import com.example.nameshareapp.nfc.ReceivedContact
import com.example.nameshareapp.nfc.Type4TagReader
import com.example.nameshareapp.nfc.VCardCodec
import com.example.nameshareapp.ui.MainUiState
import com.example.nameshareapp.ui.MainViewModel
import com.example.nameshareapp.ui.NameShareAppRoot
import com.example.nameshareapp.ui.TapRole
import com.example.nameshareapp.ui.theme.NameShareAppTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory(applicationContext)
    }

    private var nfcAdapter: NfcAdapter? = null
    private var receiverRegistered = false

    private val nfcStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != NfcAdapter.ACTION_ADAPTER_STATE_CHANGED) return
            val state = intent.getIntExtra(NfcAdapter.EXTRA_ADAPTER_STATE, NfcAdapter.STATE_OFF)
            viewModel.refreshNfcStatus(this@MainActivity, adapterStateOverride = state)
            when (state) {
                NfcAdapter.STATE_ON -> applyNfcMode(viewModel.uiState.value)
                NfcAdapter.STATE_OFF, NfcAdapter.STATE_TURNING_OFF -> {
                    setPreferredHceService(active = false)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        handleNdefIntent(intent)

        // Runs on every resume too, because Android resets the NFC mode whenever the app pauses
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.uiState
                    // Before the wallet has loaded it looks like there is no default card
                    .filter { it.isInitialized }
                    .distinctUntilChanged { old, new ->
                        old.activeTapRole == new.activeTapRole &&
                            old.isEmulationNeeded == new.isEmulationNeeded
                    }
                    .collect { state -> applyNfcMode(state) }
            }
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val darkMode = uiState.wallet.darkMode

            LaunchedEffect(darkMode) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkMode) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkMode) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            NameShareAppTheme(darkTheme = darkMode) {
                NameShareAppRoot(
                    uiState = uiState,
                    viewModel = viewModel,
                    onOpenNfcSettings = { openNfcSettings() },
                    onSaveToContacts = { contact -> launchSaveToContacts(contact) },
                    onReceivedDismissed = {
                        viewModel.clearReceivedContact()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNdefIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        CardEmulationService.setAppInForeground(true)
        registerNfcStateReceiver()
        viewModel.refreshNfcStatus(this)
    }

    override fun onPause() {
        CardEmulationService.setAppInForeground(false)
        disableReaderModeIfActive()
        setPreferredHceService(active = false)
        unregisterNfcStateReceiver()
        super.onPause()
    }

    override fun onStop() {
        // Leaving the app ends any temporary sharing. onStop rather than onPause, so a permission
        // prompt on top of the share screen does not switch the service off and on again.
        val state = viewModel.uiState.value
        if (state.isInitialized && state.wallet.defaultCard == null) {
            CardEmulationController.setEnabled(this, false)
        }
        super.onStop()
    }

    private fun registerNfcStateReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED)
        ContextCompat.registerReceiver(
            this,
            nfcStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }

    private fun unregisterNfcStateReceiver() {
        if (!receiverRegistered) return
        try {
            unregisterReceiver(nfcStateReceiver)
        } catch (_: IllegalArgumentException) {
        }
        receiverRegistered = false
    }

    private fun setPreferredHceService(active: Boolean) {
        val adapter = nfcAdapter ?: return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)) return
        try {
            val cardEmulation = CardEmulation.getInstance(adapter)
            if (active && adapter.isEnabled) {
                cardEmulation.setPreferredService(
                    this,
                    ComponentName(this, CardEmulationService::class.java)
                )
            } else {
                cardEmulation.unsetPreferredService(this)
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Gives the NFC controller one job at a time while the tap overlay is open. If two unlocked
     * phones both poll and emulate a card, each may try to read the other and neither succeeds.
     */
    private fun applyNfcMode(state: MainUiState) {
        val role = state.activeTapRole
        val emulate = state.isEmulationNeeded
        // Must be on before it can be made the preferred service, and preferred until it is off
        if (emulate) CardEmulationController.setEnabled(this, true)
        when (role) {
            TapRole.RECEIVE -> {
                setPollingPaused(false)
                setPreferredHceService(active = false)
                enableReaderMode()
            }
            TapRole.SHARE -> {
                disableReaderModeIfActive()
                setPreferredHceService(active = true)
                setPollingPaused(true)
            }
            null -> {
                setPollingPaused(false)
                disableReaderModeIfActive()
                setPreferredHceService(active = emulate)
            }
        }
        if (!emulate) CardEmulationController.setEnabled(this, false)
        Log.d(TAG, "Tap role: ${role ?: "background"}, card emulation ${if (emulate) "on" else "off"}")
    }

    /** Stops this phone from reading tags while it still emulates a card. Android 15+ only. */
    private fun setPollingPaused(paused: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val adapter = nfcAdapter ?: return
        try {
            if (paused) {
                adapter.setDiscoveryTechnology(
                    this,
                    NfcAdapter.FLAG_READER_DISABLE,
                    NfcAdapter.FLAG_LISTEN_KEEP
                )
            } else {
                adapter.resetDiscoveryTechnology(this)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not change NFC polling: ${e.message}")
        }
    }

    private fun enableReaderMode() {
        val adapter = nfcAdapter ?: return
        try {
            adapter.enableReaderMode(
                this,
                ::onTagDiscovered,
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B,
                null
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not enable reader mode: ${e.message}")
        }
    }

    /** Called on a binder thread. */
    private fun onTagDiscovered(tag: Tag) {
        // The sender can be rediscovered while its contact is already on screen
        if (viewModel.uiState.value.receivedContact != null) return
        val message = try {
            Ndef.get(tag)?.cachedNdefMessage ?: readOverIsoDep(tag)
        } catch (e: Exception) {
            Log.w(TAG, "Tag read failed: ${e.message}")
            null
        }
        runOnUiThread {
            when {
                viewModel.uiState.value.activeTapRole != TapRole.RECEIVE -> Unit
                message == null -> viewModel.showToast("Couldn't read that. Hold the phones together again")
                handleNdefMessage(message) || openLink(message) -> Unit
                else -> viewModel.showToast("No contact card found")
            }
        }
    }

    private fun readOverIsoDep(tag: Tag): NdefMessage? {
        val isoDep = IsoDep.get(tag) ?: return null
        return isoDep.use {
            it.connect()
            it.timeout = ISO_DEP_TIMEOUT_MS
            Type4TagReader.readNdefMessage(it::transceive)?.let(::NdefMessage)
        }
    }

    /** Opens link cards, which Android itself would handle outside reader mode. */
    private fun openLink(message: NdefMessage): Boolean {
        val uri = message.records.firstNotNullOfOrNull { it.toUri() } ?: return false
        if (uri.scheme?.lowercase() !in LINK_SCHEMES) return false
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    private fun disableReaderModeIfActive() {
        // Ensure the NFC controller is never stuck in reader/writer-only mode so HCE stays active
        // for any unlocked NFC-enabled phone tapping this device without a reader app installed.
        val adapter = nfcAdapter ?: return
        try {
            adapter.disableReaderMode(this)
        } catch (_: Exception) {
        }
    }

    private fun handleNdefIntent(intent: Intent?) {
        if (intent?.action != NfcAdapter.ACTION_NDEF_DISCOVERED) return

        val messages = IntentCompat.getParcelableArrayExtra(
            intent,
            NfcAdapter.EXTRA_NDEF_MESSAGES,
            NdefMessage::class.java
        ) ?: return

        for (parcelable in messages) {
            val ndefMessage = parcelable as? NdefMessage ?: continue
            if (handleNdefMessage(ndefMessage)) return
        }
    }

    /** Shows the review screen for the first vCard in [message]. Returns false if there is none. */
    private fun handleNdefMessage(message: NdefMessage): Boolean {
        val record = message.records.firstOrNull(::isVCardRecord) ?: return false
        viewModel.onContactReceived(VCardCodec.parseVCard(record.payload.toString(Charsets.UTF_8)))
        return true
    }

    private fun isVCardRecord(record: NdefRecord): Boolean {
        if (record.tnf != NdefRecord.TNF_MIME_MEDIA) return false
        val mimeType = record.toMimeType()?.lowercase() ?: return false
        return mimeType == "text/vcard" || mimeType == "text/x-vcard"
    }

    private fun launchSaveToContacts(contact: ReceivedContact) {
        val insertIntent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            if (contact.name.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.NAME, contact.name)
            }
            if (contact.phone.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.PHONE, contact.phone)
            }
            if (contact.email.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.EMAIL, contact.email)
            }
            if (contact.title.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.JOB_TITLE, contact.title)
            }

            val firstAddress = contact.addresses.firstOrNull()
            if (firstAddress != null && !firstAddress.isBlank()) {
                putExtra(ContactsContract.Intents.Insert.POSTAL, firstAddress.toDisplayString())
                putExtra(
                    ContactsContract.Intents.Insert.POSTAL_TYPE,
                    when (firstAddress.label) {
                        AddressLabel.HOME -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME
                        AddressLabel.WORK -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_WORK
                        AddressLabel.OTHER -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_OTHER
                    }
                )
            }

            val extraData = ArrayList<ContentValues>()
            if (contact.birthday.isNotBlank()) {
                extraData.add(
                    ContentValues().apply {
                        put(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE
                        )
                        put(ContactsContract.CommonDataKinds.Event.START_DATE, contact.birthday)
                        put(
                            ContactsContract.CommonDataKinds.Event.TYPE,
                            ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY
                        )
                    }
                )
            }
            contact.addresses.drop(1).forEach { addr ->
                if (!addr.isBlank()) {
                    extraData.add(
                        ContentValues().apply {
                            put(
                                ContactsContract.Data.MIMETYPE,
                                ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE
                            )
                            put(
                                ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS,
                                addr.toDisplayString()
                            )
                            put(
                                ContactsContract.CommonDataKinds.StructuredPostal.STREET,
                                addr.street
                            )
                            put(
                                ContactsContract.CommonDataKinds.StructuredPostal.CITY,
                                addr.city
                            )
                            put(
                                ContactsContract.CommonDataKinds.StructuredPostal.REGION,
                                addr.region
                            )
                            put(
                                ContactsContract.CommonDataKinds.StructuredPostal.POSTCODE,
                                addr.postalCode
                            )
                            put(
                                ContactsContract.CommonDataKinds.StructuredPostal.COUNTRY,
                                addr.country
                            )
                            put(
                                ContactsContract.CommonDataKinds.StructuredPostal.TYPE,
                                when (addr.label) {
                                    AddressLabel.HOME -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME
                                    AddressLabel.WORK -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_WORK
                                    AddressLabel.OTHER -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_OTHER
                                }
                            )
                        }
                    )
                }
            }

            // Include profile photo when safely under the Binder IPC transaction threshold (~450 KB)
            val photoBytes = contact.photoBytes
            if (photoBytes != null && photoBytes.isNotEmpty() && photoBytes.size <= 450_000) {
                extraData.add(
                    ContentValues().apply {
                        put(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE
                        )
                        put(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                    }
                )
            }

            if (extraData.isNotEmpty()) {
                putParcelableArrayListExtra(ContactsContract.Intents.Insert.DATA, extraData)
            }
        }
        try {
            startActivity(insertIntent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No Contacts app found on device", Toast.LENGTH_SHORT).show()
        } catch (_: RuntimeException) {
            // Retry without photo bytes if the Contacts provider hits a Binder size limit.
            val fallbackIntent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
                type = ContactsContract.RawContacts.CONTENT_TYPE
                if (contact.name.isNotBlank()) putExtra(ContactsContract.Intents.Insert.NAME, contact.name)
                if (contact.phone.isNotBlank()) putExtra(ContactsContract.Intents.Insert.PHONE, contact.phone)
                if (contact.email.isNotBlank()) putExtra(ContactsContract.Intents.Insert.EMAIL, contact.email)
                if (contact.title.isNotBlank()) putExtra(ContactsContract.Intents.Insert.JOB_TITLE, contact.title)
                contact.addresses.firstOrNull()?.takeIf { !it.isBlank() }?.let { addr ->
                    putExtra(ContactsContract.Intents.Insert.POSTAL, addr.toDisplayString())
                }
            }
            runCatching { startActivity(fallbackIntent) }
        }
    }

    private fun openNfcSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private companion object {
        const val TAG = "NFC_READER"
        const val ISO_DEP_TIMEOUT_MS = 2_000
        val LINK_SCHEMES = setOf("http", "https", "tel", "mailto", "weixin")
    }
}
