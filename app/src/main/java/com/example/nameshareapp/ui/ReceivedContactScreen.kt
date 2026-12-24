package com.example.nameshareapp.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nameshareapp.data.CardTint
import com.example.nameshareapp.data.StructuredAddress
import com.example.nameshareapp.nfc.NearbyPhotoTransferManager
import com.example.nameshareapp.nfc.ReceivedContact
import com.example.nameshareapp.ui.components.GroupedCard
import com.example.nameshareapp.ui.components.HairlineDivider
import com.example.nameshareapp.ui.components.NameShareIcons
import com.example.nameshareapp.ui.components.PhotoBytesAvatar
import com.example.nameshareapp.ui.components.PillButton
import com.example.nameshareapp.ui.components.PillStyle
import com.example.nameshareapp.ui.components.TextAction
import com.example.nameshareapp.ui.components.rememberNearbyPermissions
import com.example.nameshareapp.ui.theme.NameShareTheme

@Composable
fun ReceivedContactScreen(
    contact: ReceivedContact,
    onSaveToContacts: (ReceivedContact) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NameShareTheme.colors
    val context = LocalContext.current

    val nearbyPermissions = rememberNearbyPermissions()
    // Senders only include a token when the card has a photo
    val hasRemotePhoto = contact.photoToken.isNotBlank()

    var activePhotoBytes by remember(contact.photoToken, contact.rawVCard) {
        mutableStateOf(contact.photoBytes)
    }
    var photoStatus by remember(contact.photoToken, contact.rawVCard) {
        mutableStateOf<String?>(null)
    }
    var upgradedToFullRes by remember(contact.photoToken, contact.rawVCard) {
        mutableStateOf(false)
    }

    // Pull full-res 1080 px JPEG offline via Nearby Connections when token & permissions are present
    LaunchedEffect(contact.photoToken, nearbyPermissions.granted) {
        if (!hasRemotePhoto || upgradedToFullRes || !nearbyPermissions.granted) return@LaunchedEffect
        photoStatus = "Getting the full-size photo…"
        NearbyPhotoTransferManager.startDiscoveryAndReceive(
            context = context,
            token = contact.photoToken,
            onHighResReceived = { highResBytes ->
                activePhotoBytes = highResBytes
                upgradedToFullRes = true
            },
            onFinished = {
                photoStatus = if (upgradedToFullRes) "Full-size photo received" else null
            }
        )
    }

    DisposableEffect(contact.photoToken) {
        onDispose {
            if (contact.photoToken.isNotBlank()) {
                NearbyPhotoTransferManager.stopDiscovery(context)
            }
        }
    }

    val initials = contact.name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.let { parts ->
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "NS"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgSystem)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = 28.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PhotoBytesAvatar(
            photoBytes = activePhotoBytes,
            initials = initials,
            tint = CardTint.SKY,
            size = 112.dp,
            fontSize = 36.sp
        )

        if (!photoStatus.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = photoStatus.orEmpty(),
                color = colors.labelSecondary,
                fontSize = 13.sp
            )
        }

        if (hasRemotePhoto && !nearbyPermissions.granted) {
            Spacer(modifier = Modifier.height(8.dp))
            TextAction(text = "Get Full-Size Photo", onClick = nearbyPermissions.request)
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = contact.name.ifBlank { "Shared Contact" },
            style = MaterialTheme.typography.displaySmall,
            color = colors.label,
            textAlign = TextAlign.Center
        )
        if (contact.title.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = contact.title,
                color = colors.labelSecondary,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        val fields = listOf(
            "Phone" to contact.phone,
            "Email" to contact.email,
            "Link" to contact.url,
            "Birthday" to contact.birthday
        ).filter { it.second.isNotBlank() }
        if (fields.isNotEmpty() || contact.addresses.isNotEmpty()) {
            GroupedCard {
                fields.forEachIndexed { index, (label, value) ->
                    if (index > 0) HairlineDivider()
                    ContactFieldRow(label = label, value = value)
                }
                contact.addresses.forEachIndexed { index, address ->
                    if (index > 0 || fields.isNotEmpty()) HairlineDivider()
                    ClickableAddressRow(
                        address = address,
                        onClick = { openAddressInMaps(context, address) }
                    )
                }
            }
        }
    }

    PillButton(
        text = "Save to Contacts",
        onClick = { onSaveToContacts(contact.copy(photoBytes = activePhotoBytes)) },
        style = PillStyle.PRIMARY,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(4.dp))
    TextAction(
        text = "Not Now",
        onClick = onBack,
        modifier = Modifier.fillMaxWidth(),
        fontWeight = FontWeight.Normal
    )
    Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun ContactFieldRow(label: String, value: String) {
    val colors = NameShareTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            color = colors.labelSecondary,
            fontSize = 13.sp,
            lineHeight = 17.sp
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = value,
            color = colors.label,
            fontSize = 16.sp,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun ClickableAddressRow(
    address: StructuredAddress,
    onClick: () -> Unit
) {
    val colors = NameShareTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = "${address.label.displayName} Address",
                color = colors.labelSecondary,
                fontSize = 13.sp,
            lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = address.toDisplayString(),
                color = colors.label,
                fontSize = 16.sp
            )
            Text(
                text = "Open in Maps",
                color = colors.accentText,
                fontSize = 13.sp,
            lineHeight = 17.sp
            )
        }
        Icon(
            imageVector = NameShareIcons.MapPin,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun openAddressInMaps(context: Context, address: StructuredAddress) {
    val formatted = address.toDisplayString()
    if (formatted.isBlank()) return
    val encoded = Uri.encode(formatted)
    val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded"))
    try {
        context.startActivity(geoIntent)
    } catch (_: ActivityNotFoundException) {
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")
        )
        runCatching { context.startActivity(webIntent) }
    }
}
