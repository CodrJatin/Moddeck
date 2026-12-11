package dev.toolkit.features.matiks.puzzles.wend

import java.io.InputStream

/**
 * English words with a commonness level (SCOWL: 10 = most common, 80 = rare).
 * Words are kept sorted so prefix checks are a binary search.
 */
class WendDictionary(levels: Map<String, Int>) {
    private val words: Array<String> = levels.keys.sorted().toTypedArray()
    private val level: Map<String, Int> = levels

    val size get() = words.size

    fun contains(word: String): Boolean = word in level

    /** Commonness level of [word], or null if it isn't a word. Lower is more common. */
    fun level(word: String): Int? = level[word]

    /** True if some word starts with [prefix]. */
    fun hasPrefix(prefix: String): Boolean {
        var i = java.util.Arrays.binarySearch(words, prefix)
        if (i >= 0) return true
        i = -i - 1
        return i < words.size && words[i].startsWith(prefix)
    }

    companion object {
        /** Reads the bundled format: '#' comments, '@N' level headers, one word per line. */
        fun load(input: InputStream): WendDictionary {
            val levels = HashMap<String, Int>(200_000)
            var current = 99
            input.bufferedReader().useLines { lines ->
                for (line in lines) {
                    when {
                        line.isEmpty() || line[0] == '#' -> Unit
                        line[0] == '@' -> current = line.substring(1).toInt()
                        else -> levels[line] = current
                    }
                }
            }
            return WendDictionary(levels)
        }
    }
}
