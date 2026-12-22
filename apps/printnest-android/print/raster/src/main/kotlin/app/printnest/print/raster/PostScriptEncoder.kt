package app.printnest.print.raster

import app.printnest.core.model.Duplex
import app.printnest.core.model.PaperSize
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

/** Wraps page images in PostScript level 3. Image data is Flate compressed and ASCII85 coded, so it is safe on any link. */
class PostScriptEncoder(
    private val out: OutputStream,
    private val title: String,
    private val paper: PaperSize,
    private val duplex: Duplex,
    private val totalPages: Int,
) {
    private var page = 0
    private fun ascii(text: String) = out.write(text.toByteArray(Charsets.US_ASCII))

    fun start() {
        val safeTitle = title.filter { it.code in 32..126 && it !in "()\\" }.take(MAX_TITLE)
        ascii(
            "$UEL@PJL ENTER LANGUAGE=POSTSCRIPT\r\n%!PS-Adobe-3.0\n%%Title: ($safeTitle)\n%%Creator: PrintNest\n" +
                "%%LanguageLevel: 3\n%%Pages: $totalPages\n%%EndComments\n%%BeginSetup\n",
        )
        ascii("<< /PageSize [${num(paper.widthPt)} ${num(paper.heightPt)}] /ImagingBBox null >> setpagedevice\n")
        val twoSided = duplex != Duplex.NONE
        ascii("mark { << /Duplex $twoSided /Tumble ${duplex == Duplex.SHORT_EDGE} >> setpagedevice } stopped cleartomark\n%%EndSetup\n")
    }

    fun writePage(raster: PageRaster) {
        page++
        val space = if (raster.channels == 1) "/DeviceGray" else "/DeviceRGB"
        val decode = if (raster.channels == 1) "[0 1]" else "[0 1 0 1 0 1]"
        ascii("%%Page: $page $page\ngsave\n$space setcolorspace\n")
        ascii("${num(paper.widthPt)} ${num(paper.heightPt)} scale\n")
        ascii(
            "<< /ImageType 1 /Width ${raster.width} /Height ${raster.height} /BitsPerComponent 8 /Decode $decode\n" +
                "/ImageMatrix [${raster.width} 0 0 -${raster.height} 0 ${raster.height}]\n" +
                "/DataSource currentfile /ASCII85Decode filter /FlateDecode filter >> image\n",
        )
        val text = Ascii85Stream(out)
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)
        try {
            val packed = DeflaterOutputStream(text, deflater, BUFFER)
            raster.forEachRow { _, row -> packed.write(row) }
            packed.finish()
        } finally {
            deflater.end()
        }
        text.finish()
        ascii("\ngrestore\nshowpage\n")
    }

    fun finish() = ascii("%%EOF\n$UEL")

    private fun num(value: Float): String {
        val hundredths = Math.round(value * 100)
        return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}"
    }

    private companion object {
        const val UEL = "\u001B%-12345X"
        const val MAX_TITLE = 60
        const val BUFFER = 8192
    }
}

/** ASCII85 with line breaks, closed by `~>`. */
internal class Ascii85Stream(private val out: OutputStream) : OutputStream() {
    private var tuple = 0L
    private var count = 0
    private var column = 0

    override fun write(b: Int) {
        tuple = (tuple shl 8) or (b and 0xFF).toLong()
        if (++count == 4) {
            if (tuple == 0L) put('z'.code) else emit(tuple, 5)
            tuple = 0
            count = 0
        }
    }

    fun finish() {
        if (count > 0) emit(tuple shl (8 * (4 - count)), count + 1)
        count = 0
        out.write("~>".toByteArray(Charsets.US_ASCII))
    }

    private fun emit(value: Long, digits: Int) {
        var divisor = 85L * 85 * 85 * 85
        for (i in 0 until digits) {
            put((value / divisor % 85).toInt() + 33)
            divisor /= 85
        }
    }

    private fun put(c: Int) {
        out.write(c)
        if (++column == LINE) {
            out.write('\n'.code)
            column = 0
        }
    }

    private companion object {
        const val LINE = 76
    }
}
