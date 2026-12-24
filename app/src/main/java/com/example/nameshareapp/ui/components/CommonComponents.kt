package com.example.nameshareapp.ui.components

import android.graphics.BitmapFactory
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nameshareapp.data.CardPhotoStorage
import com.example.nameshareapp.data.CardTint
import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.data.FieldType
import com.example.nameshareapp.ui.NfcDeviceStatus
import com.example.nameshareapp.ui.theme.NameShareShapes
import com.example.nameshareapp.ui.theme.NameShareTheme

@Composable
fun rememberHapticTrigger(enabled: Boolean): (Int) -> Unit {
    val view = LocalView.current
    return remember(view, enabled) {
        { constant ->
            if (enabled) {
                view.performHapticFeedback(constant)
            }
        }
    }
}

fun Modifier.fluidPressScale(interactionSource: MutableInteractionSource): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "fluidPressScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "fluidPressAlpha"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}

@Composable
fun CardAvatar(
    card: ContactCard,
    size: Dp,
    fontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmap = remember(card.id, card.hasPhoto, card.photoVersion) {
        if (!card.hasPhoto) return@remember null
        CardPhotoStorage.decodeAvatarBitmap(context, card.id)?.asImageBitmap()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "${card.displayName} photo",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .border(
                    width = 1.dp,
                    color = NameShareTheme.colors.avatarTint(card.tint).rim,
                    shape = CircleShape
                )
        )
    } else {
        MonogramAvatar(
            initials = card.initials(),
            tint = card.tint,
            size = size,
            fontSize = fontSize,
            modifier = modifier
        )
    }
}

@Composable
fun PhotoBytesAvatar(
    photoBytes: ByteArray?,
    initials: String,
    tint: CardTint,
    size: Dp,
    fontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(photoBytes) {
        if (photoBytes == null || photoBytes.isEmpty()) return@remember null
        runCatching {
            BitmapFactory.decodeByteArray(photoBytes, 0, photoBytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Contact photo",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .border(
                    width = 1.dp,
                    color = NameShareTheme.colors.avatarTint(tint).rim,
                    shape = CircleShape
                )
        )
    } else {
        MonogramAvatar(
            initials = initials,
            tint = tint,
            size = size,
            fontSize = fontSize,
            modifier = modifier
        )
    }
}

@Composable
fun MonogramAvatar(
    initials: String,
    tint: CardTint,
    size: Dp,
    fontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    val palette = NameShareTheme.colors.avatarTint(tint)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(palette.background)
            .border(width = 1.dp, color = palette.rim, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = palette.ink,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** With a null [onCheckedChange] the switch only shows a state that its row controls. */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    hapticsEnabled: Boolean = true
) {
    val colors = NameShareTheme.colors
    val haptic = rememberHapticTrigger(hapticsEnabled)
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else colors.switchOff,
        animationSpec = tween(durationMillis = 220),
        label = "switchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "switchThumb"
    )

    Box(
        modifier = modifier.then(
            if (onCheckedChange == null) Modifier else Modifier
                .size(48.dp)
                .toggleable(
                    value = checked,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Switch,
                    onValueChange = {
                        haptic(HapticFeedbackConstants.CLOCK_TICK)
                        onCheckedChange(it)
                    }
                )
        ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 28.dp)
                .clip(CircleShape)
                .background(trackColor)
                .padding(2.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                    .size(24.dp)
                    .shadow(elevation = 1.dp, shape = CircleShape)
                    .background(Color.White, CircleShape)
            )
        }
    }
}

/** A settings row that toggles wherever it is tapped. */
@Composable
fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    hapticsEnabled: Boolean
) {
    val colors = NameShareTheme.colors
    val haptic = rememberHapticTrigger(hapticsEnabled)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = {
                    haptic(HapticFeedbackConstants.CLOCK_TICK)
                    onCheckedChange(it)
                }
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = colors.label, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                color = colors.labelSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
        IosSwitch(checked = checked, onCheckedChange = null)
    }
}

