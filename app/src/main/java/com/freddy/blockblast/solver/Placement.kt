package com.freddy.blockblast.solver

/** Satu langkah: piece ke-[pieceIdx] dengan rotasi [rot], diletakkan di (x, y); [cells] = koordinat absolut di board. */
data class Placement(
    val pieceIdx: Int,
    val rot: Int,
    val x: Int,
    val y: Int,
    val cells: List<Pair<Int, Int>>
)
