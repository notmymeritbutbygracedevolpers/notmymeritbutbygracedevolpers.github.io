package app.printnest.core.design

/** A ready look for letters: their colours, their line and what lies around them. The typeface and the size stay as they are. */
class TextStyle(val label: String, val colors: List<Int>, val direction: Float = 90f, val outline: Int = 0, val outlineWidth: Float = 0f, val effect: TextEffect = TextEffect.NONE, val effectColor: Int = 0) {
    fun on(look: TextLook): TextLook = look.copy(paint = Paint(colors, direction), outline = outline, outlineWidth = outlineWidth, effect = effect, effectColor = effectColor, shade = 0)

    fun isOn(look: TextLook): Boolean = look.paint.colors == colors && look.outline == outline && look.effect == effect && look.effectColor == effectColor
}

object TextStyles {
    private fun c(vararg hex: Long) = hex.map { Tint.of(it) }
    private val DARK = Tint.of(0x1A0A05)

    val GOLD = c(0xFFF6D0, 0xEFC04F, 0xFFF3BF, 0xC98B1B)
    private val DEEP_GOLD = c(0x8A5A0C, 0xE9BE57, 0xFFF0B8, 0xB57A12, 0x7A4C08)
    private val SILVER = c(0xFFFFFF, 0xB9C0C9, 0xF4F6F8, 0x858E99)
    private val ROSE = c(0xFFE8DE, 0xD99A86, 0xFFE3D8, 0xA8624E)

    val ALL: List<TextStyle> = listOf(
        TextStyle("Black", c(0x111114)), TextStyle("White", c(0xFFFFFF), effect = TextEffect.SHADOW, effectColor = Tint.BLACK),
        TextStyle("Gold", GOLD, effect = TextEffect.SHADOW, effectColor = DARK), TextStyle("Gold with a rim", GOLD, outline = Tint.of(0x5A3208), outlineWidth = 0.035f, effect = TextEffect.SHADOW, effectColor = DARK),
        TextStyle("Deep gold", DEEP_GOLD, outline = Tint.WHITE, outlineWidth = 0.05f, effect = TextEffect.SHADOW, effectColor = Tint.of(0x2A1604)), TextStyle("Raised gold", c(0xFFF3BF, 0xEFC04F), effect = TextEffect.LIFT, effectColor = Tint.of(0x8A5A0C)),
        TextStyle("Silver", SILVER, effect = TextEffect.SHADOW, effectColor = Tint.of(0x0B1220)), TextStyle("Rose gold", ROSE, outline = Tint.of(0x5C2A1E), outlineWidth = 0.03f, effect = TextEffect.SHADOW, effectColor = Tint.of(0x2A0E08)),
        TextStyle("Maroon", c(0xB3122F, 0xE03A4E, 0x8A0A22), outline = Tint.WHITE, outlineWidth = 0.05f, effect = TextEffect.SHADOW, effectColor = Tint.of(0x3A0A12)), TextStyle("Royal blue", c(0x0B2E6B, 0x2F6FD0, 0x0B2E6B), outline = Tint.WHITE, outlineWidth = 0.05f, effect = TextEffect.SHADOW, effectColor = Tint.of(0x0A1830)),
        TextStyle("Purple", c(0x5A1A7A, 0xB23BB8, 0x4A1268), outline = Tint.WHITE, outlineWidth = 0.05f, effect = TextEffect.SHADOW, effectColor = Tint.of(0x22082E)), TextStyle("Green", c(0x0E4D2A, 0x3E9A57, 0x0E4D2A), outline = Tint.WHITE, outlineWidth = 0.05f, effect = TextEffect.SHADOW, effectColor = Tint.of(0x08200F)),
        TextStyle("Red and white", c(0xE4002B), outline = Tint.WHITE, outlineWidth = 0.06f, effect = TextEffect.DOUBLE, effectColor = Tint.of(0x7A0018)), TextStyle("White and red", c(0xFFFFFF), outline = Tint.of(0xC2182F), outlineWidth = 0.06f, effect = TextEffect.SHADOW, effectColor = Tint.of(0x2A0408)),
        TextStyle("White and black", c(0xFFFFFF), outline = Tint.BLACK, outlineWidth = 0.05f), TextStyle("Yellow and black", c(0xFFE600), outline = Tint.BLACK, outlineWidth = 0.05f), TextStyle("Light around", c(0x14213D), effect = TextEffect.GLOW, effectColor = Tint.WHITE),
        TextStyle("Blue glow", c(0xFFFFFF), effect = TextEffect.GLOW, effectColor = Tint.of(0x1E88FF)), TextStyle("Golden glow", c(0xFFFDF0), effect = TextEffect.GLOW, effectColor = Tint.of(0xFFB300)), TextStyle("Raised red", c(0xF44336), effect = TextEffect.LIFT, effectColor = Tint.of(0x7F1410)),
        TextStyle("Raised blue", c(0x42A5F5), effect = TextEffect.LIFT, effectColor = Tint.of(0x0D3C75)), TextStyle("Evening", c(0xFF512F, 0xF09819, 0xFFD194), 0f, effect = TextEffect.SHADOW, effectColor = Tint.of(0x2B0A05)), TextStyle("Sea", c(0x00C6FF, 0x0072FF), 0f, outline = Tint.WHITE, outlineWidth = 0.04f, effect = TextEffect.SHADOW, effectColor = Tint.of(0x04264F)),
        TextStyle("Rainbow", c(0xE4002B, 0xF7B801, 0x1B9E4B, 0x0077B6, 0x7B2CBF), 0f), TextStyle("Grey", c(0x6B7280, 0x374151)),
    )
}
