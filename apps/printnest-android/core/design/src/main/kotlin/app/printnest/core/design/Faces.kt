package app.printnest.core.design

/** The typefaces that come with the app. [up] and [down] are how far letters reach above and below their line, in parts of the size. */
enum class Face(val file: String, val label: String, val family: String, val up: Float, val down: Float, val malayalam: Boolean = false) {
    INTER("inter_regular", "Inter", "Inter", 0.969f, 0.241f),
    INTER_BOLD("inter_bold", "Inter Bold", "Inter", 0.969f, 0.241f),
    MONTSERRAT("montserrat_semibold", "Montserrat", "Montserrat", 0.968f, 0.251f),
    OSWALD("oswald_semibold", "Oswald", "Oswald", 1.193f, 0.289f),
    PLAYFAIR("playfair_bold", "Playfair", "Playfair Display", 1.082f, 0.251f),
    CINZEL("cinzel_bold", "Cinzel", "Cinzel", 0.976f, 0.372f),
    VIBES("great_vibes", "Great Vibes", "Great Vibes", 0.851f, 0.401f),
    DANCING("dancing_script_bold", "Dancing Script", "Dancing Script", 0.92f, 0.28f),
    MANJARI("manjari_regular", "\u0D2E\u0D1E\u0D4D\u0D1C\u0D30\u0D3F Manjari", "Manjari", 0.80f, 0.40f, true),
    MANJARI_BOLD("manjari_bold", "\u0D2E\u0D1E\u0D4D\u0D1C\u0D30\u0D3F Manjari Bold", "Manjari", 0.80f, 0.44f, true),
    CHILANKA("chilanka", "\u0D1A\u0D3F\u0D32\u0D19\u0D4D\u0D15 Chilanka", "Chilanka", 0.80f, 0.40f, true),
    GAYATHRI("gayathri_bold", "\u0D17\u0D3E\u0D2F\u0D24\u0D4D\u0D30\u0D3F Gayathri", "Gayathri", 0.80f, 0.48f, true),
    BALOO("baloo_chettan_bold", "\u0D2C\u0D3E\u0D32\u0D41 Baloo Chettan", "Baloo Chettan 2", 1.0f, 0.392f, true),
    ANEK("anek_malayalam_extrabold", "\u0D05\u0D28\u0D47\u0D15\u0D4D Anek", "Anek Malayalam", 1.0f, 0.415f, true),
    NOTO_SERIF("noto_serif_malayalam_bold", "\u0D28\u0D4B\u0D1F\u0D4D\u0D1F\u0D4B Noto Serif", "Noto Serif Malayalam", 0.864f, 0.383f, true),
    ;

    /** Malayalam letters need a typeface that has them. Each Latin one has a partner that suits it. */
    fun forText(text: String): Face = if (malayalam || text.none { it in '\u0D00'..'\u0D7F' }) this else when (this) {
        INTER -> MANJARI
        PLAYFAIR, CINZEL -> NOTO_SERIF
        VIBES, DANCING -> CHILANKA
        OSWALD -> ANEK
        else -> MANJARI_BOLD
    }

    val weight: Int get() = when (this) {
        INTER, MANJARI, CHILANKA, VIBES -> 400
        MONTSERRAT, OSWALD -> 600
        ANEK -> 800
        else -> 700
    }
}
