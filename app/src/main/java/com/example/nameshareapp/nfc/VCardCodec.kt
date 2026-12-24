package com.example.nameshareapp.nfc

import com.example.nameshareapp.data.AddressLabel
import com.example.nameshareapp.data.CardFieldRules
import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.data.FieldType
import com.example.nameshareapp.data.StructuredAddress
import com.example.nameshareapp.data.UserProfile

data class ReceivedContact(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val title: String = "",
    val url: String = "",
    val birthday: String = "",
    val addresses: List<StructuredAddress> = emptyList(),
    val photoBytes: ByteArray? = null,
    val photoToken: String = "",
    val rawVCard: String = ""
)

object VCardCodec {
    const val MIME_TYPE = "text/vcard"
    private const val CRLF = "\r\n"
    private const val MAX_FIELD_CHARS = 200
    private const val FOLD_WIDTH = 75

    /**
     * Formats [profile] as a standard vCard 3.0 string.
     * Returns null when all profile fields are blank so callers never emit a dummy fallback contact.
     */
    fun toVCard30(profile: UserProfile): String? {
        val cleanName = sanitizeSingleLine(profile.name).take(MAX_FIELD_CHARS)
        val cleanPhone = sanitizeSingleLine(profile.phone).take(MAX_FIELD_CHARS)
        val cleanEmail = sanitizeSingleLine(profile.email).take(MAX_FIELD_CHARS)

        if (cleanName.isBlank() && cleanPhone.isBlank() && cleanEmail.isBlank()) {
            return null
        }

        val displayName = cleanName
            .ifBlank { cleanPhone }
            .ifBlank { cleanEmail }

        val structuredName = formatStructuredName(displayName)

        return buildString {
            append("BEGIN:VCARD").append(CRLF)
            append("VERSION:3.0").append(CRLF)
            append("N:").append(structuredName).append(CRLF)
            append("FN:").append(escapeValue(displayName)).append(CRLF)
            if (cleanPhone.isNotBlank()) {
                append("TEL;TYPE=CELL:").append(cleanPhone).append(CRLF)
            }
            if (cleanEmail.isNotBlank()) {
                append("EMAIL;TYPE=INTERNET:").append(cleanEmail).append(CRLF)
            }
            append("END:VCARD").append(CRLF)
        }
    }

    /**
     * Formats [card] as a standard RFC 2426 vCard 3.0 string.
     * Includes BDAY, ADR;TYPE=<HOME|WORK|OTHER>, folded PHOTO;ENCODING=b;TYPE=JPEG,
     * and X-NAMESHARE-TOKEN when [photoThumbBytes] is supplied.
     */
    fun toVCard30(card: ContactCard, photoThumbBytes: ByteArray? = null): String? {
        val cleanName = sanitizeSingleLine(card.displayName).take(MAX_FIELD_CHARS)
        val cleanSubtitle = sanitizeSingleLine(card.subtitle).take(MAX_FIELD_CHARS)
        val nonBlankFields = card.fields.filter { it.hasContent() }
        val hasPhotoBytes = photoThumbBytes != null && photoThumbBytes.isNotEmpty()

        if (cleanName.isBlank() && nonBlankFields.isEmpty() && !hasPhotoBytes) {
            return null
        }

        val fallbackLabel = nonBlankFields.firstOrNull()?.displayValue().orEmpty()
        val displayName = cleanName.ifBlank { fallbackLabel }.ifBlank { card.label.trim() }
        if (displayName.isBlank() && !hasPhotoBytes) return null

        val effectiveDisplayName = displayName.ifBlank { "Photo Contact" }
        val structuredName = formatStructuredName(effectiveDisplayName)

        return buildString {
            append("BEGIN:VCARD").append(CRLF)
            append("VERSION:3.0").append(CRLF)
            append("N:").append(structuredName).append(CRLF)
            append("FN:").append(escapeValue(effectiveDisplayName)).append(CRLF)
            if (cleanSubtitle.isNotBlank()) {
                append("TITLE:").append(escapeValue(cleanSubtitle)).append(CRLF)
            }
            for (field in nonBlankFields) {
                val cleanValue = sanitizeSingleLine(field.value).take(MAX_FIELD_CHARS)
                when (field.type) {
                    FieldType.PHONE -> append("TEL;TYPE=CELL:").append(cleanValue).append(CRLF)
                    FieldType.EMAIL -> append("EMAIL;TYPE=INTERNET:").append(cleanValue).append(CRLF)
                    FieldType.BIRTHDAY -> {
                        if (CardFieldRules.isValidIsoDate(cleanValue)) {
                            append("BDAY:").append(cleanValue).append(CRLF)
                        }
                    }
                    FieldType.ADDRESS -> {
                        val addr = field.address?.cleaned()
                        if (addr != null && !addr.isBlank()) {
                            append("ADR;TYPE=").append(addr.label.id).append(":;;")
                                .append(escapeValue(addr.street)).append(';')
                                .append(escapeValue(addr.city)).append(';')
                                .append(escapeValue(addr.region)).append(';')
                                .append(escapeValue(addr.postalCode)).append(';')
                                .append(escapeValue(addr.country))
                                .append(CRLF)
                        }
                    }
                    FieldType.WHATSAPP,
                    FieldType.INSTAGRAM,
                    FieldType.DISCORD,
                    FieldType.LINKEDIN,
                    FieldType.URL -> {
                        val url = NdefCodec.resolveFieldUri(field.copy(value = cleanValue))
                        if (!url.isNullOrBlank()) {
                            append("URL:").append(url).append(CRLF)
                        }
                    }
                    FieldType.WECHAT -> {
                        append("NOTE:").append(escapeValue("WeChat: $cleanValue")).append(CRLF)
                    }
                }
            }
            if (hasPhotoBytes && photoThumbBytes != null) {
                append("X-NAMESHARE-TOKEN:").append(sanitizeSingleLine(card.id)).append(CRLF)
                val base64 = Base64Codec.encode(photoThumbBytes)
                append(foldLine("PHOTO;ENCODING=b;TYPE=JPEG:$base64")).append(CRLF)
            }
            append("END:VCARD").append(CRLF)
        }
    }

