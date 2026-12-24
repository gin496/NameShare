package com.example.nameshareapp

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.example.nameshareapp.data.AddressLabel
import com.example.nameshareapp.data.CardField
import com.example.nameshareapp.data.CardFieldRules
import com.example.nameshareapp.data.CardPayloadType
import com.example.nameshareapp.data.CardTint
import com.example.nameshareapp.data.CardsJsonCodec
import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.data.FieldType
import com.example.nameshareapp.data.PhotoCropSpec
import com.example.nameshareapp.data.ProfileRepository
import com.example.nameshareapp.data.SampleCards
import com.example.nameshareapp.data.SquareCropRect
import com.example.nameshareapp.data.StructuredAddress
import com.example.nameshareapp.data.UserProfile
import com.example.nameshareapp.data.WalletState
import com.example.nameshareapp.data.DecodeSize
import com.example.nameshareapp.data.THUMB_MAX_BYTES
import com.example.nameshareapp.data.THUMB_SIZE
import com.example.nameshareapp.data.calculateDecodeSize
import com.example.nameshareapp.data.calculateSquareCropRect
import com.example.nameshareapp.data.encodeThumbUnderBudget
import com.example.nameshareapp.nfc.ApduTransferState
import com.example.nameshareapp.nfc.NdefCodec
import com.example.nameshareapp.nfc.Type4TagApduHandler
import com.example.nameshareapp.nfc.Type4TagReader
import com.example.nameshareapp.nfc.VCardCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NfcHceProtocolTest {

    private fun hex(vararg bytes: Int): ByteArray = bytes.map { it.toByte() }.toByteArray()

    @Test
    fun `full Type 4 Tag handshake with chunked READ BINARY returns valid NDEF vCard`() {
        val profile = UserProfile(
            name = "Jane Doe",
            phone = "+1-555-0199",
            email = "jane.doe@example.com",
            allowOnLockscreen = false
        )
        val handler = Type4TagApduHandler()

        val selectAid = hex(
            0x00, 0xA4, 0x04, 0x00, 0x07,
            0xD2, 0x76, 0x00, 0x00, 0x85, 0x01, 0x01, 0x00
        )
        assertArrayEquals(
            Type4TagApduHandler.SW_OK,
            handler.processCommand(selectAid, profile, isDeviceLocked = false)
        )

        val selectCc = hex(0x00, 0xA4, 0x00, 0x0C, 0x02, 0xE1, 0x03)
        assertArrayEquals(
            Type4TagApduHandler.SW_OK,
            handler.processCommand(selectCc, profile, isDeviceLocked = false)
        )

        val readCc = hex(0x00, 0xB0, 0x00, 0x00, 0x0F)
        val ccResp = handler.processCommand(readCc, profile, isDeviceLocked = false)
        assertArrayEquals(
            Type4TagApduHandler.CC_FILE_BYTES + Type4TagApduHandler.SW_OK,
            ccResp
        )

        val selectNdef = hex(0x00, 0xA4, 0x00, 0x0C, 0x02, 0xE1, 0x04)
        assertArrayEquals(
            Type4TagApduHandler.SW_OK,
            handler.processCommand(selectNdef, profile, isDeviceLocked = false)
        )

        val readLenResp = handler.processCommand(
            hex(0x00, 0xB0, 0x00, 0x00, 0x02),
            profile,
            isDeviceLocked = false
        )
        assertEquals(4, readLenResp.size)
        val nlen = ((readLenResp[0].toInt() and 0xFF) shl 8) or (readLenResp[1].toInt() and 0xFF)
        assertTrue(nlen in 50..1022)

        val ndefBytes = ByteArray(nlen)
        var offset = 2
        var copied = 0
        val maxLe = 0xFF
        while (copied < nlen) {
            val chunkToRead = minOf(maxLe, nlen - copied)
            val chunkResp = handler.processCommand(
                hex(0x00, 0xB0, (offset ushr 8) and 0xFF, offset and 0xFF, chunkToRead),
                profile,
                isDeviceLocked = false
            )
            assertEquals(chunkToRead + 2, chunkResp.size)
            assertEquals(0x90.toByte(), chunkResp[chunkToRead])
            assertEquals(0x00.toByte(), chunkResp[chunkToRead + 1])
            chunkResp.copyInto(ndefBytes, destinationOffset = copied, startIndex = 0, endIndex = chunkToRead)
            offset += chunkToRead
            copied += chunkToRead
        }

        assertEquals(0xD2.toByte(), ndefBytes[0])
        assertEquals(10.toByte(), ndefBytes[1])
        val payloadLen = ndefBytes[2].toInt() and 0xFF
        val mime = ndefBytes.copyOfRange(3, 13).toString(Charsets.US_ASCII)
        assertEquals("text/vcard", mime)

        val vcard = ndefBytes.copyOfRange(13, 13 + payloadLen).toString(Charsets.UTF_8)
        assertTrue(vcard.startsWith("BEGIN:VCARD\r\nVERSION:3.0\r\n"))
        assertTrue(vcard.endsWith("END:VCARD\r\n"))

        val parsed = VCardCodec.parseVCard(vcard)
        assertEquals("Jane Doe", parsed.name)
        assertEquals("+1-555-0199", parsed.phone)
        assertEquals("jane.doe@example.com", parsed.email)
    }

    @Test
    fun `empty profile and empty card return 69 82 instead of fallback contact`() {
        val handler = Type4TagApduHandler()
        val selectAid = hex(
            0x00, 0xA4, 0x04, 0x00, 0x07,
            0xD2, 0x76, 0x00, 0x00, 0x85, 0x01, 0x01, 0x00
        )

        assertNull(VCardCodec.toVCard30(UserProfile()))
        assertArrayEquals(
            Type4TagApduHandler.SW_SECURITY_NOT_SATISFIED,
            handler.processCommand(selectAid, UserProfile(), isDeviceLocked = false)
        )

        val emptyCard = ContactCard(label = "Empty", displayName = "   ", fields = emptyList())
        assertNull(VCardCodec.toVCard30(emptyCard))
        assertArrayEquals(
            Type4TagApduHandler.SW_SECURITY_NOT_SATISFIED,
            handler.processCommand(selectAid, emptyCard, allowOnLockscreen = true, isDeviceLocked = false)
        )
        assertArrayEquals(
            Type4TagApduHandler.SW_SECURITY_NOT_SATISFIED,
            handler.processCommand(selectAid, null, allowOnLockscreen = true, isDeviceLocked = false)
        )
    }

    @Test
    fun `URI card encodes Instagram handle as NDEF well-known URI record`() {
        val card = ContactCard(
            label = "Social",
            displayName = "maya.builds",
            tint = CardTint.SAND,
            payloadType = CardPayloadType.URI,
            fields = listOf(CardField(type = FieldType.INSTAGRAM, value = "@maya.builds"))
        )

        val ndef = NdefCodec.encodeCardNdefMessage(card)!!
        // MB=1, ME=1, SR=1, TNF=0x01 -> 0xD1, typeLen=1, type='U' (0x55)
        assertEquals(0xD1.toByte(), ndef[0])
        assertEquals(1.toByte(), ndef[1])
        val payloadLen = ndef[2].toInt() and 0xFF
        assertEquals(0x55.toByte(), ndef[3])
        // Prefix code 0x04 = "https://"
        assertEquals(0x04.toByte(), ndef[4])
        val remainder = ndef.copyOfRange(5, 4 + payloadLen).toString(Charsets.UTF_8)
        assertEquals("instagram.com/maya.builds", remainder)
    }

    @Test
    fun `CardsJsonCodec round-trips sample cards and escaped characters`() {
        val samples = SampleCards.defaults() + ContactCard(
            id = "card-custom",
            label = "Quotes \" & \\ Slash",
            displayName = "O'Connor, Jr.",
            subtitle = "Line1\nLine2",
            tint = CardTint.GRAPHITE,
            payloadType = CardPayloadType.URI,
            fields = listOf(CardField(id = "u1", type = FieldType.DISCORD, value = "discord.gg/test"))
        )

        val encoded = CardsJsonCodec.encode(samples)
        val decoded = CardsJsonCodec.decode(encoded)
        assertEquals(samples.size, decoded.size)
        assertEquals(samples, decoded)
    }

    @Test
    fun `lockscreen locked and disallowed returns 69 82 immediately`() {
        val handler = Type4TagApduHandler()
        val lockedDisallowed = UserProfile(name = "Alice", allowOnLockscreen = false)
        val selectAid = hex(
            0x00, 0xA4, 0x04, 0x00, 0x07,
            0xD2, 0x76, 0x00, 0x00, 0x85, 0x01, 0x01, 0x00
        )

        val resp = handler.processCommand(selectAid, lockedDisallowed, isDeviceLocked = true)
        assertArrayEquals(Type4TagApduHandler.SW_SECURITY_NOT_SATISFIED, resp)
    }

    @Test
    fun `lockscreen locked and allowed serves SELECT AID and NDEF`() {
        val handler = Type4TagApduHandler()
        val lockedAllowed = UserProfile(name = "Alice", allowOnLockscreen = true)
        val selectAid = hex(
            0x00, 0xA4, 0x04, 0x00, 0x07,
            0xD2, 0x76, 0x00, 0x00, 0x85, 0x01, 0x01
        )

        val resp = handler.processCommand(selectAid, lockedAllowed, isDeviceLocked = true)
        assertArrayEquals(Type4TagApduHandler.SW_OK, resp)
    }

    @Test
    fun `NdefCodec encodes long payloads without SR flag`() {
        val payload = ByteArray(300) { 'A'.code.toByte() }
        val ndef = NdefCodec.encodeMimeRecordMessage("text/vcard", payload)
        assertEquals(0xC2.toByte(), ndef[0])
        assertEquals(10.toByte(), ndef[1])
        assertEquals(0x00.toByte(), ndef[2])
        assertEquals(0x00.toByte(), ndef[3])
        assertEquals(0x01.toByte(), ndef[4])
        assertEquals(0x2C.toByte(), ndef[5])
        assertEquals(6 + 10 + 300, ndef.size)
    }

    @Test
    fun `VCardCodec parses folded lines, TITLE, URL, and escaped characters`() {
        val raw = "BEGIN:VCARD\r\n" +
            "VERSION:3.0\r\n" +
            "N:O'Connor\\;Jr.;Anne\\, Marie;;;\r\n" +
            "TITLE:Staff Designer\r\n" +
            "TEL;TYPE=CELL,VOICE:+44 20 7946\r\n 0958\r\n" +
            "EMAIL;TYPE=INTERNET:anne@example.org\r\n" +
            "URL:https://example.org/anne\r\n" +
            "END:VCARD\r\n"

        val parsed = VCardCodec.parseVCard(raw)
        assertEquals("Anne, Marie O'Connor;Jr.", parsed.name)
        assertEquals("Staff Designer", parsed.title)
        assertEquals("+44 20 79460958", parsed.phone)
        assertEquals("anne@example.org", parsed.email)
        assertEquals("https://example.org/anne", parsed.url)
    }

    @Test
    fun `transfer completion fires only on final NDEF chunk and resets on SELECT AID and deactivate`() {
        val card = SampleCards.defaults().first()
        val handler = Type4TagApduHandler()
        val selectAid = hex(
            0x00, 0xA4, 0x04, 0x00, 0x07,
            0xD2, 0x76, 0x00, 0x00, 0x85, 0x01, 0x01, 0x00
        )
        val selectCc = hex(0x00, 0xA4, 0x00, 0x0C, 0x02, 0xE1, 0x03)
        val readCc = hex(0x00, 0xB0, 0x00, 0x00, 0x0F)
        val selectNdef = hex(0x00, 0xA4, 0x00, 0x0C, 0x02, 0xE1, 0x04)

        val aidRes = handler.processCommandWithStatus(selectAid, card, allowOnLockscreen = false, isDeviceLocked = false)
        assertEquals(ApduTransferState.IDLE, aidRes.transferState)
        assertFalse(aidRes.justCompleted)

        handler.processCommandWithStatus(selectCc, card, allowOnLockscreen = false, isDeviceLocked = false)
        val ccRes = handler.processCommandWithStatus(readCc, card, allowOnLockscreen = false, isDeviceLocked = false)
        assertFalse(ccRes.justCompleted)
        assertFalse(handler.isTransferCompleted())

        val ndefSel = handler.processCommandWithStatus(selectNdef, card, allowOnLockscreen = false, isDeviceLocked = false)
        assertEquals(ApduTransferState.SENDING, ndefSel.transferState)
        assertFalse(ndefSel.justCompleted)

        // Read 2-byte NLEN header only -> must NOT mark completed
        val lenRes = handler.processCommandWithStatus(
            hex(0x00, 0xB0, 0x00, 0x00, 0x02),
            card,
            allowOnLockscreen = false,
            isDeviceLocked = false
        )
        val nlen = ((lenRes.response[0].toInt() and 0xFF) shl 8) or (lenRes.response[1].toInt() and 0xFF)
        assertEquals(ApduTransferState.SENDING, lenRes.transferState)
        assertFalse(lenRes.justCompleted)
        assertFalse(handler.isTransferCompleted())

        // Read in small chunks: readers may request less than MLe
        var offset = 2
        var completedCount = 0
        while (offset < 2 + nlen) {
            val remaining = (2 + nlen) - offset
            val chunkLen = minOf(0x3B, remaining)
            val isFinalChunk = offset + chunkLen >= 2 + nlen
            val res = handler.processCommandWithStatus(
                hex(0x00, 0xB0, (offset ushr 8) and 0xFF, offset and 0xFF, chunkLen),
                card,
                allowOnLockscreen = false,
                isDeviceLocked = false
            )
            if (isFinalChunk) {
                assertTrue(res.justCompleted)
                assertEquals(ApduTransferState.COMPLETED, res.transferState)
                assertEquals(nlen, res.payloadByteCount)
                completedCount++
            } else {
                assertFalse(res.justCompleted)
                assertEquals(ApduTransferState.SENDING, res.transferState)
            }
            offset += chunkLen
        }
        assertEquals(1, completedCount)
        assertTrue(handler.isTransferCompleted())

        // Extra trailing READ BINARY in same session should NOT double-fire justCompleted
        val repeatFinal = handler.processCommandWithStatus(
            hex(0x00, 0xB0, 0x00, 0x00, 0x02),
            card,
            allowOnLockscreen = false,
            isDeviceLocked = false
        )
        assertFalse(repeatFinal.justCompleted)
        assertEquals(ApduTransferState.COMPLETED, repeatFinal.transferState)

        // New SELECT AID resets completion flag
        val reselect = handler.processCommandWithStatus(selectAid, card, allowOnLockscreen = false, isDeviceLocked = false)
        assertEquals(ApduTransferState.IDLE, reselect.transferState)
        assertFalse(handler.isTransferCompleted())

        // Complete once more, then verify reset() (onDeactivated) clears completion
        handler.processCommandWithStatus(selectNdef, card, allowOnLockscreen = false, isDeviceLocked = false)
        val fullRead = handler.processCommandWithStatus(
            hex(0x00, 0xB0, 0x00, 0x00, 0x00), // Le=0x00 -> 256 bytes
            card,
            allowOnLockscreen = false,
            isDeviceLocked = false
        )
        assertTrue(fullRead.justCompleted == (256 >= 2 + nlen))
        handler.reset()
        assertFalse(handler.isTransferCompleted())
    }

    @Test
    fun `URI card enforces hard limit of 1 link and excludes vCard-only fields`() {
        val mixedFields = listOf(
            CardField(id = "f1", type = FieldType.PHONE, value = "+15551234"),
            CardField(id = "f2", type = FieldType.BIRTHDAY, value = "1995-04-12"),
            CardField(
                id = "f3",
                type = FieldType.ADDRESS,
                address = StructuredAddress(AddressLabel.HOME, street = "1 Main St", city = "KL")
            ),
            CardField(id = "f4", type = FieldType.INSTAGRAM, value = "@first"),
            CardField(id = "f5", type = FieldType.DISCORD, value = "discord.gg/second")
        )

        val enforcedUri = CardFieldRules.enforcePayloadFieldRules(CardPayloadType.URI, mixedFields)
        assertEquals(1, enforcedUri.size)
        assertEquals(FieldType.INSTAGRAM, enforcedUri.first().type)
        assertEquals("@first", enforcedUri.first().value)
        assertFalse(CardFieldRules.canAddField(CardPayloadType.URI, enforcedUri))
        assertTrue(CardFieldRules.canAddField(CardPayloadType.URI, emptyList()))

        // VCARD retains all fields with no cap
        val enforcedVCard = CardFieldRules.enforcePayloadFieldRules(CardPayloadType.VCARD, mixedFields)
        assertEquals(mixedFields.size, enforcedVCard.size)
        assertTrue(CardFieldRules.canAddField(CardPayloadType.VCARD, enforcedVCard))

        val availableUri = FieldType.availableFor(CardPayloadType.URI)
        assertFalse(FieldType.BIRTHDAY in availableUri)
        assertFalse(FieldType.ADDRESS in availableUri)
        assertFalse(FieldType.PHONE in availableUri)
        assertFalse(FieldType.EMAIL in availableUri)
    }

    @Test
    fun `BDAY and ADR with RFC 2426 escaping round-trip cleanly`() {
        val homeAddress = StructuredAddress(
            label = AddressLabel.HOME,
            street = "123 Jalan Ampang, Suite 4; West\\North",
            city = "Kuala Lumpur",
            region = "WP",
            postalCode = "50450",
            country = "Malaysia"
        )
        val card = ContactCard(
            id = "card-bday-adr",
            label = "Personal",
            displayName = "Maya Lin",
            payloadType = CardPayloadType.VCARD,
            fields = listOf(
                CardField(id = "b1", type = FieldType.BIRTHDAY, value = "1990-01-15"),
                CardField(id = "a1", type = FieldType.ADDRESS, address = homeAddress)
            )
        )

        val vcard = VCardCodec.toVCard30(card)!!
        assertTrue(vcard.contains("BDAY:1990-01-15\r\n"))
        assertTrue(
            vcard.contains(
                "ADR;TYPE=HOME:;;123 Jalan Ampang\\, Suite 4\\; West\\\\North;Kuala Lumpur;WP;50450;Malaysia\r\n"
            )
        )

        val parsed = VCardCodec.parseVCard(vcard)
        assertEquals("1990-01-15", parsed.birthday)
        assertEquals(1, parsed.addresses.size)
        assertEquals(homeAddress, parsed.addresses.first())

        // Verify CardsJsonCodec preserves birthday, address, and photo metadata
        val withPhotoMeta = card.copy(hasPhoto = true, photoVersion = 123456789L)
        val decoded = CardsJsonCodec.decode(CardsJsonCodec.encode(listOf(withPhotoMeta)))
        assertEquals(listOf(withPhotoMeta), decoded)
    }

    @Test
    fun `PHOTO at the 3,500 byte cap folds at 75 octets and reads back in 255-byte chunks`() {
        // 3,500 bytes -> 4,668 Base64 chars
        val fakeThumb = ByteArray(THUMB_MAX_BYTES) { idx -> ((idx * 37) and 0xFF).toByte() }
        val card = ContactCard(
            id = "card-photo-1",
            label = "Photo Card",
            displayName = "Maya Lin",
            payloadType = CardPayloadType.VCARD,
            hasPhoto = true,
            fields = listOf(CardField(id = "p1", type = FieldType.PHONE, value = "+60 12-555 0148"))
        )

        // Check CC max NDEF file size is 0x7FFF (32,767 bytes)
        assertEquals(0x7F.toByte(), Type4TagApduHandler.CC_FILE_BYTES[11])
        assertEquals(0xFF.toByte(), Type4TagApduHandler.CC_FILE_BYTES[12])

        val vcard = VCardCodec.toVCard30(card, photoThumbBytes = fakeThumb)!!
        assertTrue(vcard.contains("X-NAMESHARE-TOKEN:card-photo-1\r\n"))
        assertTrue(vcard.contains("PHOTO;ENCODING=b;TYPE=JPEG:"))
        // Every folded line must be <= 75 octets
        vcard.split("\r\n").forEach { line ->
            assertTrue("Line exceeded 75 octets (${line.length}): $line", line.length <= 75)
        }

        // Stream the full NDEF file through Type4TagApduHandler in MLe-sized chunks
        val mle = ((Type4TagApduHandler.CC_FILE_BYTES[3].toInt() and 0xFF) shl 8) or
            (Type4TagApduHandler.CC_FILE_BYTES[4].toInt() and 0xFF)
        assertEquals(0xFF, mle)
        val handler = Type4TagApduHandler()
        val selectAid = hex(0x00, 0xA4, 0x04, 0x00, 0x07, 0xD2, 0x76, 0x00, 0x00, 0x85, 0x01, 0x01, 0x00)
        val selectNdef = hex(0x00, 0xA4, 0x00, 0x0C, 0x02, 0xE1, 0x04)

        handler.processCommandWithStatus(selectAid, card, allowOnLockscreen = true, isDeviceLocked = false, photoThumbBytes = fakeThumb)
        handler.processCommandWithStatus(selectNdef, card, allowOnLockscreen = true, isDeviceLocked = false, photoThumbBytes = fakeThumb)

        val lenRes = handler.processCommandWithStatus(
            hex(0x00, 0xB0, 0x00, 0x00, 0x02),
            card,
            allowOnLockscreen = true,
            isDeviceLocked = false,
            photoThumbBytes = fakeThumb
        )
        val nlen = ((lenRes.response[0].toInt() and 0xFF) shl 8) or (lenRes.response[1].toInt() and 0xFF)
        assertTrue("Expected NDEF payload near 5 KB, got $nlen", nlen in 4_700..5_200)

        val assembled = ByteArray(nlen)
        var offset = 2
        var copied = 0
        var completions = 0
        var reads = 0
        while (copied < nlen) {
            val chunk = minOf(mle, nlen - copied)
            reads++
            val res = handler.processCommandWithStatus(
                hex(0x00, 0xB0, (offset ushr 8) and 0xFF, offset and 0xFF, chunk),
                card,
                allowOnLockscreen = true,
                isDeviceLocked = false,
                photoThumbBytes = fakeThumb
            )
            res.response.copyInto(assembled, destinationOffset = copied, startIndex = 0, endIndex = chunk)
            if (res.justCompleted) completions++
            offset += chunk
            copied += chunk
        }
        assertEquals(1, completions)
        assertTrue("Expected at most 21 reads, got $reads", reads <= 21)
        assertTrue(handler.isTransferCompleted())

        // Long NDEF MIME header (SR = 0 -> 0xC2, 1-byte typeLen=10, 4-byte payloadLen, "text/vcard")
        assertEquals(0xC2.toByte(), assembled[0])
        assertEquals(10.toByte(), assembled[1])
        val payloadLen = ((assembled[2].toInt() and 0xFF) shl 24) or
            ((assembled[3].toInt() and 0xFF) shl 16) or
            ((assembled[4].toInt() and 0xFF) shl 8) or
            (assembled[5].toInt() and 0xFF)
        val extractedVCard = assembled.copyOfRange(16, 16 + payloadLen).toString(Charsets.UTF_8)
        val parsed = VCardCodec.parseVCard(extractedVCard)
        assertEquals("card-photo-1", parsed.photoToken)
        assertArrayEquals(fakeThumb, parsed.photoBytes)
    }

    @Test
    fun `calculateSquareCropRect handles portrait, landscape, zoom, and edge clamping`() {
        // Portrait 1000x2000 centered at zoom 1f -> 1000x1000 starting at (0, 500)
        assertEquals(
            SquareCropRect(left = 0, top = 500, size = 1000),
            calculateSquareCropRect(1000, 2000, PhotoCropSpec(zoom = 1f, centerX = 0.5f, centerY = 0.5f))
        )

        // Landscape 2400x1200 centered at zoom 1f -> 1200x1200 starting at (600, 0)
        assertEquals(
            SquareCropRect(left = 600, top = 0, size = 1200),
            calculateSquareCropRect(2400, 1200, PhotoCropSpec(zoom = 1f, centerX = 0.5f, centerY = 0.5f))
        )

        // Zoomed-in 2f on 1000x2000 -> cropSize = 500, centered at (500, 1000) -> (250, 750)
        assertEquals(
            SquareCropRect(left = 250, top = 750, size = 500),
            calculateSquareCropRect(1000, 2000, PhotoCropSpec(zoom = 2f, centerX = 0.5f, centerY = 0.5f))
        )

        // Edge-clamped top-left (negative/0 center) -> (0, 0)
        assertEquals(
            SquareCropRect(left = 0, top = 0, size = 500),
            calculateSquareCropRect(1000, 2000, PhotoCropSpec(zoom = 2f, centerX = -0.2f, centerY = 0f))
        )

        // Edge-clamped bottom-right (1.0/1.5 center) -> (500, 1500)
        assertEquals(
            SquareCropRect(left = 500, top = 1500, size = 500),
            calculateSquareCropRect(1000, 2000, PhotoCropSpec(zoom = 2f, centerX = 1.5f, centerY = 1f))
        )

        // Zoom > 4f clamped to 4f; zoom < 1f clamped to 1f
        assertEquals(
            SquareCropRect(left = 375, top = 875, size = 250),
            calculateSquareCropRect(1000, 2000, PhotoCropSpec(zoom = 10f, centerX = 0.5f, centerY = 0.5f))
        )
        assertEquals(
            SquareCropRect(left = 0, top = 500, size = 1000),
            calculateSquareCropRect(1000, 2000, PhotoCropSpec(zoom = 0.5f, centerX = 0.5f, centerY = 0.5f))
        )
    }

    private class Record(val flags: Int, val type: String, val payload: ByteArray) {
        val isFirst get() = flags and 0x80 != 0
        val isLast get() = flags and 0x40 != 0
        val tnf get() = flags and 0x07
    }

    /** Independent NDEF parser, so encoder mistakes are not mirrored by the test. */
    private fun parseRecords(message: ByteArray): List<Record> {
        val records = mutableListOf<Record>()
        var i = 0
        while (i < message.size) {
            val flags = message[i++].toInt() and 0xFF
            val typeLen = message[i++].toInt() and 0xFF
            var payloadLen = 0
            repeat(if (flags and 0x10 != 0) 1 else 4) {
                payloadLen = (payloadLen shl 8) or (message[i++].toInt() and 0xFF)
            }
            val type = message.copyOfRange(i, i + typeLen).toString(Charsets.US_ASCII)
            i += typeLen
            records += Record(flags, type, message.copyOfRange(i, i + payloadLen))
            i += payloadLen
        }
        assertEquals(message.size, i)
        return records
    }

    @Test
    fun `capability container advertises 255 byte reads`() {
        assertArrayEquals(
            hex(0x00, 0x0F, 0x20, 0x00, 0xFF, 0x00, 0xFF, 0x04, 0x06, 0xE1, 0x04, 0x7F, 0xFF, 0x00, 0x00),
            Type4TagApduHandler.CC_FILE_BYTES
        )
    }

    @Test
    fun `app record is appended after the vCard only when enabled`() {
        val card = SampleCards.defaults().first { it.payloadType == CardPayloadType.VCARD }

        val single = parseRecords(NdefCodec.encodeCardNdefMessage(card)!!)
        assertEquals(1, single.size)
        assertEquals("text/vcard", single[0].type)
        assertTrue(single[0].isFirst && single[0].isLast)

        // Both the short (SR) and long MIME record forms
        for (thumb in listOf(null, ByteArray(THUMB_MAX_BYTES))) {
            val both = parseRecords(
                NdefCodec.encodeCardNdefMessage(card, photoThumbBytes = thumb, includeAppRecord = true)!!
            )
            assertEquals(2, both.size)
            assertEquals(0x02, both[0].tnf)
            assertEquals("text/vcard", both[0].type)
            assertTrue(both[0].isFirst && !both[0].isLast)
            assertEquals(0x04, both[1].tnf)
            assertEquals("android.com:pkg", both[1].type)
            assertEquals("io.github.gin496.nameshare", both[1].payload.toString(Charsets.UTF_8))
            assertTrue(!both[1].isFirst && both[1].isLast)
        }
    }

    @Test
    fun `link cards never carry an app record`() {
        val card = ContactCard(
            label = "Social",
            displayName = "maya",
            payloadType = CardPayloadType.URI,
            fields = listOf(CardField(type = FieldType.INSTAGRAM, value = "@maya"))
        )
        assertEquals(1, parseRecords(NdefCodec.encodeCardNdefMessage(card, includeAppRecord = true)!!).size)
    }

    @Test
    fun `thumbnail encoder lowers quality then size until within 3500 bytes`() {
        assertEquals(3_500, THUMB_MAX_BYTES)
        assertEquals(128, THUMB_SIZE)

        val attempts = mutableListOf<Pair<Int, Int>>()
        val easy = encodeThumbUnderBudget { edge, quality ->
            attempts += edge to quality
            ByteArray(quality * 60)
        }
        assertTrue(easy.size <= THUMB_MAX_BYTES)
        assertTrue(attempts.size > 1)
        assertTrue(attempts.all { it.first == THUMB_SIZE })

        // Too detailed for 128 px at any quality
        val noisy = encodeThumbUnderBudget { edge, quality -> ByteArray(edge * edge * (quality + 20) / 100) }
        assertTrue(noisy.size <= THUMB_MAX_BYTES)
    }

    @Test
    fun `decode size caps the longest edge at 2048 and never upscales`() {
        assertEquals(DecodeSize(2048, 1536), calculateDecodeSize(8160, 6120, 2048))
        assertEquals(DecodeSize(1536, 2048), calculateDecodeSize(3072, 4096, 2048))
        assertEquals(DecodeSize(800, 600), calculateDecodeSize(800, 600, 2048))
        assertEquals(DecodeSize(2048, 1), calculateDecodeSize(20_000, 2, 2048))
    }

    @Test
    fun `Type4TagReader reads back what the HCE handler serves`() {
        val card = SampleCards.defaults().first { it.payloadType == CardPayloadType.VCARD }.copy(hasPhoto = true)
        val thumb = ByteArray(THUMB_MAX_BYTES) { (it * 31).toByte() }
        val handler = Type4TagApduHandler()
        var apdus = 0

        val message = Type4TagReader.readNdefMessage { apdu ->
            apdus++
            handler.processCommand(
                apdu,
                card,
                allowOnLockscreen = false,
                isDeviceLocked = false,
                photoThumbBytes = thumb,
                includeAppRecord = true
            )
        }

        assertArrayEquals(
            NdefCodec.encodeCardNdefMessage(card, photoThumbBytes = thumb, includeAppRecord = true),
            message
        )
        assertTrue(handler.isTransferCompleted())
        assertTrue("Expected at most 26 APDUs, got $apdus", apdus <= 26)

        // A sender that refuses to share yields null instead of an exception
        assertNull(Type4TagReader.readNdefMessage { Type4TagApduHandler.SW_SECURITY_NOT_SATISFIED })
    }

    /** In-memory store. Two repositories on one instance behave like an app restart. */
    private class FakeDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }

    @Test
    fun `turning the default card off persists across restarts`() = runBlocking {
        val store = FakeDataStore()
        val repo = ProfileRepository(store)
        val first = repo.getWalletState().cards.first()
        assertEquals("A new install shares the first card", first.id, repo.getWalletState().defaultCardId)

        repo.setDefaultCard(null)

        val restarted = ProfileRepository(store).getWalletState()
        assertNull(restarted.defaultCardId)
        assertNull(restarted.defaultCard)
        assertNull(restarted.activeBroadcastCard)
        assertTrue(restarted.cards.isNotEmpty())
    }

    @Test
    fun `only one card is default at a time and an override works without a default`() = runBlocking {
        val repo = ProfileRepository(FakeDataStore())
        val (first, second) = repo.getWalletState().cards
        repo.setDefaultCard(null)

        repo.setTemporaryOverrideCard(first.id)
        assertEquals(first.id, repo.getWalletState().activeBroadcastCard?.id)
        assertNull(repo.getWalletState().defaultCard)
        repo.setTemporaryOverrideCard(null)
        assertNull(repo.getWalletState().activeBroadcastCard)

        repo.setDefaultCard(first.id)
        repo.setDefaultCard(second.id)
        assertEquals(second.id, repo.getWalletState().defaultCardId)
    }

    @Test
    fun `sole default card can be turned off from the editor and stays off on later saves`() = runBlocking {
        val repo = ProfileRepository(FakeDataStore())
        val cards = repo.getWalletState().cards
        val only = cards.first()
        repo.deleteCards(cards.drop(1).map { it.id }.toSet())
        assertEquals(only.id, repo.getWalletState().defaultCardId)

        repo.saveCard(only, setAsDefault = false)
        assertNull(repo.getWalletState().defaultCardId)

        repo.saveCard(only.copy(label = "Renamed"), setAsDefault = false)
        repo.saveCard(only.copy(id = "card-new"), setAsDefault = false)
        assertNull(repo.getWalletState().defaultCardId)

        repo.saveCard(only, setAsDefault = true)
        repo.saveCard(only.copy(id = "card-new"), setAsDefault = false)
        assertEquals("Saving another card keeps the default", only.id, repo.getWalletState().defaultCardId)
    }

    @Test
    fun `deleting the default card leaves no default`() = runBlocking {
        val repo = ProfileRepository(FakeDataStore())
        val (first, second) = repo.getWalletState().cards

        repo.deleteCards(setOf(second.id))
        assertEquals(first.id, repo.getWalletState().defaultCardId)

        repo.deleteCards(setOf(first.id))
        val wallet = repo.getWalletState()
        assertTrue(wallet.cards.isNotEmpty())
        assertNull(wallet.defaultCardId)
    }

    @Test
    fun `default card id codec tells never chosen from switched off`() {
        val cards = SampleCards.defaults()
        assertEquals(cards.first().id, CardsJsonCodec.decodeDefaultCardId(null, cards))
        assertNull(CardsJsonCodec.decodeDefaultCardId(CardsJsonCodec.encodeDefaultCardId(null), cards))
        assertEquals(
            cards[1].id,
            CardsJsonCodec.decodeDefaultCardId(CardsJsonCodec.encodeDefaultCardId(cards[1].id), cards)
        )
        assertNull(CardsJsonCodec.decodeDefaultCardId("deleted-card", cards))
        assertNull(CardsJsonCodec.decodeDefaultCardId(null, emptyList()))
    }

    @Test
    fun `every command returns 69 82 when no card is active`() {
        val wallet = WalletState(cards = SampleCards.defaults(), defaultCardId = null)
        val handler = Type4TagApduHandler()
        val commands = listOf(
            hex(0x00, 0xA4, 0x04, 0x00, 0x07, 0xD2, 0x76, 0x00, 0x00, 0x85, 0x01, 0x01, 0x00),
            hex(0x00, 0xA4, 0x00, 0x0C, 0x02, 0xE1, 0x03),
            hex(0x00, 0xA4, 0x00, 0x0C, 0x02, 0xE1, 0x04),
            hex(0x00, 0xB0, 0x00, 0x00, 0xFF)
        )
        for (command in commands) {
            assertArrayEquals(
                hex(0x69, 0x82),
                handler.processCommand(
                    command,
                    wallet.activeBroadcastCard,
                    allowOnLockscreen = true,
                    isDeviceLocked = false
                )
            )
        }
    }
}
