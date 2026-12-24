package com.iconpackforall.app.engine

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class BuiltinSymbol(
    val id: String,
    val label: String,
    val category: String,
    val defaultBrandColor: Int
)

/**
 * Pure Canvas vector symbols for matching Folder icons, System Utility icons,
 * and custom icon editor glyphs without external asset bloat.
 */
object BuiltinSymbols {

    val all: List<BuiltinSymbol> = listOf(
        BuiltinSymbol("folder", "Folder", "Folders", 0xFFFBBC05.toInt()),
        BuiltinSymbol("folder_social", "Social", "Folders", 0xFF4285F4.toInt()),
        BuiltinSymbol("folder_games", "Games", "Folders", 0xFF8B5CF6.toInt()),
        BuiltinSymbol("folder_work", "Work", "Folders", 0xFF0EA5E9.toInt()),
        BuiltinSymbol("folder_media", "Media", "Folders", 0xFFEA4335.toInt()),
        BuiltinSymbol("phone", "Phone", "System", 0xFF34A853.toInt()),
        BuiltinSymbol("messages", "Messages", "System", 0xFF4285F4.toInt()),
        BuiltinSymbol("camera", "Camera", "System", 0xFF9334E6.toInt()),
        BuiltinSymbol("gallery", "Gallery", "System", 0xFFEC4899.toInt()),
        BuiltinSymbol("browser", "Browser", "System", 0xFFEA4335.toInt()),
        BuiltinSymbol("settings", "Settings", "System", 0xFF64748B.toInt()),
        BuiltinSymbol("clock", "Clock", "System", 0xFF0EA5E9.toInt()),
        BuiltinSymbol("music", "Music", "Media", 0xFFF43F5E.toInt()),
        BuiltinSymbol("files", "Files", "Utilities", 0xFFF59E0B.toInt()),
        BuiltinSymbol("notes", "Notes", "Utilities", 0xFFEAB308.toInt()),
        BuiltinSymbol("wallet", "Wallet", "Utilities", 0xFF10B981.toInt()),
        BuiltinSymbol("lock", "Lock", "Utilities", 0xFF6366F1.toInt()),
        BuiltinSymbol("wifi", "Wi-Fi", "Utilities", 0xFF0284C7.toInt()),
        BuiltinSymbol("star", "Star", "Symbols", 0xFFF59E0B.toInt()),
        BuiltinSymbol("heart", "Heart", "Symbols", 0xFFEF4444.toInt()),
        BuiltinSymbol("bolt", "Bolt", "Symbols", 0xFFFACC15.toInt()),
        BuiltinSymbol("sparkles", "Spark", "Symbols", 0xFF8B5CF6.toInt())
    )

    fun findById(id: String): BuiltinSymbol = all.firstOrNull { it.id == id } ?: all.first()

