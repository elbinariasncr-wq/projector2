package com.freddy.blockblast.vision

import android.graphics.Bitmap
import com.freddy.blockblast.solver.Piece

/** Baca 3 piece di tray (di bawah board). Slot kosong dilewati. */
object PieceRecognizer {

    fun read(bmp: Bitmap): List<Piece>? {
        if (!Calib.isReady()) return null
        val trayTop = Calib.boardBottom + Calib.cellH * 0.8f
        val trayH = Calib.cellH * 4f
        val slotW = (Calib.boardRight - Calib.boardLeft) / 3f
        val step = Calib.cellW * 0.9f

        val out = ArrayList<Piece>(3)
        for (i in 0..2) {
            val slotLeft = Calib.boardLeft + i * slotW
            val centerX = slotLeft + slotW / 2f
            val centerY = trayTop + trayH / 2f

            val cells = ArrayList<Pair<Int, Int>>()
            for (ry in 0..4) {
                for (rx in 0..4) {
                    val px = (centerX + (rx - 2) * step).toInt()
                    val py = (centerY + (ry - 2) * step).toInt()
                    if (px < 0 || py < 0 || px >= bmp.width || py >= bmp.height) continue
                    if (BoardRecognizer.isFilled(bmp.getPixel(px, py))) cells.add(rx to ry)
                }
            }
            if (cells.isEmpty()) continue

            val minX = cells.minOf { it.first }
            val minY = cells.minOf { it.second }
            val normalized = cells
                .map { (it.first - minX) to (it.second - minY) }
                .sortedWith(compareBy<Pair<Int, Int>>({ it.second }, { it.first }))
            out.add(Piece(normalized))
        }
        return out
    }
}
