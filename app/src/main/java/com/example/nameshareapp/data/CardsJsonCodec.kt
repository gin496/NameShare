package com.example.nameshareapp.data

/**
 * Pure-Kotlin JSON codec for persisting [ContactCard] lists in DataStore Preferences
 * without requiring extra Gradle plugins or stubbed Android org.json classes in JVM tests.
 */
object CardsJsonCodec {

    fun encode(cards: List<ContactCard>): String {
        val sb = StringBuilder()
        sb.append('[')
        cards.forEachIndexed { i, card ->
            if (i > 0) sb.append(',')
            sb.append('{')
            appendStringField(sb, "id", card.id, first = true)
            appendStringField(sb, "label", card.label)
            appendStringField(sb, "displayName", card.displayName)
            appendStringField(sb, "subtitle", card.subtitle)
            appendStringField(sb, "tint", card.tint.id)
            appendStringField(sb, "payloadType", card.payloadType.id)
            sb.append(",\"hasPhoto\":").append(card.hasPhoto)
            sb.append(",\"photoVersion\":").append(card.photoVersion)
            sb.append(",\"fields\":[")
            card.fields.forEachIndexed { j, field ->
                if (j > 0) sb.append(',')
                sb.append('{')
                appendStringField(sb, "id", field.id, first = true)
                appendStringField(sb, "type", field.type.id)
                appendStringField(sb, "value", field.value)
                val addr = field.address
                if (addr != null) {
                    sb.append(",\"address\":{")
                    appendStringField(sb, "label", addr.label.id, first = true)
                    appendStringField(sb, "street", addr.street)
                    appendStringField(sb, "city", addr.city)
                    appendStringField(sb, "region", addr.region)
                    appendStringField(sb, "postalCode", addr.postalCode)
                    appendStringField(sb, "country", addr.country)
                    sb.append('}')
                }
                sb.append('}')
            }
            sb.append("]}")
        }
        sb.append(']')
        return sb.toString()
    }

    /** Encodes "no default card" as an empty string, which is distinct from a missing value. */
    fun encodeDefaultCardId(cardId: String?): String = cardId.orEmpty()

    /**
     * Returns the default card id, or null if background sharing is off. A missing [stored] value
     * means the user never chose, so the first card is used. An id that matches no card yields
     * null, so that no other card is shared by surprise.
     */
    fun decodeDefaultCardId(stored: String?, cards: List<ContactCard>): String? {
        if (stored == null) return cards.firstOrNull()?.id
        return cards.firstOrNull { it.id == stored }?.id
    }

    fun decode(json: String?): List<ContactCard> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val parsed = JsonParser(json).parseValue()
            val array = parsed as? List<*> ?: return emptyList()
            array.mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val payloadType = CardPayloadType.fromId(map["payloadType"] as? String)
                val rawFields = (map["fields"] as? List<*>)?.mapNotNull { fItem ->
                    val fMap = fItem as? Map<*, *> ?: return@mapNotNull null
                    val addrMap = fMap["address"] as? Map<*, *>
                    val address = addrMap?.let {
                        StructuredAddress(
                            label = AddressLabel.fromId(it["label"] as? String),
                            street = (it["street"] as? String).orEmpty(),
                            city = (it["city"] as? String).orEmpty(),
                            region = (it["region"] as? String).orEmpty(),
                            postalCode = (it["postalCode"] as? String).orEmpty(),
                            country = (it["country"] as? String).orEmpty()
                        )
                    }
                    CardField(
                        id = (fMap["id"] as? String).orEmpty().ifBlank { newId("f") },
                        type = FieldType.fromId(fMap["type"] as? String),
                        value = (fMap["value"] as? String).orEmpty(),
                        address = address
                    )
                }.orEmpty()

                val enforcedFields = CardFieldRules.enforcePayloadFieldRules(payloadType, rawFields)
                val photoVersion = (map["photoVersion"] as? Number)?.toLong() ?: 0L

                ContactCard(
                    id = (map["id"] as? String).orEmpty().ifBlank { newId("card") },
                    label = (map["label"] as? String).orEmpty(),
                    displayName = (map["displayName"] as? String).orEmpty(),
                    subtitle = (map["subtitle"] as? String).orEmpty(),
                    tint = CardTint.fromId(map["tint"] as? String),
                    payloadType = payloadType,
                    fields = enforcedFields,
                    hasPhoto = (map["hasPhoto"] as? Boolean) ?: false,
                    photoVersion = photoVersion
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun appendStringField(sb: StringBuilder, key: String, value: String, first: Boolean = false) {
        if (!first) sb.append(',')
        sb.append('"').append(escapeJson(key)).append("\":\"")
        sb.append(escapeJson(value)).append('"')
    }

    private fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    private class JsonParser(private val input: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val ch = input[pos]) {
                '[' -> parseArray()
                '{' -> parseObject()
                '"' -> parseString()
                't' -> expectLiteral("true", true)
                'f' -> expectLiteral("false", false)
                'n' -> expectLiteral("null", null)
                '-' -> parseNumber()
                else -> if (ch.isDigit()) {
                    parseNumber()
                } else {
                    throw IllegalArgumentException("Unexpected char '$ch' at $pos")
                }
            }
        }

        private fun parseNumber(): Long {
            val start = pos
            if (input[pos] == '-') pos++
            while (pos < input.length && input[pos].isDigit()) pos++
            return input.substring(start, pos).toLong()
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val result = mutableListOf<Any?>()
            skipWhitespace()
            if (pos < input.length && input[pos] == ']') {
                pos++
                return result
            }
            while (pos < input.length) {
                result.add(parseValue())
                skipWhitespace()
                if (pos >= input.length) break
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return result
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated array")
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val result = mutableMapOf<String, Any?>()
            skipWhitespace()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return result
            }
            while (pos < input.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                if (pos >= input.length || input[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' at $pos")
                }
                pos++
                val value = parseValue()
                result[key] = value
                skipWhitespace()
                if (pos >= input.length) break
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return result
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated object")
        }

        private fun parseString(): String {
            if (input[pos] != '"') throw IllegalArgumentException("Expected '\"' at $pos")
            pos++
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = input[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                if (pos + 4 > input.length) throw IllegalArgumentException("Bad unicode escape")
                                val hex = input.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun expectLiteral(literal: String, value: Any?): Any? {
            if (!input.startsWith(literal, pos)) {
                throw IllegalArgumentException("Expected '$literal' at $pos")
            }
            pos += literal.length
            return value
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) {
                pos++
            }
        }
    }
}
