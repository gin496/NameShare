package com.example.nameshareapp.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.example.nameshareapp.nfc.ReceivedContact
import com.example.nameshareapp.ui.components.CardDetailSheet
import com.example.nameshareapp.ui.components.CardEditorSheet
import com.example.nameshareapp.ui.components.SheetSpring
import com.example.nameshareapp.ui.components.TapBroadcastOverlay
import com.example.nameshareapp.ui.components.ToastPill
import com.example.nameshareapp.ui.components.TopChromeHeader
import com.example.nameshareapp.ui.theme.NameShareTheme
import kotlinx.coroutines.delay

@Composable
fun NameShareAppRoot(
    uiState: MainUiState,
    viewModel: MainViewModel,
    onOpenNfcSettings: () -> Unit,
    onSaveToContacts: (ReceivedContact) -> Unit,
    onReceivedDismissed: () -> Unit
) {
    val colors = NameShareTheme.colors
    val context = LocalContext.current
    val view = LocalView.current

    // Trigger real foreground haptic feedback on confirmed APDU transfer completion
    LaunchedEffect(uiState.foregroundHapticNonce) {
        if (uiState.foregroundHapticNonce > 0 && uiState.wallet.hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        }
    }

    // Auto-dismiss non-blocking toast pill
    LaunchedEffect(uiState.toastNonce, uiState.toastMessage) {
        if (uiState.toastMessage != null) {
            delay(2200)
            viewModel.clearToast()
        }
    }

    val received = uiState.receivedContact
    if (received != null) {
        BackHandler(onBack = onReceivedDismissed)
        ReceivedContactScreen(
            contact = received,
            onSaveToContacts = onSaveToContacts,
            onBack = onReceivedDismissed
        )
        return
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val chromeHeight = statusBarTop + 116.dp

    val hasGlobalOverlay = uiState.drawerOpen || uiState.editor.isOpen
    val hasAnyOverlay = hasGlobalOverlay || uiState.detailCardId != null

    val deckScale by animateFloatAsState(
        targetValue = if (hasAnyOverlay) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "deckScale"
    )
    val deckCorner by animateDpAsState(
        targetValue = if (hasAnyOverlay) 24.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "deckCorner"
    )
    val chromeScale by animateFloatAsState(
        targetValue = if (hasGlobalOverlay) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chromeScale"
    )

    // Back closes whatever is on top before it leaves the app
    BackHandler(
        enabled = hasAnyOverlay || uiState.tapOverlayOpen || uiState.isSelectionMode ||
            uiState.activeRoute != WalletRoute.HOME
    ) {
        when {
            uiState.tapOverlayOpen -> viewModel.closeTapOverlay()
            uiState.editor.isOpen -> viewModel.closeEditor()
            uiState.drawerOpen -> viewModel.setDrawerOpen(false)
            uiState.detailCardId != null -> viewModel.closeDetail()
            uiState.isSelectionMode -> viewModel.exitSelectionMode()
            else -> viewModel.navigate(WalletRoute.HOME)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgSystem)
    ) {
        // Background Deck (scales smoothly to 0.96 when overlays open)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = deckScale
                    scaleY = deckScale
                }
                .clip(RoundedCornerShape(deckCorner))
                .background(colors.bgSystem)
        ) {
            when (uiState.activeRoute) {
                WalletRoute.HOME -> MyCardsView(
                    uiState = uiState,
                    topPadding = chromeHeight,
                    onCardTap = viewModel::onCardTapped,
                    onCardLongPress = { viewModel.enterSelectionMode(it.id) },
                    onEditCard = { viewModel.openEditor(it.id) },
                    onToggleDefaultCard = { viewModel.toggleDefaultCard(it.id) },
                    onNewCard = { viewModel.openEditor(null) },
                    onSelectAll = viewModel::toggleSelectAll,
                    onCancelSelection = viewModel::exitSelectionMode,
                    onDeleteSelected = viewModel::deleteSelectedCards
                )
                WalletRoute.NFC_STATUS -> NfcStatusView(
                    uiState = uiState,
                    topPadding = chromeHeight,
                    onBack = { viewModel.navigate(WalletRoute.HOME) },
                    onRunHardwareCheck = { viewModel.runHardwareCheck(context) }
                )
                WalletRoute.SETTINGS -> SettingsView(
                    uiState = uiState,
                    topPadding = chromeHeight,
                    onBack = { viewModel.navigate(WalletRoute.HOME) },
                    onAllowOnLockscreenChanged = viewModel::setAllowOnLockscreen,
                    onHapticsChanged = viewModel::setHapticsEnabled,
                    onDarkModeChanged = viewModel::setDarkMode,
                    onDirectOpenChanged = viewModel::setDirectOpenInApp,
                    onResetSampleCards = viewModel::resetSampleCards
                )
                WalletRoute.ABOUT -> AboutView(
                    topPadding = chromeHeight,
                    onBack = { viewModel.navigate(WalletRoute.HOME) }
                )
            }
        }

        // Top bar with the sharing status
        TopChromeHeader(
            defaultCard = uiState.wallet.defaultCard,
            overrideCard = uiState.wallet.activeOverrideCard,
            hasCards = uiState.wallet.cards.isNotEmpty(),
            allowOnLockscreen = uiState.wallet.allowOnLockscreen,
            nfcStatus = uiState.nfcStatus,
            onMenuClick = { viewModel.setDrawerOpen(true) },
            onBrandClick = {
                viewModel.closeDetail()
                viewModel.navigate(WalletRoute.HOME)
            },
            onNfcStatusClick = { viewModel.navigate(WalletRoute.NFC_STATUS) },
            onDoneOverrideClick = { viewModel.clearOverride() },
            onOpenNfcSettings = onOpenNfcSettings,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    scaleX = chromeScale
                    scaleY = chromeScale
                }
        )

        // Card Detail Sheet
        val detailCard = uiState.activeDetailCard
        CardDetailSheet(
            card = detailCard,
            isDefault = detailCard?.id == uiState.wallet.defaultCard?.id,
            onDismiss = viewModel::closeDetail,
            onEdit = { viewModel.openEditor(it.id) },
            onShareTap = { viewModel.openTapOverlay(it.id) },
            onMakeDefault = { viewModel.toggleDefaultCard(it.id) },
            onDelete = { viewModel.deleteSingleCard(it.id) },
            onCopied = { viewModel.showToast("Copied") }
        )

        // Menu
        AnimatedVisibility(
            visible = uiState.drawerOpen,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrimStrong)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { viewModel.setDrawerOpen(false) }
            )
        }

        AnimatedVisibility(
            visible = uiState.drawerOpen,
            enter = slideInHorizontally(SheetSpring) { -it },
            exit = slideOutHorizontally(SheetSpring) { -it },
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            NavigationDrawerPanel(
                cardCount = uiState.wallet.cards.size,
                activeRoute = uiState.activeRoute,
                darkMode = uiState.wallet.darkMode,
                hapticsEnabled = uiState.wallet.hapticsEnabled,
                onClose = { viewModel.setDrawerOpen(false) },
                onNavigate = { viewModel.navigate(it) },
                onCreateCard = { viewModel.openEditor(null) },
                onDarkModeChanged = viewModel::setDarkMode
            )
        }

        // Create / Edit Card Sheet
        CardEditorSheet(
            editor = uiState.editor,
            hapticsEnabled = uiState.wallet.hapticsEnabled,
            onDismiss = viewModel::closeEditor,
            onSave = viewModel::saveEditor,
            onLabelChanged = viewModel::updateEditorLabel,
            onNameChanged = viewModel::updateEditorName,
            onSubtitleChanged = viewModel::updateEditorSubtitle,
            onTintSelected = viewModel::updateEditorTint,
            onPayloadTypeSelected = viewModel::updateEditorPayloadType,
            onPhotoSelected = { uri, crop -> viewModel.updateEditorPhoto(uri, crop) },
            onPhotoRemoved = viewModel::removeEditorPhoto,
            onDefaultChanged = viewModel::updateEditorDefault,
            onAddField = viewModel::addEditorField,
            onFieldTypeChanged = viewModel::updateEditorFieldType,
            onFieldValueChanged = viewModel::updateEditorFieldValue,
            onAddressChanged = viewModel::updateEditorAddress,
            onRemoveField = viewModel::removeEditorField
        )

        // Live NFC Broadcast Overlay driven by real APDU transfer completion
        val tapCard = uiState.activeTapOverlayCard
        TapBroadcastOverlay(
            visible = uiState.tapOverlayOpen,
            card = tapCard,
            transferState = uiState.overlayTransferState,
            role = uiState.tapRole,
            directOpenInApp = uiState.wallet.directOpenInApp,
            hapticsEnabled = uiState.wallet.hapticsEnabled,
            onRoleChanged = viewModel::setTapRole,
            onDirectOpenChanged = viewModel::setDirectOpenInApp,
            onTapAgain = viewModel::resetTapOverlayForNextTap,
            onDone = viewModel::closeTapOverlay,
            onOpenDetails = { card -> viewModel.openDetail(card.id) }
        )

        // Non-blocking Toast Pill
        AnimatedVisibility(
            visible = uiState.toastMessage != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 26.dp, start = 20.dp, end = 20.dp)
        ) {
            ToastPill(message = uiState.toastMessage)
        }
    }
}
