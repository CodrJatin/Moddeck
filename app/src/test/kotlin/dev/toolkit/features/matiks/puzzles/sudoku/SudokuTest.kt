package dev.toolkit.features.matiks.puzzles.sudoku

import dev.toolkit.features.matiks.puzzle.PixelImage
import javax.imageio.ImageIO
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SudokuTest {
    private fun screen(name: String): PixelImage {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$name"))
        return PixelImage(image.getRGB(0, 0, image.width, image.height, null, 0, image.width), image.width, image.height)
    }

    private fun grid(vararg rows: String) = rows.joinToString("").map { it - '0' }.toIntArray()

    // The board in sudoku-9x9-screen.png.
    private val nine = grid(
        "060020900", "300907000", "000650000",
        "004000000", "090073000", "003040071",
        "005708009", "107002060", "030000040",
    )

    // The daily-puzzle 6x6 board in sudoku-6x6-daily-screen.png (2x3 boxes).
    private val six = grid("210040", "400012", "124065", "035401", "360254", "540006")

    @Test
    fun reads9x9() {
        val board = SudokuReader.read(screen("sudoku-9x9-screen.png"), top = 232, bottom = 2168)
        assertNotNull(board)
        assertEquals(9, board!!.n)
        assertEquals(3, board.boxRows)
        assertArrayEquals(nine, board.digits)
    }

    @Test
    fun reads6x6() {
        val board = SudokuReader.read(screen("sudoku-6x6-daily-screen.png"), top = 260, bottom = 1500)
        assertNotNull(board)
        assertEquals(6, board!!.n)
        assertEquals(2, board.boxRows)
        assertEquals(3, board.boxCols)
        assertArrayEquals(six, board.digits)
    }

    /**
     * sudoku-6x6-selected-screen.png: Matiks' "Feeling stuck?" bubble hides the right half of
     * the board's top border, and the selected cell (top left) is filled green.
     */
    @Test
    fun readsBoardUnderHintBubble() {
        val board = SudokuReader.read(screen("sudoku-6x6-selected-screen.png"), top = 232, bottom = 1585)
        assertNotNull(board)
        assertEquals(6, board!!.n)
        assertArrayEquals(grid("600004", "314006", "400005", "062010", "003002", "200350"), board.digits)
        assertNotNull(SudokuSolver.solve(6, 2, 3, board.digits))
    }

    @Test
    fun solves9x9() {
        val started = System.nanoTime()
        val result = SudokuSolver.solve(9, 3, 3, nine)
        println("SUDOKU 9x9 solved in ${(System.nanoTime() - started) / 1000} µs, ${result?.guesses} guesses")
        assertNotNull(result)
        assertValid(9, 3, 3, nine, result!!.digits)
    }

    @Test
    fun readsAndSolvesSecond9x9() {
        val board = SudokuReader.read(screen("sudoku-9x9-b-screen.png"), top = 232, bottom = 2168)
        assertNotNull(board)
        println("SUDOKU b " + board!!.digits.joinToString("").chunked(9))
        val result = SudokuSolver.solve(9, 3, 3, board.digits)
        assertNotNull(result)
        assertValid(9, 3, 3, board.digits, result!!.digits)
    }

    @Test
    fun reads6x6FromPuzzleRun() {
        val board = SudokuReader.read(screen("sudoku-6x6-screen.png"), top = 232, bottom = 2168)!!
        assertEquals(2, board.boxRows)
        assertEquals(3, board.boxCols)
        val expected = grid("005026", "302451", "650003", "201000", "000005", "000102")
        assertArrayEquals(expected, board.digits)
        assertValid(6, 2, 3, expected, SudokuSolver.solve(6, 2, 3, expected)!!.digits)
    }

    @Test
    fun solves6x6() {
        val result = SudokuSolver.solve(6, 2, 3, six)
        assertNotNull(result)
        assertValid(6, 2, 3, six, result!!.digits)
    }

    @Test
    fun solvesHardest9x9() {
        // A well-known very hard puzzle ("Arto Inkala's").
        val hard = grid(
            "800000000", "003600000", "070090200", "050007000", "000045700",
            "000100030", "001000068", "008500010", "090000400",
        )
        val started = System.nanoTime()
        val result = SudokuSolver.solve(9, 3, 3, hard)
        println("SUDOKU hardest solved in ${(System.nanoTime() - started) / 1000} µs, ${result?.guesses} guesses")
        assertNotNull(result)
        assertValid(9, 3, 3, hard, result!!.digits)
    }

    @Test
    fun rejectsContradiction() {
        val bad = nine.copyOf().also { it[0] = 6 }  // a second 6 in the top row
        assertNull(SudokuSolver.solve(9, 3, 3, bad))
    }

    private fun assertValid(n: Int, br: Int, bc: Int, givens: IntArray, digits: IntArray) {
        for (i in givens.indices) if (givens[i] != 0) assertEquals(givens[i], digits[i])
        val full = (1..n).toSet()
        for (k in 0 until n) {
            assertEquals(full, (0 until n).map { digits[k * n + it] }.toSet())
            assertEquals(full, (0 until n).map { digits[it * n + k] }.toSet())
            val r0 = k / (n / bc) * br; val c0 = k % (n / bc) * bc
            assertEquals(full, (0 until n).map { digits[(r0 + it / bc) * n + c0 + it % bc] }.toSet())
        }
        assertTrue(digits.all { it in 1..n })
    }
}
