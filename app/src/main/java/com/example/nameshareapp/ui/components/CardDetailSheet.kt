package com.example.nameshareapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.data.FieldType
import com.example.nameshareapp.ui.theme.NameShareShapes
import com.example.nameshareapp.ui.theme.NameShareTheme

@Composable
fun CardDetailSheet(
    card: ContactCard?,
    isDefault: Boolean,
    onDismiss: () -> Unit,
    onEdit: (ContactCard) -> Unit,
    onShareTap: (ContactCard) -> Unit,
    onMakeDefault: (ContactCard) -> Unit,
    onDelete: (ContactCard) -> Unit,
    onCopied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    val clipboard = LocalClipboardManager.current
    var confirmingDelete by remember { mutableStateOf(false) }

    LaunchedEffect(card?.id) {
        confirmingDelete = false
    }

    val shown = rememberLast(card?.let { it to isDefault })
    val drag = remember { SheetDragState() }
    LaunchedEffect(card?.id) {
        if (card != null) drag.offset = 0f
    }

    AnimatedVisibility(
        visible = card != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        val (current, currentIsDefault) = shown ?: return@AnimatedVisibility

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .statusBarsPadding()
                    .padding(top = 44.dp)
                    .animateEnterExit(
                        enter = slideInVertically(SheetSpring) { it },
                        exit = slideOutVertically(SheetSpring) { it }
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationY = drag.offset }
                        .clip(NameShareShapes.Sheet)
                        .background(colors.glassSheet)
                        .border(1.dp, colors.sheetTopEdge, NameShareShapes.Sheet)
                        .pointerInput(Unit) { }
                        .navigationBarsPadding()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .dragToDismiss(drag, onDismiss)
                    ) {
                        SheetGrabber(modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 12.dp, top = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = NameShareIcons.Nfc,
                                    contentDescription = null,
                                    tint = if (currentIsDefault) colors.accent else colors.labelSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (currentIsDefault) "Default Card" else "Shares Only While Open",
                                    color = colors.labelSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            CircleIconButton(
                                icon = NameShareIcons.Close,
                                contentDescription = "Close details",
                                onClick = onDismiss
                            )
                        }
                    }

                    // Body
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))
                        CardAvatar(
                            card = current,
                            size = 88.dp,
                            fontSize = 28.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = current.label,
                            color = colors.labelSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = current.displayName.ifBlank { current.label },
                            style = MaterialTheme.typography.displaySmall,
                            color = colors.label,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = current.subtitle.ifBlank { current.payloadType.label },
                            color = colors.labelSecondary,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))

                        GroupedCard(inSheet = true) {
                            if (current.fields.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 22.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No fields added yet.",
                                        color = colors.labelSecondary,
                                        fontSize = 15.sp
                                    )
                                }
                            } else {
                                current.fields.forEachIndexed { index, field ->
                                    if (index > 0) HairlineDivider(startIndent = 56.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 60.dp)
                                            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        FieldIcon(field.type)
                                        Column(modifier = Modifier.weight(1f)) {
                                            val rowLabel = if (field.type == FieldType.ADDRESS && field.address != null) {
                                                "${field.address.label.displayName} Address"
                                            } else {
                                                field.type.label
                                            }
                                            val displayText = field.displayValue()
                                            Text(
                                                text = rowLabel,
                                                color = colors.labelSecondary,
                                                fontSize = 13.sp,
                                                lineHeight = 17.sp
                                            )
                                            Text(
                                                text = displayText,
                                                color = colors.label,
                                                fontSize = 16.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                style = if (field.type.isTabular) {
                                                    LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                } else LocalTextStyle.current
                                            )
                                        }
                                        CircleIconButton(
                                            icon = NameShareIcons.Copy,
                                            contentDescription = "Copy ${field.type.label}",
                                            onClick = {
                                                clipboard.setText(AnnotatedString(field.displayValue()))
                                                onCopied()
                                            },
                                            tint = colors.labelSecondary,
                                            background = colors.fillSubtle
                                        )
                                    }
                                }
                            }
                        }

                        if (!currentIsDefault) {
                            Spacer(modifier = Modifier.height(14.dp))
                            GroupedCard(inSheet = true) {
                                SheetActionRow(
                                    text = "Set as Default Card",
                                    color = colors.accentText,
                                    onClick = { onMakeDefault(current) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        GroupedCard(inSheet = true) {
                            if (confirmingDelete) {
                                ConfirmRow(
                                    message = "Delete ${current.label}?",
                                    confirmLabel = "Delete",
                                    onCancel = { confirmingDelete = false },
                                    onConfirm = { onDelete(current) }
                                )
                            } else {
                                SheetActionRow(
                                    text = "Delete Card",
                                    color = colors.appleRed,
                                    onClick = { confirmingDelete = true }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                    }

                    HairlineDivider(startIndent = 0.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PillButton(
                            text = "Edit",
                            onClick = { onEdit(current) },
                            modifier = Modifier.weight(1f)
                        )
                        PillButton(
                            text = "Share This Card",
                            onClick = { onShareTap(current) },
                            modifier = Modifier.weight(1.8f),
                            style = PillStyle.PRIMARY,
                            icon = NameShareIcons.Nfc
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetActionRow(text: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text = text, color = color, fontSize = 16.sp)
    }
}
