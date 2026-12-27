package app.printnest.convert.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RtfConverterTest {
    private fun html(rtf: String) = RtfConverter.convert(rtf.toByteArray(Charsets.ISO_8859_1))
    private fun words(rtf: String) = html(rtf).html.substringAfter("<body").replace(Regex("<[^>]*>"), "|").replace(Regex("\\|+"), "|").substringAfter('|').trim('|')

    @Test fun looksOfLetters() {
        val d = html("{\\rtf1\\ansi\\ansicpg1252\\deff0{\\fonttbl{\\f0\\fswiss Arial;}{\\f1 Courier New;}}{\\colortbl;\\red255\\green0\\blue0;\\red0\\green0\\blue255;}\\fs24 Plain {\\b bold {\\i both}} \\cf1 red\\cf0  \\f1\\fs40 big\\par}")
        assertTrue(d.html, "font-weight:bold\">bold </span>" in d.html)
        assertTrue(d.html, "font-weight:bold;font-style:italic\">both</span>" in d.html)
        assertTrue(d.html, "color:#ff0000\">red</span>" in d.html)
        assertTrue(d.html, "font-size:20.0pt;font-family:'Courier New'" in d.html)
        assertEquals("the table of fonts is not text", "Plain |bold |both| |red| |big", words("{\\rtf1{\\fonttbl{\\f0 Arial;}}Plain {\\b bold {\\i both}} \\cf1 red\\cf0  \\fs40 big\\par}"))
    }

    @Test fun lettersOfAllLanguages() {
        assertEquals("caf\u00E9 \u201Cyes\u201D \u0D2E\u0D32 \u20B9 end", words("{\\rtf1\\ansi\\ansicpg1252 caf\\'e9 \\ldblquote yes\\rdblquote  \\uc1\\u3374?\\u3378? \\u8377\\'3f end\\par}"))
        assertEquals("\u041F\u0440\u0438\u0432\u0435\u0442", words("{\\rtf1{\\fonttbl{\\f0\\fcharset204 Arial;}}\\f0 \\'cf\\'f0\\'e8\\'e2\\'e5\\'f2\\par}"))
        assertEquals("a{b}\\c", words("{\\rtf1 a\\{b\\}\\\\c\\par}"))
    }

    @Test fun paragraphsAndPages() {
        val d = html("{\\rtf1\\paperw16838\\paperh11906\\margl720\\margr720\\pard\\qc Middle\\par\\pard\\li720\\fi-360 Hanging\\par\\page Next}")
        assertTrue(d.html, "text-align:center\">" in d.html && "margin-left:36.0pt;text-indent:-18.0pt" in d.html && "break-before:page" in d.html)
        assertEquals(297f, d.pageWidthMm, 0.2f)
        assertEquals(12.7f, d.margins.left, 0.1f)
    }

    @Test fun tablesAndHiddenParts() {
        val d = html("{\\rtf1{\\stylesheet{\\s0 Normal;}}{\\*\\generator Nobody;}{\\info{\\author Somebody}}\\trowd\\cellx2880\\cellx5760\\pard\\intbl One\\cell Two\\cell\\row\\trowd\\cellx2880\\cellx5760\\pard\\intbl Three\\cell\\cell\\row\\pard After{\\v secret}\\par{\\header top of page}}")
        assertEquals(1, Regex("<table>").findAll(d.html).count())
        assertEquals(2, Regex("<tr>").findAll(d.html).count())
        assertTrue(d.html, "width:144.0pt" in d.html && "One" in d.html && "Three" in d.html)
        listOf("Normal", "Nobody", "Somebody", "secret", "top of page").forEach { assertFalse(it, it in d.html) }
        assertTrue(d.html.indexOf("After") > d.html.indexOf("</table>"))
    }

    @Test fun wideCellsAndListSigns() {
        val d = html("{\\rtf1{\\fonttbl{\\f0 Arial;}{\\f3\\fcharset2 Symbol;}}\\trowd\\cellx4000\\cellx6000\\intbl Wide\\cell B\\cell\\row\\trowd\\cellx2000\\cellx4010\\cellx6000\\intbl A\\cell B\\cell C\\cell\\row\\pard{\\f3\\'b7}{\\f3\\u-3913\\'b7} Point\\par}")
        assertTrue(d.html, "<td colspan=\"2\"" in d.html && Regex("<td").findAll(d.html).count() == 5)
        assertTrue(d.html, Regex("\u2022").findAll(d.html).count() == 2)
    }

    @Test fun picturesAndDamage() {
        val d = html("{\\rtf1 A{\\*\\shppict{\\pict\\pngblip\\picwgoal1440\\pichgoal720 89504e470d0a1a0a}}{\\nonshppict{\\pict\\wmetafile8 0102}}B\\par}")
        assertTrue(d.html, "<img style=\"width:72.0pt;height:36.0pt\" src=\"data:image/png;base64,iVBORw0KGgo=\">" in d.html)
        assertEquals(1, Regex("<img").findAll(d.html).count())
        assertThrows(OfficeFormatException::class.java) { html("Just text") }
        for (cut in listOf("{\\rtf1 {\\b", "{\\rtf1 \\'e", "{\\rtf1 \\u", "{\\rtf1 }}}} text", "{\\rtf1\\pict\\pngblip 8", "{\\rtf1 \\bin99999 abc")) html(cut)
    }
}
