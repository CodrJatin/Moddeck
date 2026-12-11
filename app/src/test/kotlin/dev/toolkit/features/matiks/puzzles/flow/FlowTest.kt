package dev.toolkit.features.matiks.puzzles.flow

import dev.toolkit.features.matiks.puzzle.PixelImage
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FlowTest {
    private fun screen(name: String): PixelImage {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$name"))
        return PixelImage(image.getRGB(0, 0, image.width, image.height, null, 0, image.width), image.width, image.height)
    }

    @Test
    fun readsBoardFromScreenshot() {
        val board = FlowReader.read(screen("flow-5x5-screen.png"), top = 232, bottom = 2186)
        assertNotNull(board)
        board!!
        assertEquals(5, board.rows)
        assertEquals(5, board.cols)
        assertEquals(3, board.colours.size)
        // Pairs by position: pink (0,3)+(4,0), green (0,4)+(3,3), blue (3,2)+(4,4).
        fun same(a: Int, b: Int) = board.dots[a] >= 0 && board.dots[a] == board.dots[b]
        assertTrue(same(3, 20))
        assertTrue(same(4, 18))
        assertTrue(same(17, 24))
        assertEquals(6, board.dots.count { it >= 0 })
    }

    @Test
    fun ignoresPathsAlreadyDrawn() {
        // Paint a pink path the way the game draws one: from the pink dot at (0,3) left
        // along the top row and down through (3,0) to the edge of the other pink dot's cell.
        // (A path stopped in the middle of a cell can't be told from a dot, so isn't tested.)
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/flow-5x5-screen.png"))
        val clean = FlowReader.read(screen("flow-5x5-screen.png"), top = 232, bottom = 2186)!!
        val pink = clean.colours[clean.dots[3]]
        fun centre(r: Int, c: Int) = (clean.colLines[c] + clean.colLines[c + 1]) / 2 to (clean.rowLines[r] + clean.rowLines[r + 1]) / 2
        val half = (clean.colLines[1] - clean.colLines[0]) * 3 / 10
        fun band(a: Pair<Int, Int>, b: Pair<Int, Int>) {
            for (x in minOf(a.first, b.first) - half..maxOf(a.first, b.first) + half)
                for (y in minOf(a.second, b.second) - half..maxOf(a.second, b.second) + half) image.setRGB(x, y, pink)
        }
        band(centre(0, 3), centre(0, 0))
        band(centre(0, 0), centre(3, 0).let { (x, y) -> x to y + half * 5 / 3 - half })
        val drawn = PixelImage(image.getRGB(0, 0, image.width, image.height, null, 0, image.width), image.width, image.height)
        val board = FlowReader.read(drawn, top = 232, bottom = 2186)
        assertNotNull(board)
        assertEquals(3, board!!.colours.size)
        assertEquals(clean.dots.map { it >= 0 }, board.dots.map { it >= 0 })
    }

    @Test
    fun solvesScreenshotBoard() {
        val board = FlowReader.read(screen("flow-5x5-screen.png"), top = 232, bottom = 2186)!!
        val result = FlowSolver.solve(board.rows, board.cols, board.dots)
        assertNotNull(result)
        assertValid(board.rows, board.cols, board.dots, result!!)
    }

    @Test
    fun solvesBigFilledBoard() {
        // 9x9: a snake through every cell cut into 9 paths of 9; the dots are each path's ends.
        val n = 9
        val dots = IntArray(n * n) { -1 }
        val order = (0 until n * n).map { k -> val r = k / n; r * n + if (r % 2 == 0) k % n else n - 1 - k % n }
        for (c in 0 until n) { dots[order[c * n]] = c; dots[order[c * n + n - 1]] = c }
        val started = System.currentTimeMillis()
        val result = FlowSolver.solve(n, n, dots)
        println("FLOW 9x9 solved in ${System.currentTimeMillis() - started} ms, ${result?.guesses} guesses")
        assertNotNull(result)
        assertValid(n, n, dots, result!!)
    }

    /**
     * A random board known to have a filled solution: a snake through every cell is
     * scrambled with "backbite" moves (still one path through every cell), then cut into
     * pieces of 3 to 2n cells; each piece's ends become a pair of dots.
     */
    private fun randomBoard(n: Int, random: Random): IntArray {
        var path = (0 until n * n).map { k -> val r = k / n; r * n + if (r % 2 == 0) k % n else n - 1 - k % n }
        fun neighbours(i: Int) = (0 until 4).mapNotNull { side ->
            val r = i / n + intArrayOf(-1, 0, 1, 0)[side]; val c = i % n + intArrayOf(0, 1, 0, -1)[side]
            (r * n + c).takeIf { r in 0 until n && c in 0 until n }
        }
        repeat(n * n * 30) {
            if (random.nextBoolean()) path = path.reversed()
            // Join the start to a random neighbour further along, reversing the part before it.
            val position = IntArray(n * n).also { pos -> path.forEachIndexed { k, cell -> pos[cell] = k } }
            val i = position[neighbours(path[0]).random(random)]
            if (i > 1) path = path.subList(0, i).reversed() + path.subList(i, path.size)
        }
        val dots = IntArray(n * n) { -1 }
        var start = 0
        var colour = 0
        while (start < path.size) {
            var end = minOf(path.size, start + 3 + random.nextInt(2 * n - 2))
            if (path.size - end < 3) end = path.size
            dots[path[start]] = colour
            dots[path[end - 1]] = colour
            colour++
            start = end
        }
        return dots
    }

    @Test
    fun solvesRandomFilledBoards() {
        for (n in listOf(6, 7, 8, 9, 10, 12)) {
            val random = Random(n)
            var worst = 0L; var total = 0L; var failed = 0
            val count = 15
            repeat(count) {
                val dots = randomBoard(n, random)
                val started = System.nanoTime()
                val result = FlowSolver.solve(n, n, dots, maxGuesses = 20_000)
                val ms = (System.nanoTime() - started) / 1_000_000
                total += ms; worst = maxOf(worst, ms)
                if (result == null) failed++ else assertValid(n, n, dots, result)
            }
            println("FLOW random ${n}x$n: avg ${total / count} ms, worst $worst ms, gave up on $failed of $count")
            // Random boards are much harder than designed ones; past 9x9 this only reports.
            if (n <= 9) assertEquals("gave up on a ${n}x$n board", 0, failed)
        }
    }

    @Test
    fun rejectsCrossingPairs() {
        // On a 2x2 board, diagonal pairs would have to cross.
        assertEquals(null, FlowSolver.solve(2, 2, intArrayOf(0, 1, 1, 0)))
    }

    private fun assertValid(rows: Int, cols: Int, dots: IntArray, result: FlowSolver.Result) {
        // Board filled, dots keep their colour, linked neighbours share a colour, links agree.
        assertTrue(result.colour.all { it >= 0 })
        dots.indices.filter { dots[it] >= 0 }.forEach { assertEquals(dots[it], result.colour[it]) }
        for (i in 0 until rows * cols) {
            val degree = Integer.bitCount(result.links[i])
            assertEquals(if (dots[i] >= 0) 1 else 2, degree)
            if (result.links[i] and 2 != 0) { assertTrue(result.links[i + 1] and 8 != 0); assertEquals(result.colour[i], result.colour[i + 1]) }
            if (result.links[i] and 4 != 0) { assertTrue(result.links[i + cols] and 1 != 0); assertEquals(result.colour[i], result.colour[i + cols]) }
        }
    }
}
