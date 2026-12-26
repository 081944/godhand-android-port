package com.owaissseeee.godhand

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Manages the PC-compatible loose-file mods directory:
 *   /sdcard/Android/data/com.owaissseeee.godhand/files/mods/
 *
 * Mods are loaded at runtime by the native C++ ModFileLayer without modifying
 * _DATA.AFS or GODHAND.FST on disk.
 */
object GhrModManager {
    private const val TAG = "GhrModManager"

    fun getModsDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "mods")
    }

    /**
     * Ensures the mods directory exists and restores any legacy AFS backup
     * from earlier builds so _DATA.AFS and GODHAND.FST remain pristine.
     */
    fun prepareModsDirectory(context: Context): String {
        val cacheDir = File(context.filesDir, "godhand_cache")
        restoreLegacyBackupIfPresent(cacheDir)

        val modsDir = getModsDir(context)
        if (!modsDir.exists()) {
            modsDir.mkdirs()
        }
        return modsDir.absolutePath
    }

    private fun restoreLegacyBackupIfPresent(cacheDir: File) {
        val backupDir = File(cacheDir, ".ghr_mods_backup")
        val stateFile = File(cacheDir, ".ghr_mods_state.txt")
        if (backupDir.isDirectory) {
            try {
                val origAfs = File(backupDir, "_DATA.AFS")
                val origFst = File(backupDir, "GODHAND.FST")
                val liveAfs = File(cacheDir, "_DATA.AFS")
                val liveFst = File(cacheDir, "GODHAND.FST")
                if (origAfs.isFile) {
                    origAfs.copyTo(liveAfs, overwrite = true)
                    Log.i(TAG, "Restored pristine _DATA.AFS from legacy backup (${liveAfs.length()} B)")
                }
                if (origFst.isFile) {
                    origFst.copyTo(liveFst, overwrite = true)
                    Log.i(TAG, "Restored pristine GODHAND.FST from legacy backup (${liveFst.length()} B)")
                }
                backupDir.deleteRecursively()
            } catch (t: Throwable) {
                Log.e(TAG, "Failed restoring legacy backup: ${t.message}", t)
            }
        }
        if (stateFile.exists()) {
            stateFile.delete()
        }
    }
}
