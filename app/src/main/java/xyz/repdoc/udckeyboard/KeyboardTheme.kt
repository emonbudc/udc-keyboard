package xyz.repdoc.udckeyboard

import android.graphics.Color

/**
 * Keyboard colours. v0.6.0 redesign (owner mockup): soft lavender
 * background gradient, white keys with large corner radius, light
 * blue-grey function keys, blue enter key. Dark navy keeps the same
 * shapes in a dark palette; blue/green accent variants only change
 * the accent/enter/active colours on the light base. All own colours.
 */
data class KeyboardTheme(
    val keyboardBg: Int,
    val bgTop: Int,
    val bgBottom: Int,
    val keyBg: Int,
    val keyFunctionBg: Int,
    val keyPressedBg: Int,
    val text: Int,
    val textSecondary: Int,
    val suggestionBg: Int,
    val pillBg: Int,
    val accent: Int,
    val enterBg: Int
) {
    companion object {
        val LIGHT = KeyboardTheme(
            keyboardBg = Color.parseColor("#E4E9F7"),
            bgTop = Color.parseColor("#E9EDFA"),
            bgBottom = Color.parseColor("#DCE3F5"),
            keyBg = Color.parseColor("#FFFFFF"),
            keyFunctionBg = Color.parseColor("#C9D2EA"),
            keyPressedBg = Color.parseColor("#B9CCF5"),
            text = Color.parseColor("#141A2E"),
            textSecondary = Color.parseColor("#5A6580"),
            suggestionBg = Color.parseColor("#FFFFFF"),
            pillBg = Color.parseColor("#F2F4FC"),
            accent = Color.parseColor("#0B63E5"),
            enterBg = Color.parseColor("#0B63E5")
        )
        val DARK_NAVY = KeyboardTheme(
            keyboardBg = Color.parseColor("#0B1424"),
            bgTop = Color.parseColor("#101B30"),
            bgBottom = Color.parseColor("#0B1424"),
            keyBg = Color.parseColor("#2A3448"),
            keyFunctionBg = Color.parseColor("#1B2740"),
            keyPressedBg = Color.parseColor("#3D4E73"),
            text = Color.parseColor("#FFFFFF"),
            textSecondary = Color.parseColor("#A9B7CC"),
            suggestionBg = Color.parseColor("#1B2740"),
            pillBg = Color.parseColor("#1B2740"),
            // UX audit: 5.18:1 on keyBg (was 4.16:1 with #4D94FF)
            accent = Color.parseColor("#6FA8FF"),
            enterBg = Color.parseColor("#0B63E5")
        )
        val BLUE_ACCENT = LIGHT.copy(
            bgTop = Color.parseColor("#E2EDFD"),
            bgBottom = Color.parseColor("#CFE2FC"),
            keyFunctionBg = Color.parseColor("#BCD2F5"),
            keyPressedBg = Color.parseColor("#A8C6F8"),
            accent = Color.parseColor("#0057D9"),
            enterBg = Color.parseColor("#0057D9")
        )
        val GREEN_ACCENT = LIGHT.copy(
            bgTop = Color.parseColor("#E6F4EC"),
            bgBottom = Color.parseColor("#D5EBDD"),
            keyFunctionBg = Color.parseColor("#C2DFCE"),
            keyPressedBg = Color.parseColor("#A9D8BC"),
            accent = Color.parseColor("#0E7A3E"),
            enterBg = Color.parseColor("#0E7A3E")
        )

        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark_navy"
        const val THEME_BLUE = "blue_accent"
        const val THEME_GREEN = "green_accent"

        fun byName(name: String?): KeyboardTheme = when (name) {
            THEME_DARK -> DARK_NAVY
            THEME_BLUE -> BLUE_ACCENT
            THEME_GREEN -> GREEN_ACCENT
            else -> LIGHT
        }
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

    // v0.6.0: theme choice, keyboard height, last Bangla layout
    const val KEY_THEME = "keyboard_theme"
    const val KEY_HEIGHT_PERCENT = "keyboard_height_percent"
    const val KEY_LAST_BANGLA_LAYOUT = "last_bangla_layout"

    fun prefs(context: android.content.Context) =
        context.getSharedPreferences(NAME, android.content.Context.MODE_PRIVATE)

    /** Selected theme, migrating the old dark-theme boolean. */
    fun theme(context: android.content.Context): KeyboardTheme {
        val p = prefs(context)
        val name = p.getString(KEY_THEME, null)
            ?: if (p.getBoolean(KEY_DARK_THEME, false)) {
                KeyboardTheme.THEME_DARK
            } else {
                KeyboardTheme.THEME_LIGHT
            }
        return KeyboardTheme.byName(name)
    }

    /** Keyboard height scale, 85-120 percent (default 100). */
    fun heightPercent(context: android.content.Context): Int =
        prefs(context).getInt(KEY_HEIGHT_PERCENT, 100).coerceIn(85, 120)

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
