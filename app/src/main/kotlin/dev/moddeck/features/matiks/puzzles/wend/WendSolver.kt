package dev.moddeck.features.matiks.puzzles.wend

/**
 * Splits a Wend board into words.
 *
 * Every lettered cell must belong to exactly one word, each word is a path through
 * up/down/left/right neighbours, and the word lengths must match the puzzle's.
 *
 * 1. List every path on the board that spells a dictionary word of a needed length,
 *    pruning a path as soon as no word starts with its letters.
 * 2. Choose paths that cover every cell exactly once (exact cover), always working on
 *    the cell that the fewest remaining paths can cover. A valid word that would leave
 *    letters that can't form the other words never survives this step.
 * 3. Of the complete answers that include the words already found, return the one made
 *    of the most common words.
 */
object WendSolver {
    class Placed(val word: String, val cells: IntArray)

    class Result(
        /** The chosen answer, one entry per word, in no particular order. */
        val words: List<Placed>,
        /** How many different complete answers fit the board (1 = unambiguous). */
        val answers: Int,
    )

    fun solve(board: WendBoard, dictionary: WendDictionary, maxAnswers: Int = 500): Result? {
        val open = board.letters.indices.filter { board.letters[it] != 0.toChar() }
        if (board.lengths.isEmpty() || board.lengths.sum() != open.size) return null

        val paths = wordPaths(board, dictionary)
        val covering = Array(board.letters.size) { mutableListOf<Int>() }
        paths.forEachIndexed { p, placed -> placed.cells.forEach { covering[it] += p } }

        val need = board.lengths.groupingBy { it }.eachCount().toMutableMap()
        val covered = BooleanArray(board.letters.size)
        val chosen = ArrayDeque<Int>()
        val answers = mutableListOf<List<Int>>()

        fun usable(p: Int): Boolean {
            val placed = paths[p]
            return (need[placed.cells.size] ?: 0) > 0 && placed.cells.none { covered[it] }
        }

        fun search() {
            if (answers.size >= maxAnswers) return
            // The uncovered cell with the fewest usable paths through it.
            var best = -1
            var bestCount = Int.MAX_VALUE
            for (cell in open) {
                if (covered[cell]) continue
                val count = covering[cell].count(::usable)
                if (count < bestCount) { best = cell; bestCount = count }
                if (count == 0) return
            }
            if (best < 0) { answers += chosen.toList(); return }
            for (p in covering[best]) {
                if (!usable(p)) continue
                val placed = paths[p]
                placed.cells.forEach { covered[it] = true }
                need[placed.cells.size] = need.getValue(placed.cells.size) - 1
                chosen.addLast(p)
                search()
                chosen.removeLast()
                need[placed.cells.size] = need.getValue(placed.cells.size) + 1
                placed.cells.forEach { covered[it] = false }
            }
        }
        search()

        val fitting = answers
            .map { answer -> answer.map { paths[it] } }
            .filter { answer -> containsAll(answer.map { it.word }, board.completed) }
            .distinctBy { answer -> answer.map { it.word + it.cells.joinToString(",") }.sorted() }
        val best = fitting.minByOrNull { answer -> answer.sumOf { dictionary.level(it.word) ?: 99 } } ?: return null
        return Result(best, fitting.size)
    }

    private fun containsAll(words: List<String>, required: List<String>): Boolean {
        val left = words.toMutableList()
        return required.all { left.remove(it) }
    }

    /** Every path that spells a word whose length is one the puzzle needs. */
    fun wordPaths(board: WendBoard, dictionary: WendDictionary): List<Placed> {
        val lengths = board.lengths.toSet()
        val maxLength = lengths.maxOrNull() ?: return emptyList()
        val out = mutableListOf<Placed>()
        val path = IntArray(maxLength)
        val used = BooleanArray(board.letters.size)
        val text = StringBuilder()

        fun extend(cell: Int, depth: Int) {
            path[depth] = cell
            used[cell] = true
            text.append(board.letters[cell])
            val word = text.toString()
            if (dictionary.hasPrefix(word)) {
                if (depth + 1 in lengths && dictionary.contains(word)) out += Placed(word, path.copyOf(depth + 1))
                if (depth + 1 < maxLength) {
                    val r = cell / board.cols
                    val c = cell % board.cols
                    for ((dr, dc) in NEIGHBOURS) {
                        val nr = r + dr
                        val nc = c + dc
                        if (nr !in 0 until board.rows || nc !in 0 until board.cols) continue
                        val next = nr * board.cols + nc
                        if (!used[next] && board.letters[next] != 0.toChar()) extend(next, depth + 1)
                    }
                }
            }
            text.setLength(text.length - 1)
            used[cell] = false
        }

        for (cell in board.letters.indices) if (board.letters[cell] != 0.toChar()) extend(cell, 0)
        return out
    }

    private val NEIGHBOURS = listOf(-1 to 0, 0 to 1, 1 to 0, 0 to -1)
}
