package com.example.nameshareapp.nfc

import com.example.nameshareapp.BuildConfig
import com.example.nameshareapp.data.CardField
import com.example.nameshareapp.data.CardFieldRules
import com.example.nameshareapp.data.CardPayloadType
import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.data.FieldType
import com.example.nameshareapp.data.UserProfile

/**
 * Pure-Kotlin NFC Forum NDEF encoder supporting:
 * - MIME media records (`TNF_MIME_MEDIA`, `text/vcard`) for vCard 3.0 contact cards
 * - Well-known URI records (`TNF_WELL_KNOWN`, `"U"`) for single-link social/URL cards
 * - An optional trailing Android Application Record that opens vCards directly in NameShare
 */
object NdefCodec {
    private const val TNF_WELL_KNOWN = 0x01
    private const val TNF_MIME_MEDIA = 0x02
    private const val TNF_EXTERNAL_TYPE = 0x04
    private const val AAR_TYPE = "android.com:pkg"
    private const val FLAG_MB = 0x80
    private const val FLAG_ME = 0x40
    private const val FLAG_SR = 0x10

    private val URI_PREFIXES = listOf(
        0x01 to "http://www.",
        0x02 to "https://www.",
        0x03 to "http://",
        0x04 to "https://",
        0x05 to "tel:",
        0x06 to "mailto:"
    )

    fun encodeProfileNdefMessage(profile: UserProfile): ByteArray? {
        val vcard = VCardCodec.toVCard30(profile) ?: return null
        return encodeMimeRecordMessage(VCardCodec.MIME_TYPE, vcard.toByteArray(Charsets.UTF_8))
    }

    /**
     * Encodes [card] according to its [CardPayloadType].
     * Returns null if the card has no shareable name/phone/email/URL/photo data.
     *
     * [includeAppRecord] appends an Android Application Record for [packageName] after the vCard,
     * so Android opens NameShare without a chooser. Phones without NameShare are sent to Google
     * Play instead. Link cards never carry it, because they are meant to open in a browser.
     */
    fun encodeCardNdefMessage(
        card: ContactCard?,
        photoThumbBytes: ByteArray? = null,
        includeAppRecord: Boolean = false,
        packageName: String = BuildConfig.APPLICATION_ID
    ): ByteArray? {
        if (card == null || !card.hasShareablePayload()) return null

        return when (card.payloadType) {
            CardPayloadType.VCARD -> {
                val vcard = VCardCodec.toVCard30(card, photoThumbBytes = photoThumbBytes) ?: return null
                encodeMimeRecordMessage(
                    mimeType = VCardCodec.MIME_TYPE,
                    payload = vcard.toByteArray(Charsets.UTF_8),
                    appPackageName = packageName.takeIf { includeAppRecord }
                )
            }
            CardPayloadType.URI -> {
                val uri = resolveCardUri(card) ?: return null
                encodeUriRecordMessage(uri)
            }
        }
    }

    fun resolveCardUri(card: ContactCard): String? {
        val enforced = CardFieldRules.enforcePayloadFieldRules(CardPayloadType.URI, card.fields)
        val first = enforced.firstOrNull { it.value.isNotBlank() } ?: return null
        return resolveFieldUri(first)
    }

    fun resolveFieldUri(field: CardField): String? {
        val raw = field.value.trim()
        if (raw.isEmpty()) return null

        return when (field.type) {
            FieldType.INSTAGRAM -> {
                if (hasScheme(raw)) raw
                else "https://instagram.com/${raw.removePrefix("@").trimStart('/')}"
            }
            FieldType.DISCORD -> {
                if (hasScheme(raw)) raw
                else "https://${raw.trimStart('/')}"
            }
            FieldType.LINKEDIN -> {
                when {
                    hasScheme(raw) -> raw
                    raw.contains('/') -> "https://${raw.trimStart('/')}"
                    else -> "https://linkedin.com/in/${raw.removePrefix("@")}"
                }
            }
            FieldType.WECHAT -> {
                if (hasScheme(raw)) raw
                else "weixin://dl/chat?${raw.removePrefix("@")}"
            }
            FieldType.WHATSAPP -> {
                if (hasScheme(raw)) raw
                else {
                    val digits = raw.filter { it.isDigit() }
                    if (digits.isEmpty()) null else "https://wa.me/$digits"
                }
            }
            FieldType.URL -> {
                if (hasScheme(raw)) raw else "https://$raw"
            }
            FieldType.PHONE -> {
                if (raw.startsWith("tel:", ignoreCase = true)) raw else "tel:$raw"
            }
            FieldType.EMAIL -> {
                if (raw.startsWith("mailto:", ignoreCase = true)) raw else "mailto:$raw"
            }
            FieldType.BIRTHDAY,
            FieldType.ADDRESS -> null
        }
    }

