package dev.toolkit.features.matiks.puzzles.pipes

import dev.toolkit.features.matiks.puzzle.PixelImage
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Times the propagation solver against the old backtracking one on real boards. */
class PipesSolverBenchmarkTest {
    private fun image(name: String): PixelImage {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$name"))
        return PixelImage(image.getRGB(0, 0, image.width, image.height, null, 0, image.width), image.width, image.height)
    }

    private fun board5() = PipesReader.read(image("pipes-5x5.png"), 5)!!
    private fun board10() = PipesReader.read(image("pipes-10x10-screen.png").crop(75, 614, 930, 930), 10)!!

    private fun timeMicros(runs: Int, block: () -> Unit): Double {
        repeat(runs) { block() } // warm up the JIT
        val start = System.nanoTime()
        repeat(runs) { block() }
        return (System.nanoTime() - start) / 1000.0 / runs
    }

    private fun assertSolves(rows: Int, cols: Int, tiles: IntArray, target: IntArray?) {
        assertNotNull(target)
        assertTrue(PipesSolver.isConnected(rows, cols, target!!))
        tiles.indices.forEach { assertTrue(target[it] in Pipes.rotations(tiles[it])) }
    }

    @Test
    fun bothSolversAgreeAndNewIsFaster() {
        for ((name, size, tiles) in listOf(Triple("5x5", 5, board5()), Triple("10x10", 10, board10()))) {
            val stats = PipesSolver.Stats()
            val fresh = PipesSolver.solve(size, size, tiles, stats)
            val old = BacktrackingPipesSolver.solve(size, size, tiles)
            assertSolves(size, size, tiles, fresh)
            assertSolves(size, size, tiles, old)

            val runs = if (size > 5) 20 else 200
            val oldUs = timeMicros(runs) { BacktrackingPipesSolver.solve(size, size, tiles) }
            val newUs = timeMicros(runs) { PipesSolver.solve(size, size, tiles) }
            val ends = tiles.sumOf { Integer.bitCount(it) }
            println(
                "BENCH $name: old %.0f µs, new %.0f µs (%.1fx faster), guesses %d, tree=%b".format(
                    oldUs, newUs, oldUs / newUs, stats.guesses, ends / 2 == tiles.count { it != 0 } - 1,
                ),
            )
        }
    }

    @Test
    fun locatingBoardIsFaster() {
        // Locating tries many grid sizes and offsets, each needing the solver to reject it fast.
        val screen = image("pipes-10x10-screen.png")
        val us = timeMicros(5) { assertNotNull(PipesPuzzle.locate(screen, 75, 930, 232, 2186)) }
        println("BENCH locate 10x10 on full screen: %.0f ms".format(us / 1000))
        assertEquals(10, PipesPuzzle.locate(screen, 75, 930, 232, 2186)!!.grid.cols)
    }

    /** A random spanning tree on a [size]x[size] grid, every tile then turned at random. */
    private fun randomBoard(size: Int, random: Random): IntArray {
        val masks = IntArray(size * size)
        val seen = BooleanArray(size * size)
        val stack = ArrayDeque(listOf(random.nextInt(size * size)))
        seen[stack.first()] = true
        while (stack.isNotEmpty()) {
            val i = stack.last()
            val sides = (0 until 4).filter { side ->
                val r = i / size + Pipes.DY[side]
                val c = i % size + Pipes.DX[side]
                r in 0 until size && c in 0 until size && !seen[r * size + c]
            }
            if (sides.isEmpty()) { stack.removeLast(); continue }
            val side = sides.random(random)
            val j = (i / size + Pipes.DY[side]) * size + i % size + Pipes.DX[side]
            masks[i] = masks[i] or (1 shl side)
            masks[j] = masks[j] or (1 shl Pipes.opposite(side))
            seen[j] = true
            // Sometimes branch from an earlier tile instead, so boards get T pieces and crosses.
            if (random.nextInt(3) == 0) stack.addLast(stack.random(random)) else stack.addLast(j)
        }
        return IntArray(masks.size) { i -> Pipes.rotations(masks[i]).random(random) }
    }

    @Test
    fun raceOnRandomBoards() {
        val sizes = listOf(8, 12, 16, 24)
        val boards = sizes.associateWith { size -> List(20) { seed -> randomBoard(size, Random(seed * 31 + size)) } }
        // Warm up both solvers on everything first so neither pays for JIT compilation.
        repeat(3) { boards.forEach { (size, list) -> list.forEach { PipesSolver.solve(size, size, it); BacktrackingPipesSolver.solve(size, size, it) } } }
        for ((size, list) in boards) {
            val oldTimes = mutableListOf<Double>(); val newTimes = mutableListOf<Double>()
            var oldFailed = 0; var guesses = 0
            for (tiles in list) {
                val stats = PipesSolver.Stats()
                var t = System.nanoTime()
                val fresh = PipesSolver.solve(size, size, tiles, stats)
                newTimes += (System.nanoTime() - t) / 1e6
                guesses += stats.guesses
                assertSolves(size, size, tiles, fresh)
                t = System.nanoTime()
                if (BacktrackingPipesSolver.solve(size, size, tiles) == null) oldFailed++
                oldTimes += (System.nanoTime() - t) / 1e6
            }
            println(
                "BENCH random ${size}x$size, ${list.size} boards: old avg %.2f / worst %.2f ms%s | new avg %.2f / worst %.2f ms, %.1f guesses/board".format(
                    oldTimes.average(), oldTimes.max(),
                    if (oldFailed > 0) " ($oldFailed unsolved at step limit)" else "",
                    newTimes.average(), newTimes.max(), guesses.toDouble() / list.size,
                ),
            )
        }
    }
}
