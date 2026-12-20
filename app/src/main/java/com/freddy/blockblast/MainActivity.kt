package com.freddy.blockblast

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.freddy.blockblast.service.CaptureService
import com.freddy.blockblast.util.Prefs
import com.freddy.blockblast.vision.Calib

class MainActivity : AppCompatActivity() {

    private lateinit var status: TextView

    private val notifLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Izin notifikasi opsional: service tetap jalan walau ditolak.
            requestProjection()
        }

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            val data = res.data
            if (res.resultCode == RESULT_OK && data != null) {
                val svc = Intent(this, CaptureService::class.java)
                    .putExtra(CaptureService.EXTRA_RESULT_CODE, res.resultCode)
                    .putExtra(CaptureService.EXTRA_DATA, data)
                ContextCompat.startForegroundService(this, svc)
                status.setText(R.string.status_waiting)
            } else {
                status.setText(R.string.status_denied)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.txtStatus)
        findViewById<Button>(R.id.btnStart).setOnClickListener { onStartClicked() }
        findViewById<Button>(R.id.btnStop).setOnClickListener {
            stopService(Intent(this, CaptureService::class.java))
            status.setText(R.string.status_stopped)
        }
        showLastCalibration()
    }

    private fun showLastCalibration() {
        Calib.load(this)
        if (!Calib.isReady()) return
        val mode = if (Prefs.getBoolean(this, "calib_fallback", false)) "FALLBACK" else "AUTO"
        val w = (Calib.boardRight - Calib.boardLeft).toInt()
        val h = (Calib.boardBottom - Calib.boardTop).toInt()
        status.text = getString(R.string.status_last_calib, mode, w, h)
    }

    private fun onStartClicked() {
        if (!Settings.canDrawOverlays(this)) {
            status.setText(R.string.status_need_overlay)
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        requestProjection()
    }

    private fun requestProjection() {
        val mpm = getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(mpm.createScreenCaptureIntent())
    }
}
