package dev.toolkit.features.matiks.puzzles.pipes

/** A tile is a 4-bit mask of which sides have a pipe opening. */
object Pipes {
    const val N = 1
    const val E = 2
    const val S = 4
    const val W = 8

    /** Side order matches the bits: N, E, S, W. */
    val DX = intArrayOf(0, 1, 0, -1)
    val DY = intArrayOf(-1, 0, 1, 0)

    fun rotateClockwise(mask: Int): Int = ((mask shl 1) or (mask ushr 3)) and 0xF

    /** Every distinct orientation of a tile (a straight has 2, a cross has 1). */
    fun rotations(mask: Int): List<Int> =
        generateSequence(mask, ::rotateClockwise).take(4).distinct().toList()

    fun opposite(side: Int): Int = (side + 2) % 4
}
