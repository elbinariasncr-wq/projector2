package com.freddy.blockblast.solver

/** Beam search: piece diletakkan berurutan (idx 0, 1, 2), simpan BEAM state terbaik tiap lapis. */
object Solver {
    const val BEAM = 40
    private const val N = 8

    // Di Block Blast piece tidak bisa diputar, jadi default false.
    // Ubah ke true kalau mau solver ikut mencoba rotasi.
    private const val ALLOW_ROTATION = false

    fun solve(board: Array<IntArray>, pieces: List<Piece>): List<Placement> {
        if (pieces.isEmpty()) return emptyList()
        var beam = listOf(State(copy(board), emptyList(), 0.0))

        for ((idx, piece) in pieces.withIndex()) {
            val rotations = if (ALLOW_ROTATION) piece.rotations() else listOf(piece)
            val next = ArrayList<State>()
            for (state in beam) {
                for ((rotIdx, p) in rotations.withIndex()) {
                    val pw = p.w
                    val ph = p.h
                    for (y in 0..(N - ph)) {
                        for (x in 0..(N - pw)) {
                            if (!canPlace(state.board, p, x, y)) continue
                            val nb = copy(state.board)
                            val cleared = place(nb, p, x, y)
                            val s = state.score + evaluate(nb, cleared, p)
                            val absCells = p.cells.map { (x + it.first) to (y + it.second) }
                            next.add(
                                State(nb, state.moves + Placement(idx, rotIdx, x, y, absCells), s)
                            )
                        }
                    }
                }
            }
            if (next.isEmpty()) return beam.first().moves
            beam = next
                .sortedByDescending { it.score }
                .distinctBy { it.board.contentDeepHashCode() }
                .take(BEAM)
        }
        return beam.first().moves
    }

    private fun copy(b: Array<IntArray>): Array<IntArray> = Array(N) { b[it].clone() }

    private fun canPlace(b: Array<IntArray>, p: Piece, x: Int, y: Int): Boolean {
        for ((cx, cy) in p.cells) {
            if (b[y + cy][x + cx] != 0) return false
        }
        return true
    }

    /** Taruh piece, hapus baris/kolom penuh, kembalikan jumlah baris+kolom yang terhapus. */
    private fun place(b: Array<IntArray>, p: Piece, x: Int, y: Int): Int {
        for ((cx, cy) in p.cells) b[y + cy][x + cx] = 1
        val rows = (0 until N).filter { r -> b[r].all { it == 1 } }
        val cols = (0 until N).filter { c -> (0 until N).all { r -> b[r][c] == 1 } }
        for (r in rows) for (c in 0 until N) b[r][c] = 0
        for (c in cols) for (r in 0 until N) b[r][c] = 0
        return rows.size + cols.size
    }

    private fun evaluate(b: Array<IntArray>, cleared: Int, piece: Piece): Double {
        var s = cleared * 100.0
        if (cleared >= 2) s += cleared * 50.0

        // hole: cell kosong yang punya cell terisi di atasnya (satu kolom)
        for (c in 0 until N) {
            var seenFilled = false
            var cnt = 0
            for (r in 0 until N) {
                if (b[r][c] == 1) {
                    seenFilled = true
                    cnt++
                } else if (seenFilled) {
                    s -= 12.0
                }
            }
            s += lineBonus(cnt)
        }

        var free = 0
        for (r in 0 until N) {
            var cnt = 0
            for (c in 0 until N) {
                if (b[r][c] == 1) {
                    cnt++
                    s += cellBonus(r, c)
                } else {
                    free++
                    // cell kosong tanpa tetangga kosong = lubang mati
                    if (isolatedEmpty(b, r, c)) s -= 8.0
                }
            }
            s += lineBonus(cnt)
        }
        if (free < piece.cells.size) s -= 20.0
        return s
    }

    private fun lineBonus(cnt: Int): Double = when (cnt) {
        7 -> 18.0
        6 -> 6.0
        else -> 0.0
    }

    private fun cellBonus(r: Int, c: Int): Double {
        val edgeR = r == 0 || r == N - 1
        val edgeC = c == 0 || c == N - 1
        return when {
            edgeR && edgeC -> 3.0
            edgeR || edgeC -> 1.5
            else -> 0.0
        }
    }

    private fun isolatedEmpty(b: Array<IntArray>, r: Int, c: Int): Boolean {
        if (r > 0 && b[r - 1][c] == 0) return false
        if (r < N - 1 && b[r + 1][c] == 0) return false
        if (c > 0 && b[r][c - 1] == 0) return false
        if (c < N - 1 && b[r][c + 1] == 0) return false
        return true
    }
}
