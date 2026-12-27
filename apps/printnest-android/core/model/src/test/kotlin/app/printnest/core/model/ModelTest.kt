package app.printnest.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRangeTest {
    private fun ok(text: String, count: Int = 10) = (PageRange.parse(text, count) as PageRangeResult.Valid).pages
    private fun bad(text: String, count: Int = 10) = (PageRange.parse(text, count) as PageRangeResult.Invalid).reason

    @Test fun blankMeansEveryPage() = assertEquals(listOf(0, 1, 2), ok("  ", 3))
    @Test fun mixedRangesKeepTheirOrder() = assertEquals(listOf(4, 0, 1, 2), ok("5, 1-3"))
    @Test fun openEnds() {
        assertEquals(listOf(7, 8, 9), ok("8-"))
        assertEquals(listOf(0, 1), ok("-2"))
    }
    @Test fun enDashFromPhoneKeyboards() = assertEquals(listOf(0, 1, 2), ok("1\u20133"))
    @Test fun rejectsBadInput() {
        assertEquals(PageRangeResult.Reason.NOT_A_NUMBER, bad("a"))
        assertEquals(PageRangeResult.Reason.NOT_A_NUMBER, bad("-"))
        assertEquals(PageRangeResult.Reason.NOT_A_NUMBER, bad("1.5"))
        assertEquals(PageRangeResult.Reason.ZERO_OR_NEGATIVE, bad("0"))
        assertEquals(PageRangeResult.Reason.BEYOND_LAST_PAGE, bad("3-11"))
        assertEquals(PageRangeResult.Reason.REVERSED, bad("5-2"))
        assertEquals(PageRangeResult.Reason.EMPTY_PART, bad("1,,2"))
        assertEquals(PageRangeResult.Reason.NOT_A_NUMBER, bad("99999999999"))
    }
    @Test fun ippRangesAreAscendingAndJoined() =
        assertEquals(listOf(1..3, 5..5), PageRange.toRanges(listOf(4, 0, 2, 1, 1)))
}

class LayoutEngineTest {
    private val a4 = SizePt(Papers.A4.widthPt, Papers.A4.heightPt)
    private val wide = SizePt(842f, 595f)
    private val noMargins = PrintSettings(margins = Margins.NONE)

    @Test fun samePaperAndNoMarginsIsIdentity() {
        val side = LayoutEngine.layout(listOf(a4), noMargins).single()
        val t = side.placements.single().transform
        assertEquals(1f, t.a, 0.001f)
        assertEquals(0f, t.tx, 0.01f)
        assertFalse(side.isLandscape)
    }

    @Test fun landscapePageTurnsTheSheet() {
        assertTrue(LayoutEngine.layout(listOf(wide), PrintSettings()).single().isLandscape)
        assertFalse(LayoutEngine.layout(listOf(wide), PrintSettings(orientation = Orientation.PORTRAIT)).single().isLandscape)
    }

    @Test fun marginsAreRespected() {
        val side = LayoutEngine.layout(listOf(a4), PrintSettings(margins = Margins.all(10f))).single()
        val p = side.placements.single()
        val left = p.transform.mapX(0f, 0f)
        val right = p.transform.mapX(a4.width, 0f)
        val ten = 10f * POINTS_PER_MM
        assertTrue(left >= ten - 0.01f)
        assertTrue(right <= side.size.width - ten + 0.01f)
    }

    @Test fun twoPortraitPagesGoSideBySideOnLandscape() {
        val side = LayoutEngine.layout(listOf(a4, a4), PrintSettings(pagesPerSheet = 2)).single()
        assertTrue(side.isLandscape)
        assertEquals(2, side.placements.size)
        assertTrue(side.placements[0].clip.right < side.placements[1].clip.left)
        assertEquals(side.placements[0].clip.top, side.placements[1].clip.top, 0.01f)
    }

