package xyz.repdoc.udckeyboard

import android.content.Context

/**
 * Bundled next-word (bigram) data: for 7,543 common Bangla words, up to
 * four likely next words, extracted from the bigram entries of the Bangla
 * main wordlist in Helium314/aosp-dictionaries (source lists: Leipzig
 * Corpora Collection, CC BY 4.0 — see THIRD_PARTY_NOTICES.md and the
 * Credits section in the app). Only words from our bundled top-25,000
 * dictionary were kept, in the source file's order (most likely first).
 * User-learned bigrams (LearnedWordsDb.userNextWords) rank before these.
 *
 * Asset format, one line per word: prev<TAB>next1 next2 next3 next4
 */
object BigramWords {
    private var map: Map<String, List<String>>? = null

    fun load(context: Context) {
        if (map != null) return
        map = try {
            val result = HashMap<String, List<String>>()
            context.assets.open("bangla_bigrams.txt").bufferedReader(Charsets.UTF_8)
                .useLines { lines ->
                    lines.forEach { line ->
                        val tab = line.indexOf('\t')
                        if (tab > 0) {
                            val prev = line.substring(0, tab)
                            val next = line.substring(tab + 1)
                                .split(' ').filter { it.isNotBlank() }
                            if (next.isNotEmpty()) result[prev] = next
                        }
                    }
                }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** Likely next words after [prev], most likely first. */
    fun nextWords(prev: String): List<String> = map?.get(prev) ?: emptyList()

    fun count(): Int = map?.size ?: 0
}
