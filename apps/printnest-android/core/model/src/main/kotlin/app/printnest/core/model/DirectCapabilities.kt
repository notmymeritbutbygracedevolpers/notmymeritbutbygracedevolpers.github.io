package app.printnest.core.model

/** What a printer can do when it is fed directly and cannot describe itself. The language must be known before anything is sent. */
object DirectCapabilities {
    private const val DEFAULT_HEAD = 384
    private const val EPSON_EDGE_MM = 3f
    private val COMMON_PAPERS = listOf(Papers.A4, Papers.LETTER, Papers.LEGAL, Papers.A5, Papers.EXECUTIVE, Papers.B5_JIS, Papers.ENV_DL, Papers.ENV_10)
    private val THERMAL = setOf(PageLanguage.ESC_POS, PageLanguage.TSPL, PageLanguage.ZPL)

    /** [color] is null when nobody knows. Pages are then sent in colour, because a black printer turns them grey by itself. */
    fun of(language: PageLanguage?, model: String, color: Boolean?, hostBased: String? = null): PrinterCapabilities = when (language) {
        PageLanguage.ESCPR -> epson(model)
        in THERMAL -> PrinterCapabilities(
            makeAndModel = model, papers = if (language == PageLanguage.ESC_POS) Papers.rolls else Papers.labels, maxCopies = PrintSettings.MAX_COPIES,
            resolutionsDpi = listOf(CapabilityResolver.THERMAL_DPI), language = language, headDots = DEFAULT_HEAD,
        )
        else -> PrinterCapabilities(
            makeAndModel = model, papers = COMMON_PAPERS, color = color ?: (language == PageLanguage.POSTSCRIPT), maxCopies = PrintSettings.MAX_COPIES, resolutionsDpi = listOf(300, 600),
            qualities = listOf(Quality.NORMAL, Quality.HIGH), language = language, hostBasedLanguage = hostBased,
        )
    }

    private fun epson(name: String): PrinterCapabilities {
        val model = EpsonModels.find(name) ?: EpsonModels.general
        return PrinterCapabilities(
            makeAndModel = name, papers = model.papers, borderlessPapers = model.borderless.map { it.pwgName }.toSet(), color = !model.blackOnly, maxCopies = PrintSettings.MAX_COPIES,
            resolutionsDpi = listOf(CapabilityResolver.EPSON_DPI), qualities = model.qualities, mediaTypes = model.paperTypes.map { it.keyword }, language = PageLanguage.ESCPR, edgeMm = EPSON_EDGE_MM,
        )
    }

    /**
     * Printers saved by an older version can carry the note that they only take a private language, although
     * PrintNest speaks it by now. They are brought up to date when they are loaded, so nobody has to add them again.
     */
    fun upgraded(saved: PrinterCapabilities): PrinterCapabilities {
        val private = saved.hostBasedLanguage ?: return saved
        val now = LanguageDetector.fromCommandSets(listOf(private), saved.makeAndModel) as? LanguageGuess.Known ?: return saved
        return of(now.language, saved.makeAndModel, saved.color)
    }
}
