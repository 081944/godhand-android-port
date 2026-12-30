package com.owaissseeee.godhand.ui

import android.app.Activity
import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.WindowManager
import com.owaissseeee.godhand.NativeBridge

/**
 * Manages the God Hand second-screen Presentation on dual-screen Android handhelds (e.g. AYN Thor).
 * Automatically attaches when a secondary display is available, streams authentic PS2 HUD textures
 * decoded from RDRAM & _DATA.AFS, and detaches when backgrounded/destroyed.
 */
class SecondScreenManager(
    private val activity: Activity,
    private val onActionMaskChanged: (Int) -> Unit = {}
) {

    private val handler = Handler(Looper.getMainLooper())
    private val displayManager: DisplayManager? =
        activity.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager

    private var presentation: GodHandPresentation? = null
    private var panelView: GodHandSecondScreenView? = null
    private var isForeground = false
    private var listenerRegistered = false
    private var loadedTextureMask = 0

    private val snapshotBuf = IntArray(NativeBridge.SECOND_SCREEN_SNAPSHOT_SIZE)
    private val texDimsBuf = IntArray(2)

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refresh()
        override fun onDisplayRemoved(displayId: Int) = refresh()
        override fun onDisplayChanged(displayId: Int) = Unit
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            val view = panelView
            if (!isForeground || presentation?.isShowing != true || view == null) return

            try {
                syncTextures(view)
                val valid = NativeBridge.getSecondScreenSnapshot(snapshotBuf)
                if (!view.hasMoveNames() && snapshotBuf[13] != 0) {
                    NativeBridge.getSecondScreenMoveNames()?.let { names ->
                        view.updateMoveNames(names)
                    }
                }
                view.updateSnapshot(snapshotBuf, valid)
            } catch (t: Throwable) {
                Log.w(TAG, "Poll snapshot failed", t)
            }

            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    private fun syncTextures(view: GodHandSecondScreenView) {
        if (loadedTextureMask == ALL_TEXTURES_MASK) return
        val availableMask = NativeBridge.getSecondScreenTexturesMask()
        val newlyReady = availableMask and loadedTextureMask.inv()
        if (newlyReady == 0) return

        for (i in TEXTURE_NAMES.indices) {
            val bit = 1 shl i
            if ((newlyReady and bit) == 0) continue
            val name = TEXTURE_NAMES[i]
            val pixels = NativeBridge.getSecondScreenTexture(name, texDimsBuf)
            val w = texDimsBuf[0]
            val h = texDimsBuf[1]
            if (pixels != null && w > 0 && h > 0 && pixels.size >= w * h) {
                val bmp = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
                view.addRawTexture(name, bmp)
                loadedTextureMask = loadedTextureMask or bit
            }
        }
    }

    fun onResume() {
        isForeground = true
        if (!listenerRegistered) {
            try {
                displayManager?.registerDisplayListener(displayListener, handler)
                listenerRegistered = true
            } catch (_: Throwable) {
            }
        }
        refresh()
    }

    fun onPause() {
        isForeground = false
        detach()
    }

    fun onDestroy() {
        isForeground = false
        detach()
        if (listenerRegistered) {
            try {
                displayManager?.unregisterDisplayListener(displayListener)
            } catch (_: Throwable) {
            }
            listenerRegistered = false
        }
    }

    private fun hostDisplayId(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display?.displayId ?: Display.DEFAULT_DISPLAY
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager?.defaultDisplay?.displayId ?: Display.DEFAULT_DISPLAY
            }
        } catch (_: Throwable) {
            Display.DEFAULT_DISPLAY
        }
    }

    private fun findSecondaryDisplay(): Display? {
        val dm = displayManager ?: return null
        val hostId = hostDisplayId()

        val presentationDisplays = try {
            dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
        } catch (_: Throwable) {
            null
        }
        presentationDisplays?.firstOrNull { it.displayId != hostId }?.let { return it }

        return try {
            dm.displays?.firstOrNull { it.displayId != hostId }
        } catch (_: Throwable) {
            null
        }
    }

    private fun refresh() {
        if (!isForeground || activity.isFinishing || activity.isDestroyed) {
            detach()
            return
        }
        val target = findSecondaryDisplay()
        if (target == null) {
            detach()
            return
        }
        val existing = presentation
        if (existing != null && existing.isShowing && existing.display?.displayId == target.displayId) {
            return
        }
        detach()
        try {
            val view = GodHandSecondScreenView(activity, onActionMaskChanged)
            val pres = GodHandPresentation(activity, target, view)
            pres.show()
            panelView = view
            presentation = pres
            loadedTextureMask = 0
            NativeBridge.setSecondScreenActive(true)
            handler.removeCallbacks(pollRunnable)
            handler.post(pollRunnable)
            Log.i(TAG, "Attached God Hand second screen on display ${target.displayId} (${target.name})")
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to show second-screen Presentation", t)
            detach()
        }
    }

    private fun detach() {
        handler.removeCallbacks(pollRunnable)
        onActionMaskChanged(0)
        NativeBridge.setSecondScreenActive(false)
        try {
            presentation?.dismiss()
        } catch (_: Throwable) {
        }
        presentation = null
        panelView = null
        loadedTextureMask = 0
    }

    private class GodHandPresentation(
        context: Context,
        display: Display,
        private val contentView: GodHandSecondScreenView
    ) : Presentation(context, display) {

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
            setContentView(contentView)
        }
    }

    companion object {
        private const val TAG = "GodHandSecondScreen"
        private const val POLL_INTERVAL_MS = 50L
        private const val ALL_TEXTURES_MASK = (1 shl 12) - 1

        private val TEXTURE_NAMES = arrayOf(
            "numbers",    // bit 0
            "die",        // bit 1
            "buttons",    // bit 2
            "ring",       // bit 3
            "radar",      // bit 4
            "skulls",     // bit 5
            "skulls2",    // bit 6
            "gold",       // bit 7
            "level",      // bit 8
            "orbs",       // bit 9
            "roulette",   // bit 10
            "techniques"  // bit 11
        )
    }
}
