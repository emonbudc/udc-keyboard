package xyz.repdoc.udckeyboard

import android.content.Context

/**
 * Bangla suggestion dictionary: top 25,000 words by frequency from the
 * Bangla main wordlist in Helium314/aosp-dictionaries, whose source lists
 * are the Leipzig Corpora Collection word lists under CC BY 4.0
 * (see THIRD_PARTY_NOTICES.md and the Credits section in the app).
 * Asset order is frequency order, so prefix matches come out ranked.
 */
object DictionaryWords {
    private var words: List<String>? = null

    fun load(context: Context) {
        if (words != null) return
        words = try {
            context.assets.open("bangla_words.txt").bufferedReader(Charsets.UTF_8)
                .useLines { it.filter { line -> line.isNotBlank() }.toList() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun count(): Int = words?.size ?: 0

    /** Words starting with [banglaPrefix], most frequent first. */
    fun matchesForPrefix(banglaPrefix: String, limit: Int = 5): List<String> {
        val list = words ?: return emptyList()
        if (banglaPrefix.isBlank()) return emptyList()
        val result = ArrayList<String>(limit)
        for (word in list) {
            if (word.length > banglaPrefix.length && word.startsWith(banglaPrefix)) {
                result.add(word)
                if (result.size >= limit) break
            }
        }
        return result
    }
}
