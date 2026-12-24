package com.ace.focuslock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream

object ReportCard {
    fun save(ctx: Context, store: Store): String {
        return try {
            val w = 1080
            val h = 1350
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            val bg = Paint()
            bg.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), AColor.parseColor("#0B1B33"), AColor.parseColor("#03060E"), Shader.TileMode.CLAMP)
            cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

            val gold = AColor.parseColor("#F5C451")
            val mint = AColor.parseColor("#5EEBFF")
            val cyan = AColor.parseColor("#38BDF8")
            val text = AColor.parseColor("#E6F4FF")
            val muted = AColor.parseColor("#8BA9C9")
            val card = AColor.parseColor("#081426")
            val border = AColor.parseColor("#1B3A5F")

            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = border
            p.style = Paint.Style.STROKE
            p.strokeWidth = 6f
            cv.drawRoundRect(RectF(36f, 36f, w - 36f, h - 36f), 36f, 36f, p)
            p.style = Paint.Style.FILL

            fun draw(t: String, x: Float, y: Float, size: Float, col: Int, bold: Boolean, serif: Boolean, align: Paint.Align = Paint.Align.LEFT) {
                p.color = col
                p.textSize = size
                p.textAlign = align
                p.typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
                cv.drawText(t, x, y, p)
            }

            draw("FOCUS LOCK", 84f, 150f, 64f, gold, true, true)
            draw("WEEKLY REPORT", 84f, 215f, 34f, mint, true, false)
            draw(store.weekStartKey() + "  to  " + todayKey(), 996f, 215f, 26f, muted, false, false, Paint.Align.RIGHT)

            p.color = card
            cv.drawRoundRect(RectF(72f, 270f, w - 72f, 630f), 30f, 30f, p)
            p.color = gold
            p.style = Paint.Style.STROKE
            p.strokeWidth = 4f
            cv.drawRoundRect(RectF(72f, 270f, w - 72f, 630f), 30f, 30f, p)
            p.style = Paint.Style.FILL

            draw("FOCUS THIS WEEK", 110f, 340f, 28f, muted, true, false)
            draw((store.weekFocusSec() / 60).toString() + " / " + store.weeklyGoalMin + " MIN", 110f, 455f, 76f, text, true, false)
            draw("STREAK " + store.streak + " DAYS", 110f, 535f, 34f, mint, true, false)
            draw("SCORE " + store.focusScore() + " / 100", 110f, 595f, 34f, gold, true, false)
            draw("RANK " + focusRank(store.totalFocusMin()), 640f, 595f, 34f, cyan, true, false)

            p.color = card
            cv.drawRoundRect(RectF(72f, 668f, w - 72f, 1010f), 30f, 30f, p)
            draw("LAST 7 DAYS", 110f, 730f, 28f, muted, true, false)
            val days = store.last7()
            val maxV = (days.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1).toFloat()
            val baseY = 950f
            var x = 130f
            for (d in days) {
                val bh = 30f + 150f * (d.second / maxV)
                p.color = if (d.second >= Store.FOCUS_DAY_SEC) mint else cyan
                cv.drawRoundRect(RectF(x, baseY - bh, x + 68f, baseY), 12f, 12f, p)
                draw(d.first.take(2), x + 34f, 985f, 22f, muted, false, false, Paint.Align.CENTER)
                x += 121f
            }

            val top = store.topBlocked().firstOrNull()
            val topLine = if (top == null) "No blocked tries yet" else "Most blocked: " + store.targetLabel(top.first) + " (" + top.second + ")"
            draw(topLine, 84f, 1090f, 30f, text, true, false)
            draw("TOTAL BLOCKED " + store.totalBlocked + "  ·  BROKEN LOCKS " + store.brokenLocks, 84f, 1145f, 26f, muted, false, false)
            draw("Focus Lock · personal app · never Google Play", 84f, 1270f, 24f, muted, false, false)
            draw("v1.4", 996f, 1270f, 24f, gold, true, false, Paint.Align.RIGHT)

            val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
            val name = "focuslock-week-" + todayKey() + ".png"
            val f = File(dir, name)
            FileOutputStream(f).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
            bmp.recycle()
            name
        } catch (t: Throwable) {
            ""
        }
    }
}
