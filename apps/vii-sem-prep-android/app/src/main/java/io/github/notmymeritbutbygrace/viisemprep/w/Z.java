package io.github.notmymeritbutbygrace.viisemprep.w;

/** Tap-zone fractions. They must match the layout weights in res/layout/w_*.xml. */
public final class Z {
    // w_rows_split.xml (Panic meter): top 54 | 3 rows x 12 | footer 10; rows split 42 (open) / 58 (tick)
    public static final float PANIC_TOP = 0.54f, PANIC_ROW = 0.12f, PANIC_SPLIT = 0.42f;
    // w_rows_full.xml (Today): top 34 | 3 rows x 20 | bottom 6
    public static final float TODAY_TOP = 0.34f, TODAY_ROW = 0.20f;
    // w_buttons.xml (PYQ, Flashcard): body 74 | buttons 26, split 50 / 50
    public static final float BTN_TOP = 0.74f;
    // w_focus.xml: top 34 | chronometer 32 | buttons 34, split in thirds
    public static final float FOCUS_A = 0.34f, FOCUS_B = 0.66f;

    // Subject colours
    public static final int CHN = Gfx.col("#14B8A6"), NR = Gfx.col("#818CF8"), OBG = Gfx.col("#F472B6"), ANY = Gfx.col("#A78BFA");
    public static final int CHN_D = Gfx.col("#0F766E"), NR_D = Gfx.col("#4338CA"), OBG_D = Gfx.col("#BE185D"), ANY_D = Gfx.col("#6D28D9");

    public static int subj(String s) { return "CHN".equals(s) ? CHN : "NR".equals(s) ? NR : "OBG".equals(s) ? OBG : ANY; }
    public static int subjDeep(String s) { return "CHN".equals(s) ? CHN_D : "NR".equals(s) ? NR_D : "OBG".equals(s) ? OBG_D : ANY_D; }

    private Z() {}
}
