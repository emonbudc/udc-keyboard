package xyz.repdoc.udckeyboard

/**
 * Long-press variant sets (v0.6.2, owner request): holding a key opens
 * a popup of variants above the key; sliding the finger highlights one
 * and releasing inserts it. The sets here are generic Unicode data
 * (standard accented letters, currency/math/punctuation variants and
 * related Bangla letters) arranged by us — no proprietary data file.
 *
 * Order matters: the key's existing corner-hint character is always
 * first and is the default highlight, so long-press + release without
 * sliding inserts exactly what the old long-press inserted. Keys that
 * had no hint (e.g. @, %, !) get their most common variant first.
 *
 * Exceptions handled by the caller: x/c/v long-press stays
 * Cut/Copy/Paste in the letter layouts, backspace repeats, spacebar
 * swipe/cursor and function keys are untouched.
 */
object KeyVariants {

    /** Variants for [key] in [mode], default (corner hint) first. */
    fun forKey(key: Key, mode: LayoutMode, shiftOn: Boolean): List<String> {
        if (key.type != KeyType.CHAR && key.type != KeyType.COMMA &&
            key.type != KeyType.PERIOD
        ) return emptyList()
        // x/c/v keep their edit actions in the letter layouts.
        if ((mode == LayoutMode.PHONETIC || mode == LayoutMode.ENGLISH) &&
            key.label in listOf("x", "c", "v")
        ) return emptyList()

        val result = mutableListOf<String>()
        if (key.hint.isNotEmpty()) result.add(key.hint)

        val extras: List<String> = when {
            // Digits (number row and both symbol pages): other-script
            // digit is the hint/default, then superscript/fraction forms.
            digitValue(key.label) != null -> {
                val base = digitExtras[digitValue(key.label)] ?: emptyList()
                // Number pad has no decimal key (owner, v0.6.4);
                // comma lives on 0 long-press there.
                if (mode == LayoutMode.NUMBER_PAD && digitValue(key.label) == 0) {
                    base + ","
                } else base
            }
            // Latin letters (Avro/English): accented forms after the
            // corner symbol. Uppercase forms while shift is on.
            key.label.length == 1 && key.label[0] in 'a'..'z' -> {
                val forms = letterExtras[key.label] ?: emptyList()
                if (shiftOn) forms.map { it.uppercase() } else forms
            }
            // Jatiyo/Probhat: shift variant is the hint/default, then
            // related letters/signs. While shift is on, relate to the
            // shifted character instead of the base.
            mode == LayoutMode.JATIYO || mode == LayoutMode.PROBHAT -> {
                val base = if (shiftOn && key.shiftOutput.isNotEmpty()) {
                    key.shiftOutput
                } else key.label
                banglaExtras[base] ?: banglaExtras[key.label] ?: emptyList()
            }
            else -> symbolExtras[key.label] ?: emptyList()
        }
        for (extra in extras) {
            if (extra !in result) result.add(extra)
        }
        return result
    }

    private fun digitValue(label: String): Int? = when (label) {
        "0", "০" -> 0
        "1", "১" -> 1
        "2", "২" -> 2
        "3", "৩" -> 3
        "4", "৪" -> 4
        "5", "৫" -> 5
        "6", "৬" -> 6
        "7", "৭" -> 7
        "8", "৮" -> 8
        "9", "৯" -> 9
        else -> null
    }

    private val digitExtras: Map<Int, List<String>> = mapOf(
        0 to listOf("⁰", "°"),
        1 to listOf("¹", "½"),
        2 to listOf("²", "⅔"),
        3 to listOf("³", "⅓"),
        4 to listOf("⁴", "¼"),
        5 to listOf("⁵", "⅕"),
        6 to listOf("⁶"),
        7 to listOf("⁷"),
        8 to listOf("⁸"),
        9 to listOf("⁹")
    )

    /** Accented forms per Latin letter (generic Unicode letters). */
    private val letterExtras: Map<String, List<String>> = mapOf(
        "a" to listOf("à", "á", "â", "ä", "æ", "ã", "å", "ā"),
        "b" to listOf("ḃ"),
        "d" to listOf("đ", "ď", "ð"),
        "e" to listOf("è", "é", "ê", "ë", "ē"),
        "f" to listOf("ƒ"),
        "g" to listOf("ğ", "ĝ", "ġ"),
        "h" to listOf("ĥ", "ḥ"),
        "i" to listOf("ì", "í", "î", "ï", "ī"),
        "j" to listOf("ĵ"),
        "k" to listOf("ķ"),
        "l" to listOf("ł", "ĺ", "ľ"),
        "m" to listOf("ṁ"),
        "n" to listOf("ñ", "ń", "ň"),
        "o" to listOf("ò", "ó", "ô", "ö", "ø", "õ", "ō", "œ"),
        "p" to listOf("ṗ"),
        "r" to listOf("ŕ", "ř"),
        "s" to listOf("ś", "š", "ş", "ß"),
        "t" to listOf("ť", "ţ", "ŧ"),
        "u" to listOf("ù", "ú", "û", "ü", "ū"),
        "w" to listOf("ŵ", "ẁ", "ẃ", "ẅ"),
        "y" to listOf("ÿ", "ý", "ŷ"),
        "z" to listOf("ź", "ż", "ž")
        // q has only its corner digit; x/c/v are the edit exceptions.
    )