    /**
     * Folds a content line per RFC 2426 (max 75 octets per line, continuation lines begin with
     * a single ASCII space after CRLF).
     */
    internal fun foldLine(line: String, width: Int = FOLD_WIDTH): String {
        if (line.length <= width) return line
        val sb = StringBuilder(line.length + (line.length / width) * 3)
        var offset = 0
        var first = true
        while (offset < line.length) {
            val maxChunk = if (first) width else (width - 1)
            val end = minOf(offset + maxChunk, line.length)
            if (!first) {
                sb.append(CRLF).append(' ')
            }
            sb.append(line, offset, end)
            offset = end
            first = false
        }
        return sb.toString()
    }

    fun parseVCard(rawVCard: String): ReceivedContact {
        val unfolded = unfoldLines(rawVCard)
        var fullName = ""
        var structuredNameFallback = ""
        var phone = ""
        var email = ""
        var title = ""
        var url = ""
        var birthday = ""
        val addresses = mutableListOf<StructuredAddress>()
        var photoBytes: ByteArray? = null
        var photoToken = ""

        for (line in unfolded.lineSequence()) {
            val colonIndex = line.indexOf(':')
            if (colonIndex <= 0) continue

            val propertyHeader = line.substring(0, colonIndex).uppercase()
            val propertyName = propertyHeader.substringBefore(';')
            val rawValue = line.substring(colonIndex + 1).trim()
            if (rawValue.isEmpty()) continue

            when (propertyName) {
                "FN" -> if (fullName.isEmpty()) {
                    fullName = unescapeValue(rawValue)
                }
                "N" -> if (structuredNameFallback.isEmpty()) {
                    structuredNameFallback = parseStructuredName(rawValue)
                }
                "TITLE" -> if (title.isEmpty()) {
                    title = unescapeValue(rawValue)
                }
                "TEL" -> if (phone.isEmpty()) {
                    phone = unescapeValue(rawValue)
                }
                "EMAIL" -> if (email.isEmpty()) {
                    email = unescapeValue(rawValue)
                }
                "URL" -> if (url.isEmpty()) {
                    url = unescapeValue(rawValue)
                }
                "BDAY" -> if (birthday.isEmpty()) {
                    birthday = rawValue.take(10)
                }
                "ADR" -> {
                    val label = parseAddressLabel(propertyHeader)
                    val addr = parseAddressValue(label, rawValue)
                    if (!addr.isBlank()) {
                        addresses.add(addr)
                    }
                }
                "PHOTO" -> if (photoBytes == null) {
                    photoBytes = Base64Codec.decode(rawValue)
                }
                "X-NAMESHARE-TOKEN" -> if (photoToken.isEmpty()) {
                    photoToken = rawValue
                }
            }
        }

        return ReceivedContact(
            name = fullName.ifBlank { structuredNameFallback },
            phone = phone,
            email = email,
            title = title,
            url = url,
            birthday = birthday,
            addresses = addresses,
            photoBytes = photoBytes,
            photoToken = photoToken,
            rawVCard = rawVCard
        )
    }

