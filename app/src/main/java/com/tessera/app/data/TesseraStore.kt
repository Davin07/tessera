package com.tessera.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tessera.app.core.LifeCalendar
import com.tessera.app.core.Painting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate

/** How a week square got marked during the Sunday ritual. */
enum class MarkMode { PLAIN, COLOUR }

/**
 * Everything a person left on one square: the colour they filled it with,
 * how they marked it, how the week felt, and the line they wrote about it.
 */
data class WeekReflection(
    val note: String = "",
    val mood: String = "",
    /** A week can hold two feelings; the tile takes the mix of their pigments. */
    val moodSecondary: String = "",
    val colourArgb: Long? = null,
    val mode: MarkMode = MarkMode.PLAIN,
    /** The strokes the hand laid down, in paper coordinates. */
    val painting: Painting? = null,
) {
    val moods: List<String>
        get() = listOf(mood, moodSecondary).filter { it.isNotBlank() }

    val isMarked: Boolean
        get() = note.isNotBlank() || moods.isNotEmpty() || colourArgb != null ||
            mode != MarkMode.PLAIN
}

/**
 * A tile that is not placed yet: the feelings already chosen, the line being
 * written and the strokes under the hand. The ritual asks for the feelings
 * first, so a draft that kept only the strokes would be wiped the moment the
 * person picked them again.
 */
data class WeekDraft(
    val mood: String = "",
    val moodSecondary: String = "",
    val note: String = "",
    val painting: Painting? = null,
) {
    val moods: List<String>
        get() = listOf(mood, moodSecondary).filter { it.isNotBlank() }

    fun encode(): String = listOf(
        mood,
        moodSecondary,
        note,
        painting?.encoded.orEmpty(),
    ).joinToString(SEPARATOR)

    companion object {
        private const val SEPARATOR = "\u0001"

        fun decode(text: String?): WeekDraft? {
            if (text.isNullOrEmpty()) return null
            val parts = text.split(SEPARATOR)
            if (parts.size != 4) return null
            val draft = WeekDraft(
                mood = parts[0],
                moodSecondary = parts[1],
                note = parts[2],
                painting = Painting.decode(parts[3]),
            )
            return draft.takeUnless { it.moods.isEmpty() && it.painting == null && it.note.isBlank() }
        }
    }
}

/**
 * On-device only. Date of birth is not something handed to a server for a
 * widget MVP: one DataStore preferences file, no account, no network.
 */
