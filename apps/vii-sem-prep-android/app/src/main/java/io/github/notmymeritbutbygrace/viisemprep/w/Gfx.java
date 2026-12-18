package io.github.notmymeritbutbygrace.viisemprep.w;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;

import java.util.ArrayList;
import java.util.List;

/** Small drawing kit shared by all widget renderers. All sizes passed in are dp; u = px per dp. */
public final class Gfx {
    public static Typeface REG = Typeface.DEFAULT, MED = Typeface.DEFAULT, SEMI = Typeface.DEFAULT_BOLD,
            BOLD = Typeface.DEFAULT_BOLD, BLACK = Typeface.DEFAULT_BOLD;

    public final Canvas c;
    public final float u, W, H;      // W, H in px
    public final float w, h;         // in dp
    public final boolean night;

    public Gfx(Canvas c, float u, float wPx, float hPx, boolean night) {
        this.c = c; this.u = u; this.W = wPx; this.H = hPx; this.w = wPx / u; this.h = hPx / u; this.night = night;
    }

    public float d(float dp) { return dp * u; }

    public static int a(int color, float alpha) {
        return Color.argb(Math.round(Color.alpha(color) * alpha), Color.red(color), Color.green(color), Color.blue(color));
    }

    public static int mix(int c1, int c2, float t) {
        return Color.argb(Math.round(Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * t),
                Math.round(Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t),
                Math.round(Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t),
                Math.round(Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t));
    }

    public static int col(String hex) { return Color.parseColor(hex); }

