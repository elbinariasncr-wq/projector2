package com.freddy.blockblast.solver

/** Satu node beam search: kondisi board, langkah yang sudah diambil, dan skor kumulatif. */
data class State(
    val board: Array<IntArray>,
    val moves: List<Placement>,
    val score: Double
)