data class TesseraSettings(
    val dob: LocalDate? = null,
    val lifespanYears: Int = LifeCalendar.DEFAULT_LIFESPAN_YEARS,
    val weekStartDay: DayOfWeek = LifeCalendar.DEFAULT_WEEK_START,
    val sundayReminder: Boolean = false,
    /** 0-based week index -> what was left on that square. */
    val reflections: Map<Long, WeekReflection> = emptyMap(),
) {
    /** Written lines only — what the grids use to dot a square. */
    val notes: Map<Long, String>
        get() = reflections.mapNotNull { (index, reflection) ->
            reflection.note.takeIf { it.isNotBlank() }?.let { index to it }
        }.toMap()
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("tessera")

class TesseraStore(context: Context) {

    private val store = context.applicationContext.dataStore

    val settings: Flow<TesseraSettings> = store.data.map { prefs ->
        val indices = mutableSetOf<Long>()
        for (key in prefs.asMap().keys) {
            indexOf(key.name)?.let(indices::add)
        }
        val reflections = indices.mapNotNull { index ->
            val modeRaw = prefs[stringPreferencesKey("${MODE_PREFIX}$index")]
            val storedColour = prefs[longPreferencesKey("${COLOUR_PREFIX}$index")]
            // Scratched weeks become the Ink tile. The note and mood survive.
            val colour = storedColour
                ?: if (modeRaw == "SCRATCH") LEGACY_SCRATCH_COLOUR else null
            val reflection = WeekReflection(
                note = prefs[stringPreferencesKey("${NOTE_PREFIX}$index")].orEmpty(),
                mood = prefs[stringPreferencesKey("${MOOD_PREFIX}$index")].orEmpty(),
                moodSecondary = prefs[stringPreferencesKey("${MOOD2_PREFIX}$index")].orEmpty(),
                colourArgb = colour,
                mode = if (colour != null) MarkMode.COLOUR else MarkMode.PLAIN,
                painting = Painting.decode(
                    prefs[stringPreferencesKey("$PAINT_PREFIX$index")],
                ),
            )
            if (reflection.isMarked) index to reflection else null
        }.toMap()
        TesseraSettings(
            dob = prefs[DOB_EPOCH_DAY]?.let(LocalDate::ofEpochDay),
            lifespanYears = prefs[LIFESPAN_YEARS] ?: LifeCalendar.DEFAULT_LIFESPAN_YEARS,
            weekStartDay = prefs[WEEK_START_DAY]?.let { name ->
                runCatching { DayOfWeek.valueOf(name) }.getOrNull()
            } ?: LifeCalendar.DEFAULT_WEEK_START,
            sundayReminder = prefs[SUNDAY_REMINDER] ?: false,
            reflections = reflections,
        )
    }

    suspend fun setDob(dob: LocalDate) {
        store.edit { it[DOB_EPOCH_DAY] = dob.toEpochDay() }
    }

    suspend fun setLifespan(years: Int) {
        store.edit { it[LIFESPAN_YEARS] = years }
    }

    suspend fun setWeekStartDay(day: DayOfWeek) {
        store.edit { it[WEEK_START_DAY] = day.name }
    }

    suspend fun setSundayReminder(enabled: Boolean) {
        store.edit { it[SUNDAY_REMINDER] = enabled }
    }

    /** Write the line for a square, keeping any mood/colour already on it. */
    suspend fun setNote(index0: Long, text: String) {
        val key = stringPreferencesKey("$NOTE_PREFIX$index0")
        store.edit { prefs ->
            if (text.isBlank()) prefs.remove(key) else prefs[key] = text.trim()
        }
    }

    suspend fun setReflection(index0: Long, reflection: WeekReflection) {
        store.edit { prefs ->
            fun putString(prefix: String, value: String) {
                val key = stringPreferencesKey("$prefix$index0")
                if (value.isBlank()) prefs.remove(key) else prefs[key] = value.trim()
            }
            putString(NOTE_PREFIX, reflection.note)
            putString(MOOD_PREFIX, reflection.mood)
            putString(MOOD2_PREFIX, reflection.moodSecondary)
            val colourKey = longPreferencesKey("$COLOUR_PREFIX$index0")
            if (reflection.colourArgb == null) prefs.remove(colourKey)
            else prefs[colourKey] = reflection.colourArgb
            val modeKey = stringPreferencesKey("$MODE_PREFIX$index0")
            if (reflection.mode == MarkMode.PLAIN) prefs.remove(modeKey)
            else prefs[modeKey] = reflection.mode.name
            val paintKey = stringPreferencesKey("$PAINT_PREFIX$index0")
            val painting = reflection.painting
            if (painting == null || painting.isEmpty) prefs.remove(paintKey)
            else prefs[paintKey] = painting.encoded
        }
    }

    suspend fun clearAll() {
        store.edit { it.clear() }
    }

    private fun indexOf(keyName: String): Long? {
        val prefixes = listOf(
            NOTE_PREFIX,
            MOOD_PREFIX,
            MOOD2_PREFIX,
            COLOUR_PREFIX,
            MODE_PREFIX,
            PAINT_PREFIX,
        )
        for (prefix in prefixes) {
            if (keyName.startsWith(prefix)) {
                return keyName.removePrefix(prefix).toLongOrNull()
            }
        }
        return null
    }

    private companion object {
        const val NOTE_PREFIX = "note_"
        const val MOOD_PREFIX = "mood_"
        const val MOOD2_PREFIX = "mood2_"
        const val COLOUR_PREFIX = "colour_"
        const val MODE_PREFIX = "mode_"
        const val PAINT_PREFIX = "paint_"
        const val LEGACY_SCRATCH_COLOUR = 0xFF6B7368L
        val DOB_EPOCH_DAY = longPreferencesKey("dob_epoch_day")
        val LIFESPAN_YEARS = intPreferencesKey("lifespan_years")
        val WEEK_START_DAY = stringPreferencesKey("week_start_day")
        val SUNDAY_REMINDER = booleanPreferencesKey("sunday_reminder")
    }
}
