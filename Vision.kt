package com.catpilot

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class Cell(val center: PointF, val pixels: IntArray, val empty: Boolean)

object Vision {
    private const val N = 16

    /** Samples each cell directly from the screenshot; avoids allocating hundreds of crop bitmaps. */
    fun cells(img: Bitmap, l: Float, t: Float, r: Float, b: Float, rows: Int, cols: Int): List<Cell> {
        require(rows > 0 && cols > 0 && r > l && b > t)
        val left = (l * img.width).toInt().coerceIn(0, img.width - 1)
        val top = (t * img.height).toInt().coerceIn(0, img.height - 1)
        val right = (r * img.width).toInt().coerceIn(left + 1, img.width)
        val bottom = (b * img.height).toInt().coerceIn(top + 1, img.height)
        val cellW = (right - left).toFloat() / cols
        val cellH = (bottom - top).toFloat() / rows

        return (0 until rows * cols).map { i ->
            val x = left + (i % cols) * cellW
            val y = top + (i / cols) * cellH
            val x0 = (x + cellW * .15f).toInt()
            val y0 = (y + cellH * .15f).toInt()
            val sampleW = max(1, (cellW * .7f).toInt())
            val sampleH = max(1, (cellH * .7f).toInt())
            val px = IntArray(N * N)
            for (sy in 0 until N) for (sx in 0 until N) {
                val ix = (x0 + (sx + .5f) * sampleW / N).toInt().coerceIn(0, img.width - 1)
                val iy = (y0 + (sy + .5f) * sampleH / N).toInt().coerceIn(0, img.height - 1)
                px[sy * N + sx] = img.getPixel(ix, iy)
            }
            val grey = px.map { (Color.red(it) + Color.green(it) + Color.blue(it)) / 3.0 }
            val mean = grey.average()
            val variance = grey.sumOf { (it - mean) * (it - mean) } / grey.size
            // Conservative blank-cell heuristic; tune grid bounds for the specific game.
            Cell(PointF(x + cellW / 2f, y + cellH / 2f), px, variance < 180.0)
        }
    }

    /** Mean RGB distance, 0 = identical. */
    fun diff(a: Cell, b: Cell): Double = a.pixels.indices.sumOf { i ->
        val p = a.pixels[i]; val q = b.pixels[i]
        abs(Color.red(p) - Color.red(q)) + abs(Color.green(p) - Color.green(q)) + abs(Color.blue(p) - Color.blue(q))
    } / (3.0 * a.pixels.size)

    fun bestPair(cells: List<Cell>, skip: Set<Pair<Int, Int>>): Pair<Int, Int>? {
        var best: Pair<Int, Int>? = null
        var score = 14.0
        for (i in cells.indices) for (j in i + 1 until cells.size) {
            if (cells[i].empty || cells[j].empty || (i to j) in skip) continue
            val d = diff(cells[i], cells[j])
            if (d < score) { score = d; best = i to j }
        }
        return best
    }
}