    @Test fun fillCoversTheCellAndFitStaysInside() {
        val square = SizePt(500f, 500f)
        val fit = LayoutEngine.layout(listOf(square), noMargins).single().placements.single().transform.a * 500f
        val fill = LayoutEngine.layout(listOf(square), noMargins.copy(scaling = Scaling.FILL)).single().placements.single().transform.a * 500f
        assertEquals(a4.width, fit, 0.5f)
        assertEquals(a4.height, fill, 0.5f)
    }

    @Test fun actualSizeNeverScales() {
        val t = LayoutEngine.layout(listOf(SizePt(200f, 100f)), PrintSettings(scaling = Scaling.ACTUAL)).single().placements.single().transform
        assertEquals(1f, t.a, 0f)
    }

    @Test fun rangeFilterAndReverse() {
        val settings = PrintSettings(pageRange = "1-6", pageFilter = PageFilter.EVEN, reverseOrder = true)
        assertEquals(listOf(5, 3, 1), LayoutEngine.selectPages(10, settings))
        assertEquals(emptyList<Int>(), LayoutEngine.selectPages(3, PrintSettings(pageRange = "9")))
    }

    @Test fun nineUpSpillsToSecondSheet() {
        val sides = LayoutEngine.layout(List(10) { a4 }, PrintSettings(pagesPerSheet = 9))
        assertEquals(listOf(9, 1), sides.map { it.placements.size })
    }

    @Test fun rollLengthFollowsContent() {
        val side = LayoutEngine.layout(listOf(SizePt(300f, 900f)), PrintSettings(paper = Papers.ROLL_80)).single()
        assertEquals(Papers.ROLL_80.widthPt, side.size.width, 0.01f)
        assertEquals(side.size.width * 3f, side.size.height, 0.1f)
    }

    @Test fun posterTilesCoverThePage() {
        val sides = LayoutEngine.layout(listOf(a4), PrintSettings(posterGrid = 2))
        assertEquals(4, sides.size)
        val scale = sides[0].placements.single().transform.a
        assertTrue("poster should enlarge", scale > 1.5f)
        // A point near the bottom right of the page must be visible on the last tile.
        val last = sides[3].placements.single()
        val x = last.transform.mapX(a4.width * 0.9f, a4.height * 0.9f)
        val y = last.transform.mapY(a4.width * 0.9f, a4.height * 0.9f)
        assertTrue(x in last.clip.left..last.clip.right && y in last.clip.top..last.clip.bottom)
    }

    @Test fun bookletOrderFoldsCorrectly() {
        assertEquals(listOf(7 to 0, 1 to 6, 5 to 2, 3 to 4), LayoutEngine.bookletOrder(8))
        val sides = LayoutEngine.layout(List(5) { a4 }, PrintSettings(booklet = true))
        assertEquals(4, sides.size)
        assertEquals(listOf(0), sides[0].placements.map { it.pageIndex })
        assertEquals(listOf(1), sides[1].placements.map { it.pageIndex })
    }

    @Test fun copiesKeepDuplexSheetsTogether() {
        assertEquals(listOf(0, 1, 2, null, 0, 1, 2, null), LayoutEngine.expandCopies(3, 2, true, Duplex.LONG_EDGE))
        assertEquals(listOf(0, 1, 0, 1, 2, null, 2, null), LayoutEngine.expandCopies(3, 2, false, Duplex.LONG_EDGE))
        assertEquals(listOf(0, 0, 1, 1), LayoutEngine.expandCopies(2, 2, false, Duplex.NONE))
        assertEquals(listOf(0, 1, 2), LayoutEngine.expandCopies(3, 1, true, Duplex.LONG_EDGE))
    }

