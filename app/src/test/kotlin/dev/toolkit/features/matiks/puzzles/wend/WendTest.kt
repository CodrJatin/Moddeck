package dev.toolkit.features.matiks.puzzles.wend

import dev.toolkit.features.matiks.puzzle.PixelImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WendTest {
    companion object {
        // Unit tests run from the module folder.
        val dictionary: WendDictionary by lazy { File("src/main/assets/wend/words.txt").inputStream().use(WendDictionary::load) }
    }

    // What Matiks announced for level 9 (texts in screen order, trimmed to the relevant ones).
    private fun screen(vararg completed: String) = listOf("WEND", "Skips", "2", "Word Length") +
        completed.map { "Completed ${it.length}-letter word: $it" } +
        listOf("3", "4", "5") +
        listOf(
            "U, row 1, column 3", "L, row 1, column 4",
            "H, row 2, column 1", "W, row 2, column 2", "C, row 2, column 3",
            "O, row 3, column 1", "K, row 3, column 3", "Y, row 3, column 4",
            "Y, row 4, column 1", "O, row 4, column 2", "U, row 4, column 3", "R, row 4, column 4",
            "Undo last word", "CLEAR", "Level 7", "M7", "9", "/ 20",
        )

    @Test
    fun parsesBoardFromScreenText() {
        val board = WendBoard.parse(screen("WHO"))
        assertNotNull(board)
        board!!
        assertEquals(4, board.rows)
        assertEquals(4, board.cols)
        assertEquals(listOf(3, 4, 5), board.lengths)
        assertEquals(listOf("who"), board.completed)
        assertEquals("  ul" + "hwc " + "o ky" + "your", String(board.letters).replace(0.toChar(), ' '))
    }

    @Test
    fun solvesLevel9() {
        val started = System.currentTimeMillis()
        val result = WendSolver.solve(WendBoard.parse(screen())!!, dictionary)
        println("WEND solved in ${System.currentTimeMillis() - started} ms, ${result?.answers} fitting answers")
        assertNotNull(result)
        assertEquals(setOf("who", "your", "lucky"), result!!.words.map { it.word }.toSet())
    }

    @Test
    fun skipsFoundWordsButStillUsesTheirCells() {
        val result = WendSolver.solve(WendBoard.parse(screen("WHO"))!!, dictionary)!!
        val solution = result.words.map { it.word }.toSet()
        assertEquals(setOf("who", "your", "lucky"), solution)
        // Every lettered cell is used exactly once.
        val cells = result.words.flatMap { it.cells.toList() }
        assertEquals(12, cells.size)
        assertEquals(12, cells.toSet().size)
    }

    @Test
    fun dictionaryLooksRight() {
        assertTrue(dictionary.size > 150_000)
        assertTrue(dictionary.contains("lucky"))
        assertTrue(dictionary.hasPrefix("luc"))
        assertTrue(!dictionary.hasPrefix("lqz"))
        assertEquals(10, dictionary.level("your"))
    }

    @Test
    fun solvesBig8x8WithElevenLetterWord() {
        // Eight words laid end to end along a snake (left to right, then right to left...).
        val words = listOf("information", "everything", "important", "business", "together", "problem", "people", "world")
        val letters = CharArray(64)
        words.joinToString("").forEachIndexed { k, ch ->
            val row = k / 8
            val col = if (row % 2 == 0) k % 8 else 7 - k % 8
            letters[row * 8 + col] = ch
        }
        val board = WendBoard(8, 8, letters, words.map { it.length }, emptyList())
        val started = System.currentTimeMillis()
        val paths = WendSolver.wordPaths(board, dictionary).size
        val result = WendSolver.solve(board, dictionary)
        println("WEND 8x8: $paths word paths, solved in ${System.currentTimeMillis() - started} ms, ${result?.answers} fitting answers, best = ${result?.words?.map { it.word }}")
        assertNotNull(result)
        val cells = result!!.words.flatMap { it.cells.toList() }
        assertEquals(64, cells.toSet().size)
        assertEquals(words.map { it.length }.sorted(), result.words.map { it.word.length }.sorted())
        assertTrue(result.words.any { it.word.length == 11 })
    }

    // Level 18: a 7x7 board that once failed to solve.
    private val level18 = listOf("WEND", "Word Length", "4", "5", "5", "6", "7", "8") + listOf(
        "P,1,1", "E,1,2", "Q,1,3", "C,1,7", "R,2,1", "U,2,3", "A,2,4", "E,2,7",
        "O,3,1", "D,3,2", "E,3,3", "L,3,4", "U,3,5", "T,3,6", "N,3,7", "F,4,1", "M,4,3", "R,4,5",
        "O,5,1", "D,5,2", "A,5,3", "N,5,4", "Y,5,5", "M,5,6", "U,6,1", "N,6,2", "D,6,4", "A,6,6", "T,6,7",
        "C,7,1", "U,7,2", "R,7,3", "S,7,4", "E,7,5", "E,7,7",
    ).map { val (l, r, c) = it.split(","); "$l, row $r, column $c" } + listOf("Level 7", "M7", "18", "/ 20")

    @Test
    fun solvesLevel18() {
        val board = WendBoard.parse(level18)!!
        val words = listOf("profound", "equal", "curse", "demand", "century", "mate")
        println("WEND18 levels " + words.map { it to dictionary.level(it) })
        println("WEND18 paths " + WendSolver.wordPaths(board, dictionary).map { it.word }.toSet().filter { it in words })
        val result = WendSolver.solve(board, dictionary)
        assertNotNull(result)
        assertEquals(words.toSet(), result!!.words.map { it.word }.toSet())
    }

    private fun topOf(fixture: String): Int? {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$fixture"))
        val screen = PixelImage(image.getRGB(0, 0, image.width, image.height, null, 0, image.width), image.width, image.height)
        return WendGeometry.top(screen, WendBoard.parse(level18)!!, left = 155, cell = 110, from = 232, to = 2168)
    }

    @Test
    fun findsBoardTopWithEmptyCellsAlongIt() {
        // Level 18's top row has three empty cells in a row; its tiles start at y = 702.
        val top = topOf("wend-7x7-screen.png")
        assertTrue("top was $top", top != null && top in 698..706)
    }

    @Test
    fun findsBoardTopWithFoundWordsColoured() {
        // The same board after MATE and CENTURY were found: their tiles turn green and yellow.
        val top = topOf("wend-7x7-found-screen.png")
        assertTrue("top was $top", top != null && top in 698..706)
    }
}
