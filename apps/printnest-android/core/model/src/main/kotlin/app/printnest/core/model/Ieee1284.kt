package app.printnest.core.model

/** The identity string a USB printer reports, for example `MFG:HP;MDL:LaserJet;CMD:PCL,POSTSCRIPT;`. */
data class Ieee1284DeviceId(val fields: Map<String, String>) {
    val manufacturer: String get() = first("MFG", "MANUFACTURER")
    val model: String get() = first("MDL", "MODEL")
    val description: String get() = first("DES", "DESCRIPTION")
    val serial: String get() = first("SN", "SERN", "SERIALNUMBER")
    val commandSets: List<String>
        get() = first("CMD", "COMMAND SET").split(',').map { it.trim() }.filter { it.isNotEmpty() }

    val makeAndModel: String
        get() = when {
            model.isBlank() -> description.ifBlank { manufacturer }
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model".trim()
        }

    private fun first(vararg keys: String): String = keys.firstNotNullOfOrNull { fields[it] }.orEmpty()

    companion object {
        fun parse(text: String): Ieee1284DeviceId {
            val fields = LinkedHashMap<String, String>()
            for (part in text.split(';')) {
                val colon = part.indexOf(':')
                if (colon <= 0) continue
                fields.putIfAbsent(part.substring(0, colon).trim().uppercase(), part.substring(colon + 1).trim())
            }
            return Ieee1284DeviceId(fields)
        }
    }
}

sealed interface LanguageGuess {
    data class Known(val language: PageLanguage) : LanguageGuess

    /** The printer only takes a private language that PrintNest cannot produce. */
    data class HostBased(val name: String) : LanguageGuess
    data object Unknown : LanguageGuess
}

object LanguageDetector {
    private val hostBased = listOf(
        "ZJS", "ZJSTREAM", "ACL", "GDI", "SPL", "QPDL", "CAPT", "LIPSLX", "UFRII", "UFR II", "CPCA", "HBP",
        "XQX", "HIPERC", "SLX", "DDST", "RPCS", "LAVAFLOW", "BJL", "BJRASTER", "IVEC", "ESCPL2", "ESC/P-R", "ESCPR",
        "LIDIL", "PCLM", "DW-PCL", "HPLJL", "PWG_RASTER_ONLY",
    )

    /** Chooses a language from the names a printer reports. Order follows output quality. */
    fun fromCommandSets(names: List<String>): LanguageGuess {
        val upper = names.map { it.uppercase().trim() }.filter { it.isNotEmpty() }
        fun any(vararg keys: String) = upper.any { name -> keys.any { name == it || name.startsWith(it) } }
        return when {
            any("POSTSCRIPT", "PS2", "PS3", "BR-SCRIPT", "KPDL") || "PS" in upper -> LanguageGuess.Known(PageLanguage.POSTSCRIPT)
            upper.any { isPcl5(it) } -> LanguageGuess.Known(PageLanguage.PCL)
            any("ESC/POS", "ESCPOS", "EPOS", "XPRINTER") -> LanguageGuess.Known(PageLanguage.ESC_POS)
            any("TSPL", "TSC") -> LanguageGuess.Known(PageLanguage.TSPL)
            any("ZPL") -> LanguageGuess.Known(PageLanguage.ZPL)
            any("PDF") -> LanguageGuess.Known(PageLanguage.PDF_DIRECT)
            else -> {
                val private = upper.firstOrNull { name -> hostBased.any { name.startsWith(it) } }
                if (private != null) LanguageGuess.HostBased(private) else LanguageGuess.Unknown
            }
        }
    }

    /** `PCL`, `PCL5e`, `PCL5c`, `PCL3GUI` and similar. PCL XL (PCL 6) alone is a different, binary language. */
    private fun isPcl5(name: String): Boolean {
        if (!name.startsWith("PCL")) return false
        val rest = name.removePrefix("PCL").trim()
        val notPcl5 = rest.startsWith("M") || rest.startsWith("XL") || rest.startsWith("6") || rest.startsWith("3GUI")
        return !notPcl5
    }

    /** Reads the `pdl` value from an mDNS record. */
    fun fromMimeTypes(mimes: List<String>): PageLanguage? {
        val lower = mimes.map { it.trim().lowercase() }
        return when {
            "application/postscript" in lower -> PageLanguage.POSTSCRIPT
            "application/vnd.hp-pcl" in lower || "application/x-pcl" in lower || "application/pcl" in lower -> PageLanguage.PCL
            "application/pdf" in lower -> PageLanguage.PDF_DIRECT
            else -> null
        }
    }

    /** Receipt and label printers rarely report a language, so their names are the next best hint. */
    fun guessThermalFromName(name: String): PageLanguage? {
        val n = name.uppercase()
        return when {
            listOf("ZEBRA", "ZD4", "ZD2", "GK420", "GX420", "ZT2").any { it in n } -> PageLanguage.ZPL
            listOf("TSC", "TE200", "TE244", "TTP-", "XP-4", "LABEL").any { it in n } -> PageLanguage.TSPL
            listOf("TM-", "RPP", "MTP", "PT-210", "PT210", "POS", "THERMAL", "XP-", "RP", "BLUETOOTH PRINTER", "BLUEPRINT", "MPT", "INNERPRINTER", "GOOJPRT", "RECEIPT")
                .any { it in n } -> PageLanguage.ESC_POS
            else -> null
        }
    }
}