    private fun parseAddressLabel(propertyHeader: String): AddressLabel {
        return when {
            propertyHeader.contains("WORK") -> AddressLabel.WORK
            propertyHeader.contains("OTHER") -> AddressLabel.OTHER
            else -> AddressLabel.HOME
        }
    }

    private fun parseAddressValue(label: AddressLabel, rawValue: String): StructuredAddress {
        // ADR format: PO Box;Extended;Street;City;Region;Postal Code;Country
        val parts = splitUnescapedSemicolons(rawValue)
        return StructuredAddress(
            label = label,
            street = parts.getOrNull(2).orEmpty().trim(),
            city = parts.getOrNull(3).orEmpty().trim(),
            region = parts.getOrNull(4).orEmpty().trim(),
            postalCode = parts.getOrNull(5).orEmpty().trim(),
            country = parts.getOrNull(6).orEmpty().trim()
        )
    }

    private fun formatStructuredName(displayName: String): String {
        val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> ";;;;"
            parts.size == 1 -> ";${escapeValue(parts[0])};;;"
            else -> {
                val family = escapeValue(parts.last())
                val given = escapeValue(parts.dropLast(1).joinToString(" "))
                "$family;$given;;;"
            }
        }
    }

    private fun parseStructuredName(rawN: String): String {
        val components = splitUnescapedSemicolons(rawN)
        val family = components.getOrNull(0).orEmpty().trim()
        val given = components.getOrNull(1).orEmpty().trim()
        val additional = components.getOrNull(2).orEmpty().trim()
        return listOf(given, additional, family)
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    private fun splitUnescapedSemicolons(input: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        for (ch in input) {
            if (escaped) {
                current.append(ch)
                escaped = false
            } else if (ch == '\\') {
                current.append(ch)
                escaped = true
            } else if (ch == ';') {
                result.add(unescapeValue(current.toString()))
                current.clear()
            } else {
                current.append(ch)
            }
        }
        result.add(unescapeValue(current.toString()))
        return result
    }

    private fun unfoldLines(raw: String): String {
        return raw
            .replace("\r\n ", "")
            .replace("\r\n\t", "")
            .replace("\n ", "")
            .replace("\n\t", "")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
    }

    private fun sanitizeSingleLine(value: String): String {
        return value.replace('\r', ' ').replace('\n', ' ').trim()
    }

    private fun escapeValue(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace(";", "\\;")
            .replace(",", "\\,")
    }

    private fun unescapeValue(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    '\\', ',', ';' -> sb.append(next)
                    else -> sb.append(next)
                }
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString().trim()
    }
}

/**
 * Pure-Kotlin RFC 4648 Base64 codec (no Android framework stubs in JVM unit tests).
 */
internal object Base64Codec {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val DECODE_TABLE = IntArray(128) { -1 }.apply {
        ALPHABET.forEachIndexed { idx, ch -> this[ch.code] = idx }
    }

    fun encode(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(ALPHABET[(triple ushr 18) and 0x3F])
            sb.append(ALPHABET[(triple ushr 12) and 0x3F])
            sb.append(if (hasB1) ALPHABET[(triple ushr 6) and 0x3F] else '=')
            sb.append(if (hasB2) ALPHABET[triple and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }

    fun decode(input: String): ByteArray? {
        val clean = buildString(input.length) {
            for (ch in input) {
                if (!ch.isWhitespace()) append(ch)
            }
        }
        if (clean.isEmpty()) return null
        val out = ArrayList<Byte>((clean.length * 3) / 4)
        var buffer = 0
        var bitsCollected = 0
        for (ch in clean) {
            if (ch == '=') break
            val code = if (ch.code in 0..127) DECODE_TABLE[ch.code] else -1
            if (code < 0) return null
            buffer = (buffer shl 6) or code
            bitsCollected += 6
            if (bitsCollected >= 8) {
                bitsCollected -= 8
                out.add(((buffer ushr bitsCollected) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }
}
