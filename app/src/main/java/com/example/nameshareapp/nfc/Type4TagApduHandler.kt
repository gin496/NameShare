package com.example.nameshareapp.nfc

import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.data.UserProfile

enum class ApduTransferState {
    IDLE,
    SENDING,
    COMPLETED
}

data class TransferEvent(
    val cardLabel: String,
    val payloadByteCount: Int,
    val timestampMs: Long
)

data class ApduResult(
    val response: ByteArray,
    val transferState: ApduTransferState = ApduTransferState.IDLE,
    val payloadByteCount: Int = 0,
    val justCompleted: Boolean = false
)

/**
 * Pure-Kotlin state machine implementing the NFC Forum Type 4 Tag HCE protocol:
 * - SELECT NDEF Application AID (D2760000850101)
 * - SELECT CC File (E103) + READ BINARY
 * - SELECT NDEF File (E104) + chunked READ BINARY
 * - Real transfer-completion detection once READ BINARY reaches `offset + le >= (2 + ndefPayload.size)`
 * - Lockscreen and empty-payload security enforcement (returns 69 82 when locked and disallowed,
 *   or when the active card has no shareable data)
 */
class Type4TagApduHandler {

    private enum class SelectedFile {
        NONE,
        CC,
        NDEF
    }

    private var selectedFile = SelectedFile.NONE
    private var activeNdefFile: ByteArray? = null
    private var activeNdefPayloadSize: Int = 0
    private var transferCompleted: Boolean = false

    fun reset() {
        selectedFile = SelectedFile.NONE
        activeNdefFile = null
        activeNdefPayloadSize = 0
        transferCompleted = false
    }

    fun isTransferCompleted(): Boolean = transferCompleted

    fun processCommandWithStatus(
        commandApdu: ByteArray,
        card: ContactCard?,
        allowOnLockscreen: Boolean,
        isDeviceLocked: Boolean,
        photoThumbBytes: ByteArray? = null,
        includeAppRecord: Boolean = false
    ): ApduResult {
        if (commandApdu.size < 4) {
            return ApduResult(SW_UNKNOWN)
        }

        if (isDeviceLocked && !allowOnLockscreen) {
            return ApduResult(SW_SECURITY_NOT_SATISFIED)
        }

        val ndefMessage = NdefCodec.encodeCardNdefMessage(
            card = card,
            photoThumbBytes = photoThumbBytes,
            includeAppRecord = includeAppRecord
        ) ?: return ApduResult(SW_SECURITY_NOT_SATISFIED)

        return dispatch(commandApdu) { ndefMessage }
    }

    fun processCommand(
        commandApdu: ByteArray,
        card: ContactCard?,
        allowOnLockscreen: Boolean,
        isDeviceLocked: Boolean,
        photoThumbBytes: ByteArray? = null,
        includeAppRecord: Boolean = false
    ): ByteArray = processCommandWithStatus(
        commandApdu = commandApdu,
        card = card,
        allowOnLockscreen = allowOnLockscreen,
        isDeviceLocked = isDeviceLocked,
        photoThumbBytes = photoThumbBytes,
        includeAppRecord = includeAppRecord
    ).response

    fun processCommandWithStatus(
        commandApdu: ByteArray,
        profile: UserProfile,
        isDeviceLocked: Boolean
    ): ApduResult {
        if (commandApdu.size < 4) {
            return ApduResult(SW_UNKNOWN)
        }

        if (isDeviceLocked && !profile.allowOnLockscreen) {
            return ApduResult(SW_SECURITY_NOT_SATISFIED)
        }

        val ndefMessage = NdefCodec.encodeProfileNdefMessage(profile)
            ?: return ApduResult(SW_SECURITY_NOT_SATISFIED)

        return dispatch(commandApdu) { ndefMessage }
    }

    fun processCommand(
        commandApdu: ByteArray,
        profile: UserProfile,
        isDeviceLocked: Boolean
    ): ByteArray = processCommandWithStatus(
        commandApdu = commandApdu,
        profile = profile,
        isDeviceLocked = isDeviceLocked
    ).response