    fun encodeUriRecordMessage(uri: String): ByteArray {
        val clean = uri.trim()
        val matched = URI_PREFIXES.firstOrNull { (_, prefix) ->
            clean.startsWith(prefix, ignoreCase = true)
        }
        val prefixCode = (matched?.first ?: 0x00).toByte()
        val remainder = if (matched != null) clean.substring(matched.second.length) else clean
        val payload = byteArrayOf(prefixCode) + remainder.toByteArray(Charsets.UTF_8)
        return encodeRecord(
            tnf = TNF_WELL_KNOWN,
            typeBytes = byteArrayOf(0x55), // 'U'
            payload = payload
        )
    }

    fun encodeMimeRecordMessage(
        mimeType: String,
        payload: ByteArray,
        appPackageName: String? = null
    ): ByteArray {
        val typeBytes = mimeType.toByteArray(Charsets.US_ASCII)
        require(typeBytes.size <= 255) { "MIME type length exceeds 255 bytes" }
        val mimeRecord = encodeRecord(
            tnf = TNF_MIME_MEDIA,
            typeBytes = typeBytes,
            payload = payload,
            isLast = appPackageName == null
        )
        if (appPackageName == null) return mimeRecord
        return mimeRecord + encodeApplicationRecord(appPackageName)
    }

    /**
     * Produces the same bytes as `NdefRecord.createApplicationRecord`, written out here so this
     * codec stays free of Android classes and runs in JVM unit tests.
     */
    private fun encodeApplicationRecord(packageName: String): ByteArray = encodeRecord(
        tnf = TNF_EXTERNAL_TYPE,
        typeBytes = AAR_TYPE.toByteArray(Charsets.US_ASCII),
        payload = packageName.toByteArray(Charsets.UTF_8),
        isFirst = false
    )

    private fun encodeRecord(
        tnf: Int,
        typeBytes: ByteArray,
        payload: ByteArray,
        isFirst: Boolean = true,
        isLast: Boolean = true
    ): ByteArray {
        val isShortRecord = payload.size <= 255
        val flags = (if (isFirst) FLAG_MB else 0) or
            (if (isLast) FLAG_ME else 0) or
            (if (isShortRecord) FLAG_SR else 0) or
            (tnf and 0x07)
        val headerSize = if (isShortRecord) 3 else 6
        val result = ByteArray(headerSize + typeBytes.size + payload.size)

        var idx = 0
        result[idx++] = flags.toByte()
        result[idx++] = typeBytes.size.toByte()
        if (isShortRecord) {
            result[idx++] = payload.size.toByte()
        } else {
            val len = payload.size
            result[idx++] = ((len ushr 24) and 0xFF).toByte()
            result[idx++] = ((len ushr 16) and 0xFF).toByte()
            result[idx++] = ((len ushr 8) and 0xFF).toByte()
            result[idx++] = (len and 0xFF).toByte()
        }

        typeBytes.copyInto(result, destinationOffset = idx)
        idx += typeBytes.size
        payload.copyInto(result, destinationOffset = idx)
        return result
    }

    /**
     * Wraps an NDEF message with the 2-byte big-endian NLEN header required by NFC Forum Type 4 Tag
     * EF (E104).
     */
    fun buildType4NdefFile(ndefMessage: ByteArray): ByteArray {
        val nlen = ndefMessage.size
        require(nlen <= 0xFFFF) { "NDEF message exceeds 65535 bytes" }
        val file = ByteArray(2 + nlen)
        file[0] = ((nlen ushr 8) and 0xFF).toByte()
        file[1] = (nlen and 0xFF).toByte()
        ndefMessage.copyInto(file, destinationOffset = 2)
        return file
    }

    private fun hasScheme(value: String): Boolean = value.contains("://")
}
