package app.printnest.core.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/** The files are written by Java's own TIFF writer, and by hand for Photoshop, so that reader and writer cannot share a mistake. */
class OtherPicturesTest {
    private val wide = 61
    private val high = 37
    private fun color(x: Int, y: Int) = 0xFF shl 24 or (x * 4 shl 16) or (y * 6 shl 8) or ((x * y) and 255)
    private val picture = BufferedImage(wide, high, BufferedImage.TYPE_INT_RGB).apply { for (y in 0 until high) for (x in 0 until wide) setRGB(x, y, color(x, y)) }
    private val expected = IntArray(wide * high) { color(it % wide, it / wide) }

    private fun tiff(packing: String, image: BufferedImage = picture): ByteArray {
        val writer = ImageIO.getImageWritersByFormatName("tiff").next()
        val out = ByteArrayOutputStream()
        ImageIO.createImageOutputStream(out).use { stream ->
            writer.output = stream
            val how = writer.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionType = packing }
            writer.write(null, IIOImage(image, null, null), how)
        }
        return out.toByteArray()
    }

    @Test fun tiffInEveryUsualPacking() {
        for (packing in listOf("LZW", "PackBits", "Deflate", "ZLib")) {
            val data = tiff(packing)
            assertTrue(OtherPictures.knows(data.copyOf(16)))
            val dots = OtherPictures.read(data)
            assertEquals(packing, wide to high, dots.width to dots.height)
            assertArrayEquals(packing, expected, dots.pixels)
        }
    }

    @Test fun aFaxPageOfOneBit() {
        val fax = BufferedImage(wide, high, BufferedImage.TYPE_BYTE_BINARY).apply { for (y in 0 until high) for (x in 0 until wide) setRGB(x, y, if ((x + y) % 3 == 0) 0xFFFFFF else 0) }
        val dots = OtherPictures.read(tiff("PackBits", fax))
        assertArrayEquals(IntArray(wide * high) { if ((it % wide + it / wide) % 3 == 0) -1 else 0xFF000000.toInt() }, dots.pixels)
    }

    private fun psd(packed: Boolean): ByteArray = ByteArrayOutputStream().also { bytes ->
        val o = DataOutputStream(bytes)
        o.writeBytes("8BPS")
        o.writeShort(1)
        o.write(ByteArray(6))
        o.writeShort(3)
        o.writeInt(high)
        o.writeInt(wide)
        o.writeShort(8)
        o.writeShort(3)
        repeat(3) { o.writeInt(0) }
        o.writeShort(if (packed) 1 else 0)
        val rows = listOf(16, 8, 0).flatMap { shift -> (0 until high).map { y -> ByteArray(wide) { x -> (color(x, y) shr shift).toByte() } } }
        if (packed) rows.forEach { _ -> o.writeShort(wide + 1) }
        for (row in rows) {
            if (packed) o.writeByte(wide - 1)
            o.write(row)
        }
    }.toByteArray()

    @Test fun photoshopFiles() {
        assertTrue(OtherPictures.knows(psd(true).copyOf(16)))
        assertArrayEquals(expected, OtherPictures.read(psd(false)).pixels)
        assertArrayEquals(expected, OtherPictures.read(psd(true)).pixels)
    }

    @Test fun damagedFilesAreRefusedCalmly() {
        val whole = tiff("LZW")
        // A file that is cut off shows what is there, or is refused. Nothing else may happen.
        val outcomes = (8 until whole.size step 7).map { part ->
            try {
                OtherPictures.read(whole.copyOf(part)).pixels.size
            } catch (_: IOException) {
                0
            }
        }
        assertTrue(outcomes.toString(), 0 in outcomes && outcomes.all { it == 0 || it == wide * high })
        assertThrows(IOException::class.java) { OtherPictures.read(psd(false).copyOf(300)) }
        assertFalse(OtherPictures.knows("plain text, no picture".toByteArray()))
        assertThrows(IOException::class.java) { OtherPictures.read(ByteArray(40)) }
    }
}
