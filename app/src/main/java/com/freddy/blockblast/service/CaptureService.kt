package com.freddy.blockblast.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import com.freddy.blockblast.overlay.OverlayView
import com.freddy.blockblast.solver.Placement
import com.freddy.blockblast.solver.Solver
import com.freddy.blockblast.util.Launcher
import com.freddy.blockblast.util.Prefs
import com.freddy.blockblast.vision.AutoCalibrator
import com.freddy.blockblast.vision.BoardRecognizer
import com.freddy.blockblast.vision.Calib
import com.freddy.blockblast.vision.PieceRecognizer

/**
 * Foreground service: MediaProjection -> auto launch -> auto kalibrasi -> loop baca layar,
 * solve, dan gambar overlay. Semua pemrosesan jalan di thread "bb-worker".
 */
class CaptureService : Service() {

    companion object {
        const val ACTION_STOP = "com.freddy.blockblast.action.STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "result_data"
        private const val TAG = "BBHelper"
        private const val CHANNEL_ID = "capture"
        private const val NOTIF_ID = 1
        private const val FIRST_CALIB_DELAY_MS = 1500L
        private const val RETRY_CALIB_MS = 5000L   // harus > DEBUG_MS supaya kotak magenta tidak ikut terdeteksi
        private const val MAX_RETRY = 5
        private const val DEBUG_MS = 4000L
        private const val POLL_MS = 100L
        private const val HOLD_MS = 200L
    }

    private val main = Handler(Looper.getMainLooper())
    private var worker: HandlerThread? = null
    private var bg: Handler? = null
    private var projection: MediaProjection? = null
    private var projectionCb: MediaProjection.Callback? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var overlay: OverlayView? = null
    private var wm: WindowManager? = null
    private var frame: Bitmap? = null
    private var frameCanvas: Canvas? = null
    private var padded: Bitmap? = null
    private val srcPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
    private var w = 0
    private var h = 0
    private var launchNote = ""
    private var retries = 0

    // State pengenalan (hanya disentuh dari thread worker)
    @Volatile private var looping = false
    private var pending = true
    private var lastHash = 0
    private var stableCount = 0
    private var holdUntil = 0L
    private var solvedKey: Int? = null
    private var solvedBoard: Array<IntArray>? = null
    private var ghostMask: Array<BooleanArray>? = null

    private val clearDebug = Runnable { overlay?.setDebugRect(null, "") }