    /* ---------------------------------------------------------------- paints */
    public Paint fill(int color) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(color); p.setStyle(Paint.Style.FILL); return p; }

    public Paint stroke(int color, float wDp) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(color); p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(d(wDp)); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); return p;
    }

    public TextPaint text(float sizeDp, int color, Typeface tf) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG); p.setColor(color); p.setTextSize(d(sizeDp)); p.setTypeface(tf); return p;
    }

    public Paint lin(float x0, float y0, float x1, float y1, int c0, int c1) {
        Paint p = fill(Color.WHITE); p.setShader(new LinearGradient(x0, y0, x1, y1, c0, c1, Shader.TileMode.CLAMP)); return p;
    }

    public Paint lin3(float x0, float y0, float x1, float y1, int c0, int c1, int c2) {
        Paint p = fill(Color.WHITE);
        p.setShader(new LinearGradient(x0, y0, x1, y1, new int[]{c0, c1, c2}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP)); return p;
    }

    public Paint radial(float cx, float cy, float r, int c0, int c1) {
        Paint p = fill(Color.WHITE); p.setShader(new RadialGradient(cx, cy, r, c0, c1, Shader.TileMode.CLAMP)); return p;
    }

    /* ---------------------------------------------------------------- shapes (px) */
    public void rr(float l, float t, float r, float b, float radDp, Paint p) { c.drawRoundRect(new RectF(l, t, r, b), d(radDp), d(radDp), p); }

    /** The widget card: rounded rect over the whole bitmap. */
    public void card(int top, int bottom, float radDp) {
        rr(0, 0, W, H, radDp, lin(0, 0, W * 0.35f, H, top, bottom));
        Path clip = new Path();
        clip.addRoundRect(new RectF(0, 0, W, H), d(radDp), d(radDp), Path.Direction.CW);
        c.save();
        c.clipPath(clip);
    }

    public void glow(float cx, float cy, float rPx, int color) { c.drawCircle(cx, cy, rPx, radial(cx, cy, rPx, color, a(color, 0f))); }

    public void check(float cx, float cy, float sizePx, int color, float wDp) {
        Path p = new Path();
        p.moveTo(cx - sizePx * 0.42f, cy + sizePx * 0.02f);
        p.lineTo(cx - sizePx * 0.12f, cy + sizePx * 0.32f);
        p.lineTo(cx + sizePx * 0.45f, cy - sizePx * 0.30f);
        c.drawPath(p, stroke(color, wDp));
    }

    public void chevron(float cx, float cy, float sizePx, int color, float wDp) {
        Path p = new Path();
        p.moveTo(cx - sizePx * 0.18f, cy - sizePx * 0.38f);
        p.lineTo(cx + sizePx * 0.22f, cy);
        p.lineTo(cx - sizePx * 0.18f, cy + sizePx * 0.38f);
        c.drawPath(p, stroke(color, wDp));
    }

    public void star(float cx, float cy, float rPx, int color) {
        Path p = new Path();
        for (int i = 0; i < 10; i++) {
            double ang = Math.PI / 2 + i * Math.PI / 5;
            float rr = i % 2 == 0 ? rPx : rPx * 0.45f;
            float x = cx + (float) (Math.cos(ang) * rr), y = cy - (float) (Math.sin(ang) * rr);
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        c.drawPath(p, fill(color));
    }

    /** A flame glyph centred on (cx, cy), height hPx. */
    public void flame(float cx, float cy, float hPx, int outer, int inner) {
        float w = hPx * 0.78f, top = cy - hPx / 2, bot = cy + hPx / 2;
        Path p = new Path();
        p.moveTo(cx, top);
        p.cubicTo(cx + w * 0.15f, top + hPx * 0.25f, cx + w * 0.55f, top + hPx * 0.35f, cx + w * 0.5f, cy + hPx * 0.12f);
        p.cubicTo(cx + w * 0.5f, bot - hPx * 0.05f, cx + w * 0.2f, bot, cx, bot);
        p.cubicTo(cx - w * 0.2f, bot, cx - w * 0.5f, bot - hPx * 0.05f, cx - w * 0.5f, cy + hPx * 0.12f);
        p.cubicTo(cx - w * 0.5f, cy - hPx * 0.08f, cx - w * 0.25f, cy - hPx * 0.12f, cx - w * 0.18f, cy - hPx * 0.28f);
        p.cubicTo(cx - w * 0.05f, cy - hPx * 0.12f, cx + w * 0.02f, cy - hPx * 0.2f, cx, top);
        p.close();
        c.drawPath(p, fill(outer));
        Path q = new Path();
        float t2 = cy + hPx * 0.02f;
        q.moveTo(cx, t2);
        q.cubicTo(cx + w * 0.3f, cy + hPx * 0.2f, cx + w * 0.28f, bot - hPx * 0.05f, cx, bot - hPx * 0.04f);
        q.cubicTo(cx - w * 0.28f, bot - hPx * 0.05f, cx - w * 0.3f, cy + hPx * 0.22f, cx, t2);
        q.close();
        c.drawPath(q, fill(inner));
    }

    /** Ring progress: track + arc from 12 o'clock. */
    public void ring(float cx, float cy, float rPx, float wDp, float frac, int track, int color) {
        RectF r = new RectF(cx - rPx, cy - rPx, cx + rPx, cy + rPx);
        c.drawCircle(cx, cy, rPx, stroke(track, wDp));
        if (frac > 0.001f) c.drawArc(r, -90, 360 * Math.min(1f, frac), false, stroke(color, wDp));
    }

    /* ---------------------------------------------------------------- text */
    public float lineH(TextPaint p) { Paint.FontMetrics f = p.getFontMetrics(); return f.descent - f.ascent; }

    public float asc(TextPaint p) { return -p.getFontMetrics().ascent; }

    /** Cap height approximation (for optical vertical centring). */
    public float cap(TextPaint p) { return p.getTextSize() * 0.72f; }

    public String ellip(String s, TextPaint p, float maxW) {
        if (s == null) return "";
        if (p.measureText(s) <= maxW) return s;
        String e = "…";
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (p.measureText(s.substring(0, mid).trim() + e) <= maxW) lo = mid; else hi = mid - 1;
        }
        return lo <= 0 ? e : s.substring(0, lo).trim() + e;
    }

    /** Draws s at baseline y; returns width drawn. */
    public float t(String s, float x, float y, TextPaint p) { c.drawText(s, x, y, p); return p.measureText(s); }

    public float tR(String s, float xRight, float y, TextPaint p) { float w = p.measureText(s); c.drawText(s, xRight - w, y, p); return w; }

    public float tC(String s, float cx, float y, TextPaint p) { float w = p.measureText(s); c.drawText(s, cx - w / 2, y, p); return w; }

    public float tFit(String s, float x, float y, float maxW, TextPaint p) { String e = ellip(s, p, maxW); c.drawText(e, x, y, p); return p.measureText(e); }

    /** Shrinks the paint's size (down to minDp) until s fits maxW. */
    public void fitSize(String s, TextPaint p, float maxW, float minDp) {
        while (p.measureText(s) > maxW && p.getTextSize() > d(minDp)) p.setTextSize(p.getTextSize() - d(1));
    }

    public List<String> wrap(String s, TextPaint p, float maxW, int maxLines) {
        List<String> out = new ArrayList<>();
        if (s == null || maxLines <= 0) return out;
        String[] words = s.trim().split("\\s+");
        StringBuilder cur = new StringBuilder();
        int i = 0;
        for (; i < words.length; i++) {
            String w = words[i];
            String trial = cur.length() == 0 ? w : cur + " " + w;
            if (p.measureText(trial) <= maxW) { cur.setLength(0); cur.append(trial); continue; }
            if (cur.length() == 0) { out.add(ellip(w, p, maxW)); cur.setLength(0); }
            else { out.add(cur.toString()); cur.setLength(0); cur.append(w); }
            if (out.size() == maxLines) { break; }
        }
        if (out.size() < maxLines && cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); i = words.length; }
        if (i < words.length || cur.length() > 0) { // more text left: ellipsize last line
            StringBuilder rest = new StringBuilder(out.isEmpty() ? "" : out.remove(out.size() - 1));
            for (int k = i; k < words.length; k++) rest.append(' ').append(words[k]);
            out.add(ellip(rest.toString().trim() + " ", p, maxW).replace(" …", "…"));
        }
        return out;
    }

    /** Draws wrapped lines from top y (px); returns the y after the block. */
    public float para(List<String> lines, float x, float top, TextPaint p, float lineGapDp) {
        float lh = lineH(p) + d(lineGapDp), y = top + asc(p);
        for (String l : lines) { c.drawText(l, x, y, p); y += lh; }
        return top + lines.size() * lh - d(lineGapDp);
    }

    public void strike(float x, float y, float w, TextPaint p, int color) {
        float yy = y - p.getTextSize() * 0.3f;
        Paint s = stroke(color, 1.4f); s.setStrokeCap(Paint.Cap.BUTT);
        c.drawLine(x, yy, x + w, yy, s);
    }

    /** Pill-shaped button. filled: solid bg; else outlined. Label centred. */
    public void button(RectF r, String label, int bg, int fg, boolean filled, float textDp, boolean chevron) {
        float rad = r.height() / 2 / u;
        if (filled) rr(r.left, r.top, r.right, r.bottom, rad, fill(bg));
        else rr(r.left + d(0.75f), r.top + d(0.75f), r.right - d(0.75f), r.bottom - d(0.75f), rad, stroke(bg, 1.5f));
        TextPaint p = text(textDp, fg, SEMI);
        fitSize(label, p, r.width() - d(chevron ? 34 : 18), 10);
        float tw = p.measureText(label), cw = chevron ? d(12) : 0;
        float x = r.centerX() - (tw + cw) / 2, y = r.centerY() + cap(p) / 2;
        c.drawText(label, x, y, p);
        if (chevron) chevron(x + tw + d(9), r.centerY(), d(11), fg, 2f);
    }
}