    private fun dispatch(commandApdu: ByteArray, ndefMessageProvider: () -> ByteArray): ApduResult {
        val cla = commandApdu[0]
        val ins = commandApdu[1]
        val p1 = commandApdu[2]
        val p2 = commandApdu[3]

        if (cla != CLA_ISO) {
            return ApduResult(SW_CLA_NOT_SUPPORTED)
        }

        return when (ins) {
            INS_SELECT -> handleSelect(commandApdu, p1, p2, ndefMessageProvider)
            INS_READ_BINARY -> handleReadBinary(commandApdu, p1, p2, ndefMessageProvider)
            else -> ApduResult(SW_INS_NOT_SUPPORTED)
        }
    }

    private fun handleSelect(
        apdu: ByteArray,
        p1: Byte,
        p2: Byte,
        ndefMessageProvider: () -> ByteArray
    ): ApduResult {
        // SELECT by DF Name (AID): 00 A4 04 00 07 D2 76 00 00 85 01 01 [00]
        if (p1 == 0x04.toByte() && p2 == 0x00.toByte()) {
            if (apdu.size < 5) return ApduResult(SW_WRONG_LENGTH)
            val lc = apdu[4].toInt() and 0xFF
            val hasValidLength = apdu.size == 5 + lc || apdu.size == 5 + lc + 1
            if (!hasValidLength || 5 + lc > apdu.size) {
                return ApduResult(SW_WRONG_LENGTH)
            }
            val aid = apdu.copyOfRange(5, 5 + lc)
            return if (aid.contentEquals(NDEF_AID)) {
                reset()
                ApduResult(SW_OK, transferState = ApduTransferState.IDLE)
            } else {
                ApduResult(SW_FILE_NOT_FOUND)
            }
        }

        // SELECT EF by File ID: 00 A4 00 0C 02 <FID> [00] (also accept P2=00 for compatibility)
        if (p1 == 0x00.toByte() && (p2 == 0x0C.toByte() || p2 == 0x00.toByte())) {
            if (apdu.size < 5) return ApduResult(SW_WRONG_LENGTH)
            val lc = apdu[4].toInt() and 0xFF
            val hasValidLength = apdu.size == 5 + lc || apdu.size == 5 + lc + 1
            if (!hasValidLength || lc != 2 || 5 + lc > apdu.size) {
                return ApduResult(SW_WRONG_LENGTH)
            }
            val fileId = apdu.copyOfRange(5, 7)
            return when {
                fileId.contentEquals(CC_FILE_ID) -> {
                    selectedFile = SelectedFile.CC
                    activeNdefFile = null
                    activeNdefPayloadSize = 0
                    ApduResult(SW_OK, transferState = ApduTransferState.IDLE)
                }
                fileId.contentEquals(NDEF_FILE_ID) -> {
                    selectedFile = SelectedFile.NDEF
                    val ndefBytes = ndefMessageProvider()
                    activeNdefPayloadSize = ndefBytes.size
                    activeNdefFile = NdefCodec.buildType4NdefFile(ndefBytes)
                    ApduResult(
                        response = SW_OK,
                        transferState = if (transferCompleted) ApduTransferState.COMPLETED else ApduTransferState.SENDING,
                        payloadByteCount = activeNdefPayloadSize
                    )
                }
                else -> ApduResult(SW_FILE_NOT_FOUND)
            }
        }

        return ApduResult(SW_WRONG_P1_P2)
    }

