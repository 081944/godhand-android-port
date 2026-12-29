package com.owaissseeee.godhand.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Full localized Chinese recreation of ARMSX2's God Hand second-screen panel (GodHandGauges.kt).
 *
 * Virtual canvas: 1280 x 1040 (tailored for AYN Thor 1240x1080 bottom screen & any dual-screen display).
 * Displays:
 *  - Top row: Difficulty Level emblem (Lv1/Lv2/Lv3/DIE skull + progress ring),
 *             Health & Tension gauges (with R2 God Hand ready/unleashed prompt),
 *             Gold counter, and live Radar (enemies, star/objective, rim arrows).
 *  - Bottom left: Equipped Techniques (6-hit Square combo chain + Triangle, Cross, Down+Square/Triangle/Cross).
 *  - Bottom right: God Roulette (10 slots with orb costs, affordability dimming, active selection highlight)
 *                  + Orbs row (up to 6).
 */
class GodHandSecondScreenView(context: Context) : View(context) {

    private val snapshot = IntArray(68)
    private var hasValidData = false
    private var moveNamesZh: Array<String> = emptyArray()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    private var bgShader: Shader? = null
    private var bgWidth = 0
    private var bgHeight = 0

    private val boldTypeface: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private val regularTypeface: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        drawBackground(canvas, w, h)

        val scale = min(w / VIRTUAL_W, h / VIRTUAL_H)
        val offsetX = (w - VIRTUAL_W * scale) * 0.5f
        val offsetY = (h - VIRTUAL_H * scale) * 0.5f

        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        if (!hasValidData) {
            drawStandby(canvas)
        } else {
            drawActivePanel(canvas)
        }

