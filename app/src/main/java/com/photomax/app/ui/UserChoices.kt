package com.photomax.app.ui

import android.content.Context
import androidx.core.content.edit
import com.photomax.app.camera.PhotoFormat

/** Lo que se recuerda de una vez a otra. Los ajustes manuales no: la app siempre abre en Auto. */
data class UserChoices(
    val format: PhotoFormat = PhotoFormat.JPEG,
    val grid: Boolean = false,
    val histogram: Boolean = false,
    /** Ya se le contó cómo se usa el anillo. */
    val knowsRing: Boolean = false,
)

interface ChoiceStore {
    fun load(): UserChoices

    fun save(choices: UserChoices)
}

class PreferencesChoiceStore(context: Context) : ChoiceStore {
    private val preferences = context.getSharedPreferences("choices", Context.MODE_PRIVATE)

    override fun load(): UserChoices {
        val format = preferences.getString("format", null)
        return UserChoices(
            format = PhotoFormat.entries.find { it.name == format } ?: PhotoFormat.JPEG,
            grid = preferences.getBoolean("grid", false),
            histogram = preferences.getBoolean("histogram", false),
            knowsRing = preferences.getBoolean("knowsRing", false),
        )
    }

    override fun save(choices: UserChoices) = preferences.edit {
        putString("format", choices.format.name)
        putBoolean("grid", choices.grid)
        putBoolean("histogram", choices.histogram)
        putBoolean("knowsRing", choices.knowsRing)
    }
}
