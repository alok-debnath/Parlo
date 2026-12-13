package io.github.alokdebnath.parlo.core.data.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.alokdebnath.parlo.core.model.CallStyle

/**
 * How the call screen design is stored. Before Poster became the default, every save of the call
 * settings wrote the design to [legacy], so a stored "OneUi" there usually means "never chosen"
 * rather than a choice. [design] is written only when the user actually picks a design.
 */
internal object CallDesignKeys {
    val design = stringPreferencesKey("call_design")
    val legacy = stringPreferencesKey("call_style")
}

/**
 * The design the user picked; otherwise a design that was not the old default (so it must have
 * been picked); otherwise the default, Poster.
 */
internal fun Preferences.callStyle(): CallStyle {
    this[CallDesignKeys.design]?.let { name -> CallStyle.entries.firstOrNull { it.name == name } }?.let { return it }
    val legacy = this[CallDesignKeys.legacy]?.let { name -> CallStyle.entries.firstOrNull { it.name == name } }
    return legacy?.takeIf { it != CallStyle.OneUi } ?: CallStyle.Poster
}

/** Remembers [next] only when it differs from [previous], so saving other call settings never pins a design. */
internal fun MutablePreferences.writeCallStyle(previous: CallStyle, next: CallStyle) {
    if (next == previous) return
    this[CallDesignKeys.design] = next.name
    remove(CallDesignKeys.legacy)
}