    @Test fun affineCompositionMatchesStepByStep() {
        val first = Affine(2f, 0f, 0f, 2f, 5f, 7f)
        val second = Affine(0f, 1f, -1f, 0f, 100f, 0f)
        val both = first.then(second)
        val x1 = first.mapX(3f, 4f)
        val y1 = first.mapY(3f, 4f)
        assertEquals(second.mapX(x1, y1), both.mapX(3f, 4f), 0.001f)
        assertEquals(second.mapY(x1, y1), both.mapY(3f, 4f), 0.001f)
    }
}

class CapabilityResolverTest {
    private val ipp = PrinterEndpoint(ConnectionType.IPP, "10.0.0.5", 631, "ipp/print")
    private val raw = PrinterEndpoint(ConnectionType.RAW_9100, "10.0.0.5", 9100)
    private fun plan(caps: PrinterCapabilities, endpoint: PrinterEndpoint = ipp, settings: PrintSettings = PrintSettings()) =
        CapabilityResolver.resolve(caps, endpoint, settings)

    /** Photo pages, labels and passport photos used to be shrunk into the margins. */
    @Test fun pagesMadeInTheAppKeepTheirSize() {
        val usual = PrintSettings(paper = Papers.LETTER, pagesPerSheet = 4, margins = Margins.DEFAULT, quality = Quality.HIGH)
        val a4 = usual.asMade(SizePt(595f, 842f), listOf(Papers.LETTER, Papers.A4))
        assertEquals(Papers.A4, a4.paper)
        val side = LayoutEngine.layout(listOf(SizePt(595f, 842f)), a4).single()
        assertEquals(1f, side.placements.single().transform.a, 0f)
        assertEquals("sideways pages find their paper too", Papers.A4, usual.asMade(SizePt(842f, 595f), listOf(Papers.A4)).paper)
        val other = usual.asMade(SizePt(595f, 842f), listOf(Papers.LETTER))
        assertEquals("on other paper the page is made to fit", Scaling.FIT, other.scaling)
        assertEquals(1, other.pagesPerSheet)
        val next = a4.withoutPageSetup(usual)
        assertEquals("the next document starts with the usual page setup", usual, next)
    }

    @Test fun pdfWinsOverRaster() {
        val send = plan(PrinterCapabilities(formats = listOf("image/urf", "image/pwg-raster", "application/pdf"))) as OutputPlan.Send
        assertEquals(OutputFormat.PDF, send.format)
    }

    @Test fun pwgUsesAResolutionThePrinterLists() {
        val caps = PrinterCapabilities(formats = listOf("image/pwg-raster"), pwgResolutions = listOf(300, 1200), color = true)
        assertEquals(300, (plan(caps, settings = PrintSettings(quality = Quality.HIGH)) as OutputPlan.Send).dpi)
    }

    @Test fun urfReadsResolutionAndColour() {
        val caps = PrinterCapabilities(formats = listOf("image/urf"), urf = listOf("W8", "RS300-600"), color = true)
        val send = plan(caps, settings = PrintSettings(quality = Quality.HIGH)) as OutputPlan.Send
        assertEquals(600, send.dpi)
        assertFalse("no SRGB24 means grey only", send.color)
    }

    @Test fun unknownLanguageIsNeverSentRawBytes() {
        assertTrue(plan(PrinterCapabilities(), raw) is OutputPlan.NotSupported)
        val blocked = plan(PrinterCapabilities(language = PageLanguage.PCL, hostBasedLanguage = "ZJS"), raw)
        assertTrue((blocked as OutputPlan.NotSupported).error is PrintError.HostBasedPrinter)
    }

    @Test fun optionsFollowThePrinter() {
        val printer = Printer("1", "Mono", endpoint = ipp, capabilities = PrinterCapabilities(papers = listOf(Papers.A4), color = false, duplex = false))
        val options = SupportedOptions.forPrinter(printer, Papers.A4)
        assertFalse(options.color.enabled)
        assertTrue(options.color.reason.isNotBlank())
        val fixed = options.constrain(PrintSettings(paper = Papers.LEGAL, color = ColorMode.COLOR, duplex = Duplex.LONG_EDGE, borderless = true, quality = Quality.HIGH))
        assertEquals(Papers.A4, fixed.paper)
        assertEquals(ColorMode.MONO, fixed.color)
        assertEquals(Duplex.NONE, fixed.duplex)
        assertFalse(fixed.borderless)
        assertEquals(Quality.NORMAL, fixed.quality)
    }
}