        canvas.restore()
    }

    private fun drawBackground(canvas: Canvas, w: Float, h: Float) {
        if (bgShader == null || bgWidth != width || bgHeight != height) {
            bgWidth = width
            bgHeight = height
            bgShader = RadialGradient(
                w * 0.5f, h * 0.42f, maxOf(w, h) * 0.78f,
                intArrayOf(GROUND_CENTER, GROUND_MID, GROUND_EDGE),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        paint.reset()
        paint.shader = bgShader
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    private fun drawStandby(canvas: Canvas) {
        // Stylized subtle decorative frame & God Hand title while on menus / cutscenes / loading
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = 0x44E08A4A
        rect.set(60f, 60f, VIRTUAL_W - 60f, VIRTUAL_H - 60f)
        canvas.drawRoundRect(rect, 24f, 24f, paint)

        // Emblem ring
        val cx = VIRTUAL_W * 0.5f
        val cy = VIRTUAL_H * 0.43f
        paint.style = Paint.Style.FILL
        paint.color = 0x552A1D15
        canvas.drawCircle(cx, cy, 118f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 8f
        paint.color = BRONZE
        canvas.drawCircle(cx, cy, 118f, paint)
        paint.strokeWidth = 3f
        paint.color = COPPER
        canvas.drawCircle(cx, cy, 102f, paint)

        drawTextCentered(canvas, "神之手", cx, cy + 20f, 64f, GOLD, bold = true)
        drawTextCentered(canvas, "GOD HAND", cx, cy + 168f, 34f, COPPER, bold = true)
        drawTextCentered(canvas, "等待进入战斗画面...", cx, cy + 224f, 28f, TEXT_DIM, bold = false)
    }

    private fun drawActivePanel(canvas: Canvas) {
        // Subtle section divider between top HUD row and bottom techniques/roulette area
        paint.style = Paint.Style.FILL
        paint.color = 0x338A745C
        canvas.drawRect(24f, 232f, VIRTUAL_W - 24f, 235f, paint)

        // --- Top Row ---
        drawLevelEmblem(canvas, 114f, 116f)
        drawGauges(canvas)
        drawGold(canvas)
        drawRadar(canvas, 1138f, 118f)

        // --- Bottom Row ---
        drawTechniques(canvas)
        drawRoulette(canvas)
        drawOrbsRow(canvas)
    }

    private fun drawLevelEmblem(canvas: Canvas, cx: Float, cy: Float) {
        val level = snapshot[10].coerceIn(1, 4)
        val progress = snapshot[11].coerceIn(0, 1000)

        // Outer shadow & black core
        paint.style = Paint.Style.FILL
        paint.color = 0xFF0A0807.toInt()
        canvas.drawCircle(cx, cy, 86f, paint)

        // Violet progress arc filling from bottom (6 o'clock) up the left side
        val sweepDeg = 180f * progress / 1000f
        if (sweepDeg > 0.5f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 26f
            paint.strokeCap = Paint.Cap.BUTT
            paint.color = VIOLET
            rect.set(cx - 67f, cy - 67f, cx + 67f, cy + 67f)
            canvas.drawArc(rect, 90f, sweepDeg, false, paint)
        }

        // Bronze metallic outer & inner rings
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 8f
        paint.color = BRONZE
        canvas.drawCircle(cx, cy, 84f, paint)
        paint.strokeWidth = 3f
        paint.color = 0xAA3A2E24.toInt()
        canvas.drawCircle(cx, cy, 52f, paint)

        // Stylized skull disc colored by difficulty level
        val skullColor = SKULL_COLORS[level - 1]
        paint.style = Paint.Style.FILL
        paint.color = skullColor
        canvas.drawCircle(cx, cy - 4f, 36f, paint)
        // Jaw
        rect.set(cx - 22f, cy + 16f, cx + 22f, cy + 40f)
        canvas.drawRoundRect(rect, 8f, 8f, paint)
        // Eye sockets & nose
        paint.color = 0xFF140F0C.toInt()
        canvas.drawCircle(cx - 13f, cy - 4f, 8.5f, paint)
        canvas.drawCircle(cx + 13f, cy - 4f, 8.5f, paint)
        path.rewind()
        path.moveTo(cx, cy + 5f)
        path.lineTo(cx - 5f, cy + 15f)
        path.lineTo(cx + 5f, cy + 15f)
        path.close()
        canvas.drawPath(path, paint)
        // Teeth lines
        paint.strokeWidth = 2.5f
        paint.style = Paint.Style.STROKE
        canvas.drawLine(cx - 8f, cy + 27f, cx - 8f, cy + 39f, paint)
        canvas.drawLine(cx, cy + 27f, cx, cy + 39f, paint)
        canvas.drawLine(cx + 8f, cy + 27f, cx + 8f, cy + 39f, paint)

        // Crown on Lv DIE
        if (level == 4) {
            paint.style = Paint.Style.FILL
            paint.color = GOLD
            path.rewind()
            path.moveTo(cx - 34f, cy - 44f)
            path.lineTo(cx - 38f, cy - 72f)
            path.lineTo(cx - 16f, cy - 56f)
            path.lineTo(cx, cy - 78f)
            path.lineTo(cx + 16f, cy - 56f)
            path.lineTo(cx + 38f, cy - 72f)
            path.lineTo(cx + 34f, cy - 44f)
            path.close()
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.5f
            paint.color = 0xFF6B4208.toInt()
            canvas.drawPath(path, paint)
        }

        // Level text badge bottom-right of emblem
        if (level == 4) {
            drawTextShadow(canvas, "DIE", cx + 86f, cy + 86f, 44f, RED, Paint.Align.RIGHT, bold = true)
        } else {
            drawTextShadow(canvas, "LV", cx + 38f, cy + 84f, 26f, COPPER, Paint.Align.RIGHT, bold = true)
            drawTextShadow(canvas, "$level", cx + 82f, cy + 88f, 52f, PINK, Paint.Align.RIGHT, bold = true)
        }
        drawTextCentered(canvas, "难度等级", cx, cy + 108f, 20f, TEXT_DIM, bold = true)
    }

    private fun drawGauges(canvas: Canvas) {
        val health = snapshot[1]
        val capacity = snapshot[2].coerceAtLeast(1)
        val tension = snapshot[3]
        val tensionCap = snapshot[4].coerceAtLeast(1)
        val tensionNeeded = snapshot[5]
        val unleashed = snapshot[6] != 0
        val ready = tension >= tensionNeeded

        val gaugeLeft = 248f
        // Health bar
        val hpColor = if (health * 4 <= capacity) RED else AMBER
        drawGaugeBar(
            canvas = canvas,
            label = "生命值",
            x = gaugeLeft,
            y = 32f,
            value = health,
            maxValue = capacity,
            fillColor = hpColor,
            thresholdMark = 0,
            rightBadge = null,
            rightBadgeColor = 0
        )

        // Tension bar
        val tpColor = if (unleashed || ready) HOT else DULL
        val promptText = when {
            unleashed -> "神之手解放中!"
            ready -> "[R2] 神之手解放"
            else -> null
        }
        val promptColor = if (unleashed) HOT else GOLD
        drawGaugeBar(
            canvas = canvas,
            label = "神力槽",
            x = gaugeLeft,
            y = 128f,
            value = tension,
            maxValue = tensionCap,
            fillColor = tpColor,
            thresholdMark = tensionNeeded,
            rightBadge = promptText,
            rightBadgeColor = promptColor
        )
    }

    private fun drawGaugeBar(
        canvas: Canvas,
        label: String,
        x: Float,
        y: Float,
        value: Int,
        maxValue: Int,
        fillColor: Int,
        thresholdMark: Int,
        rightBadge: String?,
        rightBadgeColor: Int
    ) {
        val barWidth = (maxValue * 1.45f).coerceIn(220f, 520f)
        val barTop = y + 32f
        val barH = 34f

        // Label
        drawTextShadow(canvas, label, x, y + 22f, 26f, COPPER, Paint.Align.LEFT, bold = true)
        if (rightBadge != null) {
            drawTextShadow(canvas, rightBadge, x + 108f, y + 22f, 26f, rightBadgeColor, Paint.Align.LEFT, bold = true)
        }

        // Outer metallic bronze bezel
        paint.style = Paint.Style.FILL
        paint.color = 0xFF0A0807.toInt()
        rect.set(x - 4f, barTop - 4f, x + barWidth + 4f, barTop + barH + 4f)
        canvas.drawRoundRect(rect, 7f, 7f, paint)

        // Fill
        if (value > 0 && maxValue > 0) {
            val fillW = (barWidth * value / maxValue).coerceIn(4f, barWidth)
            paint.color = fillColor
            rect.set(x, barTop, x + fillW, barTop + barH)
            canvas.drawRoundRect(rect, 4f, 4f, paint)

            // Gloss highlight strip
            paint.color = 0x55FFFFFF
            rect.set(x + 2f, barTop + 3f, x + fillW - 2f, barTop + 11f)
            canvas.drawRoundRect(rect, 2f, 2f, paint)
        }

        // Threshold tick (for Tension needed to unleash)
        if (thresholdMark in 1 until maxValue) {
            val tx = x + barWidth * thresholdMark / maxValue
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3.5f
            paint.color = INK
            canvas.drawLine(tx, barTop - 2f, tx, barTop + barH + 2f, paint)
        }

        // Metallic border
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3.5f
        paint.color = BRONZE
        rect.set(x - 3f, barTop - 3f, x + barWidth + 3f, barTop + barH + 3f)
        canvas.drawRoundRect(rect, 6f, 6f, paint)

        // Decorative left knob cap (echoing God Hand's gauge art)
        paint.style = Paint.Style.FILL
        paint.color = BRONZE
        canvas.drawCircle(x - 10f, barTop + barH * 0.5f, 11f, paint)
        paint.color = 0xFF2B211A.toInt()
        canvas.drawCircle(x - 10f, barTop + barH * 0.5f, 5f, paint)
    }

    private fun drawGold(canvas: Canvas) {
        val gold = snapshot[7]
        val rx = 1002f
        drawTextShadow(canvas, "金钱", rx, 78f, 24f, COPPER, Paint.Align.RIGHT, bold = true)
        drawTextShadow(canvas, "$gold G", rx, 146f, 52f, GOLD, Paint.Align.RIGHT, bold = true)
    }

    private fun drawRadar(canvas: Canvas, cx: Float, cy: Float) {
        val radius = 92f

        // Outer bronze rim & dark scope face
        paint.style = Paint.Style.FILL
        paint.color = BRONZE
        canvas.drawCircle(cx, cy, radius + 7f, paint)
        paint.color = 0xFF2C2422.toInt()
        canvas.drawCircle(cx, cy, radius, paint)

        // Subtle radar crosshairs & inner ring
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = 0x33E08A4A
        canvas.drawCircle(cx, cy, radius * 0.5f, paint)
        canvas.drawLine(cx - radius, cy, cx + radius, cy, paint)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, paint)

        // Forward field-of-view cone (player is slightly below center looking up)
        val playerY = cy + 16f
        path.rewind()
        path.moveTo(cx, playerY)
        path.lineTo(cx - radius * 0.72f, cy - radius * 0.68f)
        path.lineTo(cx + radius * 0.72f, cy - radius * 0.68f)
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = 0x44CBBB70
        canvas.drawPath(path, paint)

        // Player arrow at origin
        path.rewind()
        path.moveTo(cx, playerY - 9f)
        path.lineTo(cx - 6f, playerY + 6f)
        path.lineTo(cx + 6f, playerY + 6f)
        path.close()
        paint.color = INK
        canvas.drawPath(path, paint)

        // Radar marks from snapshot[35] & snapshot[36..67]
        val nearby = snapshot[35].coerceIn(0, 32)
        for (i in 0 until nearby) {
            val packed = snapshot[36 + i]
            val right = (packed shr 21) / 1000f
            val aheadRaw = (packed shl 11) shr 21
            val ahead = aheadRaw / 1000f
            val strength = (packed ushr 4) and 0x3F
            val kind = packed and 0xF

            if (kind >= HAND_RIM) {
                val tx = cx + right * (radius - 6f)
                val ty = cy - ahead * (radius - 6f)
                val triColor = if (kind == HAND_RIM) YELLOW else INK
                drawRadarRimTriangle(canvas, tx, ty, right, ahead, triColor)
            } else {
                val px = cx + right * (radius * 0.84f)
                val py = playerY - ahead * (radius * 0.84f)
                val baseColor = RADAR_MARK_COLORS[kind.coerceIn(0, RADAR_MARK_COLORS.lastIndex)]
                val alpha = (strength * 255 / 63).coerceIn(60, 255)
                paint.style = Paint.Style.FILL
                paint.color = (baseColor and 0x00FFFFFF) or (alpha shl 24)
                val dotRadius = if (kind == 2 || kind == 3) 8.5f else 6.5f
                canvas.drawCircle(px, py, dotRadius, paint)
            }
        }
    }

    private fun drawRadarRimTriangle(canvas: Canvas, x: Float, y: Float, right: Float, ahead: Float, color: Int) {
        val angle = atan2(-ahead, right)
        path.rewind()
        for (corner in 0..2) {
            val a = angle + corner * (2.0 * PI / 3.0).toFloat()
            val reach = if (corner == 0) 13f else 8.5f
            val px = x + reach * cos(a)
            val py = y + reach * sin(a)
            if (corner == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawPath(path, paint)
    }

    private fun drawTechniques(canvas: Canvas) {
        drawTextShadow(canvas, "招式表", 30f, 294f, 42f, COPPER, Paint.Align.LEFT, bold = true)
        drawTextShadow(canvas, "连段与单发技", 174f, 292f, 22f, TEXT_DIM, Paint.Align.LEFT, bold = false)

        val firstY = 320f
        val rowStep = 112f
        val rowH = 88f
        val halfH = rowH * 0.5f

        // Left column: up to 6-hit Square combo chain
        var chainLen = 0
        for (i in 0 until 6) {
            if (snapshot[14 + i] >= 0) chainLen = i + 1 else break
        }
        for (i in 0 until chainLen) {
            val moveId = snapshot[14 + i]
            val y = firstY + i * rowStep
            drawPsButton(canvas, "square", 24f, y + halfH - 22f, 44f)
            drawMovePlate(canvas, 78f, y, 286f, rowH)
            drawMoveLabel(canvas, moveName(moveId), 94f, y, 254f, rowH, INK)
            if (i + 1 < chainLen) {
                drawDownArrow(canvas, 46f, y + rowH + (rowStep - rowH) * 0.5f, COPPER)
            }
        }

        // Right column: 5 single-button moves (Triangle, Cross, Down+Square, Down+Triangle, Down+Cross)
        for (i in 0 until 5) {
            val moveId = snapshot[20 + i]
            val y = firstY + i * rowStep
            if (i >= 2) {
                drawBackPlusIcon(canvas, 384f, y + halfH)
            }
            drawPsButton(canvas, SINGLE_BUTTONS[i], 426f, y + halfH - 22f, 44f)
            drawMovePlate(canvas, 480f, y, 254f, rowH)
            if (moveId >= 0) {
                drawMoveLabel(canvas, moveName(moveId), 494f, y, 226f, rowH, INK)
            } else {
                drawMoveLabel(canvas, "—", 494f, y, 226f, rowH, TEXT_DIM)
            }
        }
    }

    private fun drawRoulette(canvas: Canvas) {
        val frameLeft = 758f
        val frameTop = 320f
        val frameW = 498f
        val frameH = 556f

        drawTextShadow(canvas, "神之轮盘", frameLeft, 294f, 42f, COPPER, Paint.Align.LEFT, bold = true)
        // Orb cost color legend
        drawCostLegend(canvas, frameLeft + 210f, 286f)

        // Outer Roulette board frame
        paint.style = Paint.Style.FILL
        paint.color = 0xCC1E1713.toInt()
        rect.set(frameLeft, frameTop, frameLeft + frameW, frameTop + frameH)
        canvas.drawRoundRect(rect, 14f, 14f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = BRONZE
        canvas.drawRoundRect(rect, 14f, 14f, paint)

        val orbs = snapshot[8]
        val selected = snapshot[12]

        val padX = 12f
        val padY = 12f
        val colGap = 12f
        val rowGap = 10f
        val slotW = (frameW - padX * 2f - colGap) * 0.5f
        val slotH = (frameH - padY * 2f - rowGap * 4f) / 5f

        for (i in 0 until 10) {
            val col = i / 5
            val row = i % 5
            val sx = frameLeft + padX + col * (slotW + colGap)
            val sy = frameTop + padY + row * (slotH + rowGap)

            val entry = snapshot[25 + i]
            val isChosen = (selected == i)

            // Slot plate
            paint.style = Paint.Style.FILL
            paint.color = if (isChosen) 0xFF6B4510.toInt() else PLATE
            rect.set(sx, sy, sx + slotW, sy + slotH)
            canvas.drawRoundRect(rect, 8f, 8f, paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = if (isChosen) 4.5f else 2f
            paint.color = if (isChosen) GOLD else 0xFF5A4B3E.toInt()
            canvas.drawRoundRect(rect, 8f, 8f, paint)

            if (entry < 0) continue

            val moveId = entry and 0xFF
            val cost = (entry ushr 8).coerceIn(1, 3)
            val tooExpensive = cost > orbs

            if (tooExpensive) {
                paint.style = Paint.Style.FILL
                paint.color = 0xAA0D0A09.toInt()
                rect.set(sx + 2f, sy + 2f, sx + slotW - 2f, sy + slotH - 2f)
                canvas.drawRoundRect(rect, 7f, 7f, paint)
            }

            val nameColor = when {
                isChosen -> INK
                tooExpensive -> GREY
                else -> COST_COLORS[cost - 1]
            }
            val title = wheelMoveName(moveId)
            drawTextFitted(
                canvas = canvas,
                text = title,
                cx = sx + slotW * 0.5f,
                baselineY = sy + 44f,
                maxWidth = slotW - 18f,
                maxTextSize = 29f,
                color = nameColor,
                bold = true
            )

            // Orb cost indicators centered below the name
            val orbY = sy + slotH - 21f
            for (k in 0 until cost) {
                val ox = sx + slotW * 0.5f + (k - (cost - 1) * 0.5f) * 26f
                drawOrb(canvas, ox, orbY, 9.5f, filled = k < orbs)
            }
        }
    }

    private fun drawCostLegend(canvas: Canvas, x: Float, baselineY: Float) {
        val items = arrayOf("1珠" to COST_COLORS[0], "2珠" to COST_COLORS[1], "3珠" to COST_COLORS[2])
        var cx = x
        for ((label, color) in items) {
            paint.style = Paint.Style.FILL
            paint.color = color
            canvas.drawCircle(cx + 8f, baselineY - 8f, 7f, paint)
            drawTextShadow(canvas, label, cx + 22f, baselineY, 22f, color, Paint.Align.LEFT, bold = true)
            cx += 92f
        }
    }

    private fun drawOrbsRow(canvas: Canvas) {
        val orbs = snapshot[8].coerceIn(0, 6)
        val orbCap = snapshot[9].coerceIn(0, 6)

        val baseY = 948f
        drawTextShadow(canvas, "神之珠", 764f, baseY + 12f, 34f, COPPER, Paint.Align.LEFT, bold = true)
        for (i in 0 until orbCap) {
            drawOrb(canvas, 916f + i * 62f, baseY, 24f, filled = i < orbs)
        }
    }

    private fun drawOrb(canvas: Canvas, cx: Float, cy: Float, r: Float, filled: Boolean) {
        paint.style = Paint.Style.FILL
        paint.color = if (filled) 0xFFE9B2AA.toInt() else BRONZE
        canvas.drawCircle(cx, cy, r, paint)

        paint.color = if (filled) 0xFFB84C48.toInt() else 0xFF28221E.toInt()
        canvas.drawCircle(cx, cy, r * 0.82f, paint)

        if (filled) {
            paint.color = 0xCCFFFFFF.toInt()
            canvas.drawCircle(cx - r * 0.28f, cy - r * 0.28f, r * 0.28f, paint)
        }
    }

    private fun drawMovePlate(canvas: Canvas, x: Float, y: Float, w: Float, h: Float) {
        paint.style = Paint.Style.FILL
        paint.color = 0xFF6B5A4A.toInt()
        rect.set(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, 8f, 8f, paint)

        paint.color = PLATE
        rect.set(x + 3f, y + 3f, x + w - 3f, y + h - 3f)
        canvas.drawRoundRect(rect, 6f, 6f, paint)

        // Subtle inner top highlight
        paint.color = 0x1AFFFFFF
        canvas.drawRect(x + 6f, y + 4f, x + w - 6f, y + 7f, paint)
    }

    private fun drawMoveLabel(canvas: Canvas, text: String, x: Float, y: Float, maxW: Float, rowH: Float, color: Int) {
        if (text.isEmpty()) return
        textPaint.typeface = boldTypeface
        textPaint.textAlign = Paint.Align.LEFT
        var size = 32f
        textPaint.textSize = size
        val measured = textPaint.measureText(text)
        if (measured > maxW && measured > 0f) {
            size = (size * maxW / measured).coerceAtLeast(18f)
            textPaint.textSize = size
        }
        val fm = textPaint.fontMetrics
        val baseline = y + rowH * 0.5f - (fm.ascent + fm.descent) * 0.5f

        textPaint.color = 0xBB000000.toInt()
        canvas.drawText(text, x + 2f, baseline + 2f, textPaint)
        textPaint.color = color
        canvas.drawText(text, x, baseline, textPaint)
    }

    private fun drawBackPlusIcon(canvas: Canvas, x: Float, cy: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = INK
        // Down arrow
        canvas.drawLine(x, cy - 14f, x, cy + 5f, paint)
        drawDownArrow(canvas, x, cy + 8f, INK)
        // Plus sign
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4.5f
        paint.color = INK
        canvas.drawLine(x + 15f, cy, x + 31f, cy, paint)
        canvas.drawLine(x + 23f, cy - 8f, x + 23f, cy + 8f, paint)
    }

    private fun drawDownArrow(canvas: Canvas, x: Float, y: Float, color: Int) {
        path.rewind()
        path.moveTo(x - 10f, y - 5f)
        path.lineTo(x + 10f, y - 5f)
        path.lineTo(x, y + 7f)
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawPath(path, paint)
    }

    private fun drawPsButton(canvas: Canvas, name: String, x: Float, y: Float, size: Float) {
        val r = size * 0.5f
        val cx = x + r
        val cy = y + r

        paint.style = Paint.Style.FILL
        paint.color = 0xFF3E3A38.toInt()
        canvas.drawCircle(cx, cy, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.color = 0xFF7A7068.toInt()
        canvas.drawCircle(cx, cy, r - 1f, paint)

        paint.strokeWidth = 4f
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        when (name) {
            "square" -> {
                paint.color = PINK
                rect.set(cx - 10f, cy - 10f, cx + 10f, cy + 10f)
                canvas.drawRect(rect, paint)
            }
            "triangle" -> {
                paint.color = 0xFF4FE39B.toInt()
                path.rewind()
                path.moveTo(cx, cy - 12f)
                path.lineTo(cx + 11f, cy + 9f)
                path.lineTo(cx - 11f, cy + 9f)
                path.close()
                canvas.drawPath(path, paint)
            }
            "cross" -> {
                paint.color = 0xFF7EA6FF.toInt()
                canvas.drawLine(cx - 9f, cy - 9f, cx + 9f, cy + 9f, paint)
                canvas.drawLine(cx - 9f, cy + 9f, cx + 9f, cy - 9f, paint)
            }
        }
    }

    private fun moveName(moveId: Int): String {
        if (moveId < 0) return ""
        return moveNamesZh.getOrNull(moveId)?.takeIf { it.isNotEmpty() } ?: "招式 #${moveId + 1}"
    }

    private fun wheelMoveName(wheelMoveId: Int): String {
        if (wheelMoveId < 0) return ""
        return moveNamesZh.getOrNull(114 + wheelMoveId)?.takeIf { it.isNotEmpty() } ?: "轮盘技 #${wheelMoveId + 1}"
    }

    private fun drawTextCentered(canvas: Canvas, text: String, cx: Float, baselineY: Float, size: Float, color: Int, bold: Boolean) {
        drawTextShadow(canvas, text, cx, baselineY, size, color, Paint.Align.CENTER, bold)
    }

    private fun drawTextShadow(
        canvas: Canvas,
        text: String,
        x: Float,
        baselineY: Float,
        size: Float,
        color: Int,
        align: Paint.Align,
        bold: Boolean
    ) {
        textPaint.typeface = if (bold) boldTypeface else regularTypeface
        textPaint.textAlign = align
        textPaint.textSize = size
        textPaint.color = 0xCC000000.toInt()
        canvas.drawText(text, x + 2f, baselineY + 2f, textPaint)
        textPaint.color = color
        canvas.drawText(text, x, baselineY, textPaint)
    }

    private fun drawTextFitted(
        canvas: Canvas,
        text: String,
        cx: Float,
        baselineY: Float,
        maxWidth: Float,
        maxTextSize: Float,
        color: Int,
        bold: Boolean
    ) {
        textPaint.typeface = if (bold) boldTypeface else regularTypeface
        textPaint.textAlign = Paint.Align.CENTER
        var size = maxTextSize
        textPaint.textSize = size
        val measured = textPaint.measureText(text)
        if (measured > maxWidth && measured > 0f) {
            size = (size * maxWidth / measured).coerceAtLeast(16f)
            textPaint.textSize = size
        }
        textPaint.color = 0xCC000000.toInt()
        canvas.drawText(text, cx + 2f, baselineY + 2f, textPaint)
        textPaint.color = color
        canvas.drawText(text, cx, baselineY, textPaint)
    }

    companion object {
        private const val VIRTUAL_W = 1280f
        private const val VIRTUAL_H = 1040f

        private const val HAND_RIM = 8

        private val SINGLE_BUTTONS = arrayOf("triangle", "cross", "square", "triangle", "cross")

        // ARMSX2 GodHandGauges color palette
        private val GROUND_CENTER = 0xFF231912.toInt()
        private val GROUND_MID = 0xFF17110D.toInt()
        private val GROUND_EDGE = 0xFF0E0A08.toInt()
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
        private val GOLD = 0xFFFFD866.toInt()
        private val INK = 0xFFF2ECE6.toInt()
        private val TEXT_DIM = 0xFF9E9288.toInt()
        private val GREY = 0xFF8F8780.toInt()

        private val SKULL_COLORS = intArrayOf(
            0xFF52C43A.toInt(),
            0xFF3F7FE0.toInt(),
            0xFFD05050.toInt(),
            0xFFC8C8C8.toInt()
        )

        private val RADAR_MARK_COLORS = intArrayOf(
            0xFF4F86F0.toInt(),
            0xFFFFB040.toInt(),
            0xFFFFFFFF.toInt(),
            YELLOW,
            YELLOW,
            RED,
            0xFFB060E0.toInt()
        )

        private val COST_COLORS = intArrayOf(
            0xFFF3D655.toInt(),
            0xFFB0A4F0.toInt(),
            0xFFF08A80.toInt()
        )
    }
}
