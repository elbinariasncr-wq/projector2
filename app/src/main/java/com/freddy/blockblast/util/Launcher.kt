package com.freddy.blockblast.util

import android.content.Context
import android.content.Intent
import android.util.Log

/** Cari dan buka aplikasi Block Blast. */
object Launcher {
    private const val TAG = "BBHelper"

    private val KNOWN_PACKAGES = listOf(
        "com.blockblast.game",
        "com.blockblust.game",
        "com.block.juggle",
        "com.hungrystudio.blockblast"
    )

    fun findBlockBlastPackage(ctx: Context): String? {
        val pm = ctx.packageManager
        for (pkg in KNOWN_PACKAGES) {
            try {
                pm.getPackageInfo(pkg, 0)
                return pkg
            } catch (e: Exception) {
                // belum terinstall, coba berikutnya
            }
        }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val list = pm.queryIntentActivities(intent, 0)
        for (info in list) {
            if (info.loadLabel(pm).toString().contains("Block Blast", ignoreCase = true)) {
                return info.activityInfo.packageName
            }
        }
        return null
    }

    fun launch(ctx: Context): Boolean {
        val pkg = findBlockBlastPackage(ctx)
        if (pkg == null) {
            Log.d(TAG, "Launcher: package not found")
            return false
        }
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(intent)
            Log.d(TAG, "Launcher: launched $pkg")
            true
        } catch (e: Exception) {
            Log.d(TAG, "Launcher: failed to launch $pkg (${e.message})")
            false
        }
    }
}