    /** Symbol variants; the corner hint (when any) stays first/default. */
    private val symbolExtras: Map<String, List<String>> = mapOf(
        "@" to listOf("©", "®"),
        "#" to listOf("♯", "№"),
        "৳" to listOf("₹", "€", "£", "¥"),
        "%" to listOf("‰", "‱"),
        "&" to listOf("§", "¶"),
        "*" to listOf("☆", "✦", "✧"),
        "-" to listOf("—", "_", "‐"),
        "+" to listOf("±", "∓"),
        "(" to listOf("[", "{", "〈"),
        ")" to listOf("]", "}", "〉"),
        "!" to listOf("¡", "‼"),
        "\"" to listOf("“", "”", "«", "»", "„"),
        "'" to listOf("‘", "’", "‚", "`"),
        // : keeps ৎ as default (hint), ; keeps ঞ — neither is lost.
        ":" to listOf("ঃ", "ː", "∶"),
        ";" to listOf("ং", "ঁ"),
        "/" to listOf("\\", "⁄", "÷"),
        "?" to listOf("¿", "‽"),
        "~" to listOf("˜", "∼"),
        "`" to listOf("‘", "’"),
        "|" to listOf("‖", "│"),
        "{" to listOf("[", "(", "〈"),
        "}" to listOf("]", ")", "〉"),
        "[" to listOf("{", "(", "【"),
        "]" to listOf("}", ")", "】"),
        "\\" to listOf("/", "╲"),
        "<" to listOf("«", "‹", "←"),
        ">" to listOf("»", "›", "→"),
        "£" to listOf("€", "¥", "$", "৳", "₹"),
        "€" to listOf("£", "¥", "$", "৳"),
        "¥" to listOf("£", "€", "$", "₹"),
        "$" to listOf("€", "£", "¥", "₹", "৳"),
        "¢" to listOf("$", "€", "£"),
        "^" to listOf("ˆ", "˄"),
        "_" to listOf("—", "‾"),
        "=" to listOf("≠", "≈", "≤", "≥", "(", ")"),
        "°" to listOf("º", "∘"),
        "√" to listOf("∜"),
        "π" to listOf("ϖ"),
        "÷" to listOf("×", "/", "⁄"),
        "×" to listOf("÷", "·", "✕"),
        "±" to listOf("+", "-"),
        "∞" to listOf("∝"),
        "≠" to listOf("=", "≈"),
        "," to listOf("‚", "„"),
        "." to listOf(":", "·", "…"),
        // Number-pad minus sign (display −, inserts ASCII -).
        "−" to listOf("—", "_", "‐"),
        "।" to listOf("·", "…")
    )

    /**
     * Related Bangla letters/signs for Jatiyo/Probhat keys. The shift
     * variant (corner hint) is always first/default; these follow.
     * Keyed by both base and shifted characters so the popup stays
     * sensible with shift on or off.
     */
    private val banglaExtras: Map<String, List<String>> = mapOf(
        "ঙ" to listOf("ঞ", "ণ", "ন", "ম"),
        "ং" to listOf("ঃ", "ঁ"),
        "য" to listOf("জ", "ঝ"),
        "য়" to listOf("য", "জ"),
        "ড" to listOf("ড়", "ঢ়"),
        "ঢ" to listOf("ড", "ঢ়"),
        "প" to listOf("ব", "ভ"),
        "ফ" to listOf("প", "ব"),
        "ট" to listOf("ত", "থ"),
        "ঠ" to listOf("ট", "থ"),
        "চ" to listOf("জ", "ঝ"),
        "ছ" to listOf("চ", "ঝ"),
        "জ" to listOf("য", "য়"),
        "ঝ" to listOf("জ", "য"),
        "হ" to listOf("ঃ", "ং"),
        "ঞ" to listOf("ঙ", "ণ", "ন"),
        "গ" to listOf("ক", "খ"),
        "ঘ" to listOf("গ", "খ"),
        "ড়" to listOf("ড", "ঢ"),
        "ঢ়" to listOf("ড়", "ঢ"),
        "ৃ" to listOf("ঋ", "র"),
        "ৗ" to listOf("ৃ", "ঋ"),
        "ু" to listOf("উ", "ঊ"),
        "ূ" to listOf("ু", "উ"),
        "ি" to listOf("ই", "ঈ"),
        "ী" to listOf("ি", "ই"),
        "ব" to listOf("প", "ফ"),
        "ভ" to listOf("ব", "প"),
        "্" to listOf("ঁ", "ং", "ঃ"),
        "।" to listOf("…", "·"),
        "া" to listOf("আ"),
        "অ" to listOf("আ", "া"),
        "ক" to listOf("গ", "ঘ"),
        "খ" to listOf("ক", "ঘ"),
        "ত" to listOf("ট", "ঠ"),
        "থ" to listOf("ত", "ঠ"),
        "দ" to listOf("ড", "ঢ"),
        "ধ" to listOf("দ", "ঢ"),
        "ঁ" to listOf("ং", "ঃ"),
        "ঃ" to listOf("ং", "ঁ"),
        "ো" to listOf("ও", "ঔ"),
        "ৌ" to listOf("ো", "ও"),
        "ে" to listOf("এ", "ঐ"),
        "ৈ" to listOf("ে", "এ"),
        "র" to listOf("ড়", "ঢ়"),
        "ল" to listOf("র"),
        "ন" to listOf("ঙ", "ঞ"),
        "ণ" to listOf("ন", "ঙ"),
        "স" to listOf("শ"),
        "ষ" to listOf("শ", "স"),
        "ম" to listOf("ঙ", "ন"),
        "শ" to listOf("ষ", "স"),
        // Probhat-only base/shift characters.
        "এ" to listOf("ে", "ৈ"),
        "ঐ" to listOf("এ", "ে"),
        "ও" to listOf("ো", "ৌ"),
        "ঔ" to listOf("ও", "ো"),
        "ঊ" to listOf("ূ", "ু"),
        "ঈ" to listOf("ী", "ি"),
        "আ" to listOf("অ", "া"),
        "ঋ" to listOf("ৃ", "র")
    )
}
