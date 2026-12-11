package dev.toolkit.features.matiks.puzzle

/**
 * Recognises digits and other small shapes by comparing a coarse picture of their ink,
 * scaled to its bounding box, with templates recorded from Matiks' own screens.
 */
object Glyphs {
    const val GRID_W = 5
    const val GRID_H = 7

    /**
     * Ink coverage of a GRID_W×GRID_H grid over the bounding box of the pixels in the given
     * area that pass [ink], then the box's width / height. Null if there's too little ink.
     */
    fun signature(image: PixelImage, left: Int, top: Int, right: Int, bottom: Int, minPixels: Int, minHeight: Int, ink: (Int, Int) -> Boolean): FloatArray? {
        var minX = Int.MAX_VALUE; var maxX = -1; var minY = Int.MAX_VALUE; var maxY = -1; var count = 0
        for (y in top until bottom) for (x in left until right) if (ink(x, y)) {
            count++
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        if (count < minPixels || maxY - minY < minHeight) return null
        val bw = maxX - minX + 1
        val bh = maxY - minY + 1
        val out = FloatArray(GRID_W * GRID_H + 1)
        for (gy in 0 until GRID_H) for (gx in 0 until GRID_W) {
            val sx0 = minX + gx * bw / GRID_W; val sx1 = maxOf(minX + (gx + 1) * bw / GRID_W, sx0 + 1)
            val sy0 = minY + gy * bh / GRID_H; val sy1 = maxOf(minY + (gy + 1) * bh / GRID_H, sy0 + 1)
            var inked = 0; var total = 0
            for (y in sy0 until sy1) for (x in sx0 until sx1) { total++; if (ink(x, y)) inked++ }
            out[gy * GRID_W + gx] = inked.toFloat() / total
        }
        out[GRID_W * GRID_H] = bw.toFloat() / bh
        return out
    }

    /** How unlike two signatures are; width/height counts extra, as it's what sets 1 apart. */
    fun distance(a: FloatArray, b: FloatArray): Float {
        var d = 0f
        for (k in 0 until GRID_W * GRID_H) d += (a[k] - b[k]).let { it * it }
        return d + (a.last() - b.last()).let { it * it } * 8
    }

    /** The key of the template closest to [sig], with its distance. */
    fun <K> nearest(sig: FloatArray, templates: Map<K, FloatArray>): Pair<K, Float>? =
        templates.entries.map { it.key to distance(sig, it.value) }.minByOrNull { it.second }

    /** Matiks' digits 1-9, recorded from a Sudoku board (see SudokuTest). */
    val DIGITS: Map<Int, FloatArray> = mapOf(
        1 to floatArrayOf(1.00f, 1.00f, 1.00f, 1.00f, 1.00f, 0.20f, 0.20f, 0.20f, 1.00f, 1.00f, 0.00f, 0.00f, 0.00f, 1.00f, 1.00f, 0.00f, 0.00f, 0.00f, 1.00f, 1.00f, 0.00f, 0.00f, 0.00f, 1.00f, 1.00f, 0.00f, 0.00f, 0.00f, 1.00f, 1.00f, 0.00f, 0.00f, 0.00f, 1.00f, 1.00f, 0.38f),
        2 to floatArrayOf(0.30f, 0.85f, 1.00f, 0.90f, 0.21f, 0.68f, 0.52f, 0.20f, 0.68f, 0.77f, 0.00f, 0.00f, 0.00f, 0.28f, 0.80f, 0.00f, 0.00f, 0.12f, 0.88f, 0.43f, 0.00f, 0.12f, 0.88f, 0.60f, 0.00f, 0.16f, 0.88f, 0.60f, 0.00f, 0.00f, 0.80f, 1.00f, 1.00f, 1.00f, 1.00f, 0.76f),
        3 to floatArrayOf(0.80f, 1.00f, 1.00f, 1.00f, 0.80f, 0.16f, 0.20f, 0.32f, 0.96f, 0.40f, 0.00f, 0.08f, 0.88f, 0.56f, 0.00f, 0.00f, 0.16f, 0.80f, 1.00f, 0.52f, 0.00f, 0.00f, 0.00f, 0.32f, 1.00f, 0.48f, 0.20f, 0.04f, 0.52f, 0.92f, 0.64f, 0.92f, 1.00f, 0.84f, 0.24f, 0.74f),
        4 to floatArrayOf(0.00f, 0.00f, 0.46f, 0.75f, 0.00f, 0.00f, 0.10f, 0.90f, 0.20f, 0.00f, 0.00f, 0.70f, 0.53f, 0.00f, 0.00f, 0.30f, 0.87f, 0.03f, 0.83f, 0.14f, 0.90f, 0.77f, 0.60f, 0.93f, 0.66f, 0.40f, 0.40f, 0.40f, 0.90f, 0.49f, 0.00f, 0.00f, 0.00f, 0.83f, 0.14f, 0.91f),
        5 to floatArrayOf(0.20f, 1.00f, 1.00f, 1.00f, 0.67f, 0.28f, 1.00f, 0.20f, 0.20f, 0.13f, 0.40f, 0.84f, 0.20f, 0.12f, 0.00f, 0.32f, 0.80f, 0.84f, 1.00f, 0.60f, 0.00f, 0.00f, 0.00f, 0.16f, 1.00f, 0.40f, 0.28f, 0.00f, 0.36f, 0.93f, 0.56f, 0.92f, 1.00f, 0.92f, 0.33f, 0.76f),
        6 to floatArrayOf(0.00f, 0.40f, 0.92f, 1.00f, 0.54f, 0.36f, 0.96f, 0.37f, 0.24f, 0.20f, 0.88f, 0.44f, 0.17f, 0.16f, 0.00f, 1.00f, 0.88f, 0.87f, 0.96f, 0.60f, 0.96f, 0.56f, 0.00f, 0.12f, 1.00f, 0.64f, 0.68f, 0.07f, 0.36f, 0.93f, 0.04f, 0.68f, 1.00f, 0.92f, 0.33f, 0.79f),
        7 to floatArrayOf(1.00f, 1.00f, 1.00f, 1.00f, 1.00f, 1.00f, 0.36f, 0.20f, 0.60f, 0.77f, 0.40f, 0.08f, 0.00f, 0.92f, 0.40f, 0.00f, 0.00f, 0.30f, 0.96f, 0.07f, 0.00f, 0.00f, 0.63f, 0.60f, 0.00f, 0.00f, 0.08f, 0.97f, 0.16f, 0.00f, 0.00f, 0.44f, 0.80f, 0.00f, 0.00f, 0.79f),
        8 to floatArrayOf(0.15f, 0.79f, 1.00f, 0.88f, 0.21f, 0.72f, 0.70f, 0.20f, 0.57f, 0.77f, 0.68f, 0.63f, 0.20f, 0.50f, 0.73f, 0.36f, 0.97f, 0.80f, 0.93f, 0.43f, 0.96f, 0.30f, 0.00f, 0.13f, 0.97f, 0.92f, 0.50f, 0.00f, 0.33f, 0.93f, 0.24f, 0.83f, 1.00f, 0.90f, 0.30f, 0.82f),
        9 to floatArrayOf(0.15f, 0.80f, 1.00f, 0.75f, 0.08f, 0.84f, 0.68f, 0.27f, 0.68f, 0.67f, 1.00f, 0.28f, 0.00f, 0.28f, 0.97f, 0.56f, 0.92f, 0.67f, 0.88f, 1.00f, 0.00f, 0.28f, 0.40f, 0.24f, 0.93f, 0.12f, 0.08f, 0.10f, 0.76f, 0.60f, 0.40f, 1.00f, 0.97f, 0.64f, 0.07f, 0.79f),
    )
}
