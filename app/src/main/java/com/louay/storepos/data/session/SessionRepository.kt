package com.louay.storepos.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "session")

/** Fake-auth session: shop identity kept locally in DataStore, no server at all. */
data class SessionState(
    val storeName: String = "",
    val ownerPhone: String = "",
    val pin: String = "",
    val loggedIn: Boolean = false
) {
    val hasProfile: Boolean get() = storeName.isNotBlank()
}

class SessionRepository(private val context: Context) {

    private object Keys {
        val STORE_NAME = stringPreferencesKey("store_name")
        val OWNER_PHONE = stringPreferencesKey("owner_phone")
        val PIN = stringPreferencesKey("pin")
        val LOGGED_IN = booleanPreferencesKey("logged_in")
    }

    val session: Flow<SessionState> = context.dataStore.data.map { prefs ->
        SessionState(
            storeName = prefs[Keys.STORE_NAME] ?: "",
            ownerPhone = prefs[Keys.OWNER_PHONE] ?: "",
            pin = prefs[Keys.PIN] ?: "",
            loggedIn = prefs[Keys.LOGGED_IN] ?: false
        )
    }

    /** First-run setup: create the shop profile and start the session. */
    suspend fun setupProfile(storeName: String, ownerPhone: String, pin: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STORE_NAME] = storeName
            prefs[Keys.OWNER_PHONE] = ownerPhone
            prefs[Keys.PIN] = pin
            prefs[Keys.LOGGED_IN] = true
        }
    }

    /** Settings: edit the shop identity (name + owner phone) without touching the session. */
    suspend fun updateProfile(storeName: String, ownerPhone: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STORE_NAME] = storeName
            prefs[Keys.OWNER_PHONE] = ownerPhone
        }
    }

    /** Settings: set or replace the PIN; an empty string removes it entirely. */
    suspend fun setPin(pin: String) {
        context.dataStore.edit { prefs -> prefs[Keys.PIN] = pin }
    }

    /** Returning shop: mark the session as active (PIN already checked in UI when set). */
    suspend fun unlock() {
        context.dataStore.edit { prefs -> prefs[Keys.LOGGED_IN] = true }
    }

    suspend fun logout() {
        context.dataStore.edit { prefs -> prefs[Keys.LOGGED_IN] = false }
    }
}
