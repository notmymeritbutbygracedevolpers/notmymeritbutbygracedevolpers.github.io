package app.printnest.print.service

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import app.printnest.core.model.Printer
import java.text.DateFormat
import java.util.Date

/** The test page: rulers, ink patches, grey steps, fine lines and text in several scripts. */
internal object TestPageArt {
    private const val MM = 72f / 25.4f
    private val INKS = listOf("Cyan" to 0xFF00AEEF, "Magenta" to 0xFFEC008C, "Yellow" to 0xFFFFD400, "Black" to 0xFF000000, "Red" to 0xFFE53935, "Green" to 0xFF2E9E5B, "Blue" to 0xFF3949AB)

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private fun line(width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = width; color = Color.BLACK }
    private fun text(size: Float, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = Color.BLACK
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    fun sheet(c: Canvas, printer: Printer) {
        val left = 20 * MM
        val right = 595.28f - 20 * MM
        c.drawText("PrintNest test page", left, 32 * MM, text(26f, bold = true))
        c.drawText(printer.displayName, left, 40 * MM, text(12f))
        c.drawText(printer.capabilities.makeAndModel, left, 45.5f * MM, text(10f))
        c.drawText(DateFormat.getDateTimeInstance().format(Date()), left, 51 * MM, text(10f))
        val patch = (right - left - 6 * 3 * MM) / INKS.size
        INKS.forEachIndexed { i, (name, color) ->
            val x = left + i * (patch + 3 * MM)
            c.drawRoundRect(x, 60 * MM, x + patch, 60 * MM + patch, 2 * MM, 2 * MM, fill(color.toInt()))
            c.drawText(name, x, 60 * MM + patch + 4 * MM, text(8f))
        }
        val step = (right - left) / 16
        for (i in 0..15) c.drawRect(left + i * step, 95 * MM, left + (i + 1) * step, 107 * MM, fill(Color.rgb(i * 17, i * 17, i * 17)))
        c.drawText("Grey steps: each one should look different from the next", left, 112 * MM, text(8f))
        listOf(0.25f, 0.5f, 1f, 2f).forEachIndexed { i, w -> c.drawLine(left, (120 + i * 4) * MM, right, (120 + i * 4) * MM, line(w)) }
        c.drawText("Lines of 0.25, 0.5, 1 and 2 points", left, 137 * MM, text(8f))
        ruler(c, left, 148 * MM, 150)
        c.drawText("Measure this: the long line is exactly 150 mm when printed at actual size", left, 157 * MM, text(8f))
        val samples = listOf("The quick brown fox jumps over the lazy dog 0123456789", "\u0BA4\u0BAE\u0BBF\u0BB4\u0BCD \u0BB5\u0BA3\u0B95\u0BCD\u0B95\u0BAE\u0BCD", "\u0939\u093F\u0928\u094D\u0926\u0940 \u0928\u092E\u0938\u094D\u0924\u0947", "\u0D2E\u0D32\u0D2F\u0D3E\u0D33\u0D02 \u0D28\u0D2E\u0D38\u0D4D\u0D15\u0D3E\u0D30\u0D02", "\u0C24\u0C46\u0C32\u0C41\u0C17\u0C41 \u0C28\u0C2E\u0C38\u0C4D\u0C24\u0C47")
        samples.forEachIndexed { i, s -> c.drawText(s, left, (170 + i * 8) * MM, text(13f)) }
        for (i in 0..3) c.drawText("Text at ${6 + i * 2} points", left, (214 + i * 6) * MM, text(6f + i * 2))
        val info = "${printer.endpoint.type.label}  |  ${printer.endpoint.displayAddress}"
        c.drawText(info, left, 255 * MM, text(9f))
        listOf(left to 262 * MM, right to 262 * MM, left to 18 * MM, right to 18 * MM).forEach { (x, y) ->
            c.drawCircle(x, y, 2.5f * MM, line(0.6f))
            c.drawLine(x - 4 * MM, y, x + 4 * MM, y, line(0.6f))
            c.drawLine(x, y - 4 * MM, x, y + 4 * MM, line(0.6f))
        }
    }

    fun receipt(c: Canvas, printer: Printer) {
        c.drawText("PrintNest", 10f, 30f, text(24f, bold = true))
        c.drawText(printer.displayName, 10f, 46f, text(10f))
        c.drawText(DateFormat.getDateTimeInstance().format(Date()), 10f, 60f, text(10f))
        c.drawLine(10f, 68f, 190f, 68f, line(1.5f))
        for (i in 0..11) c.drawRect(10f + i * 15, 76f, 25f + i * 15, 96f, fill(Color.rgb(i * 23, i * 23, i * 23)))
        listOf("\u0BA4\u0BAE\u0BBF\u0BB4\u0BCD \u0BB5\u0BA3\u0B95\u0BCD\u0B95\u0BAE\u0BCD", "\u0939\u093F\u0928\u094D\u0926\u0940 \u0928\u092E\u0938\u094D\u0924\u0947", "0123456789 ABC abc").forEachIndexed { i, s -> c.drawText(s, 10f, 118f + i * 18, text(13f)) }
        c.drawRect(1f, 170f, 199f, 200f, line(1f))
        c.drawText("Both side lines should be visible", 12f, 188f, text(10f))
        for (i in 0..8) c.drawLine(10f + i * 20, 212f, 30f + i * 20, 236f, line(0.5f + i * 0.25f))
    }

    private fun ruler(c: Canvas, x: Float, y: Float, mm: Int) {
        c.drawLine(x, y, x + mm * MM, y, line(0.8f))
        for (i in 0..mm) {
            val h = if (i % 10 == 0) 4f else if (i % 5 == 0) 2.6f else 1.4f
            c.drawLine(x + i * MM, y, x + i * MM, y - h * MM, line(0.4f))
        }
    }
}
