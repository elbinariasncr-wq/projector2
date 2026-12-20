package com.freddy.blockblast.vision

import android.graphics.Bitmap
import android.graphics.Color

/** Baca isi board 8x8 dari screenshot: 1 = terisi, 0 = kosong. */
object BoardRecognizer {
    // Ambang isFilled. Kalau semua cell terbaca terisi/kosong, tweak dua angka ini.
    private const val SAT_MIN = 35
    private const val VAL_MIN = 180

    fun read(bmp: Bitmap): Array<IntArray>? {
        if (!Calib.isReady()) return null
        val left = Calib.boardLeft
        val top = Calib.boardTop
        val cw = Calib.cellW
        val ch = Calib.cellH
        val out = Array(8) { IntArray(8) }
        for (row in 0..7) {
            for (col in 0..7) {
                var votes = 0
                // 3x3 titik di dalam cell, margin 25%: posisi 0.25 / 0.50 / 0.75
                for (sy in 0..2) {
                    for (sx in 0..2) {
                        val x = (left + (col + 0.25f + sx * 0.25f) * cw).toInt()
                        val y = (top + (row + 0.25f + sy * 0.25f) * ch).toInt()
                        if (x < 0 || y < 0 || x >= bmp.width || y >= bmp.height) continue
                        if (isFilled(bmp.getPixel(x, y))) votes++
                    }
                }
                out[row][col] = if (votes >= 5) 1 else 0
            }
        }
        return out
    }

    fun isFilled(px: Int): Boolean {
        val r = Color.red(px)
        val g = Color.green(px)
        val b = Color.blue(px)
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val sat = if (max == 0) 0 else (max - min) * 100 / max
        return sat > SAT_MIN || max > VAL_MIN
    }
}
