package com.freddy.blockblast.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.freddy.blockblast.solver.Piece
import com.freddy.blockblast.solver.Placement
import com.freddy.blockblast.vision.Calib

/** Overlay layar penuh: 3 ghost solusi, badge tray, dan debug rectangle hasil auto-detect. */
class OverlayView(ctx: Context) : View(ctx) {

    @Volatile private var moves: List<Placement> = emptyList()
    @Volatile private var board: Array<IntArray>? = null
    @Volatile private var pieces: List<Piece> = emptyList()
    @Volatile private var debugRect: RectF? = null
    @Volatile private var debugLabel: String = ""

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val opaque = 0xFF000000.toInt()
    private val colors = intArrayOf(
        0x8034C759.toInt(), // hijau
        0x803498DB.toInt(), // biru
        0x80F1C40F.toInt()  // kuning
    )

    fun update(m: List<Placement>, b: Array<IntArray>, p: List<Piece>) {
        moves = m
        board = b
        pieces = p
        postInvalidate()
    }

    /** Sembunyikan ghost (dipakai saat service perlu membaca layar tanpa tertutup overlay). */
    fun clear() {
        moves = emptyList()
        postInvalidate()
    }

    fun setDebugRect(rect: RectF?, label: String) {
        debugRect = rect
        debugLabel = label
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!Calib.isReady()) return
        drawGhosts(canvas)
        drawTrayBadges(canvas)
        drawDebug(canvas)
    }

    private fun drawGhosts(canvas: Canvas) {
        val left = Calib.boardLeft
        val top = Calib.boardTop
        val cw = Calib.cellW
        val ch = Calib.cellH

        for (mv in moves) {
            val color = colors[mv.pieceIdx % 3]

            paint.style = Paint.Style.FILL
            paint.color = color
            for ((cx, cy) in mv.cells) {
                val l = left + cx * cw
                val t = top + cy * ch
                canvas.drawRoundRect(l + 4f, t + 4f, l + cw - 4f, t + ch - 4f, 12f, 12f, paint)
            }

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            paint.color = color or opaque
            for ((cx, cy) in mv.cells) {
                val l = left + cx * cw
                val t = top + cy * ch
                canvas.drawRoundRect(l + 4f, t + 4f, l + cw - 4f, t + ch - 4f, 12f, 12f, paint)
            }

            val first = mv.cells.first()
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            paint.textSize = cw * 0.5f
            paint.textAlign = Paint.Align.CENTER
            val tx = left + (first.first + 0.5f) * cw
            val ty = top + (first.second + 0.5f) * ch
            canvas.drawText("${mv.pieceIdx + 1}", tx, ty + paint.textSize / 3f, paint)
        }
    }

    private fun drawTrayBadges(canvas: Canvas) {
        val cw = Calib.cellW
        val ch = Calib.cellH
        val trayTop = Calib.boardBottom + ch * 0.8f
        val slotW = (Calib.boardRight - Calib.boardLeft) / 3f
        val radius = cw * 0.35f
        val badgeY = trayTop - ch * 0.3f

        for (i in 0..2) {
            val badgeX = Calib.boardLeft + (i + 0.5f) * slotW
            paint.style = Paint.Style.FILL
            paint.color = colors[i] or opaque
            canvas.drawCircle(badgeX, badgeY, radius, paint)

            paint.color = Color.WHITE
            paint.textSize = radius * 1.4f
            paint.textAlign = Paint.Align.CENTER
            paint.isFakeBoldText = true
            canvas.drawText("${i + 1}", badgeX, badgeY + paint.textSize / 3f, paint)
        }
        paint.isFakeBoldText = false
    }

    private fun drawDebug(canvas: Canvas) {
        val r = debugRect ?: return
        val label = debugLabel

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f
        paint.color = Color.MAGENTA
        canvas.drawRect(r, paint)

        paint.style = Paint.Style.FILL
        paint.color = 0xCC000000.toInt()
        paint.textSize = 32f
        paint.textAlign = Paint.Align.LEFT
        val textW = paint.measureText(label)
        val textY = r.top - 20f
        canvas.drawRect(r.left, textY - 42f, r.left + textW + 24f, textY, paint)

        paint.color = Color.WHITE
        canvas.drawText(label, r.left + 12f, textY - 12f, paint)
    }
}
