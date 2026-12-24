package com.example.nameshareapp.ui

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.nameshareapp.data.CardField
import com.example.nameshareapp.data.CardFieldRules
import com.example.nameshareapp.data.CardPayloadType
import com.example.nameshareapp.data.CardPhotoStorage
import com.example.nameshareapp.data.CardTint
import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.data.FieldType
import com.example.nameshareapp.data.PhotoCropSpec
import com.example.nameshareapp.data.ProfileRepository
import com.example.nameshareapp.data.StructuredAddress
import com.example.nameshareapp.data.WalletState
import com.example.nameshareapp.data.newId
import com.example.nameshareapp.nfc.ApduTransferState
import com.example.nameshareapp.nfc.CardEmulationService
import com.example.nameshareapp.nfc.NdefCodec
import com.example.nameshareapp.nfc.ReceivedContact
import com.example.nameshareapp.nfc.TransferEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class WalletRoute {
    HOME,
    NFC_STATUS,
    SETTINGS,
    ABOUT
}

/** What this phone does while the tap overlay is open. */
enum class TapRole {
    /** Emulate a card so another phone can read it. */
    SHARE,

    /** Act as an NFC reader. Card emulation is off meanwhile. */
    RECEIVE
}

data class NfcDeviceStatus(
    val isNfcSupported: Boolean = false,
    val isNfcEnabled: Boolean = false,
    val isHceSupported: Boolean = false,
    val adapterState: Int = NfcAdapter.STATE_OFF
)

data class CardEditorState(
    val isOpen: Boolean = false,
    val editingCardId: String? = null,
    val label: String = "",
    val displayName: String = "",
    val subtitle: String = "",
    val tint: CardTint = CardTint.SAGE,
    val payloadType: CardPayloadType = CardPayloadType.VCARD,
    val fields: List<CardField> = emptyList(),
    val setAsDefault: Boolean = false,
    val existingHasPhoto: Boolean = false,
    val existingPhotoVersion: Long = 0L,
    val pendingPhotoUri: String? = null,
    val pendingPhotoCrop: PhotoCropSpec = PhotoCropSpec(),
    val removePhotoOnSave: Boolean = false,
    val errorMessage: String? = null
)

data class MainUiState(
    val wallet: WalletState = WalletState(),
    val activeRoute: WalletRoute = WalletRoute.HOME,
    val drawerOpen: Boolean = false,
    val detailCardId: String? = null,
    val tapOverlayOpen: Boolean = false,
    val tapOverlayCardId: String? = null,
    val tapRole: TapRole = TapRole.SHARE,
    val overlayTransferState: ApduTransferState = ApduTransferState.IDLE,
    val lastTransferEvent: TransferEvent? = null,
    val foregroundHapticNonce: Int = 0,
    val editor: CardEditorState = CardEditorState(),
    val isSelectionMode: Boolean = false,
    val selectedCardIds: Set<String> = emptySet(),
    val nfcStatus: NfcDeviceStatus = NfcDeviceStatus(),
    val lastLatencyMs: Long? = null,
    val receivedContact: ReceivedContact? = null,
    val toastMessage: String? = null,
    val toastNonce: Int = 0,
    val activePayloadBytes: Int = 0,
    val isInitialized: Boolean = false
) {
    val activeDetailCard: ContactCard?
        get() = detailCardId?.let { id -> wallet.cards.firstOrNull { it.id == id } }

    /**
     * Whether the NFC service should be on while the app is in the foreground: there is a default
     * card, or the user has opened a card to share it for now.
     */
    val isEmulationNeeded: Boolean
        get() = wallet.activeBroadcastCard != null || activeTapRole != null

    /** Null while the overlay is closed. */
    val activeTapRole: TapRole?
        get() = tapRole.takeIf { tapOverlayOpen && activeTapOverlayCard != null }

    val activeTapOverlayCard: ContactCard?
        get() = tapOverlayCardId?.let { id -> wallet.cards.firstOrNull { it.id == id } }
            ?: wallet.activeBroadcastCard
}

