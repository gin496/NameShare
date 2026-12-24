package com.example.nameshareapp.nfc

/**
 * Pure-Kotlin NFC Forum Type 4 Tag reader, the counterpart of [Type4TagApduHandler].
 * Used in Receive mode when the platform's own NDEF check did not return a message.
 */
object Type4TagReader {
    private const val DEFAULT_CHUNK = 0x3B
    private const val MAX_SHORT_LE = 0xFF

    /**
     * Reads the NDEF message through [transceive], which sends one APDU and returns the response.
     * Returns null if the tag is not a readable, non-empty Type 4 NDEF tag.
     */
    fun readNdefMessage(transceive: (ByteArray) -> ByteArray): ByteArray? {
        val aid = Type4TagApduHandler.NDEF_AID
        val selectApp = byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, aid.size.toByte()) + aid + 0x00
        transceive(selectApp).successData() ?: return null

        transceive(selectFile(Type4TagApduHandler.CC_FILE_ID)).successData() ?: return null
        val cc = transceive(readBinary(0, 15)).successData() ?: return null
        if (cc.size < 15) return null
        val chunk = uint16(cc, 3).takeIf { it > 0 }?.coerceAtMost(MAX_SHORT_LE) ?: DEFAULT_CHUNK

        transceive(selectFile(cc.copyOfRange(9, 11))).successData() ?: return null
        val header = transceive(readBinary(0, 2)).successData() ?: return null
        if (header.size < 2) return null
        val length = uint16(header, 0)
        if (length == 0) return null

        val message = ByteArray(length)
        var copied = 0
        while (copied < length) {
            val data = transceive(readBinary(2 + copied, minOf(chunk, length - copied))).successData()
            if (data == null || data.isEmpty()) return null
            val count = minOf(data.size, length - copied)
            data.copyInto(message, destinationOffset = copied, endIndex = count)
            copied += count
        }
        return message
    }

    private fun selectFile(fileId: ByteArray): ByteArray =
        byteArrayOf(0x00, 0xA4.toByte(), 0x00, 0x0C, 0x02) + fileId

    private fun readBinary(offset: Int, length: Int): ByteArray = byteArrayOf(
        0x00,
        0xB0.toByte(),
        ((offset ushr 8) and 0xFF).toByte(),
        (offset and 0xFF).toByte(),
        length.toByte()
    )

    private fun uint16(bytes: ByteArray, index: Int): Int =
        ((bytes[index].toInt() and 0xFF) shl 8) or (bytes[index + 1].toInt() and 0xFF)

    /** Response body when the status word is 90 00, otherwise null. */
    private fun ByteArray.successData(): ByteArray? {
        if (size < 2 || this[size - 2] != 0x90.toByte() || this[size - 1] != 0x00.toByte()) return null
        return copyOf(size - 2)
    }
}
