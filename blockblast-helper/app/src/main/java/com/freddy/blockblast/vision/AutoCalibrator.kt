package com.freddy.blockblast.vision

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.freddy.blockblast.util.Prefs
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs

/** Deteksi otomatis kotak board 8x8 lewat contour; kalau gagal pakai heuristic. */
object AutoCalibrator {
    private const val TAG = "BBHelper"
    private var cvReady = false

    fun detect(ctx: Context, bmp: Bitmap): Boolean {
        val rect = try {
            findBoardRect(bmp)
        } catch (t: Throwable) {
            Log.d(TAG, "AutoCalib: opencv error ${t.message}")
            null
        }
        if (rect != null) {
            Calib.save(
                ctx,
                rect.x.toFloat(),
                rect.y.toFloat(),
                (rect.x + rect.width).toFloat(),
                (rect.y + rect.height).toFloat()
            )
            Prefs.setBoolean(ctx, "calib_fallback", false)
            Log.d(TAG, "AutoCalib: contour detected (${rect.x},${rect.y},${rect.width},${rect.height})")
            return true
        }
        val boardW = bmp.width * 0.92f
        val boardLeft = (bmp.width - boardW) / 2f
        val boardTop = bmp.height * 0.25f
        Calib.save(ctx, boardLeft, boardTop, boardLeft + boardW, boardTop + boardW)
        Prefs.setBoolean(ctx, "calib_fallback", true)
        Log.d(TAG, "AutoCalib: fallback heuristic used")
        return true
    }

    private fun findBoardRect(bmp: Bitmap): Rect? {
        if (!cvReady) cvReady = OpenCVLoader.initLocal()
        if (!cvReady) return null

        val src = Mat()
        val gray = Mat()
        val edges = Mat()
        val hierarchy = Mat()
        val contours = ArrayList<MatOfPoint>()
        try {
            Utils.bitmapToMat(bmp, src)
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
            Imgproc.Canny(gray, edges, 50.0, 150.0)
            Imgproc.findContours(
                edges, contours, hierarchy,
                Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE
            )

            val screenArea = (bmp.width * bmp.height).toFloat()
            var best: Rect? = null
            var bestArea = 0L
            for (c in contours) {
                val r = Imgproc.boundingRect(c)
                if (r.height <= 0) continue
                val ratio = r.width.toFloat() / r.height
                val areaRatio = (r.width * r.height).toFloat() / screenArea
                val centerX = r.x + r.width / 2
                val centerOffset = abs(centerX - bmp.width / 2).toFloat() / bmp.width
                if (ratio !in 0.85f..1.15f) continue
                if (areaRatio <= 0.25f) continue
                if (centerOffset >= 0.15f) continue
                val area = r.width.toLong() * r.height
                if (area > bestArea) {
                    bestArea = area
                    best = r
                }
            }
            return best
        } finally {
            src.release()
            gray.release()
            edges.release()
            hierarchy.release()
            contours.forEach { it.release() }
        }
    }
}