class DetectionTest {
    @Test fun readsDeviceId() {
        val id = Ieee1284DeviceId.parse("MFG:Hewlett-Packard;CMD:PJL,PCL5e,POSTSCRIPT;MDL:HP LaserJet 400;CLS:PRINTER;SN:ABC;")
        assertEquals("Hewlett-Packard HP LaserJet 400", id.makeAndModel)
        assertEquals("ABC", id.serial)
        assertEquals(LanguageGuess.Known(PageLanguage.POSTSCRIPT), LanguageDetector.fromCommandSets(id.commandSets))
    }

    @Test fun spotsHostBasedPrinters() {
        assertEquals(LanguageGuess.HostBased("ZJS"), LanguageDetector.fromCommandSets(listOf("ZJS", "PJL")))
        assertEquals(LanguageGuess.HostBased("CAPT"), LanguageDetector.fromCommandSets(listOf("CAPT")))
        assertEquals(LanguageGuess.Unknown, LanguageDetector.fromCommandSets(listOf("PJL")))
        assertEquals("PCL XL alone is not PCL 5", LanguageGuess.Unknown, LanguageDetector.fromCommandSets(listOf("PCLXL")))
        assertEquals(LanguageGuess.Known(PageLanguage.PCL), LanguageDetector.fromCommandSets(listOf("PJL", "PCL")))
    }

    /** The identity string of the printer that the first version refused with "needs its own driver". */
    private val l3150 = "MFG:EPSON;CMD:ESCPL2,BDC,D4,D4PX,ESCPR1;MDL:L3150 Series;CLS:PRINTER;DES:EPSON L3150 Series;CID:EpsonRGB;"

    @Test fun recognisesEpsonInkjets() {
        val id = Ieee1284DeviceId.parse(l3150)
        assertEquals("EPSON L3150 Series", id.makeAndModel)
        assertEquals(LanguageGuess.Known(PageLanguage.ESCPR), LanguageDetector.fromCommandSets(id.commandSets, id.makeAndModel))
        assertEquals("the model list helps when only the old language is reported", LanguageGuess.Known(PageLanguage.ESCPR), LanguageDetector.fromCommandSets(listOf("ESCPL2"), "EPSON L3150 Series"))
        assertEquals("other printers with the old language stay blocked", LanguageGuess.HostBased("ESCPL2"), LanguageDetector.fromCommandSets(listOf("ESCPL2", "BDC"), "EPSON Stylus C41"))
        assertEquals("a name is enough for a printer on the list", LanguageGuess.Known(PageLanguage.ESCPR), LanguageDetector.identify(emptyList(), "EPSON L3150 Series"))
        assertEquals(LanguageGuess.Unknown, LanguageDetector.identify(listOf("PJL"), "Brother HL-1110"))
    }

    @Test fun receiptPrintersAreKnownByWholeWords() {
        val names = mapOf(
            "EPSON TM-T20III" to PageLanguage.ESC_POS, "RP80" to PageLanguage.ESC_POS, "RPP02N" to PageLanguage.ESC_POS, "POS-58" to PageLanguage.ESC_POS, "XP-58IIH" to PageLanguage.ESC_POS, "XP-N160" to null,
            "XP-420B" to PageLanguage.TSPL, "TSC TE200" to PageLanguage.TSPL, "ZDesigner ZD420" to PageLanguage.ZPL, "BlueTooth Printer" to PageLanguage.ESC_POS, "InnerPrinter" to PageLanguage.ESC_POS,
            // None of these may ever get receipt codes.
            "SHARP MX-M264N" to null, "EPSON XP-2100 Series" to null, "HP DeskJet 2130" to null, "Canon PIXMA TS3150" to null, "Ricoh Corp SP 210" to null,
        )
        for ((name, language) in names) assertEquals(name, language, LanguageDetector.guessThermalFromName(name))
    }