/** Segmented control with a sliding capsule. Touch height is 48 dp, the visible track 36 dp. */
@Composable
fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    inSheet: Boolean = false
) {
    val colors = NameShareTheme.colors
    val track = when {
        !colors.isDark -> colors.fillTertiary
        inSheet -> colors.bgSystem
        else -> colors.groupSurface
    }
    BoxWithConstraints(
        modifier = modifier.height(48.dp).selectableGroup(),
        contentAlignment = Alignment.CenterStart
    ) {
        val segmentWidth = (maxWidth - 4.dp) / options.size
        val capsuleOffset by animateDpAsState(
            targetValue = segmentWidth * options.indexOf(selected).coerceAtLeast(0),
            animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium),
            label = "segmentCapsule"
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(NameShareShapes.Control)
                .background(track)
                .padding(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(capsuleOffset.roundToPx(), 0) }
                    .size(width = segmentWidth, height = 32.dp)
                    .shadow(if (colors.isDark) 0.dp else 1.dp, NameShareShapes.ControlThumb)
                    .background(
                        if (colors.isDark) colors.surfaceL3 else Color.White,
                        NameShareShapes.ControlThumb
                    )
            )
        }
        Row(modifier = Modifier.padding(horizontal = 2.dp)) {
            options.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .size(width = segmentWidth, height = 48.dp)
                        .selectable(
                            selected = isSelected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { if (!isSelected) onSelect(option) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label(option),
                        color = if (isSelected) colors.label else colors.labelSecondary,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

enum class PillStyle { PRIMARY, SECONDARY, ACCENT, DESTRUCTIVE }

/** Capsule button. [compact] ones look 36 dp tall and keep a 48 dp touch target. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.SECONDARY,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    compact: Boolean = false
) {
    val colors = NameShareTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val background = when {
        !enabled -> colors.fillSubtle
        style == PillStyle.PRIMARY -> colors.accentFill
        style == PillStyle.DESTRUCTIVE -> colors.destructiveFill
        else -> colors.surfaceL3
    }
    val ink = when {
        !enabled -> colors.labelTertiary
        style == PillStyle.PRIMARY || style == PillStyle.DESTRUCTIVE -> Color.White
        style == PillStyle.ACCENT -> colors.accentText
        else -> colors.label
    }
    Box(
        modifier = modifier
            .height(if (compact) 48.dp else 50.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .then(if (compact) Modifier.height(36.dp) else Modifier.fillMaxSize())
                .fluidPressScale(interactionSource)
                .clip(CircleShape)
                .background(background)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(if (compact) 15.dp else 18.dp)
                )
            }
            Text(
                text = text,
                color = ink,
                fontSize = if (compact) 14.sp else 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/** Plain text button with a 48 dp touch target. */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = NameShareTheme.colors.accentText,
    fontWeight: FontWeight = FontWeight.SemiBold
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(NameShareShapes.Control)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = color, fontSize = 16.sp, fontWeight = fontWeight, maxLines = 1)
    }
}

/** Round icon button. The circle is [size], the touch target 48 dp. */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    iconSize: Dp = 15.dp,
    tint: Color = NameShareTheme.colors.label,
    background: Color = NameShareTheme.colors.surfaceL3
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .fluidPressScale(interactionSource)
                .background(background, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/** The round icon in front of a contact field. */
@Composable
fun FieldIcon(type: FieldType, modifier: Modifier = Modifier) {
    val colors = NameShareTheme.colors
    Box(
        modifier = modifier
            .size(28.dp)
            .background(colors.fillSubtle, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = NameShareIcons.forFieldType(type),
            contentDescription = null,
            tint = colors.labelSecondary,
            modifier = Modifier.size(15.dp)
        )
    }
}

/** Asks before something is deleted, in place of the control that started it. */
@Composable
fun ConfirmRow(
    message: String,
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    cancelLabel: String = "Keep"
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = message,
            color = NameShareTheme.colors.label,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        PillButton(text = cancelLabel, onClick = onCancel, compact = true)
        PillButton(
            text = confirmLabel,
            onClick = onConfirm,
            style = PillStyle.DESTRUCTIVE,
            compact = true
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = NameShareTheme.colors.labelSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
    )
}

/** Sheets slide without overshoot, so no gap opens under them. */
val SheetSpring: FiniteAnimationSpec<IntOffset> = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 420f,
    visibilityThreshold = IntOffset.VisibilityThreshold
)