    private fun handleReadBinary(
        apdu: ByteArray,
        p1: Byte,
        p2: Byte,
        ndefMessageProvider: () -> ByteArray
    ): ApduResult {
        val isNdefFile = selectedFile == SelectedFile.NDEF
        val fileBytes = when (selectedFile) {
            SelectedFile.NONE -> return ApduResult(SW_COMMAND_NOT_ALLOWED)
            SelectedFile.CC -> CC_FILE_BYTES
            SelectedFile.NDEF -> activeNdefFile ?: run {
                val ndefBytes = ndefMessageProvider()
                activeNdefPayloadSize = ndefBytes.size
                NdefCodec.buildType4NdefFile(ndefBytes).also { activeNdefFile = it }
            }
        }

        val offset = ((p1.toInt() and 0xFF) shl 8) or (p2.toInt() and 0xFF)
        if (offset > fileBytes.size) {
            return ApduResult(SW_WRONG_P1_P2)
        }

        val le = if (apdu.size >= 5) (apdu[4].toInt() and 0xFF) else 0
        val requestedLen = if (le == 0) 256 else le
        val available = fileBytes.size - offset
        val chunkLen = minOf(requestedLen, available)

        val response = ByteArray(chunkLen + 2)
        if (chunkLen > 0) {
            fileBytes.copyInto(
                response,
                destinationOffset = 0,
                startIndex = offset,
                endIndex = offset + chunkLen
            )
        }
        response[chunkLen] = SW_OK[0]
        response[chunkLen + 1] = SW_OK[1]

        if (!isNdefFile) {
            return ApduResult(response, transferState = ApduTransferState.IDLE)
        }

        val totalNdefFileSize = 2 + activeNdefPayloadSize
        val reachedEnd = offset + requestedLen >= totalNdefFileSize
        val justCompleted = reachedEnd && !transferCompleted
        if (justCompleted) {
            transferCompleted = true
        }

        val state = if (transferCompleted) ApduTransferState.COMPLETED else ApduTransferState.SENDING
        return ApduResult(
            response = response,
            transferState = state,
            payloadByteCount = activeNdefPayloadSize,
            justCompleted = justCompleted
        )
    }

    companion object {
        private const val CLA_ISO: Byte = 0x00
        private const val INS_SELECT: Byte = 0xA4.toByte()
        private const val INS_READ_BINARY: Byte = 0xB0.toByte()

        val NDEF_AID = byteArrayOf(
            0xD2.toByte(), 0x76, 0x00, 0x00, 0x85.toByte(), 0x01, 0x01
        )
        const val NDEF_AID_HEX = "D2760000850101"

        val CC_FILE_ID = byteArrayOf(0xE1.toByte(), 0x03)
        val NDEF_FILE_ID = byteArrayOf(0xE1.toByte(), 0x04)

        // NFC Forum Type 4 Tag Capability Container (15 bytes):
        // CCLEN=000F, Mapping=2.0 (20), MLe=00FF (255), MLc=00FF (255),
        // MLe is the most a reader may request per READ BINARY, so it sets the round-trip count.
        // NDEF TLV=04 06 E104 7FFF (32,767 B max) 00 00
        val CC_FILE_BYTES = byteArrayOf(
            0x00, 0x0F, 0x20, 0x00, 0xFF.toByte(), 0x00, 0xFF.toByte(),
            0x04, 0x06, 0xE1.toByte(), 0x04, 0x7F, 0xFF.toByte(), 0x00, 0x00
        )

        val SW_OK = byteArrayOf(0x90.toByte(), 0x00)
        val SW_WRONG_LENGTH = byteArrayOf(0x67, 0x00)
        val SW_SECURITY_NOT_SATISFIED = byteArrayOf(0x69, 0x82.toByte())
        val SW_COMMAND_NOT_ALLOWED = byteArrayOf(0x69, 0x86.toByte())
        val SW_FILE_NOT_FOUND = byteArrayOf(0x6A, 0x82.toByte())
        val SW_WRONG_P1_P2 = byteArrayOf(0x6B, 0x00)
        val SW_INS_NOT_SUPPORTED = byteArrayOf(0x6D, 0x00)
        val SW_CLA_NOT_SUPPORTED = byteArrayOf(0x6E, 0x00)
        val SW_UNKNOWN = byteArrayOf(0x6F, 0x00)
    }
}

fun ByteArray.toApduHexString(): String = joinToString(" ") { "%02X".format(it) }
