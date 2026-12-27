package com.owaissseeee.godhand

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.File

/**
 * Unified storage layout following the /sdcard/Games/<GameName>/ convention:
 *   /sdcard/Games/GodHand/game/         - Extracted PS2 disc data, cache, resources, mc0
 *   /sdcard/Games/GodHand/mods/         - PC-compatible GHR loose-file mods
 *   /sdcard/Games/GodHand/savestates/   - Quick save states
 *   /sdcard/Games/GodHand/save_backups/ - Exported memory card backups
 *
 * Falls back gracefully to app-private storage if All Files Access is not granted.
 */
object GodHandPaths {
    val EXTERNAL_ROOT: File = File("/sdcard/Games/GodHand")

    fun isExternalRootAvailable(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            return false
        }
        return try {
            if (!EXTERNAL_ROOT.exists()) {
                EXTERNAL_ROOT.mkdirs()
            }
            EXTERNAL_ROOT.isDirectory && EXTERNAL_ROOT.canWrite()
        } catch (_: Throwable) {
            false
        }
    }

    fun getGameCacheDir(context: Context): File {
        val dir = if (isExternalRootAvailable()) {
            File(EXTERNAL_ROOT, "game")
        } else {
            File(context.filesDir, "godhand_cache")
        }
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getModsDir(context: Context): File {
        val dir = if (isExternalRootAvailable()) {
            File(EXTERNAL_ROOT, "mods")
        } else {
            val base = context.getExternalFilesDir(null) ?: context.filesDir
            File(base, "mods")
        }
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getSaveStatesDir(context: Context): File {
        val dir = if (isExternalRootAvailable()) {
            File(EXTERNAL_ROOT, "savestates")
        } else {
            context.getExternalFilesDir("savestates") ?: File(context.filesDir, "savestates")
        }
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getSaveBackupsDir(context: Context): File {
        val dir = if (isExternalRootAvailable()) {
            File(EXTERNAL_ROOT, "save_backups")
        } else {
            File(context.getExternalFilesDir(null) ?: context.filesDir, "save_backups")
        }
        if (!dir.exists()) dir.mkdirs()
        return dir
    }
}