/** Keeps the last value, so a sheet still has content while it animates out. */
@Composable
fun <T : Any> rememberLast(value: T?): T? {
    val last = remember { mutableStateOf(value) }
    if (value != null && last.value != value) last.value = value
    return value ?: last.value
}

/** How far a sheet has been dragged down, in pixels. */
@Stable
class SheetDragState {
    var offset by mutableFloatStateOf(0f)
}

/** Dragging far or fast enough dismisses, anything less springs back. */
@Composable
fun Modifier.dragToDismiss(state: SheetDragState, onDismiss: () -> Unit): Modifier {
    val dismissDistance = with(LocalDensity.current) { 120.dp.toPx() }
    val dismissVelocity = with(LocalDensity.current) { 900.dp.toPx() }
    return draggable(
        orientation = Orientation.Vertical,
        state = rememberDraggableState { delta ->
            state.offset = (state.offset + delta).coerceAtLeast(0f)
        },
        onDragStopped = { velocity ->
            if (state.offset > dismissDistance || (state.offset > 0f && velocity > dismissVelocity)) {
                onDismiss()
            } else {
                animate(
                    initialValue = state.offset,
                    targetValue = 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                ) { value, _ -> state.offset = value }
            }
        }
    )
}

@Composable
fun SheetGrabber(modifier: Modifier = Modifier) {
    val colors = NameShareTheme.colors
    Box(
        modifier = modifier
            .size(width = 36.dp, height = 5.dp)
            .background(if (colors.isDark) colors.switchOff else colors.separatorStrong, CircleShape)
    )
}

@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    inSheet: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = NameShareTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(NameShareShapes.Group)
            .background(if (inSheet) colors.groupInSheet else colors.groupSurface)
            .border(width = 1.dp, color = colors.cardRing, shape = NameShareShapes.Group),
        content = content
    )
}

/** [startIndent] lines the divider up with the text of the row below it. */
@Composable
fun HairlineDivider(startIndent: Dp = 16.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent),
        thickness = 0.5.dp,
        color = NameShareTheme.colors.separator
    )
}

