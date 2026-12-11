package dev.toolkit.features.matiks.puzzles.wend

/**
 * A Wend board as Matiks describes it to accessibility services.
 *
 * Each letter is announced as "U, row 1, column 3"; cells with no letter are empty and
 * not part of any word. "Word Length" is followed by the lengths of the hidden words,
 * and found words are announced as "Completed 3-letter word: WHO".
 */
class WendBoard(
    val rows: Int,
    val cols: Int,
    /** Lowercase letter per cell, row by row; 0 for an empty cell. */
    val letters: CharArray,
    /** Lengths of all hidden words, including ones already found. */
    val lengths: List<Int>,
    /** Words already found, lowercase. */
    val completed: List<String>,
) {
    companion object {
        private val LETTER = Regex("""^([A-Z]), row (\d+), column (\d+)$""")
        private val COMPLETED = Regex("""^Completed (\d+)-letter word: ([A-Z]+)$""")
        private val NUMBER = Regex("""^\d+$""")

        /** Builds a board from the screen's texts, in screen order. Null if it isn't a Wend board. */
        fun parse(texts: List<String>): WendBoard? {
            val cells = texts.mapNotNull { LETTER.matchEntire(it) }
                .map { Triple(it.groupValues[1][0].lowercaseChar(), it.groupValues[2].toInt(), it.groupValues[3].toInt()) }
            if (cells.isEmpty()) return null
            val start = texts.indexOf("Word Length")
            val firstLetter = texts.indexOfFirst { LETTER.matches(it) }
            if (start < 0 || firstLetter < start) return null
            val lengths = texts.subList(start + 1, firstLetter).filter { NUMBER.matches(it) }.map { it.toInt() }
            val completed = texts.mapNotNull { COMPLETED.matchEntire(it)?.groupValues?.get(2)?.lowercase() }
            val rows = cells.maxOf { it.second }
            val cols = cells.maxOf { it.third }
            val letters = CharArray(rows * cols)
            for ((ch, r, c) in cells) letters[(r - 1) * cols + (c - 1)] = ch
            return WendBoard(rows, cols, letters, lengths, completed)
        }
    }
}
