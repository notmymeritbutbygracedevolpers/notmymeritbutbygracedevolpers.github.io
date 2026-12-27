package app.printnest.render

import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.shielded
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.File
import java.io.IOException

/** A page in its new place. [index] is the page of the old file, or -1 for an empty page. [turns] are quarter turns to the right. */
data class PagePlace(val index: Int, val turns: Int = 0)

enum class FormKind { TEXT, CHECK, CHOICE }

/** A field that can be filled in. */
data class FormField(val name: String, val label: String, val kind: FormKind, val value: String, val options: List<String> = emptyList(), val page: Int = 0)

/** Changes the pages of a PDF without drawing them again: they stay exactly as sharp as they were. */
object PdfPagesTool {
    private const val HEAP = 48L * 1024 * 1024

    private fun open(file: File): PDDocument = PDDocument.load(file, "", MemoryUsageSetting.setupMixed(HEAP, -1).setTempDir(file.parentFile))
    private fun fresh(out: File) = PDDocument(MemoryUsageSetting.setupMixed(HEAP, -1).setTempDir(out.parentFile))

    private fun <T> guarded(source: File, block: () -> T): T = try {
        shielded({ if (it is PrintException) it else IOException("The PDF is damaged", it) }, block)
    } catch (e: IOException) {
        throw PrintException(PrintError.CorruptFile(source.name), e)
    }

    /** Puts pages into a new order, leaves some out, turns them and adds empty ones. */
    fun arrange(source: File, places: List<PagePlace>, out: File) = guarded(source) {
        open(source).use { input ->
            fresh(out).use { output ->
                val usual = input.getPage(0).let { p -> if (p.rotation % 180 == 0) p.cropBox else PDRectangle(p.cropBox.height, p.cropBox.width) }
                for (p in places) {
                    if (p.index < 0) output.addPage(PDPage(PDRectangle(usual.width, usual.height))) else {
                        val page = output.importPage(input.getPage(p.index))
                        page.rotation = (page.rotation + p.turns * 90).mod(360)
                    }
                }
                output.save(out)
            }
        }
    }

    /** Puts all pages of [other] in front of page [at] of [source]. */
    fun insert(source: File, other: File, at: Int, out: File) = guarded(source) {
        open(source).use { a ->
            open(other).use { b ->
                fresh(out).use { output ->
                    val pages = a.pages.toList()
                    pages.take(at).forEach { output.importPage(it) }
                    b.pages.forEach { output.importPage(it) }
                    pages.drop(at).forEach { output.importPage(it) }
                    output.save(out)
                }
            }
        }
    }

    /** Cuts the edges off. The four values are parts of the page as it is seen, from 0 to 1. */
    fun crop(source: File, left: Float, top: Float, right: Float, bottom: Float, pages: Set<Int>?, out: File) = guarded(source) {
        open(source).use { document ->
            document.pages.forEachIndexed { i, page ->
                if (pages != null && i !in pages) return@forEachIndexed
                val b = page.cropBox
                // The page may be stored turned, so the edges are turned back first.
                val (l, t, r, d) = when (page.rotation.mod(360)) {
                    90 -> listOf(top, right, bottom, left)
                    180 -> listOf(right, bottom, left, top)
                    270 -> listOf(bottom, left, top, right)
                    else -> listOf(left, top, right, bottom)
                }
                page.cropBox = PDRectangle(b.lowerLeftX + b.width * l, b.lowerLeftY + b.height * d, b.width * (1 - l - r), b.height * (1 - t - d))
                page.mediaBox = page.cropBox
            }
            document.save(out)
        }
    }

    // ---- Splitting ----

    /** Writes the given groups of pages to files of their own. */
    fun split(source: File, groups: List<List<Int>>, folder: File, name: String, progress: (Float) -> Unit = {}): List<File> = guarded(source) {
        folder.mkdirs()
        open(source).use { input ->
            groups.filter { it.isNotEmpty() }.mapIndexed { n, pages ->
                val file = File(folder, "$name ${n + 1}.pdf")
                write(input, pages, file)
                progress((n + 1f) / groups.size)
                file
            }
        }
    }

