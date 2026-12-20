package com.freddy.blockblast.solver

/** Bentuk blok: daftar cell (x, y) yang sudah dinormalisasi ke origin (0,0). */
data class Piece(val cells: List<Pair<Int, Int>>) {
    val w: Int get() = cells.maxOf { it.first } + 1
    val h: Int get() = cells.maxOf { it.second } + 1

    /** 4 rotasi (0/90/180/270 derajat), duplikat dibuang. */
    fun rotations(): List<Piece> {
        val out = ArrayList<Piece>(4)
        var cur = this
        repeat(4) {
            out.add(cur)
            cur = cur.rotate90()
        }
        return out.distinctBy { it.cells.toSet() }
    }

    private fun rotate90(): Piece {
        val hh = h
        return normalize(cells.map { (x, y) -> (hh - 1 - y) to x })
    }

    private fun normalize(raw: List<Pair<Int, Int>>): Piece {
        val minX = raw.minOf { it.first }
        val minY = raw.minOf { it.second }
        val shifted = raw
            .map { (it.first - minX) to (it.second - minY) }
            .sortedWith(compareBy<Pair<Int, Int>>({ it.second }, { it.first }))
        return Piece(shifted)
    }
}
