// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 PonyDroidOS
package org.ponydroidos.look;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;

/**
 * K11a: the parts the "Flipped" theme is drawn with, the look of our website: glossy keys, words stretched to fill a
 * box, a strip of vertical Japanese and the pony in the grass. Every bright part is the accent colour. Sizes are pixels.
 * There are three identical copies: PonyLook, SystemUI and Settings, because those can't share code.
 */
public final class Flip {
    public static final int INK = 0xFF17181A;
    public static final int CAP = 0, STEEL = 1, BLACK = 2, WELL = 3, INKED = 4;
    private static final float[] SHINE = {0, .48f, .5f, 1};

    /** The accent, its shine, its shadow, its outline, the text colour that reads on it, and the accent light enough to read on black. */
    public final int accent, hi, lo, edge, on, glow;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF r = new RectF(); private final Rect b = new Rect();

    /** Mixes all colours from the accent. */
    public Flip(int accent) {
        this.accent = accent | 0xFF000000; hi = mix(accent, 0xFFFFFFFF, .72f); lo = mix(accent, 0xFF000000, .28f); edge = mix(accent, 0xFF000000, .68f);
        int light = (Color.red(accent) * 299 + Color.green(accent) * 587 + Color.blue(accent) * 114) / 1000; on = light > 120 ? INK : 0xFFFFFFFF; glow = light > 100 ? this.accent : mix(accent, 0xFFFFFFFF, .45f);
    }
    /** Something between two colours; 0 is the first, 1 the second. */
    public static int mix(int a, int b, float f) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * f), Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * f), Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }

    // ---- type

    private static Typeface sBold;
    /** Droid Sans Bold, the website's font. */
    public static Typeface bold() {
        if (sBold == null) { File f = new File("/system/fonts/DroidSans-Bold.ttf"); try { sBold = f.exists() ? Typeface.createFromFile(f) : Typeface.DEFAULT_BOLD; } catch (RuntimeException e) { sBold = Typeface.DEFAULT_BOLD; } }
        return sBold;
    }
    /** A word stretched to fill a box exactly; short words stop at most times their height-true width. */
    public void wide(Canvas c, String s, float x, float y, float w, float h, float most, int colour) {
        if (s == null || s.isEmpty()) return;
        t.setTypeface(bold()); t.setTextSize(400); t.setTextAlign(Paint.Align.LEFT); t.setTextScaleX(1); t.setFakeBoldText(false); t.setColor(colour); t.getTextBounds(s, 0, s.length(), b);
        if (b.width() <= 0 || b.height() <= 0) return;
        float sy = h / b.height(), sx = Math.min(w / b.width(), sy * most); Path q = new Path(); t.getTextPath(s, 0, s.length(), 0, 0, q);
        Matrix m = new Matrix(); m.setTranslate(-b.left, -b.top); m.postScale(sx, sy); m.postTranslate(x, y); q.transform(m); c.drawPath(q, t);
    }
    /** Japanese signs under each other on a strip, repeated down to its end. */
    public void strip(Canvas c, String s, float l, float top, float w, float bottom, float size, int bg, int colour) {
        p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(bg); c.drawRect(l, top, l + w, bottom, p);
        t.setTypeface(Typeface.DEFAULT); t.setFakeBoldText(true); t.setTextScaleX(1); t.setTextSize(size); t.setTextAlign(Paint.Align.CENTER); t.setColor(colour);
        c.save(); c.clipRect(l, top, l + w, bottom); float x = l + w / 2;
        for (int i = 0; top + i * size * 1.08f < bottom; i++) {
            String ch = s.substring(i % s.length(), i % s.length() + 1); float y = top + size + i * size * 1.08f;
            if (ch.equals("ー")) { c.save(); c.rotate(90, x, y - size * .38f); c.drawText(ch, x, y, t); c.restore(); } else c.drawText(ch, x, y, t);
        }
        c.restore(); t.setFakeBoldText(false);
    }
    /** Today the way a Japanese wall calendar writes it, e.g. 水曜日★十二月二十三日★. */
    public static String day() {
        Calendar k = Calendar.getInstance();
        return "日月火水木金土".charAt(k.get(Calendar.DAY_OF_WEEK) - 1) + "曜日★" + number(k.get(Calendar.MONTH) + 1) + "月" + number(k.get(Calendar.DAY_OF_MONTH)) + "日★";
    }
    /** 1 to 31 in Japanese signs. */
    static String number(int n) { String d = "〇一二三四五六七八九"; return (n >= 20 ? d.substring(n / 10, n / 10 + 1) : "") + (n >= 10 ? "十" : "") + (n % 10 > 0 ? d.substring(n % 10, n % 10 + 1) : ""); }
    /** A line of text in a box whose middle is y. */
    public float line(Canvas c, String s, float x, float y, float size, float room, boolean fat, int align, int colour) {
        android.text.TextPaint q = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG); q.setTypeface(fat ? bold() : Typeface.DEFAULT); q.setTextSize(size); q.setColor(colour);
        String z = android.text.TextUtils.ellipsize(s, q, Math.max(0, room), android.text.TextUtils.TruncateAt.END).toString(); float w = q.measureText(z);
        c.drawText(z, align == 0 ? x : align == 1 ? x - w / 2 : x - w, y - (q.ascent() + q.descent()) / 2, q); return w;
    }

    // ---- keys

    /** The colours of a surface from top to bottom. */
    private int[] shine(int kind) {
        switch (kind) {
            case CAP: return new int[]{hi, mix(accent, 0xFFFFFFFF, .22f), accent, mix(accent, 0xFF000000, .1f)};
            case STEEL: return new int[]{0xFFFFFFFF, 0xFFDCDEE0, 0xFFC3C6C9, 0xFFD9DBDD};
            case WELL: return new int[]{0xFF000000, 0xFF141516, 0xFF151617, 0xFF2A2C2F};
            case INKED: return new int[]{INK, INK, INK, INK};
            default: return new int[]{0xFF4C4F53, 0xFF2C2E31, 0xFF17181A, 0xFF26282A};
        }
    }
    /** A flat box with that shine, e.g. the bar at the bottom. */
    public void fill(Canvas c, int kind, float l, float top, float rr, float bottom, float rad) {
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF000000); p.setShader(new LinearGradient(0, top, 0, Math.max(top + 1, bottom), shine(kind), SHINE, Shader.TileMode.CLAMP));
        r.set(l, top, rr, bottom); c.drawRoundRect(r, rad, rad, p); p.setShader(null);
    }
    /** A plain round box. */
    private void flat(Canvas c, int colour, float l, float top, float rr, float bottom, float rad) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(colour); r.set(l, top, rr, bottom); c.drawRoundRect(r, rad, rad, p); }
    /** A key that looks as if it could be pressed: shadow, outline, shine. u = how large a design pixel is. */
    public void key(Canvas c, int kind, float l, float top, float rr, float bottom, float rad, float u) {
        int line = kind == CAP ? edge : kind == STEEL ? 0xFF55585C : 0xFF000000, up = kind == CAP ? hi : kind == STEEL ? 0xFFFFFFFF : 0xFF6B6F74, down = kind == CAP ? lo : kind == STEEL ? 0xFF8F9397 : 0xFF000000;
        flat(c, 0x30000000, l - 2.5f * u, top + u, rr + 2.5f * u, bottom + 5 * u, rad + 3 * u); flat(c, 0x30000000, l - u, top + u, rr + u, bottom + 3 * u, rad + 2 * u);
        flat(c, line, l - 1.5f * u, top - 1.5f * u, rr + 1.5f * u, bottom + 1.5f * u, rad + 1.5f * u);
        flat(c, down, l, top, rr, bottom, rad); flat(c, up, l, top, rr, bottom - 3 * u, rad); fill(c, kind, l, top + 2 * u, rr, bottom - 3 * u, rad);
    }
    /** The accent frame around what the d-pad is on. */
    public void frame(Canvas c, float l, float top, float rr, float bottom, float rad, float u) {
        p.setShader(null); p.setStyle(Paint.Style.STROKE); r.set(l, top, rr, bottom);
        p.setStrokeWidth(8 * u); p.setColor(0x80000000); c.drawRoundRect(r, rad, rad, p); p.setStrokeWidth(5 * u); p.setColor(accent); c.drawRoundRect(r, rad, rad, p); p.setStyle(Paint.Style.FILL);
    }
    /** A long hole for a slider: a rim of steel or black around a dark inside. */
    public void well(Canvas c, float l, float top, float rr, float bottom, float rad) { flat(c, 0xFF000000, l, top, rr, bottom, rad); fill(c, WELL, l + 1, top + 2, rr - 1, bottom - 1, rad - 1); }
    /** The bar at the bottom of every screen: pairs of a key and what it does. */
    public void keys(Canvas c, float w, float top, float bottom, float u, String... kv) {
        fill(c, BLACK, 0, top, w, bottom, 0); flat(c, 0xFF6B6F74, 0, top, w, top + Math.max(1, u), 0);
        float x = 14 * u, mid = (top + bottom) / 2, size = 20 * u; t.setTextScaleX(1);
        for (int i = 0; i + 1 < kv.length; i += 2) {
            t.setTypeface(bold()); t.setTextSize(size); float kw = Math.max(34 * u, t.measureText(kv[i]) + 20 * u);
            key(c, CAP, x, mid - 16 * u, x + kw, mid + 15 * u, 6 * u, u); line(c, kv[i], x + kw / 2, mid, size, kw, true, 1, on); x += kw + 9 * u;
            x += line(c, kv[i + 1], x, mid, size, w - x - 4 * u, false, 0, 0xFFFFFFFF) + 22 * u;
        }
    }

    // ---- the pony in the grass

    /** Coffixinie's drawing of Jecka's character as an outline (potrace, 1/10 units, y up). */
    private static final String PONY = "M3942 17371 c-17 -10 -18 -10 178 -46 304 -56 456 -114 635 -241 56 -39 105 -84 93 -84 -3 0 -35 13 -70 30 -158 71 -337 97 -569 81 -403 -26 -746 -172 -1184 -504 l-100 -76 -135 133 c-153 150 -191 180 -219 171 -45 -14 -168 -440 -237 -825 l-29 -155 -260 -264 c-143 -144 -287 -282 -320 -306 -123 -87 -258 -121 -443 -112 -109 5 -113 5 -98 -12 9 -10 34 -26 56 -36 22 -10 40 -22 40 -28 0 -18 -218 -1 -290 22 -115 37 -230 144 -276 255 -11 25 -22 46 -26 46 -5 0 -8 -30 -8 -67 1 -225 118 -432 295 -524 106 -55 190 -74 327 -74 65 0 118 -2 118 -4 0 -2 -15 -53 -34 -115 -71 -234 -187 -681 -216 -833 -12 -65 -25 -124 -29 -132 -15 -31 -231 -94 -486 -142 -136 -25 -198 -32 -311 -33 -78 0 -140 -4 -138 -8 7 -10 209 -75 309 -98 123 -29 314 -41 460 -30 66 5 120 8 121 7 1 -1 -4 -60 -11 -132 -69 -663 -67 -1461 6 -1884 68 -399 206 -758 380 -988 21 -29 39 -58 39 -65 0 -29 -162 -304 -220 -373 -83 -101 -167 -237 -260 -421 -184 -365 -259 -751 -219 -1135 13 -131 44 -277 75 -353 13 -32 35 -106 49 -165 107 -445 295 -787 564 -1026 111 -99 321 -246 321 -226 0 5 -20 38 -45 73 -282 398 -371 596 -419 938 -17 125 -31 318 -22 309 4 -4 20 -56 36 -115 62 -237 159 -466 274 -652 238 -383 619 -740 966 -904 122 -58 308 -130 322 -126 6 2 -23 29 -63 59 -103 78 -266 235 -361 348 -159 190 -258 363 -341 591 -76 211 -107 345 -122 535 -7 88 1 72 55 -115 103 -359 256 -656 452 -880 154 -176 353 -347 494 -426 70 -39 211 -98 259 -108 l30 -6 -30 26 c-155 134 -242 254 -359 493 -74 152 -131 300 -124 322 2 6 24 -15 48 -47 131 -177 264 -294 426 -375 l101 -52 7 -126 c3 -69 15 -211 26 -316 36 -338 40 -377 50 -615 10 -235 6 -462 -21 -1013 -6 -126 -8 -244 -5 -262 4 -20 19 -44 38 -60 l31 -26 -7 -122 c-25 -442 -90 -821 -225 -1312 -132 -481 -289 -877 -464 -1173 -37 -62 -67 -116 -67 -121 0 -7 60 -55 108 -87 2 -1 -4 -30 -13 -65 -11 -40 -15 -88 -13 -128 4 -62 6 -66 48 -102 124 -107 318 -163 660 -189 482 -37 753 -36 1042 5 118 17 101 21 175 -40 l25 -20 -16 -81 c-21 -112 -12 -142 69 -221 72 -71 206 -141 329 -173 222 -57 813 -54 1183 6 251 40 416 88 562 164 105 55 157 101 186 166 21 47 30 56 84 84 l61 30 0 71 0 72 38 -7 c261 -43 736 -30 1112 30 245 39 521 114 644 176 74 37 215 129 239 156 22 24 30 71 67 407 44 404 50 486 56 770 3 143 7 266 10 273 3 9 15 4 41 -17 59 -47 137 -77 291 -110 307 -67 498 -24 740 167 191 150 296 326 356 593 44 195 45 373 4 542 -13 52 -28 45 -28 -14 0 -60 -50 -239 -89 -324 -73 -154 -163 -247 -270 -279 -160 -47 -353 7 -489 138 -58 55 -132 145 -132 159 0 3 37 3 83 0 154 -11 286 39 407 154 81 76 122 136 161 237 29 75 54 252 28 196 -7 -14 -30 -62 -51 -108 -49 -105 -129 -187 -226 -234 -58 -27 -80 -32 -169 -36 -83 -4 -113 -1 -170 16 -79 24 -168 76 -194 112 -38 52 -54 195 -54 485 1 310 8 377 91 895 70 439 71 444 150 678 274 823 372 1764 254 2446 -83 484 -281 948 -563 1320 -192 254 -347 415 -500 517 -214 143 -401 211 -620 226 -96 6 -104 8 -147 41 -94 73 -299 156 -450 183 -95 17 -272 14 -354 -5 -38 -9 -71 -14 -73 -12 -2 2 11 26 30 53 93 128 183 349 248 602 82 321 117 601 144 1144 l15 308 33 42 c267 332 477 959 596 1782 53 369 65 510 66 785 0 315 -7 350 -94 442 -74 79 -95 81 -261 33 -131 -38 -350 -122 -476 -182 -43 -21 -78 -32 -83 -27 -4 5 -25 56 -46 114 -87 241 -185 401 -340 556 -244 243 -672 453 -1057 518 -289 49 -625 34 -875 -40 -141 -42 -125 -46 -173 43 -162 301 -496 539 -825 589 -99 15 -382 19 -403 5z";
    private static Path sPony;
    /** An outline from its written form. Android's own reader isn't in the SDK, so it is asked for by name. */
    public static Path path(String d) {
        try { return (Path) Class.forName("android.util.PathParser").getMethod("createPathFromPathData", String.class).invoke(null, d); } catch (ReflectiveOperationException | RuntimeException e) { return new Path(); }
    }

    /** A sky with a sun or moon, the pony before it and grass around its feet. Built once, then only drawn. */
    public static final class Meadow {
        private final List<Path> back = new ArrayList<>(), front = new ArrayList<>(); private final int[] far, near; private final Path pony = new Path(); private final int sky, sun, dark; private final float x, sunY, sunR;
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** Everything is measured for a width of 480, like the design: w and h are the real size, px the pony's middle. */
        public Meadow(int w, int h, int sky, int sun, int dark, long seed, float px, float tall, float sunR, float sunY) { this(w, h, sky, sun, dark, seed, px, tall, sunR, sunY, 0); }
        /** The same with the pony moved down by drop, deeper into the grass. */
        public Meadow(int w, int h, int sky, int sun, int dark, long seed, float px, float tall, float sunR, float sunY, float drop) {
            float u = w / 480f; this.sky = sky; this.sun = sun; this.dark = dark; x = px * u; this.sunR = sunR * u; this.sunY = h - (854 - sunY) * u; Random a = new Random(seed);
            far = grass(back, a, 46, 0, .4f, w, h, u); near = grass(front, a, 64, .4f, 1, w, h, u);
            if (sPony == null) sPony = path(PONY);
            float k = tall * u / 17580; Matrix m = new Matrix(); m.setScale(k, -k); m.postTranslate(x - 5540 * k, h - tall * u * .13f + drop * u); sPony.transform(m, pony);
        }
        /** Blades in four depths, the nearer the darker and larger. Each depth is one shape, so drawing stays light. */
        private int[] grass(List<Path> to, Random a, int n, float z0, float z1, int w, int h, float u) {
            int[] col = new int[4];
            for (int g = 0; g < 4; g++) {
                Path s = new Path(); float zz = z0 + (z1 - z0) * (g + .5f) / 4; col[g] = mix(mix(dark, sky, .35f), dark, zz);
                for (int i = 0; i < n / 4; i++) {
                    float z = z0 + (z1 - z0) * (g + (float) i / (n / 4)) / 4, gx = a.nextFloat() * w, gh = 150 * u * (.5f + a.nextFloat() * .8f) * (.7f + z * .5f), gw = (3 + z * 6) * u, lean = (a.nextFloat() * 44 - 22) * u, y = h + 4 * u;
                    s.moveTo(gx - gw, y); s.quadTo(gx - gw * .4f, y - gh * .6f, gx + lean, y - gh); s.quadTo(gx + gw * .8f, y - gh * .5f, gx + gw, y); s.close();
                }
                to.add(s);
            }
            return col;
        }
        /** Paints it. */
        public void draw(Canvas c) {
            c.drawColor(sky); q.setColor(sun); c.drawCircle(x, sunY, sunR, q);
            for (int i = 0; i < 4; i++) { q.setColor(far[i]); c.drawPath(back.get(i), q); }
            q.setColor(dark); c.drawPath(pony, q);
            for (int i = 0; i < 4; i++) { q.setColor(near[i]); c.drawPath(front.get(i), q); }
        }
    }

    /** One of the surfaces above as a Drawable, for buttons and rows. pad = room left around it. */
    public static final class Plate extends Drawable {
        private final Flip f; private final int kind; private final float rad, u, pad; private final boolean framed;
        /** kind = CAP, STEEL and so on; framed = with the accent frame of the d-pad. */
        public Plate(Flip f, int kind, boolean framed, float rad, float u, float pad) { this.f = f; this.kind = kind; this.framed = framed; this.rad = rad; this.u = u; this.pad = pad; }
        /** Draws the key and maybe its frame. */
        @Override public void draw(Canvas c) {
            Rect b = getBounds(); float l = b.left + pad, t = b.top + pad, r = b.right - pad, o = b.bottom - pad, m = Math.min(rad, (o - t) / 2);
            if (kind == WELL) f.well(c, l, t, r, o, m); else if (kind == INKED) f.fill(c, INKED, l, t, r, o, m); else f.key(c, kind, l, t, r, o, m, u);
            float g = Math.min(pad, 9 * u) - 3 * u; if (framed) f.frame(c, l - g, t - g, r + g, o + g, m + Math.max(0, g), u);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter x) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
