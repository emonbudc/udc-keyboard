package xyz.repdoc.udckeyboard

import android.graphics.Color

/** Colours come from replica/design/tokens.json (light default, dark-navy option). */
data class KeyboardTheme(
    val keyboardBg: Int,
    val keyBg: Int,
    val keyFunctionBg: Int,
    val keyPressedBg: Int,
    val text: Int,
    val textSecondary: Int,
    val suggestionBg: Int,
    val accent: Int
) {
    companion object {
        val LIGHT = KeyboardTheme(
            keyboardBg = Color.parseColor("#E8EDF5"),
            keyBg = Color.parseColor("#FFFFFF"),
            keyFunctionBg = Color.parseColor("#D7DEEB"),
            keyPressedBg = Color.parseColor("#C9D6F2"),
            text = Color.parseColor("#0B1424"),
            textSecondary = Color.parseColor("#44536B"),
            suggestionBg = Color.parseColor("#FFFFFF"),
            accent = Color.parseColor("#0B57D0")
        )
        val DARK_NAVY = KeyboardTheme(
            keyboardBg = Color.parseColor("#0B1424"),
            keyBg = Color.parseColor("#2A3448"),
            keyFunctionBg = Color.parseColor("#161E30"),
            keyPressedBg = Color.parseColor("#3D4E73"),
            text = Color.parseColor("#FFFFFF"),
            textSecondary = Color.parseColor("#A9B7CC"),
            suggestionBg = Color.parseColor("#0B1424"),
            accent = Color.parseColor("#0B57D0")
        )
    }
}

object Prefs {
    const val NAME = "udc_keyboard_prefs"
    const val KEY_DARK_THEME = "dark_theme"
    const val KEY_LAYOUT_AVRO = "layout_avro"
    const val KEY_LAYOUT_JATIYO = "layout_jatiyo"
    const val KEY_LAYOUT_PROBHAT = "layout_probhat"
    const val KEY_LAYOUT_ENGLISH = "layout_english"

    // Advanced settings (phase 3)
    const val KEY_POPUP_DELAY = "key_popup_dismiss_delay_ms"
    const val KEY_VIBRATION_ON = "keypress_vibration_on"
    const val KEY_VIBRATION_MS = "keypress_vibration_ms"
    const val KEY_SOUND_ON = "keypress_sound_on"
    const val KEY_SOUND_VOLUME = "keypress_sound_volume"
    const val KEY_LONG_PRESS_MS = "key_long_press_delay_ms"
    const val KEY_SPACE_CURSOR_MS = "space_cursor_long_press_delay_ms"
    const val KEY_SPACE_CURSOR_SPEED = "space_cursor_speed"
    const val KEY_EMOJI_PHYSICAL = "emoji_for_physical_keyboard"
    const val KEY_SHOW_TYPED = "show_typed_word"
    const val KEY_VOICE_ENGINE = "voice_typing_engine"

    // Phase 4
    const val KEY_NUMBER_ROW = "number_row"

    // v0.5.0 emoji panel: recent emoji, most-recent-first, newline-joined
    const val KEY_RECENT_EMOJI = "recent_emoji"

    fun prefs(context: android.content.Context) =
        context.getSharedPreferences(NAME, android.content.Context.MODE_PRIVATE)

    /**
     * Enabled layouts in swipe-cycle order: Avro -> Jatiyo -> Probhat ->
     * English. Probhat defaults OFF so the swipe cycle stays short until
     * the user enables it in the layout picker.
     */
    fun enabledLayouts(context: android.content.Context): List<LayoutMode> {
        val prefs = prefs(context)
        val list = mutableListOf<LayoutMode>()
        if (prefs.getBoolean(KEY_LAYOUT_AVRO, true)) list.add(LayoutMode.PHONETIC)
        if (prefs.getBoolean(KEY_LAYOUT_JATIYO, true)) list.add(LayoutMode.JATIYO)
        if (prefs.getBoolean(KEY_LAYOUT_PROBHAT, false)) list.add(LayoutMode.PROBHAT)
        if (prefs.getBoolean(KEY_LAYOUT_ENGLISH, true)) list.add(LayoutMode.ENGLISH)
        return if (list.isEmpty()) listOf(LayoutMode.PHONETIC) else list
    }
}
