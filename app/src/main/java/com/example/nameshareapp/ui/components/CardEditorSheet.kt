package com.example.nameshareapp.ui.components

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nameshareapp.data.AddressLabel
import com.example.nameshareapp.data.CardField
import com.example.nameshareapp.data.CardFieldRules
import com.example.nameshareapp.data.CardPayloadType
import com.example.nameshareapp.data.CardPhotoStorage
import com.example.nameshareapp.data.CardTint
import com.example.nameshareapp.data.FieldType
import com.example.nameshareapp.data.PhotoCropSpec
import com.example.nameshareapp.data.StructuredAddress
import com.example.nameshareapp.ui.CardEditorState
import com.example.nameshareapp.ui.theme.NameShareShapes
import com.example.nameshareapp.ui.theme.NameShareTheme
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardEditorSheet(
    editor: CardEditorState,
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Boolean,
    onLabelChanged: (String) -> Unit,
    onNameChanged: (String) -> Unit,
    onSubtitleChanged: (String) -> Unit,
    onTintSelected: (CardTint) -> Unit,
    onPayloadTypeSelected: (CardPayloadType) -> Unit,
    onPhotoSelected: (String, PhotoCropSpec) -> Unit,
    onPhotoRemoved: () -> Unit,
    onDefaultChanged: (Boolean) -> Unit,
    onAddField: (FieldType) -> Unit,
    onFieldTypeChanged: (String, FieldType) -> Unit,
    onFieldValueChanged: (String, String) -> Unit,
    onAddressChanged: (String, StructuredAddress) -> Unit,
    onRemoveField: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    val nearbyPermissions = rememberNearbyPermissions()

    var cropTargetUri by remember { mutableStateOf<Uri?>(null) }
    var cropInitialSpec by remember { mutableStateOf(PhotoCropSpec()) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            cropInitialSpec = PhotoCropSpec()
            cropTargetUri = uri
        }
    }

    val activeCropUri = cropTargetUri
    if (activeCropUri != null) {
        PhotoCropDialog(
            sourceUri = activeCropUri,
            initialCrop = cropInitialSpec,
            onCancel = { cropTargetUri = null },
            onConfirm = { spec ->
                onPhotoSelected(activeCropUri.toString(), spec)
                cropTargetUri = null
                nearbyPermissions.requestOnce()
            }
        )
    }

    val previewInitials = remember(editor.displayName) {
        val trimmed = editor.displayName.trim()
        if (trimmed.isEmpty()) "NS"
        else {
            val parts = trimmed.split(Regex("[\\s._-]+")).filter { it.isNotEmpty() }
            if (parts.size >= 2) "${parts[0].first()}${parts[1].first()}".uppercase()
            else trimmed.take(2).uppercase()
        }
    }

    val previewBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        editor.pendingPhotoUri,
        editor.pendingPhotoCrop,
        editor.editingCardId,
        editor.existingHasPhoto,
        editor.existingPhotoVersion,
        editor.removePhotoOnSave
    ) {
        value = withContext(Dispatchers.IO) {
            try {
                when {
                    editor.pendingPhotoUri != null -> CardPhotoStorage.decodeCroppedPreview(
                        context,
                        Uri.parse(editor.pendingPhotoUri),
                        editor.pendingPhotoCrop
                    ).asImageBitmap()
                    !editor.removePhotoOnSave && editor.existingHasPhoto && editor.editingCardId != null ->
                        CardPhotoStorage.decodeAvatarBitmap(context, editor.editingCardId)?.asImageBitmap()
                    else -> null
                }
            } catch (t: Throwable) {
                Log.w("CardEditorSheet", "Could not build photo preview", t)
                null
            }
        }
    }

    val openCropOrPicker = {
        when {
            editor.pendingPhotoUri != null -> {
                cropInitialSpec = editor.pendingPhotoCrop
                cropTargetUri = Uri.parse(editor.pendingPhotoUri)
            }
            !editor.removePhotoOnSave && editor.existingHasPhoto && editor.editingCardId != null -> {
                val highFile = CardPhotoStorage.highResFile(context, editor.editingCardId)
                if (highFile.exists()) {
                    cropInitialSpec = PhotoCropSpec()
                    cropTargetUri = Uri.fromFile(highFile)
                } else {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            }
            else -> {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        }
    }

    val hasAnyPhoto = editor.pendingPhotoUri != null ||
        (editor.existingHasPhoto && !editor.removePhotoOnSave)
    val isUriCard = editor.payloadType == CardPayloadType.URI
    val canAddMoreFields = CardFieldRules.canAddField(editor.payloadType, editor.fields)
    val availableFieldTypes = remember(editor.payloadType) {
        FieldType.availableFor(editor.payloadType)
    }

    AnimatedVisibility(
        visible = editor.isOpen,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrimStrong)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        onDismiss()
                    }
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .statusBarsPadding()
                    .padding(top = 16.dp)
                    .animateEnterExit(
                        enter = slideInVertically(SheetSpring) { it },
                        exit = slideOutVertically(SheetSpring) { it }
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(NameShareShapes.Sheet)
                        .background(colors.glassSheet)
                        .border(1.dp, colors.sheetTopEdge, NameShareShapes.Sheet)
                        .pointerInput(Unit) { }
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        TextAction(
                            text = "Cancel",
                            onClick = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                onDismiss()
                            },
                            modifier = Modifier.align(Alignment.CenterStart),
                            fontWeight = FontWeight.Normal
                        )
                        Text(
                            text = if (editor.editingCardId != null) "Edit Card" else "New Card",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.label,
                            modifier = Modifier.align(Alignment.Center)
                        )
                        TextAction(
                            text = "Save",
                            onClick = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                onSave()
                            },
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }

                    HairlineDivider(startIndent = 0.dp)

                    // Scrollable Form Body
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        if (!editor.errorMessage.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(NameShareShapes.Group)
                                    .background(colors.appleRedTint)
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = editor.errorMessage,
                                    color = colors.appleRed,
                                    fontSize = 14.sp,
                                    lineHeight = 19.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Optional Profile Photo Picker (VCARD cards only)
                        if (!isUriCard) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(CircleShape)
                                        .clickable(
                                            onClickLabel = if (hasAnyPhoto) "Adjust photo" else "Choose photo",
                                            onClick = openCropOrPicker
                                        )
                                ) {
                                    val preview = previewBitmap
                                    if (preview != null) {
                                        Image(
                                            bitmap = preview,
                                            contentDescription = "Selected card photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .border(1.dp, colors.avatarTint(editor.tint).rim, CircleShape)
                                        )
                                    } else {
                                        MonogramAvatar(
                                            initials = previewInitials,
                                            tint = editor.tint,
                                            size = 96.dp,
                                            fontSize = 32.sp
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextAction(
                                        text = if (hasAnyPhoto) "Change" else "Add Photo",
                                        onClick = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(
                                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                                )
                                            )
                                        },
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (hasAnyPhoto) {
                                        TextAction(
                                            text = "Adjust",
                                            onClick = openCropOrPicker,
                                            fontWeight = FontWeight.Medium
                                        )
                                        TextAction(
                                            text = "Remove",
                                            onClick = onPhotoRemoved,
                                            color = colors.appleRed,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        // Core Identity Fields
                        GroupedCard(inSheet = true) {
                            EditorTextFieldRow(
                                label = "Card Label",
                                value = editor.label,
                                placeholder = "Personal, Work, Social",
                                onValueChange = onLabelChanged,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words
                                )
                            )
                            HairlineDivider()
                            EditorTextFieldRow(
                                label = "Name",
                                value = editor.displayName,
                                placeholder = "Full name or handle",
                                onValueChange = onNameChanged,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words
                                ),
                                fieldModifier = Modifier.semantics {
                                    contentType = ContentType.PersonFullName
                                }
                            )
                            HairlineDivider()
                            EditorTextFieldRow(
                                label = "Role or Bio",
                                value = editor.subtitle,
                                placeholder = "Designer, studio, or city",
                                onValueChange = onSubtitleChanged,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences
                                )
                            )
                        }

                        // Monogram Tint Picker
                        GroupedCard(inSheet = true) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Initials Color",
                                    color = colors.label,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(modifier = Modifier.selectableGroup()) {
                                    CardTint.entries.forEach { tint ->
                                        val selected = editor.tint == tint
                                        val swatch = colors.avatarTint(tint)
                                        Box(
                                            modifier = Modifier
                                                .size(width = 40.dp, height = 48.dp)
                                                .selectable(
                                                    selected = selected,
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                    role = Role.RadioButton,
                                                    onClick = { onTintSelected(tint) }
                                                )
                                                .semantics {
                                                    contentDescription = tint.name.lowercase()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .border(2.dp, colors.accent, CircleShape)
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .background(swatch.background, CircleShape)
                                                    .border(1.dp, swatch.rim, CircleShape)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Column {
                            SectionLabel("Card Type", modifier = Modifier.padding(bottom = 0.dp))
                            SegmentedControl(
                                options = CardPayloadType.entries,
                                selected = editor.payloadType,
                                label = { it.label },
                                onSelect = onPayloadTypeSelected,
                                modifier = Modifier.fillMaxWidth(),
                                inSheet = true
                            )
                        }

                        // Contact & Social Fields (hard limit of 1 on URI cards)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isUriCard) "Link" else "Contact Details",
                                    color = colors.labelSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (isUriCard) "${editor.fields.size} of ${CardFieldRules.MAX_URI_FIELDS}" else editor.fields.size.toString(),
                                    color = colors.labelTertiary,
                                    fontSize = 13.sp,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }

                            GroupedCard(inSheet = true) {
                                if (editor.fields.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 20.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (isUriCard) "Choose a link type below" else "Add a phone, email or link below",
                                            color = colors.labelSecondary,
                                            fontSize = 15.sp
                                        )
                                    }
                                } else {
                                    editor.fields.forEachIndexed { index, field ->
                                        if (index > 0) HairlineDivider(startIndent = 56.dp)
                                        when (field.type) {
                                            FieldType.BIRTHDAY -> EditorBirthdayRow(
                                                field = field,
                                                allowedTypes = availableFieldTypes,
                                                onTypeChange = { onFieldTypeChanged(field.id, it) },
                                                onValueChange = { onFieldValueChanged(field.id, it) },
                                                onRemove = { onRemoveField(field.id) }
                                            )
                                            FieldType.ADDRESS -> EditorAddressRow(
                                                field = field,
                                                allowedTypes = availableFieldTypes,
                                                onTypeChange = { onFieldTypeChanged(field.id, it) },
                                                onAddressChange = { onAddressChanged(field.id, it) },
                                                onRemove = { onRemoveField(field.id) }
                                            )
                                            else -> EditorFieldRow(
                                                field = field,
                                                allowedTypes = availableFieldTypes,
                                                onTypeChange = { onFieldTypeChanged(field.id, it) },
                                                onValueChange = { onFieldValueChanged(field.id, it) },
                                                onRemove = { onRemoveField(field.id) }
                                            )
                                        }
                                    }
                                }
                            }

                            if (canAddMoreFields) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    availableFieldTypes.forEach { ft ->
                                        PillButton(
                                            text = ft.label,
                                            onClick = { onAddField(ft) },
                                            icon = NameShareIcons.forFieldType(ft),
                                            compact = true
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "A link card shares one link per tap",
                                    color = colors.labelSecondary,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }

                        // Set as Default Card
                        GroupedCard(inSheet = true) {
                            ToggleRow(
                                title = "Set as Default Card",
                                subtitle = if (editor.setAsDefault) {
                                    "Ready in the background"
                                } else {
                                    "Shares only while you have it open"
                                },
                                checked = editor.setAsDefault,
                                onCheckedChange = onDefaultChanged,
                                hapticsEnabled = hapticsEnabled
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorTextFieldRow(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    fieldModifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            color = colors.labelSecondary,
            fontSize = 13.sp,
            lineHeight = 17.sp
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = colors.labelTertiary,
                    fontSize = 16.sp
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = keyboardOptions,
                textStyle = TextStyle(
                    color = colors.label,
                    fontSize = 16.sp
                ),
                cursorBrush = SolidColor(colors.accent),
                modifier = fieldModifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun FieldTypeSelector(
    current: FieldType,
    allowedTypes: List<FieldType>,
    onTypeChange: (FieldType) -> Unit
) {
    val colors = NameShareTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Change field type",
                    role = Role.DropdownList
                ) { menuExpanded = true }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = current.label,
                color = colors.labelSecondary,
                fontSize = 13.sp,
                lineHeight = 17.sp
            )
            Icon(
                imageVector = NameShareIcons.ChevronLeft,
                contentDescription = null,
                tint = colors.labelSecondary,
                modifier = Modifier.size(12.dp).rotate(-90f)
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            shape = NameShareShapes.Row
        ) {
            allowedTypes.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        menuExpanded = false
                        onTypeChange(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun EditorFieldRow(
    field: CardField,
    allowedTypes: List<FieldType>,
    onTypeChange: (FieldType) -> Unit,
    onValueChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val colors = NameShareTheme.colors
    val keyboardType = when (field.type) {
        FieldType.PHONE, FieldType.WHATSAPP -> KeyboardType.Phone
        FieldType.EMAIL -> KeyboardType.Email
        FieldType.URL, FieldType.DISCORD, FieldType.LINKEDIN -> KeyboardType.Uri
        else -> KeyboardType.Text
    }
    val autofillModifier = when (field.type) {
        FieldType.PHONE, FieldType.WHATSAPP -> Modifier.semantics {
            contentType = ContentType.PhoneNumber
        }
        FieldType.EMAIL -> Modifier.semantics {
            contentType = ContentType.EmailAddress
        }
        else -> Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FieldIcon(field.type)

        Column(modifier = Modifier.weight(1f)) {
            FieldTypeSelector(field.type, allowedTypes, onTypeChange)
            Box(modifier = Modifier.fillMaxWidth()) {
                if (field.value.isEmpty()) {
                    Text(
                        text = field.type.placeholder,
                        color = colors.labelTertiary,
                        fontSize = 16.sp
                    )
                }
                BasicTextField(
                    value = field.value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    textStyle = TextStyle(
                        color = colors.label,
                        fontSize = 16.sp,
                        fontFeatureSettings = if (field.type.isTabular) "tnum" else null
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = autofillModifier.fillMaxWidth()
                )
            }
        }

        RemoveFieldButton(onRemove)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorBirthdayRow(
    field: CardField,
    allowedTypes: List<FieldType>,
    onTypeChange: (FieldType) -> Unit,
    onValueChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val colors = NameShareTheme.colors
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = datePickerState.selectedDateMillis
                    if (millis != null) {
                        val iso = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .toString()
                        onValueChange(iso)
                    }
                    showDatePicker = false
                }) {
                    Text("Set")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FieldIcon(field.type)

        Column(modifier = Modifier.weight(1f)) {
            FieldTypeSelector(field.type, allowedTypes, onTypeChange)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (field.value.isEmpty()) {
                        Text(
                            text = "YYYY-MM-DD",
                            color = colors.labelTertiary,
                            fontSize = 16.sp
                        )
                    }
                    BasicTextField(
                        value = field.value,
                        onValueChange = { raw ->
                            onValueChange(raw.filter { it.isDigit() || it == '-' }.take(10))
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = TextStyle(
                            color = colors.label,
                            fontSize = 16.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        TextAction(
            text = "Pick",
            onClick = { showDatePicker = true },
            fontWeight = FontWeight.Medium
        )
        RemoveFieldButton(onRemove)
    }
}

@Composable
private fun EditorAddressRow(
    field: CardField,
    allowedTypes: List<FieldType>,
    onTypeChange: (FieldType) -> Unit,
    onAddressChange: (StructuredAddress) -> Unit,
    onRemove: () -> Unit
) {
    val colors = NameShareTheme.colors
    val addr = field.address ?: StructuredAddress()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FieldIcon(field.type)
            Column(modifier = Modifier.weight(1f)) {
                FieldTypeSelector(field.type, allowedTypes, onTypeChange)
            }
            RemoveFieldButton(onRemove, modifier = Modifier.offset(x = 10.dp))
        }

        SegmentedControl(
            options = AddressLabel.entries,
            selected = addr.label,
            label = { it.displayName },
            onSelect = { onAddressChange(addr.copy(label = it)) },
            modifier = Modifier.fillMaxWidth(),
            inSheet = true
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactAddressInput(
                placeholder = "Street",
                value = addr.street,
                onValueChange = { onAddressChange(addr.copy(street = it)) }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactAddressInput(
                    placeholder = "City",
                    value = addr.city,
                    onValueChange = { onAddressChange(addr.copy(city = it)) },
                    modifier = Modifier.weight(1f)
                )
                CompactAddressInput(
                    placeholder = "State",
                    value = addr.region,
                    onValueChange = { onAddressChange(addr.copy(region = it)) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactAddressInput(
                    placeholder = "Postal Code",
                    value = addr.postalCode,
                    onValueChange = { onAddressChange(addr.copy(postalCode = it)) },
                    modifier = Modifier.weight(1f)
                )
                CompactAddressInput(
                    placeholder = "Country",
                    value = addr.country,
                    onValueChange = { onAddressChange(addr.copy(country = it)) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CompactAddressInput(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(NameShareShapes.Control)
            .background(colors.fillSubtle)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = colors.labelTertiary,
                fontSize = 15.sp
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            textStyle = TextStyle(
                color = colors.label,
                fontSize = 15.sp
            ),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun RemoveFieldButton(onRemove: () -> Unit, modifier: Modifier = Modifier) {
    CircleIconButton(
        icon = NameShareIcons.Close,
        contentDescription = "Remove field",
        onClick = onRemove,
        modifier = modifier,
        size = 28.dp,
        iconSize = 13.dp,
        tint = NameShareTheme.colors.labelSecondary,
        background = NameShareTheme.colors.fillSubtle
    )
}
