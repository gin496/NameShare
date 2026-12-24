package com.example.nameshareapp.data

import java.util.UUID

enum class CardTint(val id: String, val displayName: String) {
    SLATE("slate", "Warm Stone"),
    SAGE("sage", "Soft Sage"),
    SAND("sand", "Muted Sand"),
    SKY("sky", "Powder Mist"),
    GRAPHITE("graphite", "Soft Lavender-Gray");

    companion object {
        fun fromId(id: String?): CardTint =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SLATE
    }
}

enum class AddressLabel(val id: String, val displayName: String) {
    HOME("HOME", "Home"),
    WORK("WORK", "Work"),
    OTHER("OTHER", "Other");

    companion object {
        fun fromId(id: String?): AddressLabel =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: HOME
    }
}

data class StructuredAddress(
    val label: AddressLabel = AddressLabel.HOME,
    val street: String = "",
    val city: String = "",
    val region: String = "",
    val postalCode: String = "",
    val country: String = ""
) {
    fun isBlank(): Boolean =
        street.isBlank() &&
            city.isBlank() &&
            region.isBlank() &&
            postalCode.isBlank() &&
            country.isBlank()

    fun cleaned(): StructuredAddress = copy(
        street = street.trim(),
        city = city.trim(),
        region = region.trim(),
        postalCode = postalCode.trim(),
        country = country.trim()
    )

    fun toDisplayString(): String = listOf(street, city, region, postalCode, country)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(", ")
}

enum class FieldType(
    val id: String,
    val label: String,
    val placeholder: String,
    val isTabular: Boolean = false
) {
    PHONE("phone", "Phone", "+60 12-555 0100", isTabular = true),
    EMAIL("email", "Email", "name@example.com"),
    INSTAGRAM("instagram", "Instagram", "@username"),
    DISCORD("discord", "Discord Server", "discord.gg/invite"),
    LINKEDIN("linkedin", "LinkedIn", "linkedin.com/in/handle"),
    WECHAT("wechat", "WeChat", "wechat_id"),
    WHATSAPP("whatsapp", "WhatsApp", "+60 12-555 0100", isTabular = true),
    URL("url", "Custom URL", "example.com"),
    BIRTHDAY("birthday", "Birthday", "YYYY-MM-DD", isTabular = true),
    ADDRESS("address", "Address", "Street address");

    val isUriCapable: Boolean
        get() = this != PHONE && this != EMAIL && this != BIRTHDAY && this != ADDRESS

    val isVCardOnly: Boolean
        get() = this == BIRTHDAY || this == ADDRESS

    companion object {
        fun fromId(id: String?): FieldType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: URL

        fun availableFor(payloadType: CardPayloadType): List<FieldType> = when (payloadType) {
            CardPayloadType.VCARD -> entries
            CardPayloadType.URI -> entries.filter { it.isUriCapable }
        }
    }
}

enum class CardPayloadType(val id: String, val label: String) {
    VCARD("vcard", "Contact"),
    URI("uri", "Link");

    companion object {
        fun fromId(id: String?): CardPayloadType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: VCARD
    }
}

data class CardField(
    val id: String = newId("f"),
    val type: FieldType,
    val value: String = "",
    val address: StructuredAddress? = null
) {
    fun hasContent(): Boolean = if (type == FieldType.ADDRESS) {
        address != null && !address.isBlank()
    } else {
        value.isNotBlank()
    }

    fun displayValue(): String = if (type == FieldType.ADDRESS) {
        address?.toDisplayString().orEmpty()
    } else {
        value
    }
}

/**
 * Enforces the hard 1-link cap on [CardPayloadType.URI] cards while keeping
 * [CardPayloadType.VCARD] cards unlimited across all field types.
 */
object CardFieldRules {
    const val MAX_URI_FIELDS = 1
    private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun enforcePayloadFieldRules(
        payloadType: CardPayloadType,
        fields: List<CardField>
    ): List<CardField> = when (payloadType) {
        CardPayloadType.VCARD -> fields
        CardPayloadType.URI -> fields
            .filter { it.type.isUriCapable }
            .take(MAX_URI_FIELDS)
    }

    fun canAddField(payloadType: CardPayloadType, currentFields: List<CardField>): Boolean =
        when (payloadType) {
            CardPayloadType.VCARD -> true
            CardPayloadType.URI -> currentFields.size < MAX_URI_FIELDS
        }

    fun isValidIsoDate(value: String): Boolean {
        val trimmed = value.trim()
        if (!ISO_DATE_REGEX.matches(trimmed)) return false
        val month = trimmed.substring(5, 7).toIntOrNull() ?: return false
        val day = trimmed.substring(8, 10).toIntOrNull() ?: return false
        return month in 1..12 && day in 1..31
    }
}