@Composable
fun TopChromeHeader(
    defaultCard: ContactCard?,
    overrideCard: ContactCard?,
    hasCards: Boolean,
    allowOnLockscreen: Boolean,
    nfcStatus: NfcDeviceStatus,
    onMenuClick: () -> Unit,
    onBrandClick: () -> Unit,
    onNfcStatusClick: () -> Unit,
    onDoneOverrideClick: () -> Unit,
    onOpenNfcSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    val isOverride = overrideCard != null
    val activeCard = overrideCard ?: defaultCard

    val pillBg by animateColorAsState(
        targetValue = if (isOverride) colors.accentTint else colors.statusBannerBg,
        animationSpec = tween(320),
        label = "pillBg"
    )
    val pillBorder by animateColorAsState(
        targetValue = if (isOverride) colors.accentBorder else colors.statusBannerBorder,
        animationSpec = tween(320),
        label = "pillBorder"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.glassChrome)
            .statusBarsPadding()
            .padding(bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CircleIconButton(
                icon = NameShareIcons.Menu,
                contentDescription = "Open menu",
                onClick = onMenuClick,
                iconSize = 20.dp,
                background = Color.Transparent
            )

            Text(
                text = "NameShare",
                style = MaterialTheme.typography.titleMedium,
                color = colors.label,
                modifier = Modifier
                    .clip(NameShareShapes.Control)
                    .clickable(onClick = onBrandClick)
                    .padding(horizontal = 12.dp, vertical = 13.dp)
            )

            val indicatorColor = when {
                isOverride -> colors.accent
                nfcStatus.isNfcSupported && nfcStatus.isNfcEnabled && defaultCard != null -> colors.accent
                else -> colors.labelTertiary
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onNfcStatusClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .size(width = 46.dp, height = 32.dp)
                        .background(
                            if (isOverride) colors.accentTint else colors.fillSubtle,
                            CircleShape
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                ) {
                    Box(modifier = Modifier.size(7.dp).background(indicatorColor, CircleShape))
                    Icon(
                        imageVector = NameShareIcons.Nfc,
                        contentDescription = "Open NFC Status",
                        tint = if (isOverride) colors.accent else colors.label,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // What the phone is sharing right now
        val pillTitle: String
        val pillSubtitle: String
        val pillIconTint: Color
        val pillTitleColor: Color
        when {
            isOverride -> {
                pillTitle = "Sharing ${overrideCard.label}"
                pillSubtitle = if (defaultCard != null) {
                    "Goes back to ${defaultCard.label} when closed"
                } else {
                    "Sharing stops when closed"
                }
                pillIconTint = colors.accent
                pillTitleColor = colors.label
            }
            !nfcStatus.isNfcSupported -> {
                pillTitle = "NFC Not Available"
                pillSubtitle = "This phone doesn't have NFC"
                pillIconTint = colors.labelTertiary
                pillTitleColor = colors.nfcNeutralInk
            }
            !nfcStatus.isNfcEnabled -> {
                pillTitle = "NFC Is Off"
                pillSubtitle = "Tap to turn it on in settings"
                pillIconTint = colors.accent
                pillTitleColor = colors.label
            }
            activeCard == null && hasCards -> {
                pillTitle = "Background Sharing Off"
                pillSubtitle = "Turn on Default for a card to share it"
                pillIconTint = colors.labelTertiary
                pillTitleColor = colors.nfcNeutralInk
            }
            activeCard == null -> {
                pillTitle = "No Cards Yet"
                pillSubtitle = "Create a card to start sharing"
                pillIconTint = colors.labelTertiary
                pillTitleColor = colors.nfcNeutralInk
            }
            else -> {
                pillTitle = "${activeCard.label} Is Ready to Share"
                pillSubtitle = if (allowOnLockscreen) {
                    "In the background and on the lock screen"
                } else {
                    "While your phone is unlocked"
                }
                pillIconTint = colors.accent
                pillTitleColor = colors.label
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(min = 52.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(width = 1.dp, color = pillBorder, shape = CircleShape)
                .clickable(
                    enabled = !isOverride && nfcStatus.isNfcSupported && !nfcStatus.isNfcEnabled,
                    onClick = onOpenNfcSettings
                )
                .padding(start = 18.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = NameShareIcons.Nfc,
                contentDescription = null,
                tint = pillIconTint,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pillTitle,
                    color = pillTitleColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp
                )
                Text(
                    text = pillSubtitle,
                    color = colors.labelSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
            }
            if (isOverride) {
                TextAction(text = "Done", onClick = onDoneOverrideClick)
            }
        }
    }
}

@Composable
fun ToastPill(
    message: String?,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    if (message.isNullOrBlank()) return
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.toastBg)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Text(
            text = message,
            color = colors.toastText,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SectionBackHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircleIconButton(
            icon = NameShareIcons.ChevronLeft,
            contentDescription = "Back to My Cards",
            onClick = onBack,
            modifier = Modifier.offset(x = (-14).dp),
            iconSize = 24.dp,
            tint = colors.accent,
            background = Color.Transparent
        )
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = colors.label,
            modifier = Modifier.offset(x = (-14).dp)
        )
    }
}
