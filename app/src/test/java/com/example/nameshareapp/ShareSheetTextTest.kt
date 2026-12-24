package com.example.nameshareapp

import com.example.nameshareapp.data.CardField
import com.example.nameshareapp.data.ContactCard
import com.example.nameshareapp.data.FieldType
import com.example.nameshareapp.ui.components.fieldSummary
import com.example.nameshareapp.ui.components.payloadMetadata
import org.junit.Assert.assertEquals
import org.junit.Test

class ShareSheetTextTest {

    private fun card(vararg types: FieldType) = ContactCard(
        label = "Personal",
        displayName = "Maya",
        fields = types.map { CardField(type = it, value = "x") }
    )

    @Test
    fun `summary names three kinds of field and counts the rest`() {
        assertEquals("Name only", fieldSummary(card()))
        assertEquals("Phone, Email", fieldSummary(card(FieldType.PHONE, FieldType.PHONE, FieldType.EMAIL)))
        assertEquals(
            "Phone, Email, WhatsApp +4 more",
            fieldSummary(
                card(
                    FieldType.PHONE, FieldType.EMAIL, FieldType.WHATSAPP, FieldType.INSTAGRAM,
                    FieldType.LINKEDIN, FieldType.WECHAT, FieldType.BIRTHDAY
                )
            )
        )
    }

    @Test
    fun `metadata shows field count and readable size`() {
        assertEquals("7 fields · 5.2 KB", payloadMetadata(7, 5299))
        assertEquals("1 field · 26 B", payloadMetadata(1, 26))
        assertEquals("90 B", payloadMetadata(0, 90))
        assertEquals("Nothing to share yet", payloadMetadata(3, 0))
    }
}