    private val poll = object : Runnable {
        override fun run() {
            if (!looping) return
            try {
                if (grabFrame()) pending = true
                if (pending) pending = !processFrame()
            } catch (t: Throwable) {
                Log.e(TAG, "poll error", t)
            }
            bg?.postDelayed(this, POLL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground("Menunggu Block Blast...")
        val code = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val data = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_DATA, Intent::class.java) }
        if (code != Activity.RESULT_OK || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        teardown()
        try {
            startCapture(code, data)
        } catch (t: Throwable) {
            Log.e(TAG, "startCapture failed", t)
            teardown()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    // ---------- setup ----------

    private fun startCapture(code: Int, data: Intent) {
        val size = screenSize()
        w = size.x
        h = size.y
        retries = 0
        worker = HandlerThread("bb-worker").also { it.start() }
        bg = Handler(worker!!.looper)

        val mpm = getSystemService(MediaProjectionManager::class.java)
        val mp = mpm.getMediaProjection(code, data)
        val cb = object : MediaProjection.Callback() {
            override fun onStop() {
                main.post { stopSelf() }
            }
        }
        mp.registerCallback(cb, main) // wajib sebelum createVirtualDisplay di Android 14+
        projection = mp
        projectionCb = cb

        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        reader = r
        display = mp.createVirtualDisplay(
            "bb-capture", w, h, resources.displayMetrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null
        )
        val f = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        frame = f
        frameCanvas = Canvas(f)

        addOverlay()
        if (!Launcher.launch(this)) {
            launchNote = "Block Blast tidak terinstall"
            setStatus(launchNote)
        }
        bg?.postDelayed({ calibrateAndStart() }, FIRST_CALIB_DELAY_MS)
    }

    @Suppress("DEPRECATION")
    private fun screenSize(): Point {
        val m = getSystemService(WindowManager::class.java)
        wm = m
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = m.maximumWindowMetrics.bounds
            Point(b.width(), b.height())
        } else {
            val p = Point()
            m.defaultDisplay.getRealSize(p)
            p
        }
    }

    private fun addOverlay() {
        val v = OverlayView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm?.addView(v, lp)
        overlay = v
    }

    private fun teardown() {
        looping = false
        bg?.removeCallbacksAndMessages(null)
        main.removeCallbacksAndMessages(null)
        worker?.quitSafely()
        worker = null
        bg = null
        projectionCb?.let { projection?.unregisterCallback(it) }
        try { projection?.stop() } catch (e: Exception) { Log.d(TAG, "projection.stop: ${e.message}") }
        projection = null
        projectionCb = null
        display?.release()
        display = null
        try { reader?.close() } catch (e: Exception) { Log.d(TAG, "reader.close: ${e.message}") }
        reader = null
        overlay?.let { v ->
            try { wm?.removeView(v) } catch (e: Exception) { Log.d(TAG, "removeView: ${e.message}") }
        }
        overlay = null
        frame = null
        frameCanvas = null
        padded = null
    }

    // ---------- kalibrasi ----------

    private fun calibrateAndStart() {
        runCalibration()
        setStatus(
            if (launchNote.isEmpty()) "Aktif — overlay jalan"
            else "Aktif — $launchNote (buka manual)"
        )
        looping = true
        bg?.post(poll)
    }

    /** Kalau hasilnya fallback (mis. game masih loading), coba lagi tiap RETRY_CALIB_MS. */
    private fun runCalibration() {
        grabFrame()
        val f = frame ?: return
        AutoCalibrator.detect(this, f)
        resetRecognition()
        showDebug()
        if (Prefs.getBoolean(this, "calib_fallback", false) && retries < MAX_RETRY) {
            retries++
            bg?.postDelayed({ runCalibration() }, RETRY_CALIB_MS)
        }
    }

    private fun showDebug() {
        val rect = RectF(Calib.boardLeft, Calib.boardTop, Calib.boardRight, Calib.boardBottom)
        val isFallback = Prefs.getBoolean(this, "calib_fallback", false)
        val label = (if (isFallback) "FALLBACK " else "AUTO ") +
            "${rect.width().toInt()}x${rect.height().toInt()}"
        overlay?.setDebugRect(rect, label)
        main.removeCallbacks(clearDebug)
        main.postDelayed(clearDebug, DEBUG_MS)
    }

    // ---------- frame ----------

    /** Ambil frame terbaru ke [frame]. True kalau ada frame baru. */
    private fun grabFrame(): Boolean {
        val r = reader ?: return false
        val f = frame ?: return false
        val img = try { r.acquireLatestImage() } catch (e: Exception) { null }
        if (img == null) return false
        try {
            val plane = img.planes[0]
            val pw = plane.rowStride / plane.pixelStride
            val buf = plane.buffer
            buf.rewind()
            if (pw == w) {
                f.copyPixelsFromBuffer(buf)
            } else { // ada padding di tiap baris: salin ke bitmap lebar, lalu crop ke ukuran layar
                val p = padded?.takeIf { it.width == pw }
                    ?: Bitmap.createBitmap(pw, h, Bitmap.Config.ARGB_8888).also { padded = it }
                p.copyPixelsFromBuffer(buf)
                frameCanvas?.drawBitmap(p, 0f, 0f, srcPaint)
            }
            return true
        } catch (e: Exception) {
            Log.d(TAG, "grabFrame failed: ${e.message}")
            return false
        } finally {
            img.close()
        }
    }

    /** True kalau tidak ada yang perlu diproses lagi sampai layar berubah. */
    private fun processFrame(): Boolean {
        val bmp = frame ?: return true
        val raw = BoardRecognizer.read(bmp) ?: return true
        if (SystemClock.uptimeMillis() < holdUntil) return false

        // Overlay ikut tertangkap MediaProjection: cell di bawah ghost diganti board terakhir yang bersih.
        val mask = ghostMask
        val base = solvedBoard
        val board = if (mask != null && base != null) {
            Array(8) { r -> IntArray(8) { c -> if (mask[r][c]) base[r][c] else raw[r][c] } }
        } else raw

        val hash = board.contentDeepHashCode()
        if (hash == lastHash) stableCount++ else { stableCount = 0; lastHash = hash }
        if (stableCount < 2) return false

        val pieces = PieceRecognizer.read(bmp) ?: return true
        val key = 31 * hash + pieces.hashCode()
        if (key == solvedKey) return true

        if (mask != null) { // ada yang berubah: sembunyikan ghost, baca ulang layar bersih
            ghostMask = null
            solvedKey = null
            overlay?.clear()
            holdUntil = SystemClock.uptimeMillis() + HOLD_MS
            stableCount = 0
            lastHash = 0
            return false
        }

        val moves = Solver.solve(board, pieces)
        solvedKey = key
        solvedBoard = board
        ghostMask = if (moves.isEmpty()) null else buildMask(moves)
        overlay?.update(moves, board, pieces)
        Log.d(TAG, boardToString(board) + " moves=$moves")
        return true
    }

    private fun buildMask(moves: List<Placement>): Array<BooleanArray> {
        val m = Array(8) { BooleanArray(8) }
        for (mv in moves) for ((cx, cy) in mv.cells) if (cx in 0..7 && cy in 0..7) m[cy][cx] = true
        return m
    }

    private fun resetRecognition() {
        solvedKey = null
        solvedBoard = null
        ghostMask = null
        lastHash = 0
        stableCount = 0
        holdUntil = 0L
        pending = true
        overlay?.clear()
    }

    private fun boardToString(b: Array<IntArray>): String =
        b.joinToString("/") { row -> row.joinToString("") }

    // ---------- notifikasi ----------

    private fun startInForeground(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Capture", NotificationManager.IMPORTANCE_LOW)
        )
        val n = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun setStatus(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, CaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Block Blast Helper")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop)
            .build()
    }
}