    /**
     * Draws the chosen vector symbol centered inside [bounds] using the provided [paint].
     */
    fun drawSymbol(canvas: Canvas, symbolId: String, bounds: RectF, paint: Paint) {
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        val w = bounds.width()
        val h = bounds.height()
        val r = minOf(w, h) / 2f

        val strokePaint = Paint(paint).apply {
            style = Paint.Style.STROKE
            strokeWidth = r * 0.16f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fillPaint = Paint(paint).apply {
            style = Paint.Style.FILL
        }

        when (symbolId) {
            "folder", "folder_social", "folder_games", "folder_work", "folder_media" -> {
                val path = Path().apply {
                    val left = cx - r * 0.85f
                    val right = cx + r * 0.85f
                    val top = cy - r * 0.65f
                    val bottom = cy + r * 0.68f
                    val corner = r * 0.18f
                    moveTo(left + corner, top)
                    lineTo(cx - r * 0.15f, top)
                    lineTo(cx + r * 0.05f, top + r * 0.22f)
                    lineTo(right - corner, top + r * 0.22f)
                    quadTo(right, top + r * 0.22f, right, top + r * 0.22f + corner)
                    lineTo(right, bottom - corner)
                    quadTo(right, bottom, right - corner, bottom)
                    lineTo(left + corner, bottom)
                    quadTo(left, bottom, left, bottom - corner)
                    lineTo(left, top + corner)
                    quadTo(left, top, left + corner, top)
                    close()
                }
                folderEmblem(symbolId, cx, cy + r * 0.16f, r)?.let { path.op(it, Path.Op.DIFFERENCE) }
                canvas.drawPath(path, fillPaint)
            }

            "phone" -> {
                // Classic handset: a thick arc with two rounded ear/mouth pieces, tilted 45 degrees
                canvas.save()
                canvas.rotate(-45f, cx, cy)
                val body = Path().apply {
                    moveTo(cx - r * 0.86f, cy - r * 0.02f)
                    cubicTo(cx - r * 0.86f, cy + r * 0.62f, cx + r * 0.86f, cy + r * 0.62f, cx + r * 0.86f, cy - r * 0.02f)
                    lineTo(cx + r * 0.86f, cy - r * 0.16f)
                    quadTo(cx + r * 0.86f, cy - r * 0.30f, cx + r * 0.72f, cy - r * 0.30f)
                    lineTo(cx + r * 0.46f, cy - r * 0.30f)
                    quadTo(cx + r * 0.34f, cy - r * 0.30f, cx + r * 0.34f, cy - r * 0.18f)
                    lineTo(cx + r * 0.34f, cy + r * 0.02f)
                    quadTo(cx, cy + r * 0.14f, cx - r * 0.34f, cy + r * 0.02f)
                    lineTo(cx - r * 0.34f, cy - r * 0.18f)
                    quadTo(cx - r * 0.34f, cy - r * 0.30f, cx - r * 0.46f, cy - r * 0.30f)
                    lineTo(cx - r * 0.72f, cy - r * 0.30f)
                    quadTo(cx - r * 0.86f, cy - r * 0.30f, cx - r * 0.86f, cy - r * 0.16f)
                    close()
                }
                canvas.drawPath(body, fillPaint)
                canvas.restore()
            }

            "messages" -> {
                val rect = RectF(cx - r * 0.80f, cy - r * 0.62f, cx + r * 0.80f, cy + r * 0.42f)
                canvas.drawRoundRect(rect, r * 0.26f, r * 0.26f, fillPaint)
                val tail = Path().apply {
                    moveTo(cx - r * 0.45f, cy + r * 0.35f)
                    lineTo(cx - r * 0.65f, cy + r * 0.72f)
                    lineTo(cx - r * 0.10f, cy + r * 0.38f)
                    close()
                }
                canvas.drawPath(tail, fillPaint)
            }

            "camera" -> {
                val body = RectF(cx - r * 0.82f, cy - r * 0.46f, cx + r * 0.82f, cy + r * 0.64f)
                canvas.drawRoundRect(body, r * 0.20f, r * 0.20f, strokePaint)
                val topBump = RectF(cx - r * 0.34f, cy - r * 0.68f, cx + r * 0.34f, cy - r * 0.44f)
                canvas.drawRoundRect(topBump, r * 0.10f, r * 0.10f, fillPaint)
                canvas.drawCircle(cx, cy + r * 0.09f, r * 0.30f, strokePaint)
                canvas.drawCircle(cx, cy + r * 0.09f, r * 0.10f, fillPaint)
            }

            "gallery" -> {
                val frame = RectF(cx - r * 0.78f, cy - r * 0.65f, cx + r * 0.78f, cy + r * 0.65f)
                canvas.drawRoundRect(frame, r * 0.18f, r * 0.18f, strokePaint)
                canvas.drawCircle(cx - r * 0.30f, cy - r * 0.22f, r * 0.14f, fillPaint)
                val mountain = Path().apply {
                    moveTo(cx - r * 0.62f, cy + r * 0.50f)
                    lineTo(cx - r * 0.10f, cy - r * 0.05f)
                    lineTo(cx + r * 0.22f, cy + r * 0.28f)
                    lineTo(cx + r * 0.42f, cy + r * 0.08f)
                    lineTo(cx + r * 0.64f, cy + r * 0.50f)
                    close()
                }
                canvas.drawPath(mountain, fillPaint)
            }

            "browser" -> {
                canvas.drawCircle(cx, cy, r * 0.76f, strokePaint)
                canvas.drawOval(RectF(cx - r * 0.38f, cy - r * 0.76f, cx + r * 0.38f, cy + r * 0.76f), strokePaint)
                canvas.drawLine(cx - r * 0.74f, cy, cx + r * 0.74f, cy, strokePaint)
            }

            "settings" -> {
                val gear = Path().apply { addCircle(cx, cy, r * 0.56f, Path.Direction.CW) }
                val tooth = RectF(cx - r * 0.15f, cy - r * 0.80f, cx + r * 0.15f, cy - r * 0.40f)
                for (i in 0 until 8) {
                    val arm = Path().apply { addRoundRect(tooth, r * 0.06f, r * 0.06f, Path.Direction.CW) }
                    arm.transform(Matrix().apply { setRotate(i * 45f, cx, cy) })
                    gear.op(arm, Path.Op.UNION)
                }
                gear.op(Path().apply { addCircle(cx, cy, r * 0.25f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
                canvas.drawPath(gear, fillPaint)
            }

            "clock" -> {
                canvas.drawCircle(cx, cy, r * 0.76f, strokePaint)
                canvas.drawLine(cx, cy, cx, cy - r * 0.44f, strokePaint)
                canvas.drawLine(cx, cy, cx + r * 0.36f, cy + r * 0.18f, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.09f, fillPaint)
            }

            "music" -> {
                val note = Path().apply {
                    moveTo(cx - r * 0.18f, cy + r * 0.45f)
                    lineTo(cx - r * 0.18f, cy - r * 0.58f)
                    lineTo(cx + r * 0.56f, cy - r * 0.74f)
                    lineTo(cx + r * 0.56f, cy + r * 0.26f)
                }
                canvas.drawPath(note, strokePaint)
                canvas.drawCircle(cx - r * 0.38f, cy + r * 0.48f, r * 0.24f, fillPaint)
                canvas.drawCircle(cx + r * 0.36f, cy + r * 0.30f, r * 0.24f, fillPaint)
            }

            "files" -> {
                // A page with a folded corner
                val fold = r * 0.38f
                val page = Path().apply {
                    moveTo(cx + r * 0.62f - fold, cy - r * 0.78f)
                    lineTo(cx - r * 0.46f, cy - r * 0.78f)
                    quadTo(cx - r * 0.62f, cy - r * 0.78f, cx - r * 0.62f, cy - r * 0.62f)
                    lineTo(cx - r * 0.62f, cy + r * 0.62f)
                    quadTo(cx - r * 0.62f, cy + r * 0.78f, cx - r * 0.46f, cy + r * 0.78f)
                    lineTo(cx + r * 0.46f, cy + r * 0.78f)
                    quadTo(cx + r * 0.62f, cy + r * 0.78f, cx + r * 0.62f, cy + r * 0.62f)
                    lineTo(cx + r * 0.62f, cy - r * 0.78f + fold)
                    close()
                    moveTo(cx + r * 0.62f - fold, cy - r * 0.78f)
                    lineTo(cx + r * 0.62f - fold, cy - r * 0.78f + fold)
                    lineTo(cx + r * 0.62f, cy - r * 0.78f + fold)
                }
                canvas.drawPath(page, strokePaint)
            }

            "notes" -> {
                val doc = RectF(cx - r * 0.62f, cy - r * 0.78f, cx + r * 0.62f, cy + r * 0.78f)
                canvas.drawRoundRect(doc, r * 0.16f, r * 0.16f, strokePaint)
                canvas.drawLine(cx - r * 0.32f, cy - r * 0.26f, cx + r * 0.32f, cy - r * 0.26f, strokePaint)
                canvas.drawLine(cx - r * 0.32f, cy + r * 0.05f, cx + r * 0.32f, cy + r * 0.05f, strokePaint)
                canvas.drawLine(cx - r * 0.32f, cy + r * 0.36f, cx + r * 0.12f, cy + r * 0.36f, strokePaint)
            }

            "wallet" -> {
                val body = RectF(cx - r * 0.82f, cy - r * 0.56f, cx + r * 0.82f, cy + r * 0.56f)
                canvas.drawRoundRect(body, r * 0.20f, r * 0.20f, strokePaint)
                val flap = RectF(cx + r * 0.18f, cy - r * 0.18f, cx + r * 0.82f, cy + r * 0.18f)
                canvas.drawRoundRect(flap, r * 0.12f, r * 0.12f, fillPaint)
            }

            "lock" -> {
                val shackle = Path().apply {
                    moveTo(cx - r * 0.36f, cy - r * 0.08f)
                    lineTo(cx - r * 0.36f, cy - r * 0.36f)
                    arcTo(RectF(cx - r * 0.36f, cy - r * 0.72f, cx + r * 0.36f, cy), 180f, 180f)
                    lineTo(cx + r * 0.36f, cy - r * 0.08f)
                }
                canvas.drawPath(shackle, strokePaint)
                val body = RectF(cx - r * 0.64f, cy - r * 0.14f, cx + r * 0.64f, cy + r * 0.76f)
                canvas.drawRoundRect(body, r * 0.18f, r * 0.18f, fillPaint)
            }

            "wifi" -> {
                for (scale in listOf(0.76f, 0.50f, 0.26f)) {
                    val arc = RectF(cx - r * scale, cy - r * scale + r * 0.25f, cx + r * scale, cy + r * scale + r * 0.25f)
                    canvas.drawArc(arc, 225f, 90f, false, strokePaint)
                }
                canvas.drawCircle(cx, cy + r * 0.54f, r * 0.11f, fillPaint)
            }

            "star" -> {
                val star = Path()
                for (i in 0 until 10) {
                    val rad = if (i % 2 == 0) r * 0.82f else r * 0.36f
                    val angle = -PI / 2.0 + i * (PI / 5.0)
                    val x = cx + (rad * cos(angle)).toFloat()
                    val y = cy + (rad * sin(angle)).toFloat()
                    if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
                }
                star.close()
                canvas.drawPath(star, fillPaint)
            }

            "heart" -> {
                val heart = Path().apply {
                    moveTo(cx, cy + r * 0.72f)
                    cubicTo(cx - r * 0.95f, cy + r * 0.12f, cx - r * 0.95f, cy - r * 0.72f, cx, cy - r * 0.22f)
                    cubicTo(cx + r * 0.95f, cy - r * 0.72f, cx + r * 0.95f, cy + r * 0.12f, cx, cy + r * 0.72f)
                    close()
                }
                canvas.drawPath(heart, fillPaint)
            }

            "bolt" -> {
                val bolt = Path().apply {
                    moveTo(cx + r * 0.15f, cy - r * 0.82f)
                    lineTo(cx - r * 0.54f, cy + r * 0.08f)
                    lineTo(cx - r * 0.02f, cy + r * 0.08f)
                    lineTo(cx - r * 0.18f, cy + r * 0.82f)
                    lineTo(cx + r * 0.56f, cy - r * 0.08f)
                    lineTo(cx + r * 0.04f, cy - r * 0.08f)
                    close()
                }
                canvas.drawPath(bolt, fillPaint)
            }

            else -> {
                // Sparkles
                val spark = Path().apply {
                    moveTo(cx, cy - r * 0.80f)
                    quadTo(cx, cy, cx + r * 0.80f, cy)
                    quadTo(cx, cy, cx, cy + r * 0.80f)
                    quadTo(cx, cy, cx - r * 0.80f, cy)
                    quadTo(cx, cy, cx, cy - r * 0.80f)
                    close()
                }
                canvas.drawPath(spark, fillPaint)
            }
        }
    }

    /** The picture cut out of a themed folder, so folders can be told apart at a glance. */
    private fun folderEmblem(symbolId: String, cx: Float, cy: Float, r: Float): Path? {
        val cut = Path()
        when (symbolId) {
            "folder_social" -> {
                cut.addCircle(cx, cy - r * 0.17f, r * 0.15f, Path.Direction.CW)
                cut.addRoundRect(
                    RectF(cx - r * 0.28f, cy + r * 0.04f, cx + r * 0.28f, cy + r * 0.32f),
                    floatArrayOf(r * 0.26f, r * 0.26f, r * 0.26f, r * 0.26f, r * 0.05f, r * 0.05f, r * 0.05f, r * 0.05f),
                    Path.Direction.CW
                )
            }
            "folder_games" -> {
                val arm = r * 0.32f
                val half = r * 0.105f
                cut.addRoundRect(RectF(cx - arm, cy - half, cx + arm, cy + half), half * 0.5f, half * 0.5f, Path.Direction.CW)
                val vertical = Path().apply {
                    addRoundRect(RectF(cx - half, cy - arm, cx + half, cy + arm), half * 0.5f, half * 0.5f, Path.Direction.CW)
                }
                cut.op(vertical, Path.Op.UNION)
            }
            "folder_work" -> {
                val handle = Path().apply {
                    addRoundRect(RectF(cx - r * 0.16f, cy - r * 0.29f, cx + r * 0.16f, cy + r * 0.1f), r * 0.07f, r * 0.07f, Path.Direction.CW)
                    val inside = Path()
                    inside.addRect(RectF(cx - r * 0.08f, cy - r * 0.21f, cx + r * 0.08f, cy + r * 0.1f), Path.Direction.CW)
                    op(inside, Path.Op.DIFFERENCE)
                }
                cut.addRoundRect(RectF(cx - r * 0.35f, cy - r * 0.13f, cx + r * 0.35f, cy + r * 0.31f), r * 0.07f, r * 0.07f, Path.Direction.CW)
                cut.op(handle, Path.Op.UNION)
            }
            "folder_media" -> {
                cut.moveTo(cx - r * 0.18f, cy - r * 0.29f)
                cut.lineTo(cx + r * 0.32f, cy)
                cut.lineTo(cx - r * 0.18f, cy + r * 0.29f)
                cut.close()
            }
            else -> return null
        }
        return cut
    }
}
