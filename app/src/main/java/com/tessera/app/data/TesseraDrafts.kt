package com.tessera.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Work in progress, kept apart from the weeks that are finished.
 *
 * A draft is written on every lift, and a week that is placed is the only
 * thing the rest of the app ever reads. Sharing one store meant every stroke
 * re-emitted the whole settings flow and recomposed the shell, which is a
 * janky brush; only the ritual collects this one.
 */
private val Context.draftDataStore: DataStore<Preferences> by
    preferencesDataStore("tessera-drafts")

class TesseraDrafts(context: Context) {

    private val store = context.applicationContext.draftDataStore

    val flow: Flow<Map<Long, WeekDraft>> = store.data.map { prefs ->
        val drafts = mutableMapOf<Long, WeekDraft>()
        for (key in prefs.asMap().keys) {
            val name = key.name
            if (!name.startsWith(PREFIX)) continue
            val index = name.removePrefix(PREFIX).toLongOrNull() ?: continue
            WeekDraft.decode(prefs[key] as? String)?.let { drafts[index] = it }
        }
        drafts
    }

    suspend fun set(index0: Long, draft: WeekDraft?) {
        val key = stringPreferencesKey("$PREFIX$index0")
        store.edit { prefs ->
            if (draft == null) prefs.remove(key) else prefs[key] = draft.encode()
        }
    }

    private companion object {
        const val PREFIX = "draft_"
    }
}
