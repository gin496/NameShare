package com.example.nameshareapp.ui.components

import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.nameshareapp.data.CardPayloadType
import com.example.nameshareapp.data.CardPhotoStorage
import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.nfc.ApduTransferState
import com.example.nameshareapp.nfc.NdefCodec
import com.example.nameshareapp.nfc.NearbyPhotoTransferManager
import com.example.nameshareapp.ui.TapRole
import com.example.nameshareapp.ui.theme.DarkNameShareColors
import com.example.nameshareapp.ui.theme.LocalNameShareColors
import com.example.nameshareapp.ui.theme.NameShareShapes
import com.example.nameshareapp.ui.theme.NameShareTheme
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Full-screen NFC broadcast overlay driven purely by real [CardEmulationService] APDU state.
 * Keeps the screen awake via [WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON] while open,
 * stays in "Ready to tap" until a receiving phone finishes reading the NDEF payload,
 * and clears screen-on + temporary override when the user taps Done or leaves the overlay.
 *
 * In [TapRole.RECEIVE] the activity runs NFC reader mode instead and this only shows instructions.
 *
 * Always uses the dark palette on solid black, also when the rest of the app is light.
 */
@Composable
fun TapBroadcastOverlay(
    visible: Boolean,
    card: ContactCard?,
    transferState: ApduTransferState,
    role: TapRole,
    directOpenInApp: Boolean,
    hapticsEnabled: Boolean,
    onRoleChanged: (TapRole) -> Unit,
    onDirectOpenChanged: (Boolean) -> Unit,
    onTapAgain: () -> Unit,
    onDone: () -> Unit,
    onOpenDetails: (ContactCard) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val context = LocalContext.current
    val isReceiving = role == TapRole.RECEIVE
    val askForNotifications = rememberNotificationPermissionPrompt()
    // Android drops a permission request made while another is open, so these go one at a time
    val nearbyPermissions = rememberNearbyPermissions(
        onAnswered = { if (visible && !isReceiving) askForNotifications() }
    )

    LaunchedEffect(visible) {
        if (visible) {
            NearbyPhotoTransferManager.logPermissionState(context, "tap overlay opened")
            val nearbyPromptShown = nearbyPermissions.requestOnce()
            if (!nearbyPromptShown && !isReceiving) askForNotifications()
        }
    }

    // Advertise before the tap, so the receiver does not wait for Nearby to start up
    val sharesPhoto = card != null && card.payloadType == CardPayloadType.VCARD && card.hasPhoto
    val shouldAdvertise = visible && sharesPhoto && !isReceiving && nearbyPermissions.granted
    DisposableEffect(shouldAdvertise, card?.id) {
        if (shouldAdvertise) {
            NearbyPhotoTransferManager.startAdvertising(
                context = context,
                token = card.id,
                highResFile = CardPhotoStorage.highResFile(context, card.id)
            )
        }
        onDispose {
            if (shouldAdvertise) NearbyPhotoTransferManager.stopAdvertisingUnlessTapped(context)
        }
    }

    // Keep screen on while the broadcast overlay is open; clear immediately when closed/disposed.
    DisposableEffect(visible, card?.id) {
        val window = (view.context as? Activity)?.window
        if (visible && card != null) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // White status bar icons on the black sheet, also in light mode
    DisposableEffect(visible, card != null) {
        val window = (view.context as? Activity)?.window
        if (!visible || card == null || window == null) return@DisposableEffect onDispose { }
        val bars = WindowCompat.getInsetsController(window, view)
        val lightStatus = bars.isAppearanceLightStatusBars
        val lightNavigation = bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        onDispose {
            bars.isAppearanceLightStatusBars = lightStatus
            bars.isAppearanceLightNavigationBars = lightNavigation
        }
    }

    val isCompleted = transferState == ApduTransferState.COMPLETED
    val isSending = transferState == ApduTransferState.SENDING

    val checkProgress = remember { Animatable(0f) }
    val completionScale = remember { Animatable(1f) }
    val cardSlide = remember { Animatable(CARD_SLIDE_DISTANCE) }
    val drag = remember { SheetDragState() }
    val lastCard = rememberLast(card)

    LaunchedEffect(visible, card?.id) {
        if (visible && card != null) {
            drag.offset = 0f
            cardSlide.snapTo(CARD_SLIDE_DISTANCE)
            cardSlide.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    LaunchedEffect(transferState, visible) {
        if (!visible) return@LaunchedEffect
        when (transferState) {
            ApduTransferState.COMPLETED -> {
                checkProgress.snapTo(0f)
                completionScale.snapTo(0.96f)
                completionScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
                )
                delay(60)
                checkProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(380, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
                )
            }
            else -> {
                checkProgress.snapTo(0f)
                completionScale.snapTo(1f)
            }
        }
    }

    AnimatedVisibility(
        visible = visible && card != null,
        enter = slideInVertically(SheetSpring) { it },
        exit = slideOutVertically(SheetSpring) { it },
        modifier = modifier.fillMaxSize()
    ) {
        val active = lastCard ?: return@AnimatedVisibility
        val payloadSize = remember(active, directOpenInApp) {
            val thumb = if (active.payloadType == CardPayloadType.VCARD && active.hasPhoto) {
                CardPhotoStorage.readThumbBytes(context, active.id)
            } else null
            NdefCodec.encodeCardNdefMessage(
                card = active,
                photoThumbBytes = thumb,
                includeAppRecord = directOpenInApp
            )?.size ?: 0
        }

        CompositionLocalProvider(LocalNameShareColors provides DarkNameShareColors) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = drag.offset }
                    .background(NameShareTheme.colors.bgSystem)
                    // Keeps touches from reaching the card list underneath
                    .pointerInput(Unit) { }
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SheetHeader(drag = drag, onDone = onDone)
                SegmentedControl(
                    options = TapRole.entries,
                    selected = role,
                    label = { if (it == TapRole.SHARE) "Share" else "Receive" },
                    onSelect = onRoleChanged,
                    modifier = Modifier.width(212.dp)
                )

                if (isReceiving) {
                    ReceiveContent(modifier = Modifier.weight(1f))
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(40.dp))
                        SheetTitle(
                            title = when (transferState) {
                                ApduTransferState.IDLE -> "Ready to Share"
                                ApduTransferState.SENDING -> "Sharing…"
                                ApduTransferState.COMPLETED -> "Shared"
                            },
                            subtitle = when (transferState) {
                                ApduTransferState.IDLE -> "Hold near an unlocked phone"
                                ApduTransferState.SENDING -> "Keep the phones together"
                                ApduTransferState.COMPLETED -> "${active.label} was delivered"
                            }
                        )
                        Spacer(modifier = Modifier.height(32.dp))
                        SharedCard(
                            card = active,
                            payloadSize = payloadSize,
                            isSending = isSending,
                            isCompleted = isCompleted,
                            checkProgress = { checkProgress.value },
                            modifier = Modifier.graphicsLayer {
                                translationY = cardSlide.value
                                scaleX = completionScale.value
                                scaleY = completionScale.value
                                alpha = (1f - cardSlide.value / CARD_SLIDE_DISTANCE).coerceIn(0f, 1f)
                            }
                        )
                        if (isCompleted) {
                            Spacer(modifier = Modifier.height(20.dp))
                            PillButton(
                                text = "Share Again",
                                onClick = onTapAgain,
                                modifier = Modifier.width(180.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }

                    GroupedCard {
                        if (active.payloadType == CardPayloadType.VCARD) {
                            ToggleRow(
                                title = "Direct Open in NameShare",
                                subtitle = "Skips the Contacts chooser",
                                checked = directOpenInApp,
                                onCheckedChange = onDirectOpenChanged,
                                hapticsEnabled = hapticsEnabled
                            )
                            HairlineDivider()
                        }
                        if (sharesPhoto && !nearbyPermissions.granted) {
                            ActionRow(text = "Allow Nearby for Full-Size Photos", onClick = nearbyPermissions.request)
                            HairlineDivider()
                        }
                        ActionRow(text = "View Details & Edit", onClick = { onOpenDetails(active) })
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

private const val CARD_SLIDE_DISTANCE = 80f

/** Names up to three kinds of field, for example "Phone, Email, WhatsApp +4 more". */
internal fun fieldSummary(card: ContactCard): String {
    val names = card.fields.map { it.type.label }.distinct()
    if (names.isEmpty()) return if (card.displayName.isNotBlank()) "Name only" else "Empty card"
    val shown = names.take(3).joinToString(", ")
    return if (names.size > 3) "$shown +${names.size - 3} more" else shown
}

internal fun formatByteSize(bytes: Int): String =
    if (bytes < 1024) "$bytes B" else String.format(Locale.US, "%.1f KB", bytes / 1024f)

/** Quiet card footer, for example "7 fields · 5.2 KB". */
internal fun payloadMetadata(fieldCount: Int, payloadBytes: Int): String {
    if (payloadBytes <= 0) return "Nothing to share yet"
    val size = formatByteSize(payloadBytes)
    return when (fieldCount) {
        0 -> size
        1 -> "1 field · $size"
        else -> "$fieldCount fields · $size"
    }
}

@Composable
private fun SheetHeader(drag: SheetDragState, onDone: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .dragToDismiss(drag, onDone)
    ) {
        SheetGrabber(modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
        TextAction(
            text = "Done",
            onClick = onDone,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp)
        )
    }
}

@Composable
private fun SheetTitle(title: String, subtitle: String) {
    val colors = NameShareTheme.colors
    Text(
        text = title,
        style = MaterialTheme.typography.displaySmall,
        color = colors.label,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = subtitle,
        color = colors.labelSecondary,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun SharedCard(
    card: ContactCard,
    payloadSize: Int,
    isSending: Boolean,
    isCompleted: Boolean,
    checkProgress: () -> Float,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    val shape = NameShareShapes.Card
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardSurface)
            .border(1.dp, colors.cardTopEdge, shape)
            .padding(24.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CardAvatar(card = card, size = 64.dp, fontSize = 21.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = card.label,
                    color = colors.labelSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = card.displayName.ifBlank { card.label },
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = fieldSummary(card),
            color = colors.labelSecondary,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth().height(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = payloadMetadata(card.fields.size, payloadSize),
                color = colors.labelTertiary,
                fontSize = 14.sp,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            if (isCompleted) {
                CompletionCheck(progress = checkProgress)
            } else {
                Icon(
                    imageVector = NameShareIcons.Nfc,
                    contentDescription = null,
                    tint = if (isSending) colors.accent else colors.labelTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CompletionCheck(progress: () -> Float) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(NameShareTheme.colors.accent),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(13.dp)) {
            val p = progress()
            if (p <= 0f) return@Canvas
            val start = Offset(size.width * 0.17f, size.height * 0.50f)
            val mid = Offset(size.width * 0.39f, size.height * 0.72f)
            val end = Offset(size.width * 0.85f, size.height * 0.25f)
            val path = Path().apply {
                moveTo(start.x, start.y)
                val firstLeg = lerp(start, mid, (p / 0.4f).coerceAtMost(1f))
                lineTo(firstLeg.x, firstLeg.y)
                if (p > 0.4f) {
                    val secondLeg = lerp(mid, end, (p - 0.4f) / 0.6f)
                    lineTo(secondLeg.x, secondLeg.y)
                }
            }
            drawPath(
                path = path,
                color = Color.White,
                style = Stroke(width = 2.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun ReceiveContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        RippleRings()
        Spacer(modifier = Modifier.height(40.dp))
        SheetTitle(
            title = "Ready to Receive",
            subtitle = "Hold the phones back to back.\nThe other phone should be set to Share."
        )
        // Optical balance with the header above
        Spacer(modifier = Modifier.height(56.dp))
    }
}

/** Rings that spread from the contactless icon while the phone is listening. */
@Composable
private fun RippleRings() {
    val colors = NameShareTheme.colors
    val transition = rememberInfiniteTransition(label = "ripple")
    val progress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rippleProgress"
    )
    Box(modifier = Modifier.size(260.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inner = 44.dp.toPx()
            val outer = size.minDimension / 2f - 1.dp.toPx()
            repeat(3) { index ->
                val p = (progress.value + index / 3f) % 1f
                // Fades in at the disc and out at the edge, so the loop has no visible jump
                val fade = (p / 0.12f).coerceAtMost(1f) * (1f - p)
                drawCircle(
                    color = colors.accent.copy(alpha = 0.5f * fade),
                    radius = inner + (outer - inner) * p,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(colors.groupSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = NameShareIcons.Nfc,
                contentDescription = null,
                tint = colors.label,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}

@Composable
private fun ActionRow(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = NameShareTheme.colors.accent,
            fontSize = 16.sp
        )
    }
}
