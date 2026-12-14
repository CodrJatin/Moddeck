package dev.moddeck.features.matiks.puzzle

import dev.moddeck.features.matiks.puzzles.flip.FlipReader
import dev.moddeck.features.matiks.puzzles.flow.FlowReader
import dev.moddeck.features.matiks.puzzles.patches.PatchesReader
import dev.moddeck.features.matiks.puzzles.queens.QueensReader
import dev.moddeck.features.matiks.puzzles.sudoku.SudokuReader
import dev.moddeck.features.matiks.puzzles.tango.TangoReader
import dev.moddeck.features.matiks.puzzles.zip.ZipReader
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Matiks shows a "Feeling stuck? Use Hint" bubble under its hint button, over the top right
 * of the play area. Every reader must read the same board with the bubble on screen.
 */
class HintBubbleTest {
    private fun argb(name: String): Triple<IntArray, Int, Int> {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$name"))
        return Triple(image.getRGB(0, 0, image.width, image.height, null, 0, image.width), image.width, image.height)
    }

    private fun screen(name: String, bubble: Boolean): PixelImage {
        val (pixels, w, h) = argb(name)
        if (bubble) {
            // The bubble, with its pointer, as captured in sudoku-6x6-selected-screen.png.
            val (src, sw, _) = argb("sudoku-6x6-selected-screen.png")
            for (y in 258..446) for (x in 584..1036) pixels[y * w + x] = src[y * sw + x]
        }
        return PixelImage(pixels, w, h)
    }

    private fun both(name: String, read: (PixelImage) -> Any?) {
        val clean = read(screen(name, false))
        val covered = read(screen(name, true))
        assertNotNull("$name without the bubble", clean)
        assertEquals("$name with the bubble", clean, covered)
    }

    /** This 6×6 board sits low enough that the bubble only clips its top border. */
    @Test fun sudokuClippedBorder() {
        both("sudoku-6x6-screen.png") { SudokuReader.read(it, 232, 2168)?.digits?.toList() }
        assertFalse(covered(screen("sudoku-6x6-screen.png", true)))
    }

    /**
     * Boards reaching higher (9×9, the daily 6×6) go under the bubble: covered cells can't be
     * read reliably, so the board isn't solved.
     */
    @Test fun sudokuCoveredCells() = listOf("sudoku-9x9-screen.png", "sudoku-9x9-b-screen.png", "sudoku-6x6-daily-screen.png").forEach { name ->
        assertFalse(name, covered(screen(name, false)))
        assertTrue(name, covered(screen(name, true)))
    }

    @Test fun sudokuSelectedUnderBubble() = assertFalse(covered(screen("sudoku-6x6-selected-screen.png", false)))

    private fun covered(image: PixelImage) = SudokuReader.topRowCovered(image, SudokuReader.read(image, 232, 2168)!!)

    @Test fun tango() = both("tango-6x6-screen.png") { TangoReader.read(it, 232, 2180)?.let { b -> b.cells.toList() to b.links } }

    @Test fun flow() = both("flow-5x5-screen.png") { FlowReader.read(it, 232, 2186)?.dots?.toList() }

    @Test fun patches() = listOf("patches-7x7-screen.png", "patches-8x8-screen.png", "patches-8x8-wide-screen.png").forEach { name ->
        both(name) { PatchesReader.read(it, 232, 2168)?.clues?.map { c -> Triple(c.cell, c.size, c.colour) } }
    }

    @Test fun queens() = both("queens-12x12-screen.png") { QueensReader.read(it, 232, 2168)?.regions?.toList() }

    @Test fun zip() = listOf("zip-6x6-screen.png", "zip-6x6-b-screen.png", "zip-8x8-screen.png", "zip-8x8-b-screen.png").forEach { name ->
        both(name) { ZipReader.read(it, 232, 2168)?.let { b -> b.n to b.numbered } }
    }

    @Test fun flip() = both("flip-6x6-reveal.png") { FlipReader.read(it, 6, 6, 232, 1675)?.cards?.map { c -> c.toList() } }
}
