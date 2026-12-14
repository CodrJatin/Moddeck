package dev.moddeck.features.matiks.puzzles.tango

import dev.moddeck.features.matiks.puzzle.PixelImage
import dev.moddeck.features.matiks.puzzles.tango.TangoSolver.A
import dev.moddeck.features.matiks.puzzles.tango.TangoSolver.B
import dev.moddeck.features.matiks.puzzles.tango.TangoSolver.Link
import javax.imageio.ImageIO
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TangoTest {
    private fun screen(name: String): PixelImage {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$name"))
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        return PixelImage(pixels, image.width, image.height)
    }

    // Level M7 as on screen: A = pink, B = green.
    private val given = intArrayOf(
        0, 0, 0, 0, 0, 0,
        0, 0, 0, 0, 0, 0,
        0, 0, 0, 0, 0, A,
        0, 0, 0, B, 0, 0,
        A, B, 0, 0, 0, A,
        0, 0, B, 0, 0, B,
    )
    private val links = setOf(
        Link(2, 3, same = true),    // row 0, = between columns 2 and 3
        Link(14, 15, same = false), // row 2, × between columns 2 and 3
        Link(16, 22, same = true),  // column 4, = between rows 2 and 3
        Link(25, 31, same = false), // column 1, × between rows 4 and 5
    )

    @Test
    fun readsBoardFromScreenshot() {
        val board = TangoReader.read(screen("tango-6x6-screen.png"), top = 260, bottom = 2180)
        assertNotNull(board)
        board!!
        assertEquals(6, board.rows)
        assertEquals(6, board.cols)
        assertArrayEquals(given, board.cells)
        assertEquals(links, board.links.toSet())
    }

    @Test
    fun solvesByDeductionAlone() {
        val result = TangoSolver.solve(6, 6, given, links.toList())
        assertNotNull(result)
        assertEquals("no guessing needed", 0, result!!.guesses)
        assertValid(6, 6, given, links, result.cells)
    }

    @Test
    fun solvesLargerBoard() {
        // An 8x8 with only a few clues; checks size handling and the fallback path.
        val g = IntArray(64).also { it[0] = A; it[9] = B; it[27] = A; it[63] = B }
        val result = TangoSolver.solve(8, 8, g, listOf(Link(1, 2, same = true), Link(40, 48, same = false)))
        assertNotNull(result)
        assertValid(8, 8, g, setOf(Link(1, 2, true), Link(40, 48, false)), result!!.cells)
    }

    @Test
    fun rejectsImpossibleBoard() {
        // Three pinks in a row can never be completed.
        val g = IntArray(16).also { it[0] = A; it[1] = A; it[2] = A }
        assertEquals(null, TangoSolver.solve(4, 4, g, emptyList()))
    }

    private fun assertValid(rows: Int, cols: Int, given: IntArray, links: Set<Link>, cells: IntArray) {
        assertTrue(cells.all { it == A || it == B })
        given.indices.filter { given[it] != 0 }.forEach { assertEquals(given[it], cells[it]) }
        links.forEach { assertEquals(it.same, cells[it.a] == cells[it.b]) }
        val lines = List(rows) { r -> List(cols) { cells[r * cols + it] } } +
            List(cols) { c -> List(rows) { cells[it * cols + c] } }
        for (line in lines) {
            assertEquals(line.size / 2, line.count { it == A })
            assertTrue(line.windowed(3).none { it.toSet().size == 1 })
        }
    }
}