class MainViewModel(
    private val profileRepository: ProfileRepository,
    private val appContext: Context? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // An override only lives while its screen is open. One left behind by a killed process
            // would keep a card shared without the user having opened it.
            profileRepository.setTemporaryOverrideCard(null)
            profileRepository.walletFlow.collect { wallet ->
                _uiState.update { state ->
                    val validSelected = state.selectedCardIds.filter { id ->
                        wallet.cards.any { it.id == id }
                    }.toSet()
                    val activeCard = wallet.activeBroadcastCard
                    val thumbBytes = if (appContext != null &&
                        activeCard != null &&
                        activeCard.payloadType == CardPayloadType.VCARD &&
                        activeCard.hasPhoto
                    ) {
                        CardPhotoStorage.readThumbBytes(appContext, activeCard.id)
                    } else null
                    val payloadSize = NdefCodec.encodeCardNdefMessage(
                        card = activeCard,
                        photoThumbBytes = thumbBytes,
                        includeAppRecord = wallet.directOpenInApp
                    )?.size ?: 0
                    state.copy(
                        wallet = wallet,
                        selectedCardIds = validSelected,
                        isSelectionMode = state.isSelectionMode && wallet.cards.isNotEmpty(),
                        activePayloadBytes = payloadSize,
                        isInitialized = true
                    )
                }
            }
        }

        viewModelScope.launch {
            CardEmulationService.lastLatencyMs.collect { latency ->
                if (latency != null) {
                    _uiState.update { it.copy(lastLatencyMs = latency) }
                }
            }
        }

        viewModelScope.launch {
            CardEmulationService.transferState.collect { apduState ->
                _uiState.update { state ->
                    if (!state.tapOverlayOpen) return@update state
                    // Keep COMPLETED visible after onDeactivated() until user taps Tap Again or Done
                    if (state.overlayTransferState == ApduTransferState.COMPLETED &&
                        apduState == ApduTransferState.IDLE
                    ) {
                        return@update state
                    }
                    state.copy(overlayTransferState = apduState)
                }
            }
        }

        viewModelScope.launch {
            CardEmulationService.transferEvents.collect { event ->
                _uiState.update { state ->
                    val nextHapticNonce = if (state.wallet.hapticsEnabled) {
                        state.foregroundHapticNonce + 1
                    } else {
                        state.foregroundHapticNonce
                    }
                    if (state.tapOverlayOpen) {
                        state.copy(
                            lastTransferEvent = event,
                            overlayTransferState = ApduTransferState.COMPLETED,
                            foregroundHapticNonce = nextHapticNonce
                        )
                    } else {
                        state.copy(
                            lastTransferEvent = event,
                            foregroundHapticNonce = nextHapticNonce,
                            toastMessage = "Shared ${event.cardLabel}",
                            toastNonce = state.toastNonce + 1
                        )
                    }
                }
            }
        }
    }

    fun navigate(route: WalletRoute) {
        _uiState.update { state ->
            val closingDetail = route != WalletRoute.HOME && state.detailCardId != null
            state.copy(
                activeRoute = route,
                drawerOpen = false,
                detailCardId = if (closingDetail) null else state.detailCardId,
                isSelectionMode = if (route != WalletRoute.HOME) false else state.isSelectionMode,
                selectedCardIds = if (route != WalletRoute.HOME) emptySet() else state.selectedCardIds
            )
        }
        if (route != WalletRoute.HOME && !_uiState.value.tapOverlayOpen) {
            setTemporaryOverride(null)
        }
    }

    fun setDrawerOpen(open: Boolean) {
        _uiState.update { it.copy(drawerOpen = open) }
    }

    fun onCardTapped(card: ContactCard) {
        if (_uiState.value.isSelectionMode) {
            toggleCardSelection(card.id)
            return
        }
        val isDefault = card.id == _uiState.value.wallet.defaultCard?.id
        if (isDefault) {
            _uiState.update {
                it.copy(
                    detailCardId = card.id,
                    tapOverlayOpen = false,
                    tapOverlayCardId = null
                )
            }
            setTemporaryOverride(null)
        } else {
            // Secondary card tap: activate temporary HCE override and open Ready to tap overlay
            CardEmulationService.resetTransferState()
            setTemporaryOverride(card.id)
            _uiState.update {
                it.copy(
                    detailCardId = null,
                    tapOverlayOpen = true,
                    tapOverlayCardId = card.id,
                    tapRole = TapRole.SHARE,
                    overlayTransferState = ApduTransferState.IDLE
                )
            }
        }
    }

    fun openDetail(cardId: String) {
        val isDefault = cardId == _uiState.value.wallet.defaultCard?.id
        setTemporaryOverride(if (isDefault) null else cardId)
        _uiState.update {
            it.copy(
                detailCardId = cardId,
                tapOverlayOpen = false,
                drawerOpen = false
            )
        }
    }

    fun closeDetail() {
        _uiState.update { it.copy(detailCardId = null) }
        if (!_uiState.value.tapOverlayOpen) {
            setTemporaryOverride(null)
        }
    }

    fun openTapOverlay(cardId: String? = null) {
        val targetId = cardId
            ?: _uiState.value.detailCardId
            ?: _uiState.value.wallet.activeBroadcastCard?.id
            ?: run {
                val hasCards = _uiState.value.wallet.cards.isNotEmpty()
                showToast(if (hasCards) "Choose a card to share" else "Create a card first")
                return
            }
        val isDefault = targetId == _uiState.value.wallet.defaultCard?.id
        if (!isDefault) {
            setTemporaryOverride(targetId)
        }
        CardEmulationService.resetTransferState()
        _uiState.update {
            it.copy(
                drawerOpen = false,
                tapOverlayOpen = true,
                tapOverlayCardId = targetId,
                tapRole = TapRole.SHARE,
                overlayTransferState = ApduTransferState.IDLE
            )
        }
    }

    fun setTapRole(role: TapRole) {
        CardEmulationService.resetTransferState()
        _uiState.update { it.copy(tapRole = role, overlayTransferState = ApduTransferState.IDLE) }
    }

    fun resetTapOverlayForNextTap() {
        CardEmulationService.resetTransferState()
        _uiState.update { it.copy(overlayTransferState = ApduTransferState.IDLE) }
    }

    fun closeTapOverlay() {
        CardEmulationService.resetTransferState()
        _uiState.update {
            it.copy(
                tapOverlayOpen = false,
                tapOverlayCardId = null,
                overlayTransferState = ApduTransferState.IDLE
            )
        }
        val detailId = _uiState.value.detailCardId
        val defaultId = _uiState.value.wallet.defaultCard?.id
        if (detailId == null || detailId == defaultId) {
            setTemporaryOverride(null)
        }
    }

    fun clearOverride() {
        CardEmulationService.resetTransferState()
        _uiState.update {
            it.copy(
                detailCardId = null,
                tapOverlayOpen = false,
                tapOverlayCardId = null,
                overlayTransferState = ApduTransferState.IDLE
            )
        }
        setTemporaryOverride(null)
    }

    private fun setTemporaryOverride(cardId: String?) {
        viewModelScope.launch {
            profileRepository.setTemporaryOverrideCard(cardId)
        }
    }

    // --- Multi-select delete ---

    fun enterSelectionMode(initialCardId: String) {
        _uiState.update {
            it.copy(
                isSelectionMode = true,
                selectedCardIds = setOf(initialCardId),
                detailCardId = null
            )
        }
    }

    fun toggleCardSelection(cardId: String) {
        _uiState.update { state ->
            val next = state.selectedCardIds.toMutableSet()
            if (cardId in next) next.remove(cardId) else next.add(cardId)
            state.copy(
                selectedCardIds = next,
                isSelectionMode = next.isNotEmpty()
            )
        }
    }

    fun toggleSelectAll() {
        _uiState.update { state ->
            val allIds = state.wallet.cards.map { it.id }.toSet()
            val next = if (state.selectedCardIds.size == allIds.size) emptySet() else allIds
            state.copy(selectedCardIds = next, isSelectionMode = true)
        }
    }

    fun exitSelectionMode() {
        _uiState.update { it.copy(isSelectionMode = false, selectedCardIds = emptySet()) }
    }

    fun deleteSelectedCards() {
        val ids = _uiState.value.selectedCardIds
        if (ids.isEmpty()) return
        val count = ids.size
        viewModelScope.launch {
            profileRepository.deleteCards(ids)
            appContext?.let { ctx ->
                withContext(Dispatchers.IO) { CardPhotoStorage.deletePhotos(ctx, ids) }
            }
            _uiState.update {
                it.copy(
                    isSelectionMode = false,
                    selectedCardIds = emptySet(),
                    detailCardId = it.detailCardId?.takeIf { id -> id !in ids },
                    tapOverlayCardId = it.tapOverlayCardId?.takeIf { id -> id !in ids }
                )
            }
            showToast(if (count == 1) "Deleted 1 card" else "Deleted $count cards")
        }
    }

    fun deleteSingleCard(cardId: String) {
        val label = _uiState.value.wallet.cards.firstOrNull { it.id == cardId }?.label ?: "card"
        viewModelScope.launch {
            profileRepository.deleteCards(setOf(cardId))
            appContext?.let { ctx ->
                withContext(Dispatchers.IO) { CardPhotoStorage.deletePhotos(ctx, cardId) }
            }
            _uiState.update {
                it.copy(
                    detailCardId = if (it.detailCardId == cardId) null else it.detailCardId,
                    tapOverlayOpen = if (it.tapOverlayCardId == cardId) false else it.tapOverlayOpen,
                    tapOverlayCardId = if (it.tapOverlayCardId == cardId) null else it.tapOverlayCardId
                )
            }
            showToast("Deleted $label")
        }
    }

    // --- Default card ---

    /** Makes [cardId] the default card, or turns background sharing off if it already is. */
    fun toggleDefaultCard(cardId: String) {
        val wallet = _uiState.value.wallet
        if (cardId == wallet.defaultCard?.id) {
            viewModelScope.launch {
                profileRepository.setDefaultCard(null)
                showToast("Background sharing is off")
            }
            return
        }
        val card = wallet.cards.firstOrNull { it.id == cardId } ?: return
        viewModelScope.launch {
            profileRepository.setDefaultCard(cardId)
            showToast("${card.label} is now your default")
        }
    }

    // --- Editor ---

    fun openEditor(cardId: String? = null) {
        val existing = cardId?.let { id -> _uiState.value.wallet.cards.firstOrNull { it.id == id } }
        val editorState = if (existing != null) {
            CardEditorState(
                isOpen = true,
                editingCardId = existing.id,
                label = existing.label,
                displayName = existing.displayName,
                subtitle = existing.subtitle,
                tint = existing.tint,
                payloadType = existing.payloadType,
                fields = existing.fields,
                setAsDefault = existing.id == _uiState.value.wallet.defaultCard?.id,
                existingHasPhoto = existing.hasPhoto,
                existingPhotoVersion = existing.photoVersion
            )
        } else {
            CardEditorState(
                isOpen = true,
                editingCardId = null,
                label = "",
                displayName = "",
                subtitle = "",
                tint = CardTint.SAGE,
                payloadType = CardPayloadType.VCARD,
                fields = listOf(
                    CardField(id = newId("f"), type = FieldType.PHONE, value = ""),
                    CardField(id = newId("f"), type = FieldType.EMAIL, value = "")
                ),
                setAsDefault = _uiState.value.wallet.cards.isEmpty()
            )
        }
        _uiState.update { it.copy(drawerOpen = false, editor = editorState) }
    }

    fun closeEditor() {
        _uiState.update { it.copy(editor = it.editor.copy(isOpen = false, errorMessage = null)) }
    }

    fun updateEditorLabel(value: String) {
        _uiState.update { it.copy(editor = it.editor.copy(label = value.take(26), errorMessage = null)) }
    }

    fun updateEditorName(value: String) {
        _uiState.update { it.copy(editor = it.editor.copy(displayName = value.take(36), errorMessage = null)) }
    }

    fun updateEditorSubtitle(value: String) {
        _uiState.update { it.copy(editor = it.editor.copy(subtitle = value.take(60))) }
    }

    fun updateEditorTint(tint: CardTint) {
        _uiState.update { it.copy(editor = it.editor.copy(tint = tint)) }
    }

    fun updateEditorPayloadType(payloadType: CardPayloadType) {
        _uiState.update { state ->
            val enforcedFields = CardFieldRules.enforcePayloadFieldRules(payloadType, state.editor.fields)
            state.copy(
                editor = state.editor.copy(
                    payloadType = payloadType,
                    fields = enforcedFields,
                    pendingPhotoUri = if (payloadType == CardPayloadType.URI) null else state.editor.pendingPhotoUri,
                    removePhotoOnSave = if (payloadType == CardPayloadType.URI) true else state.editor.removePhotoOnSave,
                    errorMessage = null
                )
            )
        }
    }

    fun updateEditorPhoto(uriString: String, cropSpec: PhotoCropSpec = PhotoCropSpec()) {
        _uiState.update {
            it.copy(
                editor = it.editor.copy(
                    pendingPhotoUri = uriString,
                    pendingPhotoCrop = cropSpec,
                    removePhotoOnSave = false,
                    errorMessage = null
                )
            )
        }
    }

    fun removeEditorPhoto() {
        _uiState.update {
            it.copy(
                editor = it.editor.copy(
                    pendingPhotoUri = null,
                    pendingPhotoCrop = PhotoCropSpec(),
                    removePhotoOnSave = true,
                    errorMessage = null
                )
            )
        }
    }

    fun updateEditorDefault(setAsDefault: Boolean) {
        _uiState.update { it.copy(editor = it.editor.copy(setAsDefault = setAsDefault)) }
    }

    fun addEditorField(type: FieldType) {
        _uiState.update { state ->
            val editor = state.editor
            if (!CardFieldRules.canAddField(editor.payloadType, editor.fields)) {
                return@update state.copy(
                    editor = editor.copy(errorMessage = "A link card shares one link per tap.")
                )
            }
            if (editor.payloadType == CardPayloadType.URI && !type.isUriCapable) {
                return@update state
            }
            val newField = if (type == FieldType.ADDRESS) {
                CardField(id = newId("f"), type = type, address = StructuredAddress())
            } else {
                CardField(id = newId("f"), type = type, value = "")
            }
            val updated = CardFieldRules.enforcePayloadFieldRules(
                editor.payloadType,
                editor.fields + newField
            )
            state.copy(
                editor = editor.copy(
                    fields = updated,
                    errorMessage = null
                )
            )
        }
    }

    fun updateEditorFieldType(fieldId: String, type: FieldType) {
        _uiState.update { state ->
            if (state.editor.payloadType == CardPayloadType.URI && !type.isUriCapable) {
                return@update state
            }
            val updated = state.editor.fields.map { field ->
                if (field.id == fieldId) {
                    if (type == FieldType.ADDRESS) {
                        field.copy(type = type, address = field.address ?: StructuredAddress())
                    } else {
                        field.copy(type = type, address = null)
                    }
                } else field
            }
            state.copy(editor = state.editor.copy(fields = updated))
        }
    }

    fun updateEditorFieldValue(fieldId: String, value: String) {
        _uiState.update { state ->
            val updated = state.editor.fields.map {
                if (it.id == fieldId) it.copy(value = value) else it
            }
            state.copy(editor = state.editor.copy(fields = updated, errorMessage = null))
        }
    }

    fun updateEditorAddress(fieldId: String, address: StructuredAddress) {
        _uiState.update { state ->
            val updated = state.editor.fields.map {
                if (it.id == fieldId) {
                    it.copy(address = address, value = address.toDisplayString())
                } else it
            }
            state.copy(editor = state.editor.copy(fields = updated, errorMessage = null))
        }
    }

    fun removeEditorField(fieldId: String) {
        _uiState.update { state ->
            val updated = state.editor.fields.filterNot { it.id == fieldId }
            state.copy(editor = state.editor.copy(fields = updated, errorMessage = null))
        }
    }

    fun saveEditor(): Boolean {
        val editor = _uiState.value.editor
        val label = editor.label.trim()
        val displayName = editor.displayName.trim()
        val subtitle = editor.subtitle.trim()

        val cleanedFields = CardFieldRules.enforcePayloadFieldRules(
            payloadType = editor.payloadType,
            fields = editor.fields.map { field ->
                if (field.type == FieldType.ADDRESS) {
                    val cleanedAddr = field.address?.cleaned()
                    field.copy(address = cleanedAddr, value = cleanedAddr?.toDisplayString().orEmpty())
                } else {
                    field.copy(value = field.value.trim())
                }
            }.filter { it.hasContent() }
        )

        val invalidBirthday = cleanedFields.firstOrNull {
            it.type == FieldType.BIRTHDAY && !CardFieldRules.isValidIsoDate(it.value)
        }
        if (invalidBirthday != null) {
            _uiState.update {
                it.copy(editor = it.editor.copy(errorMessage = "Enter birthday as YYYY-MM-DD."))
            }
            return false
        }

        if (label.isEmpty()) {
            _uiState.update { it.copy(editor = it.editor.copy(errorMessage = "Enter a card label.")) }
            return false
        }
        val willHavePhoto = editor.payloadType == CardPayloadType.VCARD &&
            (editor.pendingPhotoUri != null || (editor.existingHasPhoto && !editor.removePhotoOnSave))
        if (displayName.isEmpty() && cleanedFields.isEmpty() && !willHavePhoto) {
            _uiState.update {
                it.copy(editor = it.editor.copy(errorMessage = "Enter a display name or at least one field."))
            }
            return false
        }
        if (editor.payloadType == CardPayloadType.URI && cleanedFields.isEmpty()) {
            _uiState.update {
                it.copy(editor = it.editor.copy(errorMessage = "Add a link or social handle to a link card."))
            }
            return false
        }

        val cardId = editor.editingCardId ?: newId("card")
        viewModelScope.launch {
            var hasPhoto = editor.existingHasPhoto && !editor.removePhotoOnSave
            var photoVersion = editor.existingPhotoVersion

            val ctx = appContext
            if (ctx != null) {
                if (editor.payloadType == CardPayloadType.URI || editor.removePhotoOnSave) {
                    withContext(Dispatchers.IO) { CardPhotoStorage.deletePhotos(ctx, cardId) }
                    hasPhoto = false
                    photoVersion = 0L
                } else if (editor.pendingPhotoUri != null) {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            CardPhotoStorage.saveFromUri(
                                ctx,
                                cardId,
                                Uri.parse(editor.pendingPhotoUri),
                                editor.pendingPhotoCrop
                            )
                        }.onFailure { Log.w("MainViewModel", "Could not save card photo", it) }.getOrNull()
                    }
                    if (saved == null) {
                        // Keep the editor open so nothing typed is lost
                        _uiState.update {
                            it.copy(
                                editor = it.editor.copy(
                                    errorMessage = "Couldn't process this photo. Choose a different one or remove it."
                                )
                            )
                        }
                        return@launch
                    }
                    hasPhoto = true
                    photoVersion = System.currentTimeMillis()
                }
            }

            val card = ContactCard(
                id = cardId,
                label = label,
                displayName = displayName,
                subtitle = subtitle,
                tint = editor.tint,
                payloadType = editor.payloadType,
                fields = cleanedFields,
                hasPhoto = hasPhoto,
                photoVersion = photoVersion
            )

            profileRepository.saveCard(card, setAsDefault = editor.setAsDefault)
            // The detail sheet behind the editor shares its card, also after it stops being default
            if (!editor.setAsDefault && _uiState.value.detailCardId == cardId) {
                profileRepository.setTemporaryOverrideCard(cardId)
            }
            _uiState.update {
                it.copy(editor = CardEditorState(isOpen = false))
            }
            showToast(if (editor.editingCardId != null) "Saved $label" else "Created $label")
        }
        return true
    }

    // --- Settings ---

    fun setAllowOnLockscreen(allow: Boolean) {
        viewModelScope.launch {
            profileRepository.setAllowOnLockscreen(allow)
        }
        showToast(if (allow) "Lock screen sharing is on" else "Lock screen sharing is off")
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            profileRepository.setHapticsEnabled(enabled)
        }
        showToast(if (enabled) "Haptics are on" else "Haptics are off")
    }

    fun setDarkMode(dark: Boolean) {
        viewModelScope.launch {
            profileRepository.setDarkMode(dark)
        }
    }

    fun setDirectOpenInApp(enabled: Boolean) {
        viewModelScope.launch {
            profileRepository.setDirectOpenInApp(enabled)
        }
    }

    fun resetSampleCards() {
        viewModelScope.launch {
            val existingIds = _uiState.value.wallet.cards.map { it.id }.toSet()
            appContext?.let { ctx ->
                withContext(Dispatchers.IO) { CardPhotoStorage.deletePhotos(ctx, existingIds) }
            }
            profileRepository.resetSampleCards()
            _uiState.update {
                it.copy(
                    detailCardId = null,
                    tapOverlayOpen = false,
                    tapOverlayCardId = null,
                    isSelectionMode = false,
                    selectedCardIds = emptySet(),
                    activeRoute = WalletRoute.HOME
                )
            }
            showToast("Sample cards restored")
        }
    }

    // --- NFC Hardware & Receiver ---

    fun refreshNfcStatus(context: Context, adapterStateOverride: Int? = null) {
        val adapter = NfcAdapter.getDefaultAdapter(context)
        val pm = context.packageManager
        val isSupported = adapter != null || pm.hasSystemFeature(PackageManager.FEATURE_NFC)
        val isEnabled = when (adapterStateOverride) {
            NfcAdapter.STATE_ON -> true
            NfcAdapter.STATE_OFF, NfcAdapter.STATE_TURNING_OFF -> false
            else -> adapter?.isEnabled == true
        }
        val stateCode = adapterStateOverride ?: if (isEnabled) NfcAdapter.STATE_ON else NfcAdapter.STATE_OFF
        val status = NfcDeviceStatus(
            isNfcSupported = isSupported,
            isNfcEnabled = isEnabled,
            isHceSupported = pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION),
            adapterState = stateCode
        )
        _uiState.update { it.copy(nfcStatus = status) }
    }

    fun runHardwareCheck(context: Context) {
        val startNs = System.nanoTime()
        refreshNfcStatus(context)
        val activeCard = _uiState.value.wallet.activeBroadcastCard
        val thumbBytes = if (activeCard != null &&
            activeCard.payloadType == CardPayloadType.VCARD &&
            activeCard.hasPhoto
        ) {
            CardPhotoStorage.readThumbBytes(context, activeCard.id)
        } else null
        val encoded = NdefCodec.encodeCardNdefMessage(
            card = activeCard,
            photoThumbBytes = thumbBytes,
            includeAppRecord = _uiState.value.wallet.directOpenInApp
        )
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        _uiState.update { it.copy(lastLatencyMs = elapsedMs, activePayloadBytes = encoded?.size ?: 0) }

        val status = _uiState.value.nfcStatus
        val message = when {
            !status.isNfcSupported -> "This phone doesn't have NFC"
            !status.isNfcEnabled -> "NFC is turned off"
            !status.isHceSupported -> "This phone can't share cards over NFC"
            activeCard == null -> "Sharing is paused: no default card"
            encoded == null -> "${activeCard.label} has nothing to share yet"
            else -> "NFC is ready"
        }
        showToast(message)
    }

    fun onContactReceived(contact: ReceivedContact) {
        _uiState.update { it.copy(receivedContact = contact) }
    }

    fun clearReceivedContact() {
        _uiState.update { it.copy(receivedContact = null) }
        // Reader mode stays on behind the review screen, otherwise Android would read the phone
        // that is still in range a second time and open its app chooser on top.
        if (_uiState.value.activeTapRole == TapRole.RECEIVE) closeTapOverlay()
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message, toastNonce = it.toastNonce + 1) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            return MainViewModel(ProfileRepository(appCtx), appCtx) as T
        }
    }
}
