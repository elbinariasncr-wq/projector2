package com.freddy.blockblast.util

import android.content.Context
import android.content.SharedPreferences

/** Wrapper tipis SharedPreferences. Key "calib" = rect board, "calib_fallback" = flag heuristic. */
object Prefs {
    private const val FILE = "bbhelper_prefs"

    private fun sp(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun getFloat(ctx: Context, key: String, def: Float = 0f): Float = sp(ctx).getFloat(key, def)

    fun setFloat(ctx: Context, key: String, value: Float) {
        sp(ctx).edit().putFloat(key, value).apply()
    }

    fun getBoolean(ctx: Context, key: String, def: Boolean = false): Boolean =
        sp(ctx).getBoolean(key, def)

    fun setBoolean(ctx: Context, key: String, value: Boolean) {
        sp(ctx).edit().putBoolean(key, value).apply()
    }

    fun getString(ctx: Context, key: String, def: String = ""): String =
        sp(ctx).getString(key, def) ?: def

    fun setString(ctx: Context, key: String, value: String) {
        sp(ctx).edit().putString(key, value).apply()
    }
}
