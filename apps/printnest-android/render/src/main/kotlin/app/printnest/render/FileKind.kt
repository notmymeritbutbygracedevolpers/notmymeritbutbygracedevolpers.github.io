package app.printnest.render

import app.printnest.core.model.OtherPictures

enum class FileKind { PDF, IMAGE, TEXT, CSV, MARKDOWN, HTML, DOCX, XLSX, PPTX, RTF, OLD_OFFICE, UNKNOWN;

    companion object {
        /** Contents decide first, then the name, then the type another app claims. */
        fun detect(name: String, mime: String?, head: ByteArray): FileKind {
            val extension = name.substringAfterLast('.', "").lowercase()
            return fromContents(head, extension, mime) ?: fromExtension(extension) ?: fromMime(mime) ?: if (looksLikeText(head)) TEXT else UNKNOWN
        }

        /** For lists, where a file has not been opened yet. */
        fun guess(name: String, mime: String?): FileKind = fromExtension(name.substringAfterLast('.', "").lowercase()) ?: fromMime(mime) ?: UNKNOWN

        private fun fromContents(head: ByteArray, extension: String, mime: String?): FileKind? {
            fun starts(vararg b: Int) = head.size >= b.size && b.indices.all { head[it].toInt() and 0xFF == b[it] }
            val ascii = String(head, 0, minOf(head.size, 1024), Charsets.ISO_8859_1)
            return when {
                ascii.contains("%PDF-") -> PDF
                starts(0xFF, 0xD8, 0xFF) || starts(0x89, 0x50, 0x4E, 0x47) || ascii.startsWith("GIF8") -> IMAGE
                ascii.startsWith("RIFF") && ascii.drop(8).startsWith("WEBP") -> IMAGE
                OtherPictures.knows(head) -> IMAGE
                starts(0x42, 0x4D) && head.size > 14 && !looksLikeText(head) -> IMAGE
                ascii.drop(4).startsWith("ftyp") && listOf("heic", "heix", "mif1", "avif", "hevc").any { ascii.drop(8).startsWith(it) } -> IMAGE
                ascii.startsWith("{\\rtf") -> RTF
                starts(0xD0, 0xCF, 0x11, 0xE0) -> OLD_OFFICE
                starts(0x50, 0x4B) -> when {
                    ascii.contains("word/") -> DOCX
                    ascii.contains("xl/") -> XLSX
                    ascii.contains("ppt/") -> PPTX
                    else -> fromExtension(extension) ?: fromMime(mime)
                }
                else -> null
            }
        }

        private fun fromExtension(extension: String): FileKind? = when (extension) {
            "pdf" -> PDF
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "tif", "tiff", "psd" -> IMAGE
            "csv", "tsv" -> CSV
            "md", "markdown" -> MARKDOWN
            "htm", "html", "xhtml", "mht" -> HTML
            "docx", "docm", "dotx" -> DOCX
            "xlsx", "xlsm", "xltx" -> XLSX
            "pptx", "pptm", "ppsx", "potx" -> PPTX
            "rtf" -> RTF
            "doc", "xls", "ppt", "odt", "ods", "odp" -> OLD_OFFICE
            "txt", "log", "json", "xml", "kt", "java", "py", "js", "css", "c", "cpp", "h", "ini", "yaml", "yml" -> TEXT
            else -> null
        }

        private fun fromMime(mime: String?): FileKind? = when {
            mime == null -> null
            mime == "application/pdf" -> PDF
            mime.startsWith("image/") -> IMAGE
            mime == "text/csv" || mime == "text/tab-separated-values" -> CSV
            mime == "text/markdown" -> MARKDOWN
            mime == "text/html" -> HTML
            mime.endsWith("wordprocessingml.document") -> DOCX
            mime.endsWith("spreadsheetml.sheet") -> XLSX
            mime.endsWith("presentationml.presentation") -> PPTX
            mime == "application/rtf" || mime == "text/rtf" -> RTF
            mime in setOf("application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint") -> OLD_OFFICE
            mime.startsWith("text/") -> TEXT
            else -> null
        }

        private fun looksLikeText(head: ByteArray): Boolean {
            if (head.isEmpty()) return true
            val odd = head.count { b -> b in 0..8 || b in 14..26 || b in 28..31 }
            return odd * 50 < head.size
        }
    }
}
