package dev.toolkit.features.matiks.puzzles.pipes

import dev.toolkit.features.matiks.puzzle.PixelImage
import javax.imageio.ImageIO
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PipesTest {
    private fun board(name: String): PixelImage {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$name"))
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        return PixelImage(pixels, image.width, image.height)
    }

    // Level 7 as it appears on screen (N=1 E=2 S=4 W=8).
    private val level7 = intArrayOf(
        9, 7, 10, 2, 4,
        5, 5, 2, 12, 6,
        1, 14, 11, 13, 2,
        1, 11, 9, 3, 13,
        8, 10, 14, 8, 4,
    )

    @Test
    fun readsTilesFromScreenshot() {
        assertArrayEquals(level7, PipesReader.read(board("pipes-5x5.png"), 5))
    }

    @Test
    fun detectsGridSizeAndSolves() {
        val grid = PipesPuzzle.solveGrid(board("pipes-5x5.png"))
        assertNotNull(grid)
        grid!!
        assertEquals(5, grid.rows)
        assertEquals(5, grid.cols)
        assertArrayEquals(level7, grid.tiles)
        assertTrue(PipesSolver.isConnected(5, 5, grid.target))
        // Every target tile is a rotation of the tile on screen.
        grid.target.indices.forEach { assertTrue(grid.target[it] in Pipes.rotations(grid.tiles[it])) }
    }

    @Test
    fun solvesNonSquareBoard() {
        // 2 rows x 3 cols, solved form:  ╶ ┬ ╴ / ╶ ┴ ╴  (given here scrambled).
        val tiles = intArrayOf(
            Pipes.N, Pipes.N or Pipes.E or Pipes.W, Pipes.S,
            Pipes.W, Pipes.E or Pipes.S or Pipes.W, Pipes.N,
        )
        val target = PipesSolver.solve(rows = 2, cols = 3, tiles = tiles)
        assertNotNull(target)
        assertTrue(PipesSolver.isConnected(2, 3, target!!))
    }

    @Test
    fun findsBoardWithSourceTileLitUp() {
        // A 6x6 whose source and the tile next to it are drawn filled green (water flowing).
        // Matiks reported it at [75,286][1005,616].
        val found = PipesPuzzle.locate(board("pipes-6x6-source-screen.png"), left = 75, width = 930, from = 232, to = 2112)
        assertNotNull(found)
        assertEquals(6, found!!.grid.cols)
        assertTrue(PipesSolver.isConnected(6, 6, found.grid.target))
    }

    @Test
    fun findsBoardWhenAnotherViewIsReportedFirst() {
        // Matiks also had a hidden view at [155,286][925,2112]; the board is under [75,286][1005,616].
        val screen = board("pipes-6x6-b-screen.png")
        assertNull(PipesPuzzle.locate(screen, left = 155, width = 770, from = 232, to = 2186))
        // So the solver tries each reported position; the board's own one finds it.
        assertNotNull(PipesPuzzle.locate(screen, left = 75, width = 930, from = 232, to = 2186))
    }

    @Test
    fun findsBoardOnceTheMenuButtonIsPaintedOut() {
        // A capture with Toolkit's three-dot button at [939,277][1035,383], inside the
        // board's columns; it hides the board's top. The service paints it out before reading.
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/pipes-6x6-failed-screen.png"))
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        assertNull(PipesPuzzle.locate(PixelImage(pixels, image.width, image.height), left = 75, width = 930, from = 232, to = 2179))
        val fill = pixels[277 * image.width + 935]
        for (y in 277 until 383) for (x in 939 until 1035) pixels[y * image.width + x] = fill
        assertNotNull(PipesPuzzle.locate(PixelImage(pixels, image.width, image.height), left = 75, width = 930, from = 232, to = 2179))
    }

    @Test
    fun findsAndSolvesBigBoardOnFullScreen() {
        // Matiks reported this board at [75,286][1005,616]: right left/right edges, wrong top.
        val started = System.currentTimeMillis()
        val found = PipesPuzzle.locate(board("pipes-10x10-screen.png"), left = 75, width = 930, from = 232, to = 2186)
        val took = System.currentTimeMillis() - started
        assertNotNull(found)
        found!!
        assertEquals(10, found.grid.cols)
        assertEquals(10, found.grid.rows)
        assertTrue("board top ${found.top}", found.top in 608..620)
        assertTrue(PipesSolver.isConnected(10, 10, found.grid.target))
        println("10x10 located and solved in ${took}ms")
    }

    @Test
    fun rotatesClockwise() {
        assertEquals(Pipes.E, Pipes.rotateClockwise(Pipes.N))
        assertEquals(Pipes.N, Pipes.rotateClockwise(Pipes.W))
        assertEquals(Pipes.N or Pipes.E, Pipes.rotateClockwise(Pipes.N or Pipes.W))
    }
}