    @Test fun knowsWhatTheL3150CanDo() {
        assertEquals(586, EpsonModels.count)
        val caps = DirectCapabilities.of(PageLanguage.ESCPR, "EPSON L3150 Series", color = false)
        assertTrue("it is a colour printer, whatever the caller thinks", caps.color)
        assertTrue(listOf(Papers.A4, Papers.LEGAL, Papers.PHOTO_4X6, Papers.PHOTO_5X7, Papers.ENV_DL).all { it in caps.papers })
        assertFalse(Papers.A3 in caps.papers)
        assertEquals(setOf(Papers.PHOTO_4X6, Papers.PHOTO_L, Papers.PHOTO_WIDE, Papers.POSTCARD).map { it.pwgName }.toSet(), caps.borderlessPapers)
        assertEquals(EpsonPaperType.entries.map { it.keyword }, caps.mediaTypes)
        val printer = Printer("1", "L3150", endpoint = PrinterEndpoint(ConnectionType.USB), capabilities = caps)
        assertFalse("no borderless A4", SupportedOptions.forPrinter(printer, Papers.A4).borderless.enabled)
        assertTrue(SupportedOptions.forPrinter(printer, Papers.PHOTO_4X6).borderless.enabled)
        val narrow = SupportedOptions.forPrinter(printer, Papers.A4).constrain(PrintSettings(margins = Margins.NONE))
        assertEquals("a fitted page stays where the printer can reach", Margins.all(3f), narrow.margins)
        val plan = CapabilityResolver.resolve(caps, printer.endpoint, PrintSettings())
        assertEquals(OutputPlan.Send(OutputFormat.ESCPR, 360, color = true), plan)
        assertEquals("only plain paper on the L3110", listOf(EpsonPaperType.PLAIN, EpsonPaperType.ENVELOPE), EpsonModels.find("L3110 Series")?.paperTypes)
        assertTrue(EpsonModels.find("EPSON ET-M1100 Series")!!.blackOnly)
        assertTrue(Papers.A3 in EpsonModels.find("EPSON L1455 Series")!!.papers)
        val newer = DirectCapabilities.of(PageLanguage.ESCPR, "EPSON L9999 Series", color = null)
        assertTrue("an unknown model gets the common sizes, without borderless", Papers.A4 in newer.papers && newer.borderlessPapers.isEmpty())
    }

    /** Printers that were saved by version 1.0.21 work after the update without adding them again. */
    @Test fun repairsPrintersSavedByTheFirstVersion() {
        val old = PrinterCapabilities(makeAndModel = "EPSON L3150 Series", papers = listOf(Papers.A4), color = true, resolutionsDpi = listOf(300, 600), hostBasedLanguage = "ESCPL2")
        val new = DirectCapabilities.upgraded(old)
        assertNull(new.hostBasedLanguage)
        assertEquals(PageLanguage.ESCPR, new.language)
        assertEquals(listOf(360), new.resolutionsDpi)
        val other = old.copy(makeAndModel = "HP LaserJet 1020", hostBasedLanguage = "ZJS")
        assertEquals("printers that really need another driver stay as they are", other, DirectCapabilities.upgraded(other))
    }

