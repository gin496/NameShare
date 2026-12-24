package com.example.nameshareapp.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.profileDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "profile_preferences"
)

data class UserProfile(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val allowOnLockscreen: Boolean = false
)

class ProfileRepository(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.profileDataStore)

    val walletFlow: Flow<WalletState> = dataStore.data.map { prefs ->
        val rawCards = prefs[KEY_CARDS_JSON]
        val hasCardsKey = prefs.contains(KEY_CARDS_JSON)
        val cards = if (hasCardsKey) {
            CardsJsonCodec.decode(rawCards)
        } else {
            migrateLegacyOrSampleCards(prefs)
        }

        val resolvedDefaultId = CardsJsonCodec.decodeDefaultCardId(prefs[KEY_DEFAULT_CARD_ID], cards)

        val storedOverrideId = prefs[KEY_OVERRIDE_CARD_ID]
        val resolvedOverrideId = storedOverrideId?.takeIf { id ->
            id != resolvedDefaultId && cards.any { it.id == id }
        }

        WalletState(
            cards = cards,
            defaultCardId = resolvedDefaultId,
            temporaryOverrideCardId = resolvedOverrideId,
            allowOnLockscreen = prefs[KEY_ALLOW_ON_LOCKSCREEN] ?: false,
            hapticsEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
            darkMode = prefs[KEY_DARK_MODE] ?: true,
            directOpenInApp = prefs[KEY_DIRECT_OPEN_IN_APP] ?: false
        )
    }

    val profileFlow: Flow<UserProfile> = walletFlow.map { state ->
        val active = state.activeBroadcastCard
        UserProfile(
            name = active?.displayName.orEmpty(),
            phone = active?.primaryPhone().orEmpty(),
            email = active?.primaryEmail().orEmpty(),
            allowOnLockscreen = state.allowOnLockscreen
        )
    }

    suspend fun getWalletState(): WalletState = walletFlow.first()

    suspend fun getProfile(): UserProfile = profileFlow.first()

    /** Saves [card]. With [setAsDefault] false, a card that was the default stops being it. */
    suspend fun saveCard(card: ContactCard, setAsDefault: Boolean) {
        dataStore.edit { prefs ->
            val current = readCurrentCards(prefs).toMutableList()
            val currentDefault = readDefaultCardId(prefs, current)
            val idx = current.indexOfFirst { it.id == card.id }
            if (idx >= 0) {
                current[idx] = card
            } else {
                current.add(card)
            }
            prefs[KEY_CARDS_JSON] = CardsJsonCodec.encode(current)
            writeDefaultCardId(
                prefs,
                if (setAsDefault) card.id else currentDefault.takeIf { it != card.id }
            )
        }
    }

    /** Makes [cardId] the only default card, or turns background sharing off when null. */
    suspend fun setDefaultCard(cardId: String?) {
        dataStore.edit { prefs ->
            if (cardId == null) {
                writeDefaultCardId(prefs, null)
                return@edit
            }
            val current = readCurrentCards(prefs)
            if (current.any { it.id == cardId }) {
                prefs[KEY_DEFAULT_CARD_ID] = cardId
                if (prefs[KEY_OVERRIDE_CARD_ID] == cardId) {
                    prefs.remove(KEY_OVERRIDE_CARD_ID)
                }
            }
        }
    }

    suspend fun setTemporaryOverrideCard(cardId: String?) {
        dataStore.edit { prefs ->
            if (cardId.isNullOrBlank()) {
                prefs.remove(KEY_OVERRIDE_CARD_ID)
            } else {
                val current = readCurrentCards(prefs)
                if (current.any { it.id == cardId }) {
                    prefs[KEY_OVERRIDE_CARD_ID] = cardId
                } else {
                    prefs.remove(KEY_OVERRIDE_CARD_ID)
                }
            }
        }
    }

    suspend fun deleteCards(cardIds: Set<String>) {
        if (cardIds.isEmpty()) return
        dataStore.edit { prefs ->
            val current = readCurrentCards(prefs)
            val currentDefault = readDefaultCardId(prefs, current)
            val remaining = current.filterNot { it.id in cardIds }
            prefs[KEY_CARDS_JSON] = CardsJsonCodec.encode(remaining)
            writeDefaultCardId(prefs, currentDefault.takeIf { it !in cardIds })
            val currentOverride = prefs[KEY_OVERRIDE_CARD_ID]
            if (currentOverride != null && (currentOverride in cardIds || remaining.none { it.id == currentOverride })) {
                prefs.remove(KEY_OVERRIDE_CARD_ID)
            }
        }
    }

    suspend fun resetSampleCards() {
        val samples = SampleCards.defaults()
        dataStore.edit { prefs ->
            prefs[KEY_CARDS_JSON] = CardsJsonCodec.encode(samples)
            prefs[KEY_DEFAULT_CARD_ID] = samples.first().id
            prefs.remove(KEY_OVERRIDE_CARD_ID)
        }
    }

    suspend fun saveProfile(name: String, phone: String, email: String) {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        val cleanEmail = email.trim()
        dataStore.edit { prefs ->
            prefs[KEY_NAME] = cleanName
            prefs[KEY_PHONE] = cleanPhone
            prefs[KEY_EMAIL] = cleanEmail

            val current = readCurrentCards(prefs).toMutableList()
            val fields = buildList {
                if (cleanPhone.isNotBlank()) add(CardField(type = FieldType.PHONE, value = cleanPhone))
                if (cleanEmail.isNotBlank()) add(CardField(type = FieldType.EMAIL, value = cleanEmail))
            }
            val defaultId = prefs[KEY_DEFAULT_CARD_ID]
            val idx = current.indexOfFirst { it.id == defaultId }.takeIf { it >= 0 } ?: 0
            if (current.isEmpty()) {
                val created = ContactCard(
                    id = "card-personal",
                    label = "Personal",
                    displayName = cleanName,
                    tint = CardTint.SLATE,
                    payloadType = CardPayloadType.VCARD,
                    fields = fields
                )
                prefs[KEY_CARDS_JSON] = CardsJsonCodec.encode(listOf(created))
                prefs[KEY_DEFAULT_CARD_ID] = created.id
            } else {
                val existing = current[idx]
                current[idx] = existing.copy(
                    displayName = cleanName,
                    fields = fields
                )
                prefs[KEY_CARDS_JSON] = CardsJsonCodec.encode(current)
            }
        }
    }

    suspend fun setAllowOnLockscreen(allow: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ALLOW_ON_LOCKSCREEN] = allow
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_HAPTICS_ENABLED] = enabled
        }
    }

    suspend fun setDarkMode(dark: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DARK_MODE] = dark
        }
    }

    suspend fun setDirectOpenInApp(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DIRECT_OPEN_IN_APP] = enabled
        }
    }

    private fun readDefaultCardId(prefs: Preferences, cards: List<ContactCard>): String? =
        CardsJsonCodec.decodeDefaultCardId(prefs[KEY_DEFAULT_CARD_ID], cards)

    private fun writeDefaultCardId(prefs: MutablePreferences, cardId: String?) {
        prefs[KEY_DEFAULT_CARD_ID] = CardsJsonCodec.encodeDefaultCardId(cardId)
    }

    private fun readCurrentCards(prefs: Preferences): List<ContactCard> {
        return if (prefs.contains(KEY_CARDS_JSON)) {
            CardsJsonCodec.decode(prefs[KEY_CARDS_JSON])
        } else {
            migrateLegacyOrSampleCards(prefs)
        }
    }

    private fun migrateLegacyOrSampleCards(prefs: Preferences): List<ContactCard> {
        val legacyName = prefs[KEY_NAME].orEmpty().trim()
        val legacyPhone = prefs[KEY_PHONE].orEmpty().trim()
        val legacyEmail = prefs[KEY_EMAIL].orEmpty().trim()
        if (legacyName.isNotEmpty() || legacyPhone.isNotEmpty() || legacyEmail.isNotEmpty()) {
            val fields = buildList {
                if (legacyPhone.isNotEmpty()) add(CardField(type = FieldType.PHONE, value = legacyPhone))
                if (legacyEmail.isNotEmpty()) add(CardField(type = FieldType.EMAIL, value = legacyEmail))
            }
            return listOf(
                ContactCard(
                    id = "card-personal",
                    label = "Personal",
                    displayName = legacyName,
                    tint = CardTint.SLATE,
                    payloadType = CardPayloadType.VCARD,
                    fields = fields
                )
            )
        }
        return SampleCards.defaults()
    }

    private companion object {
        val KEY_NAME = stringPreferencesKey("name")
        val KEY_PHONE = stringPreferencesKey("phone")
        val KEY_EMAIL = stringPreferencesKey("email")
        val KEY_ALLOW_ON_LOCKSCREEN = booleanPreferencesKey("allow_on_lockscreen")
        val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val KEY_DARK_MODE = booleanPreferencesKey("dark_mode")
        val KEY_DIRECT_OPEN_IN_APP = booleanPreferencesKey("direct_open_in_app")
        val KEY_CARDS_JSON = stringPreferencesKey("cards_json")
        val KEY_DEFAULT_CARD_ID = stringPreferencesKey("default_card_id")
        val KEY_OVERRIDE_CARD_ID = stringPreferencesKey("override_card_id")
    }
}
