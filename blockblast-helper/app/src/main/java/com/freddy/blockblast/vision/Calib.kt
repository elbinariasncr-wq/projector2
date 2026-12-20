package com.freddy.blockblast.vision

import android.content.Context
import com.freddy.blockblast.util.Prefs

/** Posisi board di layar (piksel). Papan 8x8, jadi cell = lebar/8. */
object Calib {
    private const val KEY = "calib"

    @Volatile var boardLeft: Float = 0f
        private set
    @Volatile var boardTop: Float = 0f
        private set
    @Volatile var boardRight: Float = 0f
        private set
    @Volatile var boardBottom: Float = 0f
        private set

    val cellW: Float get() = (boardRight - boardLeft) / 8f
    val cellH: Float get() = (boardBottom - boardTop) / 8f

    fun load(ctx: Context) {
        val parts = Prefs.getString(ctx, KEY, "").split(",")
        if (parts.size != 4) return
        val v = parts.mapNotNull { it.trim().toFloatOrNull() }
        if (v.size != 4) return
        boardLeft = v[0]
        boardTop = v[1]
        boardRight = v[2]
        boardBottom = v[3]
    }

    fun save(ctx: Context, l: Float, t: Float, r: Float, b: Float) {
        boardLeft = l
        boardTop = t
        boardRight = r
        boardBottom = b
        Prefs.setString(ctx, KEY, "$l,$t,$r,$b")
    }

    fun isReady(): Boolean = cellW > 0f && cellH > 0f
}
