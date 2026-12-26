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
}