    private fun write(input: PDDocument, pages: List<Int>, file: File) = fresh(file).use { output ->
        pages.forEach { output.importPage(input.getPage(it)) }
        output.save(file)
    }

    /** Groups of pages whose files stay below [most] bytes. A single page that is larger gets a file of its own. */
    fun groupsBySize(source: File, most: Long, progress: (Float) -> Unit = {}): List<List<Int>> = guarded(source) {
        val test = File(source.parentFile, "size-test.pdf")
        try {
            open(source).use { input ->
                val groups = ArrayList<List<Int>>()
                var start = 0
                val count = input.numberOfPages
                while (start < count) {
                    // The size grows with the pages, so the last page that still fits is found by doubling and halving.
                    fun size(end: Int): Long = write(input, (start until end).toList(), test).let { test.length() }
                    var good = start + 1
                    var step = 1
                    while (good + step <= count && size(good + step) <= most) {
                        good += step
                        step *= 2
                    }
                    step /= 2
                    while (step > 0) {
                        if (good + step <= count && size(good + step) <= most) good += step
                        step /= 2
                    }
                    groups += (start until good).toList()
                    start = good
                    progress(start / count.toFloat())
                }
                groups
            }
        } finally {
            test.delete()
        }
    }

    // ---- Password ----

    /** Locks a copy with a password. Without it nobody can open the file, also not with this app. */
    fun protect(source: File, password: String, out: File) = guarded(source) {
        open(source).use { document ->
            val policy = StandardProtectionPolicy(password, password, AccessPermission())
            policy.encryptionKeyLength = 256
            policy.isPreferAES = true
            document.protect(policy)
            document.save(out)
        }
    }

    // ---- Forms ----

    fun fields(source: File): List<FormField> = guarded(source) {
        open(source).use { document ->
            val form = document.documentCatalog.acroForm ?: return@use emptyList()
            form.fieldTree.mapNotNull { field(document, it) }
        }
    }

    private fun field(document: PDDocument, f: PDField): FormField? {
        if (f.isReadOnly) return null
        val label = f.alternateFieldName?.takeIf { it.isNotBlank() } ?: f.partialName.orEmpty()
        val page = f.widgets.firstOrNull()?.page?.let { document.pages.indexOf(it) }?.coerceAtLeast(0) ?: 0
        return when (f) {
            is PDTextField -> FormField(f.fullyQualifiedName, label, FormKind.TEXT, f.value.orEmpty(), page = page)
            is PDCheckBox -> FormField(f.fullyQualifiedName, label, FormKind.CHECK, if (f.isChecked) "on" else "", page = page)
            is PDRadioButton -> FormField(f.fullyQualifiedName, label, FormKind.CHOICE, f.value.orEmpty().let { if (it == "Off") "" else it }, f.onValues.toList(), page)
            is PDChoice -> FormField(f.fullyQualifiedName, label, FormKind.CHOICE, f.value.firstOrNull().orEmpty(), f.options, page)
            else -> null
        }
    }

    /** Fills in the fields. [fixed] turns the answers into plain letters on the page that nobody can change by accident. */
    fun fill(source: File, values: Map<String, String>, fixed: Boolean, out: File) = guarded(source) {
        open(source).use { document ->
            val form = document.documentCatalog.acroForm ?: throw IOException("This PDF has no fields")
            for ((name, value) in values) when (val f = form.getField(name)) {
                is PDCheckBox -> if (value.isEmpty()) f.unCheck() else f.check()
                is PDRadioButton -> if (value.isNotEmpty()) f.value = value
                is PDChoice -> if (value.isNotEmpty()) f.setValue(value)
                is PDTextField -> f.value = latin(value)
                else -> Unit
            }
            if (fixed) form.flatten()
            document.save(out)
        }
    }

    /** The typeface of a form field has only western letters. Others would stop the whole form, so they are replaced. */
    private fun latin(text: String): String = text.replace("\u20B9", "Rs.").map { if (it.code in 32..126 || it.code in 160..255 || it == '\n') it else '?' }.joinToString("")
}
