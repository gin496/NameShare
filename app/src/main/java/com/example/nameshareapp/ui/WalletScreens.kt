package com.example.nameshareapp.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nameshareapp.BuildConfig
import com.example.nameshareapp.data.CardPayloadType
import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.ui.components.CardAvatar
import com.example.nameshareapp.ui.components.CircleIconButton
import com.example.nameshareapp.ui.components.ConfirmRow
import com.example.nameshareapp.ui.components.FieldIcon
import com.example.nameshareapp.ui.components.GroupedCard
import com.example.nameshareapp.ui.components.HairlineDivider
import com.example.nameshareapp.ui.components.IosSwitch
import com.example.nameshareapp.ui.components.NameShareIcons
import com.example.nameshareapp.ui.components.PillButton
import com.example.nameshareapp.ui.components.PillStyle
import com.example.nameshareapp.ui.components.SectionBackHeader
import com.example.nameshareapp.ui.components.SectionLabel
import com.example.nameshareapp.ui.components.SegmentedControl
import com.example.nameshareapp.ui.components.SheetSpring
import com.example.nameshareapp.ui.components.TextAction
import com.example.nameshareapp.ui.components.ToggleRow
import com.example.nameshareapp.ui.components.formatByteSize
import com.example.nameshareapp.ui.components.rememberHapticTrigger
import com.example.nameshareapp.ui.theme.NameShareShapes
import com.example.nameshareapp.ui.theme.NameShareTheme
import kotlin.math.abs
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MyCardsView(
    uiState: MainUiState,
    topPadding: androidx.compose.ui.unit.Dp,
    onCardTap: (ContactCard) -> Unit,
    onCardLongPress: (ContactCard) -> Unit,
    onEditCard: (ContactCard) -> Unit,
    onToggleDefaultCard: (ContactCard) -> Unit,
    onNewCard: () -> Unit,
    onSelectAll: () -> Unit,
    onCancelSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    val cards = uiState.wallet.cards
    val defaultId = uiState.wallet.defaultCard?.id
    val haptic = rememberHapticTrigger(uiState.wallet.hapticsEnabled)
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = topPadding, bottom = if (uiState.isSelectionMode) 104.dp else 36.dp)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        if (cards.isEmpty()) {
            Spacer(modifier = Modifier.height(64.dp))
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(NameShareShapes.Group)
                    .background(colors.fillSubtle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = NameShareIcons.Card,
                    contentDescription = null,
                    tint = colors.labelSecondary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "No Cards Yet",
                style = MaterialTheme.typography.titleLarge,
                color = colors.label
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Create a contact or link card, then hold your phone near another one to share it.",
                color = colors.labelSecondary,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 36.dp)
            )
            Spacer(modifier = Modifier.height(22.dp))
            PillButton(
                text = "New Card",
                onClick = onNewCard,
                style = PillStyle.PRIMARY,
                icon = NameShareIcons.Plus,
                modifier = Modifier.width(180.dp)
            )
            return@Column
        }

        val pagerState = rememberPagerState(pageCount = { cards.size })

        Spacer(modifier = Modifier.height(12.dp))

        // Card carousel. Neighbours shrink and fade a little
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 28.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val card = cards[page]
            val isDefault = card.id == defaultId
            val isSelected = card.id in uiState.selectedCardIds
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            val clampedDist = abs(pageOffset).coerceIn(0f, 1f)
            val scale = 1f - 0.06f * clampedDist
            val alpha = 1f - 0.34f * clampedDist

            PassCardItem(
                card = card,
                isDefault = isDefault,
                isSelectionMode = uiState.isSelectionMode,
                isSelected = isSelected,
                hapticsEnabled = uiState.wallet.hapticsEnabled,
                onClick = { onCardTap(card) },
                onLongClick = {
                    haptic(HapticFeedbackConstants.LONG_PRESS)
                    onCardLongPress(card)
                },
                onDefaultToggle = { onToggleDefaultCard(card) },
                onEditClick = { onEditCard(card) },
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                    }
            )
        }

        // Page dots
        Row(verticalAlignment = Alignment.CenterVertically) {
            cards.forEachIndexed { idx, _ ->
                val active = idx == pagerState.currentPage
                val dotWidth by animateDpAsState(
                    targetValue = if (active) 18.dp else 7.dp,
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
                    label = "dotWidth"
                )
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClickLabel = "Show card ${idx + 1}"
                        ) {
                            haptic(HapticFeedbackConstants.CLOCK_TICK)
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = dotWidth, height = 7.dp)
                            .background(if (active) colors.label else colors.switchOff, CircleShape)
                    )
                }
            }
        }

        if (!uiState.isSelectionMode) {
            PillButton(
                text = "New Card",
                onClick = onNewCard,
                style = PillStyle.ACCENT,
                icon = NameShareIcons.Plus,
                compact = true
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Saved Cards",
                color = colors.labelSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (uiState.isSelectionMode) "Tap to select" else "Hold to select",
                color = colors.labelTertiary,
                fontSize = 13.sp
            )
        }

        GroupedCard(modifier = Modifier.padding(horizontal = 20.dp)) {
            cards.forEachIndexed { index, card ->
                val isDefault = card.id == defaultId
                val isSelected = card.id in uiState.selectedCardIds
                if (index > 0) {
                    // Two selected rows in a row share one unbroken highlight
                    val joined = isSelected && cards[index - 1].id in uiState.selectedCardIds
                    Box(modifier = Modifier.background(if (joined) colors.accentTint else Color.Transparent)) {
                        HairlineDivider(startIndent = if (uiState.isSelectionMode) 102.dp else 68.dp)
                    }
                }
                SavedPassRow(
                    card = card,
                    isDefault = isDefault,
                    isSelectionMode = uiState.isSelectionMode,
                    isSelected = isSelected,
                    onClick = { onCardTap(card) },
                    onLongClick = {
                        haptic(HapticFeedbackConstants.LONG_PRESS)
                        onCardLongPress(card)
                    }
                )
            }
        }
    }

    // Stays in reach however far the list is scrolled
    AnimatedVisibility(
        visible = uiState.isSelectionMode,
        enter = slideInVertically(SheetSpring) { it } + fadeIn(),
        exit = slideOutVertically(SheetSpring) { it } + fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        SelectionActionBar(
            selectedCount = uiState.selectedCardIds.size,
            totalCount = cards.size,
            onCancel = onCancelSelection,
            onToggleSelectAll = onSelectAll,
            onDelete = onDeleteSelected,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        )
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PassCardItem(
    card: ContactCard,
    isDefault: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDefaultToggle: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    val shape = NameShareShapes.Card
    val haptic = rememberHapticTrigger(hapticsEnabled)
    val borderColor = if (isSelected) colors.accent else colors.cardRing
    val borderWidth = if (isSelected) 2.dp else 1.dp

    val shownFields = card.fields.take(3)
    val extraCount = (card.fields.size - 3).coerceAtLeast(0)

    Column(
        modifier = modifier
            .shadow(
                elevation = if (colors.isDark) 0.dp else 6.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.2f),
                spotColor = Color.Black.copy(alpha = 0.2f)
            )
            .clip(shape)
            .background(colors.cardSurface)
            .border(width = borderWidth, color = borderColor, shape = shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 12.dp)
    ) {
        // Card Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = card.label,
                    color = if (isDefault) colors.label else colors.labelSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (card.payloadType == CardPayloadType.URI) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.fillSubtle)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Link",
                            color = colors.labelSecondary,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (isSelectionMode) {
                SelectionCircle(selected = isSelected)
            } else {
                Icon(
                    imageVector = NameShareIcons.Nfc,
                    contentDescription = null,
                    tint = if (isDefault) colors.labelSecondary else colors.labelTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Identity Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CardAvatar(
                card = card,
                size = 56.dp,
                fontSize = 18.sp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = card.displayName.ifBlank { card.label },
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = card.subtitle.ifBlank { "Contact profile" },
                    color = colors.labelSecondary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Preview Fields (up to 3)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 130.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (shownFields.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(130.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tap Edit to add contact fields",
                        color = colors.labelTertiary,
                        fontSize = 14.sp
                    )
                }
            } else {
                shownFields.forEach { field ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FieldIcon(field.type)
                        Text(
                            text = field.displayValue(),
                            color = colors.label,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = if (field.type.isTabular) {
                                LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            } else LocalTextStyle.current
                        )
                    }
                }
                if (extraCount > 0) {
                    Text(
                        text = "+$extraCount more",
                        color = colors.labelSecondary,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(start = 40.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HairlineDivider(startIndent = 0.dp)
        Spacer(modifier = Modifier.height(8.dp))

        // Footer: Default Switch + Edit Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .toggleable(
                        value = isDefault,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Switch,
                        onValueChange = {
                            haptic(HapticFeedbackConstants.CLOCK_TICK)
                            onDefaultToggle()
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IosSwitch(checked = isDefault, onCheckedChange = null)
                Text(
                    text = "Default",
                    color = if (isDefault) colors.label else colors.labelSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            CircleIconButton(
                icon = NameShareIcons.Edit,
                contentDescription = "Edit ${card.label}",
                onClick = onEditClick,
                modifier = Modifier.offset(x = 6.dp),
                size = 36.dp,
                iconSize = 16.dp,
                tint = colors.accentText
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedPassRow(
    card: ContactCard,
    isDefault: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = NameShareTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) colors.accentTint else Color.Transparent)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isSelectionMode) {
            SelectionCircle(selected = isSelected)
        }
        CardAvatar(
            card = card,
            size = 40.dp,
            fontSize = 14.sp
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = card.label,
                    color = colors.label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isDefault) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accentTint)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Default",
                            color = colors.accentText,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Text(
                text = listOf(card.displayName, card.subtitle)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                    .ifBlank { "Empty card" },
                color = colors.labelSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!isSelectionMode) {
            Icon(
                imageVector = NameShareIcons.Nfc,
                contentDescription = null,
                tint = if (isDefault) colors.accent else colors.labelTertiary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SelectionCircle(selected: Boolean) {
    val colors = NameShareTheme.colors
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) colors.accentFill else Color.Transparent)
            .border(
                width = 1.5.dp,
                color = if (selected) colors.accentFill else colors.labelTertiary,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                imageVector = NameShareIcons.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun SelectionActionBar(
    selectedCount: Int,
    totalCount: Int,
    onCancel: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    val allSelected = totalCount > 0 && selectedCount == totalCount
    var confirming by remember(selectedCount) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(if (colors.isDark) 0.dp else 8.dp, NameShareShapes.Group)
            .clip(NameShareShapes.Group)
            .background(colors.cardElevated)
            .border(1.dp, colors.cardTopEdge, NameShareShapes.Group)
    ) {
        if (confirming) {
            ConfirmRow(
                message = if (selectedCount == 1) "Delete 1 card?" else "Delete $selectedCount cards?",
                confirmLabel = "Delete",
                onCancel = { confirming = false },
                onConfirm = onDelete
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(
                    icon = NameShareIcons.Close,
                    contentDescription = "Cancel selection",
                    onClick = onCancel,
                    background = colors.fillTertiary
                )
                Text(
                    text = "$selectedCount Selected",
                    color = colors.label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
                TextAction(
                    text = if (allSelected) "Clear" else "Select All",
                    onClick = onToggleSelectAll
                )
                Spacer(modifier = Modifier.width(4.dp))
                PillButton(
                    text = "Delete",
                    onClick = { confirming = true },
                    style = PillStyle.DESTRUCTIVE,
                    enabled = selectedCount > 0,
                    compact = true
                )
            }
        }
    }
}

@Composable
fun NfcStatusView(
    uiState: MainUiState,
    topPadding: androidx.compose.ui.unit.Dp,
    onBack: () -> Unit,
    onRunHardwareCheck: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    val status = uiState.nfcStatus
    val activeCard = uiState.wallet.activeBroadcastCard
    val isOverride = uiState.wallet.isOverrideActive
    val payloadBytes = uiState.activePayloadBytes
    val lockscreenActive = uiState.wallet.allowOnLockscreen && uiState.wallet.defaultCard != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = topPadding, bottom = 36.dp)
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
    ) {
        SectionBackHeader(title = "NFC Status", onBack = onBack)

        GroupedCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryCell(
                    value = uiState.lastLatencyMs?.let { "$it ms" } ?: "—",
                    label = "Response Time",
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(40.dp)
                        .background(colors.separator)
                )
                TelemetryCell(
                    value = if (payloadBytes > 0) formatByteSize(payloadBytes) else "—",
                    label = "Card Size",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        GroupedCard {
            StatusDetailRow(
                label = "NFC",
                value = when {
                    !status.isNfcSupported -> "Not available"
                    status.isNfcEnabled -> "On"
                    else -> "Off"
                },
                valueColor = if (status.isNfcSupported) colors.labelSecondary else colors.appleRed
            )
            HairlineDivider()
            StatusDetailRow(
                label = "Background Sharing",
                value = when {
                    !status.isHceSupported -> "Not supported"
                    uiState.wallet.defaultCard == null -> "Off, no default card"
                    status.isNfcEnabled -> "On"
                    else -> "Waiting for NFC"
                },
                valueColor = if (status.isHceSupported) colors.labelSecondary else colors.appleRed
            )
            HairlineDivider()
            StatusDetailRow(
                label = "Lock Screen Sharing",
                value = if (lockscreenActive) "On" else "Off",
                valueColor = colors.labelSecondary
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        GroupedCard {
            StatusDetailRow(
                label = "Active Card",
                value = when {
                    activeCard == null -> "None"
                    isOverride -> "${activeCard.label}, while open"
                    else -> activeCard.label
                },
                valueColor = colors.labelSecondary
            )
            if (activeCard != null) {
                HairlineDivider()
                StatusDetailRow(
                    label = "Card Type",
                    value = activeCard.payloadType.label,
                    valueColor = colors.labelSecondary
                )
            }
            val lastEvent = uiState.lastTransferEvent
            if (lastEvent != null) {
                HairlineDivider()
                StatusDetailRow(
                    label = "Last Shared",
                    value = "${lastEvent.cardLabel} · ${formatByteSize(lastEvent.payloadByteCount)}",
                    valueColor = colors.labelSecondary,
                    tabular = true
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        PillButton(
            text = "Check NFC",
            onClick = onRunHardwareCheck,
            style = PillStyle.ACCENT,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Your card goes straight from this phone to the other one, with no internet connection. To share from the lock screen, Secure NFC must be off in Android settings.",
            color = colors.labelSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

@Composable
private fun TelemetryCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    Column(
        modifier = modifier.padding(vertical = 16.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = colors.label,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = colors.labelSecondary,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun StatusDetailRow(
    label: String,
    value: String,
    valueColor: Color,
    tabular: Boolean = false
) {
    val colors = NameShareTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.label,
            fontSize = 16.sp
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 16.sp,
            style = if (tabular) {
                LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            } else LocalTextStyle.current,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
fun SettingsView(
    uiState: MainUiState,
    topPadding: androidx.compose.ui.unit.Dp,
    onBack: () -> Unit,
    onAllowOnLockscreenChanged: (Boolean) -> Unit,
    onHapticsChanged: (Boolean) -> Unit,
    onDarkModeChanged: (Boolean) -> Unit,
    onDirectOpenChanged: (Boolean) -> Unit,
    onResetSampleCards: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = topPadding, bottom = 36.dp)
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
    ) {
        SectionBackHeader(title = "Settings", onBack = onBack)

        SectionLabel("Sharing")
        GroupedCard {
            ToggleRow(
                title = "Allow on Lock Screen",
                subtitle = "Share your default card while locked. Needs Secure NFC off in Android settings.",
                checked = uiState.wallet.allowOnLockscreen,
                onCheckedChange = onAllowOnLockscreenChanged,
                hapticsEnabled = uiState.wallet.hapticsEnabled
            )
            HairlineDivider()
            ToggleRow(
                title = "Direct Open in NameShare",
                subtitle = "Skips the Contacts chooser. Phones without NameShare go to Google Play instead.",
                checked = uiState.wallet.directOpenInApp,
                onCheckedChange = onDirectOpenChanged,
                hapticsEnabled = uiState.wallet.hapticsEnabled
            )
            HairlineDivider()
            ToggleRow(
                title = "Haptic Feedback",
                subtitle = "Vibrates when you share a card or use a control",
                checked = uiState.wallet.hapticsEnabled,
                onCheckedChange = onHapticsChanged,
                hapticsEnabled = true
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        SectionLabel("Appearance", modifier = Modifier.padding(bottom = 0.dp))
        SegmentedControl(
            options = listOf(false, true),
            selected = uiState.wallet.darkMode,
            label = { dark -> if (dark) "Dark" else "Light" },
            onSelect = onDarkModeChanged,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Replaces every card, so it asks first
        var confirmingReset by remember { mutableStateOf(false) }
        SectionLabel("Cards")
        GroupedCard {
            if (confirmingReset) {
                ConfirmRow(
                    message = "Replace all your cards?",
                    confirmLabel = "Replace",
                    onCancel = { confirmingReset = false },
                    onConfirm = {
                        confirmingReset = false
                        onResetSampleCards()
                    }
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { confirmingReset = true }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(text = "Reset to Sample Cards", color = colors.appleRed, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = "Deletes your cards and adds 3 samples",
                        color = colors.labelSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

@Composable
fun AboutView(
    topPadding: androidx.compose.ui.unit.Dp,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = topPadding, bottom = 36.dp)
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
    ) {
        SectionBackHeader(title = "About", onBack = onBack)

        GroupedCard {
            Column(modifier = Modifier.padding(24.dp)) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(NameShareShapes.Row)
                        .background(colors.accentFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = NameShareIcons.Nfc,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "NameShare",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.label
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Open-source NameDrop alternative for Android 10+ devices without relying on Quick Share — unlike Google's Tap to Share, which requires Android 17+ on select devices.",
                    color = colors.labelSecondary,
                    fontSize = 15.sp,
                    lineHeight = 21.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Creator Card
        GroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Developer & Creator",
                    color = colors.labelSecondary,
                    fontSize = 13.sp
                )
                Text(
                    text = "Ahmed Faiaz",
                    color = colors.label,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Clickable Links
        GroupedCard {
            ExternalLinkRow(
                label = "GitHub Repository",
                subtitle = "github.com/gin496/NameShare",
                onClick = { uriHandler.openUri("https://github.com/gin496/NameShare") }
            )
            HairlineDivider()
            ExternalLinkRow(
                label = "LinkedIn",
                subtitle = "linkedin.com/in/gin496",
                onClick = { uriHandler.openUri("https://www.linkedin.com/in/gin496/") }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        GroupedCard {
            StatusDetailRow(label = "Version", value = BuildConfig.VERSION_NAME, valueColor = colors.labelSecondary, tabular = true)
            HairlineDivider()
            StatusDetailRow(label = "Privacy", value = "Stored on device", valueColor = colors.labelSecondary)
        }
    }
}

@Composable
private fun ExternalLinkRow(
    label: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = NameShareTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = label,
                color = colors.label,
                fontSize = 16.sp
            )
            Text(
                text = subtitle,
                color = colors.accentText,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = NameShareIcons.ExternalLink,
            contentDescription = "Open link",
            tint = colors.labelTertiary,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
fun NavigationDrawerPanel(
    cardCount: Int,
    activeRoute: WalletRoute,
    darkMode: Boolean,
    hapticsEnabled: Boolean,
    onClose: () -> Unit,
    onNavigate: (WalletRoute) -> Unit,
    onCreateCard: () -> Unit,
    onDarkModeChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(296.dp)
            .clip(NameShareShapes.Drawer)
            .background(colors.glassDrawer)
            .border(width = 1.dp, color = colors.cardTopEdge, shape = NameShareShapes.Drawer)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 26.dp, end = 12.dp, top = 20.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "NameShare",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.label
                )
                Text(
                    text = "Your cards, one tap away",
                    color = colors.labelSecondary,
                    fontSize = 13.sp
                )
            }
            CircleIconButton(
                icon = NameShareIcons.Close,
                contentDescription = "Close menu",
                onClick = onClose
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DrawerNavItem(
                icon = NameShareIcons.Card,
                label = "My Cards",
                selected = activeRoute == WalletRoute.HOME,
                trailingText = cardCount.toString(),
                onClick = { onNavigate(WalletRoute.HOME) }
            )
            DrawerNavItem(
                icon = NameShareIcons.PlusSquare,
                label = "Create Card",
                selected = false,
                onClick = onCreateCard
            )
            DrawerNavItem(
                icon = NameShareIcons.Activity,
                label = "NFC Status",
                selected = activeRoute == WalletRoute.NFC_STATUS,
                onClick = { onNavigate(WalletRoute.NFC_STATUS) }
            )
            DrawerNavItem(
                icon = NameShareIcons.Settings,
                label = "Settings",
                selected = activeRoute == WalletRoute.SETTINGS,
                onClick = { onNavigate(WalletRoute.SETTINGS) }
            )
            DrawerNavItem(
                icon = NameShareIcons.Info,
                label = "About",
                selected = activeRoute == WalletRoute.ABOUT,
                onClick = { onNavigate(WalletRoute.ABOUT) }
            )
        }

        HairlineDivider(startIndent = 0.dp)
        val haptic = rememberHapticTrigger(hapticsEnabled)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = darkMode,
                    role = Role.Switch,
                    onValueChange = {
                        haptic(HapticFeedbackConstants.CLOCK_TICK)
                        onDarkModeChanged(it)
                    }
                )
                .padding(horizontal = 26.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "Dark Mode", color = colors.label, fontSize = 16.sp)
            IosSwitch(checked = darkMode, onCheckedChange = null)
        }
    }
}

@Composable
private fun DrawerNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    trailingText: String? = null,
    onClick: () -> Unit
) {
    val colors = NameShareTheme.colors
    val contentColor = colors.label
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(NameShareShapes.Row)
            .background(if (selected) colors.fillSubtle else Color.Transparent)
            .clickable(onClick = onClick)
            .height(48.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.accent else colors.labelSecondary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = contentColor,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (trailingText != null) {
            Text(
                text = trailingText,
                color = colors.labelSecondary,
                fontSize = 13.sp,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}
