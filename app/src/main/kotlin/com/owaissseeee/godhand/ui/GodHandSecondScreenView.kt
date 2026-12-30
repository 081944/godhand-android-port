package com.owaissseeee.godhand.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.SparseArray
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Faithful port of ARMSX2's GodHandGauges.kt using the game's own PS2 textures decoded at runtime
 * from RDRAM and _DATA.AFS, with localized Chinese move names (GodHandMoveNamesZh) and full
 * support for both high/square screens (AYN Thor 1240x1080) and standard widescreen displays.
 */
class GodHandSecondScreenView(
    context: Context,
    private val onActionMaskChanged: (Int) -> Unit = {}
) : View(context) {

    private class Cut(val from: String, val x: Int, val y: Int, val w: Int, val h: Int, val soft: Int = 0)

    private class Sheet(
        val name: String,
        val characters: String,
        val columns: Int,
        val width: Int,
        val height: Int,
        val shaped: Boolean = false,
        val gap: Int = 0,
        val space: Int = width
    )

    private class SheetSpacing(private val sheet: Sheet, bitmap: Bitmap) {
        val from = IntArray(sheet.characters.length)
        val until = IntArray(sheet.characters.length) { sheet.width }

        init {
            if (sheet.shaped) {
                val imgW = bitmap.width
                val pixels = IntArray(imgW * bitmap.height)
                bitmap.getPixels(pixels, 0, imgW, 0, 0, imgW, bitmap.height)
                for (i in from.indices) {
                    val left = (i % sheet.columns) * sheet.width
                    val top = (i / sheet.columns) * sheet.height
                    var firstCol = -1
                    var lastCol = -1
                    for (x in 0 until sheet.width) {
                        var inked = false
                        for (y in top until (top + sheet.height).coerceAtMost(bitmap.height)) {
                            if ((pixels[y * imgW + left + x] ushr 24) != 0) {
                                inked = true
                                break
                            }
                        }
                        if (inked) {
                            if (firstCol < 0) firstCol = x
                            lastCol = x
                        }
                    }
                    from[i] = if (firstCol >= 0) firstCol else 0
                    until[i] = if (lastCol >= 0) lastCol + 1 else 0
                }
                var minDigit = Int.MAX_VALUE
                var maxDigit = -1
                for (i in from.indices) {
                    if (sheet.characters[i].isDigit() && until[i] > 0) {
                        if (from[i] < minDigit) minDigit = from[i]
                        if (until[i] > maxDigit) maxDigit = until[i]
                    }
                }
                if (maxDigit >= 0) {
                    for (i in from.indices) {
                        if (sheet.characters[i].isDigit() && until[i] > 0) {
                            from[i] = minDigit
                            until[i] = maxDigit
                        }
                    }
                }
            }
        }

        fun advance(index: Int): Int =
            if (index < 0 || until[index] == 0) sheet.space else until[index] - from[index] + sheet.gap

        fun width(text: String): Int {
            if (text.isEmpty()) return 0
            var total = 0
            for (ch in text) total += advance(sheet.characters.indexOf(ch))
            return (total - sheet.gap).coerceAtLeast(0)
        }
    }

    private val snapshot = IntArray(68)
    private var hasValidData = false
    private var moveNamesZh: Array<String> = emptyArray()

    private val sprites = HashMap<String, Bitmap>()
    private val sheetSpacings = HashMap<Sheet, SheetSpacing>()
    private val tints = SparseArray<PorterDuffColorFilter>()
    private var titleLogoBitmap: Bitmap? = null
    private var godHandBtnOffBitmap: Bitmap? = null
    private var godHandBtnReadyBitmap: Bitmap? = null
    private var godHandBtnActiveBitmap: Bitmap? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val rect = RectF()

    private val boldTypeface: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val mediumTypeface: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    // Current frame's layout mode (matches ARMSX2 Pen.high: true on AYN Thor 1240x1080)
    private var high = false
    private var lastScale = 1f
    private var lastOffsetX = 0f
    private var lastOffsetY = 0f

    // Top-left skull touch zone (Taunt = L2) & top-right button (Unleash God Hand = R2)
    private val tauntBtnRect = RectF()
    private val godHandBtnRect = RectF()
    private var tauntPressed = false
    private var godHandPressed = false
    private var lastEmittedMask = 0

    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Throwable) {
        null
    }

    init {
        titleLogoBitmap = loadAssetBitmap(context, "title_logo.png")
        godHandBtnOffBitmap = loadAssetBitmap(context, "second_screen/godhand_btn_off.png")
        godHandBtnReadyBitmap = loadAssetBitmap(context, "second_screen/godhand_btn_ready.png")
        godHandBtnActiveBitmap = loadAssetBitmap(context, "second_screen/godhand_btn_active.png")
    }

    private fun loadAssetBitmap(context: Context, assetPath: String): Bitmap? {
        return try {
            context.assets.open(assetPath).use { BitmapFactory.decodeStream(it) }
        } catch (_: Throwable) {
            null
        }
    }

    fun updateSnapshot(data: IntArray, valid: Boolean) {
        if (data.size >= snapshot.size) {
            System.arraycopy(data, 0, snapshot, 0, snapshot.size)
        }
        hasValidData = valid
        invalidate()
    }

    fun updateMoveNames(rawEnglishNames: Array<String>) {
        moveNamesZh = Array(rawEnglishNames.size) { i ->
            GodHandMoveNamesZh.translate(rawEnglishNames[i])
        }
        invalidate()
    }

    fun hasMoveNames(): Boolean = moveNamesZh.isNotEmpty()

    fun addRawTexture(name: String, bitmap: Bitmap) {
        if (name in WHOLE_TEXTURES) {
            sprites[name] = bitmap
            if (name == NUMBERS_SHEET.name) {
                sheetSpacings[NUMBERS_SHEET] = SheetSpacing(NUMBERS_SHEET, bitmap)
            } else if (name == LEVEL_SHEET.name) {
                sheetSpacings[LEVEL_SHEET] = SheetSpacing(LEVEL_SHEET, bitmap)
            }
        }
        for ((cutName, cut) in CUTS) {
            if (cut.from == name && cut.x + cut.w <= bitmap.width && cut.y + cut.h <= bitmap.height) {
                sprites[cutName] = sliceCut(bitmap, cut)
            }
        }
        invalidate()
    }

    private fun sliceCut(from: Bitmap, cut: Cut): Bitmap {
        if (cut.soft == 0) {
            return Bitmap.createBitmap(from, cut.x, cut.y, cut.w, cut.h)
        }
        val pixels = IntArray(cut.w * cut.h)
        from.getPixels(pixels, 0, cut.w, cut.x, cut.y, cut.w, cut.h)
        for (i in pixels.indices) {
            val x = i % cut.w
            val y = i / cut.w
            val edge = minOf(minOf(x, cut.w - 1 - x), minOf(y, cut.h - 1 - y), cut.soft)
            val a = (pixels[i] ushr 24) * edge / cut.soft
            pixels[i] = (pixels[i] and 0x00FFFFFF) or (a shl 24)
        }
        return Bitmap.createBitmap(pixels, cut.w, cut.h, Bitmap.Config.ARGB_8888)
    }

    private fun pick(usual: Float, inHigh: Float): Float = if (high) inHigh else usual

    private val rowHeight: Float get() = pick(64f, 92f)
    private val frameTop: Float get() = pick(288f, 268f)
    private val frameScale: Float get() = pick(FRAME_SCALE, 2.17f)
    private val slotHeight: Float get() = 39f * frameScale

    private fun slotX(i: Int): Float = FRAME_LEFT + (if (i < PLACES / 2) 8f else 166f) * FRAME_SCALE
    private fun slotY(i: Int): Float = frameTop + (7.5f + (i % (PLACES / 2)) * 46.5f) * frameScale

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val scale = min(w / BASE_W, h / BASE_H)
        val offsetX = (w - BASE_W * scale) * 0.5f
        val offsetY = (h - BASE_H * scale) * 0.5f
        val visibleBottom = (h - offsetY) / scale
        high = visibleBottom > (BASE_H + HIGH_THRESHOLD) * 0.5f
        lastScale = scale
        lastOffsetX = offsetX
        lastOffsetY = offsetY

        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        drawGround(canvas)

        if (!hasValidData) {
            drawStandby(canvas)
        } else {
            drawActivePanel(canvas)
        }

        canvas.restore()
    }

    private fun drawGround(canvas: Canvas) {
        canvas.drawColor(GROUND)
        if (picture(canvas, "wall", -160f, pick(-180f, -200f), 1600f, pick(1160f, 1200f))) {
            canvas.drawColor(0x99100B08.toInt())
        }
    }

    private fun drawStandby(canvas: Canvas) {
        val logo = titleLogoBitmap
        val cy = BASE_H * 0.5f
        if (logo != null && logo.width > 0 && logo.height > 0) {
            val maxW = 760f
            val ratio = logo.height.toFloat() / logo.width.toFloat()
            val lw = maxW
            val lh = lw * ratio
            dstRect.set((BASE_W - lw) * 0.5f, cy - lh * 0.65f, (BASE_W + lw) * 0.5f, cy + lh * 0.35f)
            bmpPaint.colorFilter = null
            canvas.drawBitmap(logo, null, dstRect, bmpPaint)
            drawLabel(canvas, "等待进入战斗画面...", BASE_W * 0.5f, cy + lh * 0.35f + 78f, 34f, COPPER, Paint.Align.CENTER, bold = true)
        } else {
            drawLabel(canvas, "神之手", BASE_W * 0.5f, cy - 10f, 72f, GOLD, Paint.Align.CENTER, bold = true)
            drawLabel(canvas, "等待进入战斗画面...", BASE_W * 0.5f, cy + 68f, 32f, COPPER, Paint.Align.CENTER, bold = true)
        }
    }

    private fun drawActivePanel(canvas: Canvas) {
        if (high) {
            // AYN Thor (1240x1080) ergonomic top row:
            //   Top-left:  Level Skull Emblem (tap = Taunt L2)
            //   Center:    Health & Tension gauges + Gold cleanly below gauges (zero overlap with radar)
            //   Mid-right: Radar shifted left & sized cleanly
            //   Top-right: Dedicated God Hand Unleash button (tap = R2) right under right thumb
            tauntBtnRect.set(10f, -104f, 258f, 146f)
            godHandBtnRect.set(1056f, -92f, 1262f, 120f)

            enlarged(canvas, 1.35f, 20f, 10f, 14f, -100f) { drawLevel(canvas) }
            enlarged(canvas, 1.18f, 212f, 22f, 264f, -98f) { drawGauges(canvas) }
            enlarged(canvas, 1.0f, 1064f, 24f, 756f, 92f) { drawGold(canvas) }
            enlarged(canvas, 1.18f, 1266f, 0f, 1030f, -96f) { drawRadar(canvas) }
        } else {
            tauntBtnRect.set(16f, 10f, 202f, 192f)
            godHandBtnRect.set(1108f, 18f, 1264f, 178f)

            drawLevel(canvas)
            drawGauges(canvas)
            enlarged(canvas, 0.92f, 1064f, 24f, 892f, 124f) { drawGold(canvas) }
            enlarged(canvas, 0.88f, 1266f, 0f, 1094f, 12f) { drawRadar(canvas) }
        }

        drawSkullTauntFeedback(canvas)
        drawGodHandButton(canvas)

        drawMoves(canvas)
        drawWheel(canvas)

        // Bottom-right Orbs row
        drawLabel(canvas, "神之珠", FRAME_LEFT + 8f, pick(746f, 854f), pick(30f, 36f), COPPER, Paint.Align.LEFT, bold = true)
        val orbs = snapshot[8].coerceIn(0, MOST_ORBS)
        val orbCap = snapshot[9].coerceIn(0, MOST_ORBS)
        for (i in 0 until orbCap) {
            drawOrb(canvas, FRAME_LEFT + 142f + i * 66f, pick(734f, 840f), pick(28f, 32f), i < orbs)
        }
    }

    private fun enlarged(canvas: Canvas, k: Float, x: Float, y: Float, toX: Float, toY: Float, block: () -> Unit) {
        canvas.save()
        canvas.translate(toX - x, toY - y)
        canvas.scale(k, k, x, y)
        block()
        canvas.restore()
    }

    private fun drawLevel(canvas: Canvas) {
        val level = snapshot[10].coerceIn(1, LEVELS)
        val progress = snapshot[11].coerceIn(0, 1000)

        // Black disc core
        fill(BLACK)
        canvas.drawCircle(98f, 92f, 70f, paint)

        // Violet progress arc filling from bottom (6 o'clock) up the left side
        val steps = progress * ARC / 1000
        for (i in 0 until steps) {
            val turn = (PI * (0.5 + 1.0 * i / ARC)).toFloat()
            val next = (PI * (0.5 + 1.0 * (i + 1) / ARC)).toFloat()
            path.rewind()
            path.moveTo(98f + 70f * cos(turn), 92f + 70f * sin(turn))
            path.lineTo(98f + 70f * cos(next), 92f + 70f * sin(next))
            path.lineTo(98f + 42f * cos(next), 92f + 42f * sin(next))
            path.lineTo(98f + 42f * cos(turn), 92f + 42f * sin(turn))
            path.close()
            fill(VIOLET)
            canvas.drawPath(path, paint)
        }

        if (!picture(canvas, "ring", 20f, 14f, 172f, 162f)) {
            stroke(BRONZE, 7f)
            canvas.drawCircle(98f, 92f, 73f, paint)
        }
        if (!picture(canvas, "skull$level", 72f, 48f, 66f, 97f)) {
            fill(SKULLS[level - 1])
            canvas.drawCircle(98f, 92f, 38f, paint)
        }
        if (level == LEVELS) {
            picture(canvas, "crown", 58f, 10f, 92f, 76f)
            if (!picture(canvas, "die", 80f, 104f, 124f, 90f)) {
                drawLabel(canvas, "DIE", 196f, 182f, 52f, RED, Paint.Align.RIGHT, bold = true)
            }
        } else if (!drawSheetText(canvas, LEVEL_SHEET, "$level", 146f, 118f, 62f, 62f, 0)) {
            drawLabel(canvas, "$level", 194f, 182f, 64f, PINK, Paint.Align.RIGHT, bold = true)
        } else {
            picture(canvas, "lv", 108f, 150f, 46f, 31f)
        }
    }

    private fun drawGauges(canvas: Canvas) {
        val health = snapshot[1]
        val capacity = snapshot[2].coerceAtLeast(1)
        val tension = snapshot[3]
        val tensionCap = snapshot[4].coerceAtLeast(1)
        val tensionNeeded = snapshot[5]
        val out = snapshot[6] != 0
        val ready = tension >= tensionNeeded

        drawGauge(canvas, "生命值", 22f, health, capacity, if (health * 4 <= capacity) RED else AMBER)
        val end = drawGauge(canvas, "神力槽", 104f, tension, tensionCap, if (out || ready) HOT else DULL, tensionNeeded)

        if (high) {
            if (ready && !out) drawButton(canvas, "r2", 398f, 98f, 30f)
            if (out || ready) {
                drawLabel(
                    canvas,
                    if (out) "神之手解放" else "神之手就绪",
                    if (out) 402f else 434f,
                    122f,
                    24f,
                    if (out) HOT else GOLD,
                    Paint.Align.LEFT,
                    bold = true
                )
            }
            return
        }
        if (out) {
            drawLabel(canvas, "神之手", end + 16f, 157f, 26f, HOT, Paint.Align.LEFT, bold = true)
        } else if (ready) {
            drawButton(canvas, "r2", end + 14f, 128f, 38f)
            drawLabel(canvas, "神之手", end + 60f, 157f, 26f, GOLD, Paint.Align.LEFT, bold = true)
        }
    }

    private fun drawGauge(
        canvas: Canvas,
        name: String,
        y: Float,
        value: Int,
        most: Int,
        color: Int,
        mark: Int = 0
    ): Float {
        val left = 278f
        val room = (most * 1.6f).coerceIn(150f, 340f)
        val top = y + 24f

        drawLabel(canvas, name, left, y + 20f, 24f, COPPER, Paint.Align.LEFT, bold = true)

        // Dark backing
        fill(BLACK)
        canvas.drawRect(left - 2f, top + 14f, left + room + 2f, top + 44f, paint)

        // Active fill + gloss strip
        if (value > 0 && most > 0) {
            val fillW = (room * value / most).coerceIn(3f, room)
            fill(color)
            canvas.drawRect(left, top + 16f, left + fillW, top + 42f, paint)
            fill(0x66FFFFFF)
            canvas.drawRect(left, top + 20f, left + fillW, top + 27f, paint)
        }

        // Tension threshold tick
        if (mark in 1 until most) {
            val mx = left + room * mark / most
            stroke(INK, 3f)
            canvas.drawLine(mx, top + 14f, mx, top + 44f, paint)
        }

        // Game's own mechanical gauge knob + rail + cap
        if (picture(canvas, "knob", left - 66f, top, 66f, 52f)) {
            picture(canvas, "rail", left, top, room, 52f)
            picture(canvas, "cap", left + room, top, 32f, 52f)
        } else {
            stroke(BRONZE, 4f)
            rect.set(left - 4f, top + 12f, left + room + 4f, top + 46f)
            canvas.drawRoundRect(rect, 4f, 4f, paint)
        }
        return left + room + 32f
    }

    private fun drawGold(canvas: Canvas) {
        val gold = snapshot[7]
        val text = "$gold"
        val cell = 58f
        val textW = sheetWidth(NUMBERS_SHEET, text) * cell / NUMBERS_SHEET.width
        if (textW > 0f && drawSheetText(canvas, NUMBERS_SHEET, text, 1012f - textW, 24f, cell, cell, 0)) {
            picture(canvas, "g", 1016f, 24f, 48f, 58f)
        } else {
            drawLabel(canvas, "$text G", 1056f, 72f, 52f, GOLD, Paint.Align.RIGHT, bold = true, maxWidth = 380f)
        }
    }

    private fun drawRadar(canvas: Canvas) {
        val k = 1.78f
        val x = 1168f
        val y = 114f

        if (!picture(canvas, "scope", x - 53f * k, y - 64f * k, 108f * k, 106f * k)) {
            fill(BRONZE)
            canvas.drawCircle(x, y - 11f * k, 48f * k, paint)
            fill(0xFF342C2C.toInt())
            canvas.drawCircle(x, y - 11f * k, 42f * k, paint)
            path.rewind()
            path.moveTo(x, y)
            path.lineTo(x - 36f * k, y - 34f * k)
            path.lineTo(x + 36f * k, y - 34f * k)
            path.close()
            fill(0x66CBBB70)
            canvas.drawPath(path, paint)
        }

        val nearby = snapshot[35].coerceIn(0, 32)
        for (i in 0 until nearby) {
            val packed = snapshot[36 + i]
            val right = (packed shr 21) / 1000f
            val ahead = ((packed shl 11) shr 21) / 1000f
            val strength = (packed ushr 4) and 0x3F
            val kind = packed and 0xF

            if (kind >= HAND_RIM) {
                drawRadarTriangle(
                    canvas,
                    x + right * 43f * k,
                    y - 11f * k - ahead * 43f * k,
                    right,
                    ahead,
                    if (kind == HAND_RIM) YELLOW else INK
                )
                continue
            }

            val px = x + right * 38f * k
            val py = y - ahead * 38f * k
            val size = if (kind == 3) 26f else 15f
            val baseColor = MARKS[kind.coerceIn(0, MARKS.lastIndex)]
            val color = (baseColor and 0x00FFFFFF) or ((strength * 255 / 63).coerceIn(0, 255) shl 24)
            val tint = if (strength == 63) 0 else color
            if (!picture(canvas, "mark$kind", px - size * 0.5f, py - size * 0.5f, size, size, tint)) {
                fill(color)
                canvas.drawCircle(px, py, 6f, paint)
            }
        }
    }

    private fun drawRadarTriangle(canvas: Canvas, x: Float, y: Float, right: Float, ahead: Float, color: Int) {
        val turn = atan2(-ahead, right)
        path.rewind()
        for (corner in 0..2) {
            val at = turn + corner * (2.0 * PI / 3.0).toFloat()
            val reach = if (corner == 0) 13f else 9f
            val cx = x + reach * cos(at)
            val cy = y + reach * sin(at)
            if (corner == 0) path.moveTo(cx, cy) else path.lineTo(cx, cy)
        }
        path.close()
        fill(color)
        canvas.drawPath(path, paint)
    }

    private fun drawMoves(canvas: Canvas) {
        enlarged(canvas, pick(1f, 1.15f), 22f, 196f, pick(22f, 16f), pick(196f, 166f)) {
            if (!picture(canvas, "movestitle", 22f, 196f, 262f, 76f)) {
                drawLabel(canvas, "招式表", 30f, 254f, 44f, COPPER, Paint.Align.LEFT, bold = true)
            }
        }

        val first = pick(288f, 268f)
        val row = pick(83f, 107f)
        val half = rowHeight * 0.5f

        var chainLen = 0
        for (i in 0 until CHAIN) {
            if (snapshot[14 + i] >= 0) chainLen = i + 1 else break
        }
        for (i in 0 until chainLen) {
            val moveId = snapshot[14 + i]
            val y = first + i * row
            drawButton(canvas, "square", 22f, y + half - 21f, 42f)
            drawPlate(canvas, 74f, y, 292f, rowHeight)
            drawMoveText(canvas, moveName(moveId), 92f, y, 256f)
            if (i + 1 < chainLen) {
                drawDownArrow(canvas, 43f, y + half + row * 0.5f + 0.5f, COPPER)
            }
        }

        for (i in SINGLE_BUTTONS.indices) {
            val moveId = snapshot[20 + i]
            val y = first + i * row
            if (i >= 2) drawBackPlus(canvas, 384f, y + half)
            drawButton(canvas, SINGLE_BUTTONS[i], 424f, y + half - 21f, 42f)
            drawPlate(canvas, 476f, y, 266f, rowHeight)
            if (moveId >= 0) {
                drawMoveText(canvas, moveName(moveId), 492f, y, 234f)
            }
        }
    }

    /**
     * Subtle press highlight on the top-left Skull Emblem touch zone (Taunt = L2), with no text prompts.
     */
    private fun drawSkullTauntFeedback(canvas: Canvas) {
        if (!tauntPressed) return
        val cx = tauntBtnRect.centerX() - 4f
        val cy = tauntBtnRect.centerY() - 6f
        val r = min(tauntBtnRect.width(), tauntBtnRect.height()) * 0.44f
        fill(0x38FFD866)
        canvas.drawCircle(cx, cy, r, paint)
        stroke(GOLD, 4.5f)
        canvas.drawCircle(cx, cy, r, paint)
    }

    /**
     * Top-right Unleash God Hand (R2) image button with 3 visual states:
     *   - OFF (charging / cannot unleash): godhand_btn_off.png
     *   - READY (tension >= needed):       godhand_btn_ready.png
     *   - ACTIVE (unleashed):              godhand_btn_active.png
     */
    private fun drawGodHandButton(canvas: Canvas) {
        val tension = snapshot[3]
        val tensionNeeded = snapshot[5]
        val unleashed = snapshot[6] != 0
        val ready = tension >= tensionNeeded && tensionNeeded > 0

        val pressShift = if (godHandPressed) 3f else 0f
        val x = godHandBtnRect.left
        val y = godHandBtnRect.top + pressShift
        val w = godHandBtnRect.width()
        val h = godHandBtnRect.height()

        val bmp = when {
            unleashed -> godHandBtnActiveBitmap
            ready -> godHandBtnReadyBitmap
            else -> godHandBtnOffBitmap
        }
        if (bmp != null) {
            dstRect.set(x, y, x + w, y + h)
            bmpPaint.colorFilter = null
            canvas.drawBitmap(bmp, null, dstRect, bmpPaint)
            if (godHandPressed) {
                fill(0x33FFD866)
                rect.set(x + 3f, y + 3f, x + w - 3f, y + h - 3f)
                canvas.drawRoundRect(rect, 10f, 10f, paint)
            }
        } else {
            // Minimal fallback if asset missing
            fill(if (unleashed) 0xFF8A4510.toInt() else if (ready) 0xFF5A3A10.toInt() else PLATE)
            rect.set(x, y, x + w, y + h)
            canvas.drawRoundRect(rect, 14f, 14f, paint)
            stroke(if (unleashed || ready || godHandPressed) GOLD else BRONZE, 4f)
            canvas.drawRoundRect(rect, 14f, 14f, paint)
        }
    }

    private fun triggerButtonVibration() {
        try {
            val v = vibrator
            if (v != null && v.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(28L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(28L)
                }
                return
            }
        } catch (_: Throwable) {
        }
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!hasValidData || lastScale <= 0f) {
            if (tauntPressed || godHandPressed) {
                tauntPressed = false
                godHandPressed = false
                emitActionMask()
                invalidate()
            }
            return super.onTouchEvent(event)
        }

        val action = event.actionMasked
        val upIndex = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            event.actionIndex
        } else {
            -1
        }

        var nextTaunt = false
        var nextGodHand = false
        if (action != MotionEvent.ACTION_CANCEL) {
            val pad = 12f
            for (i in 0 until event.pointerCount) {
                if (i == upIndex) continue
                val vx = (event.getX(i) - lastOffsetX) / lastScale
                val vy = (event.getY(i) - lastOffsetY) / lastScale
                if (vx >= tauntBtnRect.left - pad && vx <= tauntBtnRect.right + pad &&
                    vy >= tauntBtnRect.top - pad && vy <= tauntBtnRect.bottom + pad
                ) {
                    nextTaunt = true
                }
                if (vx >= godHandBtnRect.left - pad && vx <= godHandBtnRect.right + pad &&
                    vy >= godHandBtnRect.top - pad && vy <= godHandBtnRect.bottom + pad
                ) {
                    nextGodHand = true
                }
            }
        }

        val newlyPressed = (nextTaunt && !tauntPressed) || (nextGodHand && !godHandPressed)
        val changed = (nextTaunt != tauntPressed) || (nextGodHand != godHandPressed)
        if (newlyPressed) {
            triggerButtonVibration()
        }
        if (changed) {
            tauntPressed = nextTaunt
            godHandPressed = nextGodHand
            emitActionMask()
            invalidate()
        }
        return nextTaunt || nextGodHand || changed
    }

    private fun emitActionMask() {
        var mask = 0
        if (tauntPressed) mask = mask or TouchControllerOverlay.BTN_L2
        if (godHandPressed) mask = mask or TouchControllerOverlay.BTN_R2
        if (mask != lastEmittedMask) {
            lastEmittedMask = mask
            onActionMaskChanged(mask)
        }
    }

    private fun drawPlate(canvas: Canvas, x: Float, y: Float, w: Float, h: Float) {
        if (picture(canvas, "plate", x, y, w, h)) return
        fill(0xFF6B5A4A.toInt())
        rect.set(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, 6f, 6f, paint)
        fill(PLATE)
        rect.set(x + 3f, y + 3f, x + w - 3f, y + h - 3f)
        canvas.drawRoundRect(rect, 5f, 5f, paint)
    }

    private fun drawMoveText(canvas: Canvas, text: String, x: Float, y: Float, maxW: Float) {
        if (text.isEmpty()) return
        textPaint.typeface = boldTypeface
        textPaint.textAlign = Paint.Align.LEFT
        var size = pick(28f, 34f)
        textPaint.textSize = size
        val measured = textPaint.measureText(text)
        if (measured > maxW && measured > 0f) {
            size = (size * maxW / measured).coerceAtLeast(18f)
            textPaint.textSize = size
        }
        val fm = textPaint.fontMetrics
        val baseline = y + rowHeight * 0.5f - (fm.ascent + fm.descent) * 0.5f
        textPaint.color = 0xCC000000.toInt()
        canvas.drawText(text, x + 2f, baseline + 2f, textPaint)
        textPaint.color = INK
        canvas.drawText(text, x, baseline, textPaint)
    }

    private fun drawBackPlus(canvas: Canvas, x: Float, y: Float) {
        stroke(INK, 6f)
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x, y - 13f, x, y + 4f, paint)
        drawDownArrow(canvas, x, y + 5f, INK)
        stroke(INK, 5f)
        canvas.drawLine(x + 17f, y, x + 33f, y, paint)
        canvas.drawLine(x + 25f, y - 8f, x + 25f, y + 8f, paint)
    }

    private fun drawDownArrow(canvas: Canvas, x: Float, y: Float, color: Int) {
        path.rewind()
        path.moveTo(x - 11f, y - 5f)
        path.lineTo(x + 11f, y - 5f)
        path.lineTo(x, y + 7f)
        path.close()
        fill(color)
        canvas.drawPath(path, paint)
    }

    private fun drawButton(canvas: Canvas, name: String, x: Float, y: Float, size: Float) {
        if (picture(canvas, name, x, y, size, size)) return
        val r = size * 0.5f
        val cx = x + r
        val cy = y + r
        fill(0xFF5B5B5B.toInt())
        canvas.drawCircle(cx, cy, r, paint)
        when (name) {
            "square" -> {
                stroke(PINK, 4f)
                rect.set(cx - 10f, cy - 10f, cx + 10f, cy + 10f)
                canvas.drawRoundRect(rect, 1f, 1f, paint)
            }
            "triangle" -> {
                path.rewind()
                path.moveTo(cx, cy - 12f)
                path.lineTo(cx + 11f, cy + 8f)
                path.lineTo(cx - 11f, cy + 8f)
                path.close()
                stroke(0xFF4FE39B.toInt(), 4f)
                canvas.drawPath(path, paint)
            }
            "cross" -> {
                stroke(0xFF7EA6FF.toInt(), 4f)
                canvas.drawLine(cx - 9f, cy - 9f, cx + 9f, cy + 9f, paint)
                canvas.drawLine(cx - 9f, cy + 9f, cx + 9f, cy - 9f, paint)
            }
            else -> drawLabel(canvas, name.uppercase(), cx, cy + 7f, 20f, BLACK, Paint.Align.CENTER, bold = true)
        }
    }

    private fun drawWheel(canvas: Canvas) {
        if (!picture(canvas, "wheeltitle", 752f, pick(196f, 180f), pick(290f, 246f), pick(78f, 66f))) {
            drawLabel(canvas, "神之轮盘", 768f, pick(254f, 236f), 44f, COPPER, Paint.Align.LEFT, bold = true)
        }
        picture(canvas, "costs", pick(1062f, 1002f), pick(204f, 160f), pick(200f, 262f), pick(80f, 105f))

        if (!picture(canvas, "frame", FRAME_LEFT, frameTop, FRAME_WIDTH, 240f * frameScale)) {
            for (i in 0 until PLACES) {
                fill(PLATE)
                rect.set(slotX(i), slotY(i), slotX(i) + SLOT_WIDTH, slotY(i) + slotHeight)
                canvas.drawRoundRect(rect, 6f, 6f, paint)
            }
        }

        val orbs = snapshot[8]
        val selected = snapshot[12]

        for (i in 0 until PLACES) {
            val entry = snapshot[25 + i]
            if (entry < 0) continue

            val moveId = entry and 0xFF
            val cost = (entry ushr 8).coerceIn(1, 3)
            val x = slotX(i)
            val y = slotY(i)
            val chosen = (selected == i)
            val short = cost > orbs

            if (chosen && !picture(canvas, "choice", x - 2f, y - 2f, SLOT_WIDTH + 4f, slotHeight + 4f)) {
                fill(0xFF8A5A10.toInt())
                rect.set(x, y, x + SLOT_WIDTH, y + slotHeight)
                canvas.drawRoundRect(rect, 6f, 6f, paint)
            }
            if (short) {
                fill(0xC00D0A09.toInt())
                rect.set(x + 3f, y + 3f, x + SLOT_WIDTH - 3f, y + slotHeight - 3f)
                canvas.drawRoundRect(rect, 6f, 6f, paint)
            }

            val textColor = when {
                chosen -> INK
                short -> GREY
                else -> COSTS[cost - 1]
            }
            val title = wheelMoveName(moveId)
            if (high) {
                drawLabel(
                    canvas,
                    title,
                    x + SLOT_WIDTH * 0.5f,
                    y + 44f,
                    30f,
                    textColor,
                    Paint.Align.CENTER,
                    bold = true,
                    maxWidth = SLOT_WIDTH - 16f
                )
            } else {
                drawLabel(
                    canvas,
                    title,
                    x + 12f,
                    y + 40f,
                    24f,
                    textColor,
                    Paint.Align.LEFT,
                    bold = true,
                    maxWidth = 156f
                )
            }

            for (k in 0 until cost) {
                if (high) {
                    drawOrb(canvas, x + SLOT_WIDTH * 0.5f + (k - (cost - 1) * 0.5f) * 24f, y + 69f, 10f, k < orbs)
                } else {
                    drawOrb(canvas, x + SLOT_WIDTH - 17f - (cost - 1 - k) * 17f, y + slotHeight * 0.5f, 8f, k < orbs)
                }
            }
        }
    }

    private fun drawOrb(canvas: Canvas, x: Float, y: Float, r: Float, full: Boolean) {
        if (picture(canvas, if (full) "orb" else "noorb", x - r, y - r, 2f * r, 2f * r)) return
        fill(if (full) 0xFFE9B2AA.toInt() else BRONZE)
        canvas.drawCircle(x, y, r, paint)
        fill(if (full) 0xFFB0605C.toInt() else 0xFF2C2622.toInt())
        canvas.drawCircle(x, y, r * 0.82f, paint)
        if (full) {
            fill(INK)
            canvas.drawCircle(x - r * 0.25f, y - r * 0.25f, r * 0.35f, paint)
        }
    }

    private fun picture(canvas: Canvas, name: String, x: Float, y: Float, w: Float, h: Float, tintColor: Int = 0): Boolean {
        val bmp = sprites[name] ?: return false
        dstRect.set(x, y, x + w, y + h)
        bmpPaint.colorFilter = if (tintColor == 0) null else getTint(tintColor)
        canvas.drawBitmap(bmp, null, dstRect, bmpPaint)
        return true
    }

    private fun getTint(color: Int): PorterDuffColorFilter {
        return tints[color] ?: PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN).also { tints.put(color, it) }
    }

    private fun sheetWidth(sheet: Sheet, text: String): Int {
        val spacing = sheetSpacings[sheet] ?: return 0
        return spacing.width(text)
    }

    private fun drawSheetText(
        canvas: Canvas,
        sheet: Sheet,
        text: String,
        x: Float,
        y: Float,
        cell: Float,
        height: Float,
        tintColor: Int
    ): Boolean {
        val bmp = sprites[sheet.name] ?: return false
        val spacing = sheetSpacings[sheet] ?: return false
        for (ch in text) {
            if (ch != ' ' && sheet.characters.indexOf(ch) < 0) return false
        }
        bmpPaint.colorFilter = if (tintColor == 0) null else getTint(tintColor)
        val scale = cell / sheet.width
        var at = 0
        for (ch in text) {
            val idx = sheet.characters.indexOf(ch)
            if (idx >= 0 && spacing.until[idx] > spacing.from[idx]) {
                val left = (idx % sheet.columns) * sheet.width
                val top = (idx / sheet.columns) * sheet.height
                val from = spacing.from[idx]
                val until = spacing.until[idx]
                srcRect.set(left + from, top, left + until, top + sheet.height)
                dstRect.set(x + at * scale, y, x + (at + until - from) * scale, y + height)
                canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
            }
            at += spacing.advance(idx)
        }
        return true
    }

    private fun moveName(moveId: Int): String {
        if (moveId < 0) return ""
        GodHandMoveNamesZh.byMoveId(moveId)?.let { return it }
        return moveNamesZh.getOrNull(moveId)?.takeIf { it.isNotEmpty() } ?: "招式 #${moveId + 1}"
    }

    private fun wheelMoveName(wheelMoveId: Int): String {
        if (wheelMoveId < 0) return ""
        GodHandMoveNamesZh.byWheelMoveId(wheelMoveId)?.let { return it }
        return moveNamesZh.getOrNull(114 + wheelMoveId)?.takeIf { it.isNotEmpty() } ?: "轮盘技 #${wheelMoveId + 1}"
    }

    private fun fill(color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
    }

    private fun stroke(color: Int, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.color = color
        paint.strokeWidth = width
    }

    private fun drawLabel(
        canvas: Canvas,
        text: String,
        x: Float,
        baselineY: Float,
        size: Float,
        color: Int,
        align: Paint.Align,
        bold: Boolean,
        maxWidth: Float = Float.MAX_VALUE
    ) {
        textPaint.typeface = if (bold) boldTypeface else mediumTypeface
        textPaint.textAlign = align
        textPaint.textSize = size
        val measured = textPaint.measureText(text)
        if (measured > maxWidth && measured > 0f) {
            textPaint.textSize = (size * maxWidth / measured).coerceAtLeast(15f)
        }
        textPaint.color = 0xCC000000.toInt()
        canvas.drawText(text, x + 2f, baselineY + 2f, textPaint)
        textPaint.color = color
        canvas.drawText(text, x, baselineY, textPaint)
    }

    companion object {
        private const val BASE_W = 1280f
        private const val BASE_H = 800f
        private const val HIGH_THRESHOLD = 1000f

        private const val CHAIN = 6
        private const val PLACES = 10
        private const val LEVELS = 4
        private const val MOST_ORBS = 6
        private const val ARC = 48
        private const val HAND_RIM = 8

        private const val FRAME_LEFT = 762f
        private const val FRAME_SCALE = 1.55f
        private const val FRAME_WIDTH = 322f * FRAME_SCALE
        private const val SLOT_WIDTH = 149f * FRAME_SCALE

        private val SINGLE_BUTTONS = arrayOf("triangle", "cross", "square", "triangle", "cross")

        private val GROUND = 0xFF17110D.toInt()
        private val PLATE = 0xFF2A2522.toInt()
        private val COPPER = 0xFFE08A4A.toInt()
        private val BRONZE = 0xFF8A745C.toInt()
        private val AMBER = 0xFFF0B43C.toInt()
        private val RED = 0xFFE5402C.toInt()
        private val HOT = 0xFFFF9A5E.toInt()
        private val DULL = 0xFF96485A.toInt()
        private val VIOLET = 0xFF5A57B8.toInt()
        private val PINK = 0xFFE070C8.toInt()
        private val YELLOW = 0xFFFFE24A.toInt()
        private val GOLD = 0xFFEDCB88.toInt()
        private val INK = 0xFFF4F6F9.toInt()
        private val GREY = 0xFF8F8780.toInt()
        private val BLACK = 0xFF060508.toInt()

        private val SKULLS = intArrayOf(
            0xFF52C43A.toInt(),
            0xFF3F7FE0.toInt(),
            0xFFD05050.toInt(),
            0xFFC8C8C8.toInt()
        )

        private val MARKS = intArrayOf(
            0xFF4F86F0.toInt(),
            0xFFFFB040.toInt(),
            0xFFFFFFFF.toInt(),
            YELLOW,
            YELLOW,
            RED,
            0xFFB060E0.toInt()
        )

        private val COSTS = intArrayOf(
            0xFFF3D655.toInt(),
            0xFFB0A4F0.toInt(),
            0xFFF08A80.toInt()
        )

        private val WHOLE_TEXTURES = setOf("numbers", "level")

        // Exact sprite cuts from ARMSX2 GodHandGauges.kt
        private val CUTS = mapOf(
            "wall" to Cut("techniques", 112, 78, 400, 290),
            "movestitle" to Cut("techniques", 13, 14, 212, 62, 8),
            "plate" to Cut("techniques", 143, 450, 160, 32),
            "wheeltitle" to Cut("roulette", 10, 14, 232, 62, 8),
            "costs" to Cut("roulette", 340, 20, 160, 64, 8),
            "frame" to Cut("roulette", 15, 104, 322, 240),
            "choice" to Cut("roulette", 43, 449, 142, 34),
            "ring" to Cut("ring", 0, 0, 80, 75),
            "knob" to Cut("ring", 0, 82, 33, 24),
            "rail" to Cut("ring", 34, 82, 20, 24),
            "cap" to Cut("ring", 113, 82, 15, 24),
            "crown" to Cut("die", 0, 11, 46, 38),
            "die" to Cut("die", 0, 52, 56, 40),
            "circle" to Cut("buttons", 0, 0, 32, 32),
            "triangle" to Cut("buttons", 32, 0, 32, 32),
            "square" to Cut("buttons", 64, 0, 32, 32),
            "cross" to Cut("buttons", 96, 0, 32, 32),
            "r2" to Cut("buttons", 32, 32, 32, 32),
            "skull1" to Cut("skulls", 39, 0, 36, 50),
            "skull2" to Cut("skulls", 79, 0, 36, 50),
            "skull3" to Cut("skulls2", 39, 0, 36, 50),
            "skull4" to Cut("skulls", 0, 0, 36, 50),
            "lv" to Cut("level", 67, 70, 26, 20),
            "g" to Cut("gold", 100, 0, 28, 34),
            "orb" to Cut("orbs", 0, 0, 16, 17),
            "noorb" to Cut("orbs", 16, 17, 15, 14),
            "scope" to Cut("radar", 0, 0, 108, 106),
            "mark0" to Cut("radar", 112, 32, 16, 16),
            "mark1" to Cut("radar", 111, 142, 16, 16),
            "mark2" to Cut("radar", 112, 48, 16, 16),
            "mark3" to Cut("radar", 112, 0, 16, 16),
            "mark5" to Cut("radar", 112, 16, 16, 16),
            "mark6" to Cut("radar", 112, 64, 16, 16)
        )

        private val NUMBERS_SHEET = Sheet("numbers", "0123456789x:/.-+", 4, 32, 32, shaped = true, gap = 1)
        private val LEVEL_SHEET = Sheet("level", "0123456789", 4, 32, 32, shaped = false)
    }
}