data class ContactCard(
    val id: String = newId("card"),
    val label: String,
    val displayName: String,
    val subtitle: String = "",
    val tint: CardTint = CardTint.SLATE,
    val payloadType: CardPayloadType = CardPayloadType.VCARD,
    val fields: List<CardField> = emptyList(),
    val hasPhoto: Boolean = false,
    val photoVersion: Long = 0L
) {
    /**
     * Returns true only when the card carries real user data to transmit over NFC.
     * Prevents broadcasting empty or dummy fallback contacts.
     */
    fun hasShareablePayload(): Boolean {
        val effectiveFields = CardFieldRules.enforcePayloadFieldRules(payloadType, fields)
        val nonBlankFields = effectiveFields.filter { it.hasContent() }
        return when (payloadType) {
            CardPayloadType.VCARD -> displayName.isNotBlank() || nonBlankFields.isNotEmpty() || hasPhoto
            CardPayloadType.URI -> nonBlankFields.any { it.type.isUriCapable }
        }
    }

    fun primaryPhone(): String =
        fields.firstOrNull { it.type == FieldType.PHONE && it.value.isNotBlank() }?.value.orEmpty()

    fun primaryEmail(): String =
        fields.firstOrNull { it.type == FieldType.EMAIL && it.value.isNotBlank() }?.value.orEmpty()

    fun initials(): String {
        val trimmed = displayName.trim()
        if (trimmed.isEmpty()) return "NS"
        val parts = trimmed.split(Regex("[\\s._-]+")).filter { it.isNotEmpty() }
        return if (parts.size >= 2) {
            "${parts[0].first()}${parts[1].first()}".uppercase()
        } else {
            trimmed.take(2).uppercase()
        }
    }
}

data class WalletState(
    val cards: List<ContactCard> = emptyList(),
    /** Card shared in the background, or null while background sharing is off. */
    val defaultCardId: String? = null,
    val temporaryOverrideCardId: String? = null,
    val allowOnLockscreen: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val darkMode: Boolean = true,
    val directOpenInApp: Boolean = false
) {
    val defaultCard: ContactCard?
        get() = cards.firstOrNull { it.id == defaultCardId }

    val activeOverrideCard: ContactCard?
        get() {
            val overrideId = temporaryOverrideCardId ?: return null
            if (overrideId == defaultCard?.id) return null
            return cards.firstOrNull { it.id == overrideId }
        }

    val activeBroadcastCard: ContactCard?
        get() = activeOverrideCard ?: defaultCard

    val isOverrideActive: Boolean
        get() = activeOverrideCard != null
}

fun newId(prefix: String = "id"): String = "$prefix-${UUID.randomUUID().toString().take(8)}"

object SampleCards {
    fun defaults(): List<ContactCard> = listOf(
        ContactCard(
            id = "card-personal",
            label = "Personal",
            displayName = "Maya Lin",
            subtitle = "Product Designer, Kuala Lumpur",
            tint = CardTint.SLATE,
            payloadType = CardPayloadType.VCARD,
            fields = listOf(
                CardField(id = "p1", type = FieldType.PHONE, value = "+60 12-555 0148"),
                CardField(id = "p2", type = FieldType.EMAIL, value = "maya.lin@example.com"),
                CardField(id = "p3", type = FieldType.WHATSAPP, value = "+60 12-555 0148")
            )
        ),
        ContactCard(
            id = "card-work",
            label = "Work & Network",
            displayName = "Maya Lin",
            subtitle = "Staff Interaction Designer, Meridian",
            tint = CardTint.SAGE,
            payloadType = CardPayloadType.VCARD,
            fields = listOf(
                CardField(id = "w1", type = FieldType.LINKEDIN, value = "linkedin.com/in/mayalin-design"),
                CardField(id = "w2", type = FieldType.EMAIL, value = "maya@meridian.example"),
                CardField(id = "w3", type = FieldType.WHATSAPP, value = "+60 12-555 0192"),
                CardField(id = "w4", type = FieldType.URL, value = "meridian.example/maya")
            )
        ),
        ContactCard(
            id = "card-social",
            label = "Social & Community",
            displayName = "maya.builds",
            subtitle = "Keyboards, prototyping & indie games",
            tint = CardTint.SAND,
            payloadType = CardPayloadType.URI,
            fields = listOf(
                CardField(id = "s1", type = FieldType.INSTAGRAM, value = "@maya.builds")
            )
        )
    )
}
