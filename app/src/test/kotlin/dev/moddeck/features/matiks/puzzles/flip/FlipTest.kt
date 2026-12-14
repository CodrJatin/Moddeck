package dev.moddeck.features.matiks.puzzles.flip

import dev.moddeck.features.matiks.puzzle.PixelImage
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FlipTest {
    private fun screen(name: String): PixelImage {
        val image = ImageIO.read(javaClass.getResourceAsStream("/matiks/$name"))
        return PixelImage(image.getRGB(0, 0, image.width, image.height, null, 0, image.width), image.width, image.height)
    }

    // A frame from a screen recording; the overlay panel below the cards is cut off by `bottom`.
    @Test
    fun pairsCardsWhileFaceUp() {
        val board = FlipReader.read(screen("flip-6x6-reveal.png"), 6, 6, top = 232, bottom = 1675)
        assertNotNull(board)
        board!!
        assertEquals(36, board.cards.size)
        println("FLIP pairs " + board.partner.withIndex().filter { it.index < it.value }.map { "${it.index}-${it.value}" })
        assertEquals(3, board.partner[2])   // the two balloons, side by side in the top row
        assertEquals(25, board.partner[0])  // the masks: top left, and row 5
        assertEquals(23, board.partner[1])  // the green crosses: top row, and end of row 4
        assertEquals(32, board.partner[17]) // the crowns: end of row 3, and row 6
    }

    @Test
    fun rejectsFaceDownCards() {
        assertNull(FlipReader.read(screen("flip-6x6-hidden.png"), 6, 6, top = 232, bottom = 1675))
    }

    // Before Matiks reports the cards, the whole screen is searched and the size found from pixels.
    @Test
    fun findsBoardSizeFromPixels() {
        val reveal = screen("flip-6x6-reveal.png")
        val board = FlipReader.read(reveal, null, null, top = 0, bottom = reveal.height)
        assertNotNull(board)
        assertEquals(6, board!!.rows)
        assertEquals(6, board.cols)
        assertEquals(25, board.partner[0])
        val hidden = screen("flip-6x6-hidden.png")
        assertNull(FlipReader.read(hidden, null, null, top = 0, bottom = hidden.height))
    }
}