    @Test fun papersForAPaperType() {
        assertEquals(EpsonPaperType.PREMIUM_GLOSSY, EpsonPaperType.of(null, Papers.PHOTO_4X6))
        assertEquals(EpsonPaperType.PLAIN, EpsonPaperType.of(null, Papers.A4))
        assertEquals(EpsonPaperType.ENVELOPE, EpsonPaperType.of(null, Papers.ENV_DL))
        assertEquals("a choice by the user wins", EpsonPaperType.PLAIN, EpsonPaperType.of("stationery", Papers.PHOTO_4X6))
        val l3150 = EpsonModels.find("L3150 Series")!!
        assertEquals(Quality.NORMAL, l3150.quality(EpsonPaperType.PLAIN, Quality.DRAFT))
        assertEquals(Quality.HIGH, l3150.quality(EpsonPaperType.GLOSSY, Quality.HIGH))
        assertEquals("plain paper has one quality on the L3110", Quality.NORMAL, EpsonModels.find("L3110")!!.quality(EpsonPaperType.PLAIN, Quality.HIGH))
    }

    /** The cable has to win: somebody has just plugged it in. */
    @Test fun aCableIsPreferredToTheNetwork() {
        val usb = PrinterEndpoint(ConnectionType.USB, usbVendorId = 0x04B8, usbProductId = 0x1143)
        val both = DiscoveredPrinter("EPSON L3150 Series", "", listOf(PrinterEndpoint(ConnectionType.RAW_9100, "192.168.1.7", 9100), usb))
        assertEquals(usb, both.best)
    }

    @Test fun mergesRecordsForOnePrinter() {
        fun rec(type: ConnectionType, port: Int, name: String = "Office", uuid: String = "") =
            DiscoveredPrinter(name, "", listOf(PrinterEndpoint(type, "192.168.1.9", port, "ipp/print")), uuid = uuid)
        val merged = DiscoveredPrinter.merge(listOf(rec(ConnectionType.RAW_9100, 9100), rec(ConnectionType.IPP, 631, uuid = "u1"), rec(ConnectionType.IPPS, 443, uuid = "u1")))
        assertEquals(1, merged.size)
        assertEquals(ConnectionType.IPP, merged.single().best.type)
        val queues = DiscoveredPrinter.merge(listOf(rec(ConnectionType.IPP, 631, "A", "u1"), rec(ConnectionType.IPP, 631, "B", "u2").copy(endpoints = listOf(PrinterEndpoint(ConnectionType.IPP, "192.168.1.9", 631, "printers/b")))))
        assertEquals("two queues on one print server stay apart", 2, queues.size)
        val renamed = DiscoveredPrinter.merge(listOf(rec(ConnectionType.RAW_9100, 9100), rec(ConnectionType.RAW_9100, 9100, "Office (2)")))
        assertEquals("an old and a new name of one printer", "Office", renamed.single().name)
    }

    @Test fun jobStatesOnlyMoveForward() {
        assertTrue(JobState.QUEUED.canMoveTo(JobState.PREPARING))
        assertFalse(JobState.PRINTED.canMoveTo(JobState.PRINTING))
        assertFalse(JobState.QUEUED.canMoveTo(JobState.PRINTED))
        assertTrue(JobState.FAILED.canMoveTo(JobState.QUEUED))
    }

    @Test fun paperNames() {
        assertEquals("a4", Papers.fromPwgName("iso_a4_210x297mm")?.id)
        assertEquals("letter", Papers.fromPwgName("na_letter_8.5x11in")?.id)
        assertEquals("4x6", Papers.fromPwgName("na_index-4x6_4x6in")?.id)
        val odd = Papers.fromPwgName("om_card_54x86mm")
        assertNotNull(odd)
        assertEquals(54f, odd!!.widthMm, 0f)
        assertNull(Papers.fromPwgName("auto"))
        assertNull(Papers.fromPwgName("iso_a4_0x0mm"))
        val custom = Papers.custom(80f, 120.5f)
        assertTrue(Papers.byId(custom.id)!!.sameSizeAs(custom, 0.1f))
        assertEquals(Papers.LETTER, Papers.defaultFor("us"))
        assertEquals(Papers.A4, Papers.defaultFor("IN"))
    }
}
