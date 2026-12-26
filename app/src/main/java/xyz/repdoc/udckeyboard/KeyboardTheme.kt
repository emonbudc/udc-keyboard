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
    const val KEY_LAYOUT_ENGLISH = "layout_english"

    /** Enabled layouts in swipe-cycle order: Avro -> Jatiyo -> English. */
    fun enabledLayouts(context: android.content.Context): List<LayoutMode> {
        val prefs = context.getSharedPreferences(NAME, android.content.Context.MODE_PRIVATE)
        val list = mutableListOf<LayoutMode>()
        if (prefs.getBoolean(KEY_LAYOUT_AVRO, true)) list.add(LayoutMode.PHONETIC)
        if (prefs.getBoolean(KEY_LAYOUT_JATIYO, true)) list.add(LayoutMode.JATIYO)
        if (prefs.getBoolean(KEY_LAYOUT_ENGLISH, true)) list.add(LayoutMode.ENGLISH)
        return if (list.isEmpty()) listOf(LayoutMode.PHONETIC) else list
    }
}
