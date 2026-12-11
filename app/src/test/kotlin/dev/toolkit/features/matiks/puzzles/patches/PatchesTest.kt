package dev.toolkit.features.matiks.puzzles.patches

import dev.toolkit.features.matiks.puzzle.PixelImage
import javax.imageio.ImageIO
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PatchesTest {
    private fun screen(name: String): PixelImage {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$name"))
        return PixelImage(image.getRGB(0, 0, image.width, image.height, null, 0, image.width), image.width, image.height)
    }

    private fun board() = PatchesReader.read(screen("patches-8x8-screen.png"), top = 232, bottom = 2168)!!

    @Test
    fun readsBoard() {
        val board = board()
        assertEquals(8, board.n)
        val read = board.clues.associate { it.cell to (it.shape to it.size) }
        val tall6 = PatchShape.TALL to 6
        val any4 = PatchShape.ANY to 4
        assertEquals(
            mapOf(
                4 to (PatchShape.ANY to null), 9 to tall6, 14 to (PatchShape.TALL to 12), 19 to tall6, 25 to tall6,
                26 to any4, 36 to tall6, 44 to tall6, 51 to tall6, 54 to any4, 56 to any4,
            ),
            read,
        )
    }

    @Test
    fun solvesScreenshotBoard() {
        val board = board()
        val started = System.nanoTime()
        val patches = PatchesSolver.solve(board.n, board.clues)
        println("PATCHES 8x8 solved in ${(System.nanoTime() - started) / 1000} µs")
        assertNotNull(patches)
        assertValid(board.n, board.clues, patches!!)
    }

    @Test
    fun rejectsImpossibleBoard() {
        // Two 3-cell clues can't share a 2x2 board.
        val clues = listOf(PatchClue(0, PatchShape.ANY, 3, 0), PatchClue(3, PatchShape.ANY, 3, 0))
        assertNull(PatchesSolver.solve(2, clues))
    }

    /** A random board with an answer: the grid cut into random rectangles, a clue in each. */
    private fun randomBoard(n: Int, random: Random): List<PatchClue> {
        val owner = IntArray(n * n) { -1 }
        val clues = mutableListOf<PatchClue>()
        for (cell in 0 until n * n) {
            if (owner[cell] >= 0) continue
            val r = cell / n; val c = cell % n
            var w = 1
            while (c + w < n && owner[r * n + c + w] < 0 && w < 4 && random.nextInt(3) > 0) w++
            var h = 1
            while (r + h < n && h < 4 && random.nextInt(3) > 0) h++
            for (dr in 0 until h) for (dc in 0 until w) owner[(r + dr) * n + c + dc] = clues.size
            val at = (r + random.nextInt(h)) * n + c + random.nextInt(w)
            val shape = when {
                random.nextInt(4) == 0 -> PatchShape.ANY
                h > w -> PatchShape.TALL
                w > h -> PatchShape.WIDE
                else -> PatchShape.SQUARE
            }
            clues += PatchClue(at, shape, if (random.nextInt(6) == 0) null else w * h, 0)
        }
        return clues
    }

    @Test
    fun solvesRandomBoards() {
        for (n in listOf(6, 8, 10, 12)) {
            val random = Random(n)
            var total = 0L; var worst = 0L
            repeat(20) {
                val clues = randomBoard(n, random)
                val started = System.nanoTime()
                val patches = PatchesSolver.solve(n, clues)
                val us = (System.nanoTime() - started) / 1000
                total += us; worst = maxOf(worst, us)
                assertNotNull(patches)
                assertValid(n, clues, patches!!)
            }
            println("PATCHES random ${n}x$n: avg ${total / 20} µs, worst $worst µs")
        }
    }

    private fun assertValid(n: Int, clues: List<PatchClue>, patches: List<PatchesSolver.Patch>) {
        val owner = IntArray(n * n) { -1 }
        for (p in patches) for (r in p.top until p.top + p.height) for (c in p.left until p.left + p.width) {
            assertEquals(-1, owner[r * n + c])
            owner[r * n + c] = p.clue
        }
        assertTrue(owner.all { it >= 0 })
        for (p in patches) {
            val clue = clues[p.clue]
            assertEquals(p.clue, owner[clue.cell])
            clue.size?.let { assertEquals(it, p.width * p.height) }
            when (clue.shape) {
                PatchShape.TALL -> assertTrue(p.height > p.width)
                PatchShape.WIDE -> assertTrue(p.width > p.height)
                PatchShape.SQUARE -> assertEquals(p.width, p.height)
                PatchShape.ANY -> Unit
            }
        }
    }

    /** Prints digit signatures to paste into PatchesReader.DIGITS. */
    @Test
    fun printDigits() {
        fun print(fixture: String, cell: Int, digits: String) {
            val image = screen(fixture)
            val clue = PatchesReader.read(image, top = 232, bottom = 2168)!!.clues.first { it.cell == cell }
            val (l, t, r, b) = clue.tile.toList()
            PatchesReader.glyphs(image, l, t, r, b)!!.forEachIndexed { k, sig ->
                println("DIGIT        ${digits[k]} to floatArrayOf(${sig.joinToString(", ") { "%.2ff".format(it) }}),")
            }
        }
        print("patches-8x8-wide-screen.png", 6 * 8 + 3, "10")
        print("patches-8x8-wide-screen.png", 1 * 8 + 0, "2")
        print("patches-8x8-screen.png", 26, "4")
        print("patches-8x8-screen.png", 9, "6")
    }

    @Test
    fun readsWideTilesAndTen() {
        val board = PatchesReader.read(screen("patches-8x8-wide-screen.png"), top = 232, bottom = 2168)!!
        val T = PatchShape.TALL; val W = PatchShape.WIDE
        assertEquals(
            mapOf(
                1 to (T to null), 4 to (W to null), 8 to (T to 2), 16 to (T to null), 17 to (T to null),
                19 to (W to 2), 22 to (T to null), 31 to (T to 2), 32 to (T to null), 34 to (PatchShape.ANY to null),
                43 to (W to null), 47 to (T to 2), 51 to (W to 10), 56 to (T to 2), 63 to (T to null),
            ),
            board.clues.associate { it.cell to (it.shape to it.size) },
        )
        assertTrue("all numbers read surely", board.clues.all { it.sizeSure })
        val patches = PatchesSolver.solve(board.n, board.clues)
        assertNotNull(patches)
        assertValid(board.n, board.clues, patches!!)
    }

    @Test
    fun reads7x7WithNine() {
        val board = PatchesReader.read(screen("patches-7x7-screen.png"), top = 232, bottom = 2168)!!
        val T = PatchShape.TALL; val W = PatchShape.WIDE; val A = PatchShape.ANY
        assertEquals(
            mapOf(10 to (A to 9), 14 to (T to 6), 19 to (T to 6), 22 to (W to 6), 27 to (A to 4), 32 to (A to 4), 37 to (A to 4), 39 to (W to 6), 43 to (A to 4)),
            board.clues.associate { it.cell to (it.shape to it.size) },
        )
        assertTrue(board.clues.all { it.sizeSure })
        assertValid(board.n, board.clues, PatchesSolver.solve(board.n, board.clues)!!)
    }
}
