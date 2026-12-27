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

        // v0.6.5: eight more themes (owner approved all eight from a
        // preview). Base colours are the preview's; accent/enter are
        // darkened minimally where white-on-enter was below 4.5:1
        // (Sunset, Mint, Ocean, Neon) and dark themes use a lighter
        // accent for icons/text on dark keys, enter stays deep.
        val SUNSET = KeyboardTheme(
            keyboardBg = Color.parseColor("#FDE8D7"),
            bgTop = Color.parseColor("#FEEEDD"),
            bgBottom = Color.parseColor("#FBDCC0"),
            keyBg = Color.parseColor("#FFF7EE"),
            keyFunctionBg = Color.parseColor("#F8CFA8"),
            keyPressedBg = Color.parseColor("#F5BE8E"),
            text = Color.parseColor("#5A2E12"),
            textSecondary = Color.parseColor("#8A5A33"),
            suggestionBg = Color.parseColor("#FFF7EE"),
            pillBg = Color.parseColor("#FFF1E2"),
            accent = Color.parseColor("#A84302"),
            enterBg = Color.parseColor("#C24E02")
        )
        val ROSE = KeyboardTheme(
            keyboardBg = Color.parseColor("#FDE3EC"),
            bgTop = Color.parseColor("#FEEAF1"),
            bgBottom = Color.parseColor("#FBD3E1"),
            keyBg = Color.parseColor("#FFF5F8"),
            keyFunctionBg = Color.parseColor("#F6BDD3"),
            keyPressedBg = Color.parseColor("#F2A3C2"),
            text = Color.parseColor("#5C1230"),
            textSecondary = Color.parseColor("#8F4A63"),
            suggestionBg = Color.parseColor("#FFF5F8"),
            pillBg = Color.parseColor("#FEEDF3"),
            accent = Color.parseColor("#C2255C"),
            enterBg = Color.parseColor("#D6336C")
        )
        val MINT = KeyboardTheme(
            keyboardBg = Color.parseColor("#D9F5EE"),
            bgTop = Color.parseColor("#E4F9F3"),
            bgBottom = Color.parseColor("#C6EFE3"),
            keyBg = Color.parseColor("#F2FFFB"),
            keyFunctionBg = Color.parseColor("#A9E6D8"),
            keyPressedBg = Color.parseColor("#8FDCC8"),
            text = Color.parseColor("#0B3D33"),
            textSecondary = Color.parseColor("#35705F"),
            suggestionBg = Color.parseColor("#F2FFFB"),
            pillBg = Color.parseColor("#E9FAF4"),
            accent = Color.parseColor("#087355"),
            enterBg = Color.parseColor("#0B8563")
        )
        val SAND = KeyboardTheme(
            keyboardBg = Color.parseColor("#F1E8D8"),
            bgTop = Color.parseColor("#F6EFE0"),
            bgBottom = Color.parseColor("#E9DCC2"),
            keyBg = Color.parseColor("#FCF8EF"),
            keyFunctionBg = Color.parseColor("#E0D0B2"),
            keyPressedBg = Color.parseColor("#D3BE95"),
            text = Color.parseColor("#4A3820"),
            textSecondary = Color.parseColor("#7A6547"),
            suggestionBg = Color.parseColor("#FCF8EF"),
            pillBg = Color.parseColor("#F7F0E0"),
            accent = Color.parseColor("#8A5F28"),
            enterBg = Color.parseColor("#9A6B2F")
        )
        val AMOLED = KeyboardTheme(
            keyboardBg = Color.parseColor("#000000"),
            bgTop = Color.parseColor("#050505"),
            bgBottom = Color.parseColor("#000000"),
            keyBg = Color.parseColor("#1A1A1A"),
            keyFunctionBg = Color.parseColor("#262626"),
            keyPressedBg = Color.parseColor("#333333"),
            text = Color.parseColor("#FFFFFF"),
            textSecondary = Color.parseColor("#A9B7CC"),
            suggestionBg = Color.parseColor("#1A1A1A"),
            pillBg = Color.parseColor("#141414"),
            accent = Color.parseColor("#6FA8FF"),
            enterBg = Color.parseColor("#0B63E5")
        )
        val MIDNIGHT_PURPLE = KeyboardTheme(
            keyboardBg = Color.parseColor("#17102B"),
            bgTop = Color.parseColor("#1E1538"),
            bgBottom = Color.parseColor("#17102B"),
            keyBg = Color.parseColor("#2E2450"),
            keyFunctionBg = Color.parseColor("#241B42"),
            keyPressedBg = Color.parseColor("#40336B"),
            text = Color.parseColor("#FFFFFF"),
            textSecondary = Color.parseColor("#C4B5E8"),
            suggestionBg = Color.parseColor("#241B42"),
            pillBg = Color.parseColor("#241B42"),
            accent = Color.parseColor("#B197FC"),
            enterBg = Color.parseColor("#7C3AED")
        )
        val OCEAN_DARK = KeyboardTheme(
            keyboardBg = Color.parseColor("#062A33"),
            bgTop = Color.parseColor("#08333E"),
            bgBottom = Color.parseColor("#062A33"),
            keyBg = Color.parseColor("#11424F"),
            keyFunctionBg = Color.parseColor("#0B3540"),
            keyPressedBg = Color.parseColor("#17586A"),
            text = Color.parseColor("#FFFFFF"),
            textSecondary = Color.parseColor("#A8D8E8"),
            suggestionBg = Color.parseColor("#0B3540"),
            pillBg = Color.parseColor("#0B3540"),
            accent = Color.parseColor("#06A6C9"),
            enterBg = Color.parseColor("#0780A0")
        )
        val NEON_DARK = KeyboardTheme(
            keyboardBg = Color.parseColor("#0A0F0A"),
            bgTop = Color.parseColor("#0E150E"),
            bgBottom = Color.parseColor("#0A0F0A"),
            keyBg = Color.parseColor("#162016"),
            keyFunctionBg = Color.parseColor("#1E2E1E"),
            keyPressedBg = Color.parseColor("#2A422A"),
            text = Color.parseColor("#D8FFD8"),
            textSecondary = Color.parseColor("#9AD89A"),
            suggestionBg = Color.parseColor("#1E2E1E"),
            pillBg = Color.parseColor("#142014"),
            accent = Color.parseColor("#22C55E"),
            enterBg = Color.parseColor("#15803D")
        )

        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark_navy"
        const val THEME_BLUE = "blue_accent"
        const val THEME_GREEN = "green_accent"
        const val THEME_SUNSET = "sunset"
        const val THEME_ROSE = "rose"
        const val THEME_MINT = "mint"
        const val THEME_SAND = "sand"
        const val THEME_AMOLED = "amoled_black"
        const val THEME_MIDNIGHT = "midnight_purple"
        const val THEME_OCEAN = "ocean_dark"
        const val THEME_NEON = "neon_dark"

        /** Picker order: id, English name, theme. */
        val ALL: List<Triple<String, String, KeyboardTheme>> = listOf(
            Triple(THEME_LIGHT, "Light Lavender", LIGHT),
            Triple(THEME_DARK, "Dark Navy", DARK_NAVY),
            Triple(THEME_BLUE, "Blue Accent", BLUE_ACCENT),
            Triple(THEME_GREEN, "Green Accent", GREEN_ACCENT),
            Triple(THEME_SUNSET, "Sunset", SUNSET),
            Triple(THEME_ROSE, "Rose", ROSE),
            Triple(THEME_MINT, "Mint", MINT),
            Triple(THEME_SAND, "Sand", SAND),
            Triple(THEME_AMOLED, "AMOLED Black", AMOLED),
            Triple(THEME_MIDNIGHT, "Midnight Purple", MIDNIGHT_PURPLE),
            Triple(THEME_OCEAN, "Ocean Dark", OCEAN_DARK),
            Triple(THEME_NEON, "Neon Dark", NEON_DARK)
        )

        fun byName(name: String?): KeyboardTheme =
            ALL.firstOrNull { it.first == name }?.third ?: LIGHT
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

    // v0.7.0 real-time translate: last direction (true = Bangla -> English)
    const val KEY_TRANSLATE_BN_TO_EN = "translate_bangla_to_english"

    // v0.7.1 Termux-style extra keys row (owner order): shown by
    // default below the suggestion bar; the expand key collapses it
    // to a slim handle, and Advanced settings can hide it entirely.
    const val KEY_EXTRA_KEYS = "extra_keys_row"
    const val KEY_EXTRA_KEYS_COLLAPSED = "extra_keys_collapsed"

    // v0.7.5 auto update check (owner order): GitHub Releases latest,
    // at most once per 24h, toggle in Advanced (default on).
    const val KEY_UPDATE_CHECK = "check_for_updates"
    const val KEY_UPDATE_LAST_CHECK = "update_last_check_ms"
    const val KEY_UPDATE_LATEST = "update_latest_version"
    const val KEY_UPDATE_PAGE_URL = "update_release_page_url"
    const val KEY_UPDATE_APK_URL = "update_apk_url"
    const val KEY_UPDATE_PROMPTED = "update_prompted_version"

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
     * v0.6.6 layout defaults (owner order): fresh install = Avro +
     * English only; Jatiyo/Probhat OFF until enabled in settings or
     * the gear panel. Existing installs keep their choices: if any
     * preference was already saved before this version and Jatiyo was
     * never explicitly set, its old default-ON is written out so the
     * upgrade does not silently turn it off.
     */
    fun migrateLayoutDefaults(context: android.content.Context) {
        val prefs = prefs(context)
        if (prefs.contains(KEY_LAYOUT_JATIYO)) return
        val existingInstall = prefs.all.isNotEmpty()
        prefs.edit().putBoolean(KEY_LAYOUT_JATIYO, existingInstall).apply()
    }

    /**
     * Enabled layouts in swipe-cycle order: Avro -> Jatiyo -> Probhat ->
     * English. Only enabled layouts cycle (space swipe / gear panel).
     */
    fun enabledLayouts(context: android.content.Context): List<LayoutMode> {
        migrateLayoutDefaults(context)
        val prefs = prefs(context)
        val list = mutableListOf<LayoutMode>()
        if (prefs.getBoolean(KEY_LAYOUT_AVRO, true)) list.add(LayoutMode.PHONETIC)
        if (prefs.getBoolean(KEY_LAYOUT_JATIYO, false)) list.add(LayoutMode.JATIYO)
        if (prefs.getBoolean(KEY_LAYOUT_PROBHAT, false)) list.add(LayoutMode.PROBHAT)
        if (prefs.getBoolean(KEY_LAYOUT_ENGLISH, true)) list.add(LayoutMode.ENGLISH)
        return if (list.isEmpty()) listOf(LayoutMode.PHONETIC) else list
    }
}
