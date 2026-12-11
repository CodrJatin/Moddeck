package dev.toolkit.features.matiks.puzzles.queens

import dev.toolkit.features.matiks.puzzle.PixelImage
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueensTest {
    private fun screen(name: String): PixelImage {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$name"))
        return PixelImage(image.getRGB(0, 0, image.width, image.height, null, 0, image.width), image.width, image.height)
    }

    @Test
    fun readsBoardFromScreenshot() {
        val board = QueensReader.read(screen("queens-12x12-screen.png"), top = 232, bottom = 2168)
        assertNotNull(board)
        board!!
        assertEquals(12, board.n)
        // Eleven two-cell regions and one big one.
        val sizes = board.regions.toList().groupingBy { it }.eachCount().values.sorted()
        assertEquals(List(11) { 2 } + 122, sizes)
        // Pink is the pair at row 1, columns 1-2; orange the pair at rows 2-3, column 4.
        assertEquals(board.regions[1 * 12 + 1], board.regions[1 * 12 + 2])
        assertEquals(board.regions[2 * 12 + 4], board.regions[3 * 12 + 4])
        assertTrue(board.regions[1 * 12 + 1] != board.regions[2 * 12 + 4])
    }

    @Test
    fun solvesScreenshotBoard() {
        val board = QueensReader.read(screen("queens-12x12-screen.png"), top = 232, bottom = 2168)!!
        val started = System.nanoTime()
        val result = QueensSolver.solve(board.n, board.regions)
        println("QUEENS 12x12 solved in ${(System.nanoTime() - started) / 1_000_000} ms, ${result?.guesses} guesses")
        assertNotNull(result)
        assertValid(board.n, board.regions, result!!.queens)
    }

    /** Random regions grown around a random valid queen placement, so there's always an answer. */
    private fun randomBoard(n: Int, random: Random): IntArray? {
        val queens = IntArray(n) { -1 }
        fun place(r: Int): Boolean {
            if (r == n) return true
            for (c in (0 until n).shuffled(random)) {
                if ((0 until r).any { queens[it] == c || (r - it == 1 && abs(queens[it] - c) <= 1) }) continue
                queens[r] = c
                if (place(r + 1)) return true
            }
            return false
        }
        if (!place(0)) return null
        val regions = IntArray(n * n) { -1 }
        for (r in 0 until n) regions[r * n + queens[r]] = r
        var left = n * n - n
        while (left > 0) {
            val i = random.nextInt(n * n)
            if (regions[i] >= 0) continue
            val r = i / n; val c = i % n
            val next = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1).mapNotNull { (dr, dc) ->
                val nr = r + dr; val nc = c + dc
                if (nr in 0 until n && nc in 0 until n && regions[nr * n + nc] >= 0) regions[nr * n + nc] else null
            }
            if (next.isEmpty()) continue
            regions[i] = next.random(random)
            left--
        }
        return regions
    }

    @Test
    fun solvesRandomBoards() {
        for (n in listOf(6, 8, 10, 12, 14)) {
            val random = Random(n)
            var total = 0L; var worst = 0L; var guesses = 0
            val boards = generateSequence { randomBoard(n, random) }.filterNotNull().take(20).toList()
            for (regions in boards) {
                val started = System.nanoTime()
                val result = QueensSolver.solve(n, regions)
                val us = (System.nanoTime() - started) / 1000
                total += us; worst = maxOf(worst, us)
                assertNotNull(result)
                assertValid(n, regions, result!!.queens)
                guesses += result.guesses
            }
            println("QUEENS random ${n}x$n: avg ${total / boards.size} µs, worst $worst µs, ${guesses / boards.size.toFloat()} guesses/board")
        }
    }

    @Test
    fun rejectsImpossibleBoard() {
        // 2x2 can never fit two queens that don't touch.
        assertNull(QueensSolver.solve(2, intArrayOf(0, 0, 1, 1)))
    }

    private fun assertValid(n: Int, regions: IntArray, queens: IntArray) {
        assertEquals(n, queens.size)
        assertEquals(n, queens.toSet().size)                                 // one per column
        assertEquals(n, queens.indices.map { regions[it * n + queens[it]] }.toSet().size)  // one per region
        for (r in 1 until n) assertTrue(abs(queens[r] - queens[r - 1]) > 1)  // no touching
    }
}
