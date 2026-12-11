package dev.toolkit.features.matiks.puzzles.zip

import dev.toolkit.features.matiks.puzzle.PixelImage
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZipTest {
    private fun screen(name: String): PixelImage {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$name"))
        return PixelImage(image.getRGB(0, 0, image.width, image.height, null, 0, image.width), image.width, image.height)
    }

    private fun board() = ZipReader.read(screen("zip-6x6-screen.png"), top = 232, bottom = 2168)!!

    // zip-6x6-screen.png: number per cell.
    private val numbers = mapOf(2 to 2, 7 to 7, 16 to 6, 17 to 1, 24 to 3, 26 to 5, 35 to 4)

    /** Prints signatures to paste into ZipPuzzle.TEMPLATES. */
    @Test
    fun printTemplates() {
        val board = board()
        board.numbered.forEachIndexed { d, cell ->
            println("TEMPLATE        ${numbers[cell]} to floatArrayOf(${board.signatures[d].joinToString(", ") { "%.2ff".format(it) }}),")
        }
    }

    @Test
    fun readsBoard() {
        val board = board()
        assertEquals(6, board.n)
        assertEquals(numbers.keys.sorted(), board.numbered)
        assertEquals(listOf(24), board.right.indices.filter { board.right[it] })
        assertEquals(listOf(14, 21, 28), board.down.indices.filter { board.down[it] })
    }

    @Test
    fun recognisesNumbers() {
        val board = board()
        val first = ZipPuzzle.numberings(board).first()
        assertEquals(numbers, board.numbered.associateWith { first[it] })
    }

    @Test
    fun solvesScreenshotBoard() {
        val board = board()
        val cells = IntArray(36).also { a -> numbers.forEach { (cell, v) -> a[cell] = v } }
        val started = System.nanoTime()
        val result = ZipSolver.solve(6, cells, board.right, board.down)
        println("ZIP 6x6 solved in ${(System.nanoTime() - started) / 1000} µs, ${result?.steps} steps")
        assertNotNull(result)
        assertValid(6, cells, board.right, board.down, result!!.path)
    }

    @Test
    fun rejectsBoardSplitByWalls() {
        // A 2x2 with a wall down the middle: no path can cover both halves.
        val right = booleanArrayOf(true, false, true, false)
        assertNull(ZipSolver.solve(2, intArrayOf(1, 0, 0, 2), right, BooleanArray(4)))
    }

    /**
     * A random board with a known answer: a random path through every cell (a snake shuffled
     * with "backbite" moves), numbers on its ends and a few cells along it, and walls on some
     * edges the path doesn't use.
     */
    private fun randomBoard(n: Int, random: Random): Triple<IntArray, BooleanArray, BooleanArray> {
        var path = (0 until n * n).map { k -> val r = k / n; r * n + if (r % 2 == 0) k % n else n - 1 - k % n }
        fun neighbours(i: Int) = listOf(-n, 1, n, -1).map { i + it }.filter { j ->
            j in 0 until n * n && (abs(j % n - i % n) + abs(j / n - i / n)) == 1
        }
        repeat(n * n * 30) {
            if (random.nextBoolean()) path = path.reversed()
            val pos = IntArray(n * n).also { p -> path.forEachIndexed { k, c -> p[c] = k } }
            val i = pos[neighbours(path[0]).random(random)]
            if (i > 1) path = path.subList(0, i).reversed() + path.subList(i, path.size)
        }
        val numbers = IntArray(n * n)
        val stops = (listOf(0, path.size - 1) + (1 until path.size - 1).shuffled(random).take(n)).sorted()
        stops.forEachIndexed { k, at -> numbers[path[at]] = k + 1 }
        val used = path.zipWithNext().map { (a, b) -> minOf(a, b) to maxOf(a, b) }.toSet()
        val right = BooleanArray(n * n) { i -> i % n < n - 1 && (i to i + 1) !in used && random.nextInt(6) == 0 }
        val down = BooleanArray(n * n) { i -> i / n < n - 1 && (i to i + n) !in used && random.nextInt(6) == 0 }
        return Triple(numbers, right, down)
    }

    @Test
    fun solvesRandomBoards() {
        for (n in listOf(5, 6, 7, 8, 9, 10)) {
            val random = Random(n)
            var total = 0L; var worst = 0L; var failed = 0
            repeat(20) {
                val (numbers, right, down) = randomBoard(n, random)
                val started = System.nanoTime()
                val result = ZipSolver.solve(n, numbers, right, down, maxSteps = 200_000)
                val ms = (System.nanoTime() - started) / 1_000_000
                total += ms; worst = maxOf(worst, ms)
                if (result == null) failed++ else assertValid(n, numbers, right, down, result.path)
            }
            println("ZIP random ${n}x$n: avg ${total / 20} ms, worst $worst ms, gave up on $failed of 20")
            if (n <= 8) assertEquals("gave up on a ${n}x$n board", 0, failed)
        }
    }

    private fun assertValid(n: Int, numbers: IntArray, right: BooleanArray, down: BooleanArray, path: IntArray) {
        assertEquals((0 until n * n).toSet(), path.toSet())
        assertEquals(1, numbers[path.first()])
        assertEquals(numbers.max(), numbers[path.last()])
        val order = path.map { numbers[it] }.filter { it > 0 }
        assertEquals(order.sorted(), order)
        for ((a, b) in path.toList().zipWithNext()) {
            val lo = minOf(a, b); val hi = maxOf(a, b)
            assertTrue(abs(a % n - b % n) + abs(a / n - b / n) == 1)
            assertTrue(if (hi - lo == 1) !right[lo] else !down[lo])
        }
    }

    private fun readAndSolve(fixture: String, expected: Map<Int, Int>) {
        val board = ZipReader.read(screen(fixture), top = 232, bottom = 2168)!!
        val numbers = ZipPuzzle.numberings(board).first()
        assertEquals(expected, board.numbered.associateWith { numbers[it] })
        val result = ZipSolver.solve(board.n, numbers, board.right, board.down)
        assertNotNull(result)
        assertValid(board.n, numbers, board.right, board.down, result!!.path)
    }

    @Test
    fun readsAndSolvesSecondBoard() = readAndSolve("zip-6x6-b-screen.png", mapOf(1 to 7, 5 to 5, 8 to 6, 15 to 4, 19 to 1, 25 to 2, 29 to 3))

    @Test
    fun readsNumbersOverDrawnPath() =
        // The player's path is drawn in green under the discs.
        readAndSolve("zip-6x6-solved-screen.png", mapOf(9 to 5, 12 to 6, 14 to 7, 16 to 4, 22 to 1, 24 to 3, 28 to 2))

    @Test
    fun readsTwoDigitNumbersOn8x8() = readAndSolve(
        "zip-8x8-screen.png",
        mapOf(0 to 3, 7 to 11, 10 to 1, 13 to 12, 19 to 2, 25 to 8, 28 to 13, 29 to 14, 40 to 4, 42 to 9, 47 to 10, 50 to 7, 55 to 6, 59 to 5),
    )

    @Test
    fun readsThinOneInTenAndFourteen() =
        // The "1" of 10 and 14 is drawn thinner here; read loosely they swapped, and the
        // swapped numbers also have a path, so the answer came out wrong.
        readAndSolve(
            "zip-8x8-b-screen.png",
            mapOf(0 to 5, 5 to 6, 20 to 14, 22 to 10, 25 to 12, 26 to 13, 28 to 11, 31 to 7, 40 to 4, 44 to 1, 46 to 9, 51 to 2, 57 to 3, 63 to 8),
        )
}
