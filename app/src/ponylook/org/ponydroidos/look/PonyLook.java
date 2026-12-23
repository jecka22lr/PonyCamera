// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 PonyDroidOS
package org.ponydroidos.look;

import android.app.ActionBar;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ViewGroup;
import android.view.Window;

/**
 * The look of the theme applied in Kisekae, for our own apps: title bar, colours, list highlight and key bar as that
 * version of Android (or a garakei) had them. The accent colour stands in for each version's own highlight.
 * install() dresses every screen of an app; the colours and sizes are in res/values/pony_look.xml.
 */
public final class PonyLook {
    public static final String THEME = "pony_theme";
    static final int STOCK = 0, GREY = 1, GINGER = 2, HOLO = 3, MATERIAL = 4, G2005 = 5, G2010 = 6, KYOCERA = 7, FLIPPED = 8;   // K11a: 8

    public final int accent, text, dim, bg, barText;
    /** Corner size of small plates, 0 = square, 1 = round. */
    public final float round;
    final int kind; final float d; final boolean night;
    /** The drawing of the Flipped theme, null in all others. */
    public final Flip flip;

    /** Reads which theme is on and mixes its colours. Everything starts from the accent colour. */
    public PonyLook(Context c) {
        kind = kind(era(c)); d = c.getResources().getDisplayMetrics().density;
        TypedArray a = c.obtainStyledAttributes(new int[]{android.R.attr.colorAccent, android.R.attr.textColorPrimary, android.R.attr.textColorSecondary, android.R.attr.colorBackground});
        accent = a.getColor(0, 0xFF607D8B) | 0xFF000000; text = a.getColor(1, 0xFFFFFFFF); dim = a.getColor(2, 0xFFB0B0B0); bg = a.getColor(3, 0xFF000000) | 0xFF000000; a.recycle();
        night = Color.luminance(bg) < 0.4f;
        flip = kind == FLIPPED ? new Flip(accent) : null; barText = kind == STOCK ? text : flip != null ? flip.glow : 0xFFFFFFFF;
        round = kind == HOLO ? 0.12f : kind == G2005 ? 0 : kind == STOCK || kind == MATERIAL ? 0.35f : 0.3f;
    }

    /** The name of the theme Kisekae has put on, "" for the normal one. */
    static String era(Context c) { String s = Settings.System.getString(c.getContentResolver(), THEME); return s == null ? "" : s; }
    /** Which family of looks a theme belongs to. */
    static int kind(String era) {
        switch (era) {
            case "a16": case "a22": return GREY;
            case "a23": return GINGER;
            case "a32": case "a40": case "a44": return HOLO;
            case "a51": case "a71": return MATERIAL;
            case "g2005": return G2005;
            case "g2010": return G2010;
            case "kyf42": return KYOCERA;
            case "flipped": return FLIPPED;
            default: return STOCK;
        }
    }
    private static final String[] STYLES = {null, "Grey", "Ginger", "Holo", "Material", "G2005", "G2010", "Kyocera", "Flipped"};
    /** Everything but today's Android and 5.1 / 7.1 is a dark look, whatever the dark mode switch says. */
    static boolean dark(int kind) { return kind != STOCK && kind != MATERIAL; }

    // ---- the bars

    /** Behind a title or a row of tabs. */
    public Drawable titleBar() {
        switch (kind) {
            case GREY: return new Bar(new int[]{0xFF8E8E8E, 0xFF686868, 0xFF525252}, new float[]{0, .5f, 1}, 0xFF3A3A3A, d, false);
            case GINGER: return new Bar(new int[]{0xFF3A3A3A, 0xFF1A1A1A}, null, 0xFF000000, d, false);
            case HOLO: return new Bar(new int[]{0xFF000000, 0xFF000000}, null, accent, 2 * d, false);
            case MATERIAL: return new ColorDrawable(0xFF263238);
            case G2005: return new Bar(new int[]{shade(accent, .3f), shade(accent, .3f)}, null, accent, 2 * d, false);
            case G2010: return gloss(false);
            case KYOCERA: return new Bar(new int[]{0xFF2A2A2E, 0xFF050506}, null, 0x66FFFFFF, d, false);
            case FLIPPED: return new Bar(new int[]{Flip.INK, Flip.INK}, null, accent, 3 * d, false);
            default: return new ColorDrawable(bg);
        }
    }
    /** Behind the key names at the bottom. */
    public Drawable keyBar() {
        switch (kind) {
            case GREY: return new Bar(new int[]{0xFF686868, 0xFF303030}, null, 0xFF9A9A9A, d, true);
            case GINGER: return new Bar(new int[]{0xFF303030, 0xFF080808}, null, 0xFF4A4A4A, d, true);
            case HOLO: return new Bar(new int[]{0xFF000000, 0xFF000000}, null, accent, 2 * d, true);
            case G2005: return new Bar(new int[]{shade(accent, .3f), shade(accent, .3f)}, null, accent, 2 * d, true);
            case G2010: return gloss(true);
            case KYOCERA: return new Bar(new int[]{0xFF2A2A2E, 0xFF050506}, null, 0x66FFFFFF, d, true);
            case FLIPPED: return new Bar(new int[]{0xFF4C4F53, 0xFF2C2E31, 0xFF17181A, 0xFF26282A}, new float[]{0, .48f, .5f, 1}, 0xFF6B6F74, d, true);
            default: int b = mix(bg, night ? 0xFFFFFFFF : 0xFF000000, night ? .07f : .05f); return new Bar(new int[]{b, b}, null, mix(b, night ? 0xFFFFFFFF : 0xFF000000, .12f), d, true);
        }
    }
    /** The text on keyBar(). */
    public int keyText() { return kind == STOCK || kind == MATERIAL ? text : 0xFFFFFFFF; }
    /** The shiny bar of the 2010 garakei look. */
    private Drawable gloss(boolean top) {
        return new Bar(new int[]{shade(accent, .62f), shade(accent, .42f), shade(accent, .22f), shade(accent, .34f)}, new float[]{0, .5f, .501f, 1}, 0x99FFFFFF, d, top);
    }

    /** K10s: 1.6 to 2.3's highlight from top to bottom, as PonyFocusHighlight in the framework draws it. */
    private static final float[] ROW = {0, .035f, .07f, .11f, .5f, 1};
    /** The six steps of the old highlight, light to dark, in the accent colour. */
    private int[] row() {
        float[] f = kind == GREY ? new float[]{.58f, .68f, .82f, .89f, 1, .86f} : new float[]{.92f, .93f, .935f, .95f, 1, .93f}; int[] c = new int[6];
        for (int i = 0; i < 6; i++) c[i] = shade(accent, f[i]); return c;
    }

    /** What marks the row the d-pad is on. */
    public Drawable selected() {
        switch (kind) {
            case GREY: case GINGER: return new Bar(row(), ROW, 0, 0, false);
            case G2010: return gloss(false);
            case G2005: return new ColorDrawable(shade(accent, .55f));
            case FLIPPED: return new Plate(new int[]{0xFF26282A, 0xFF26282A}, null, 0, accent, 3 * d);
            case HOLO: return new Plate(new int[]{accent & 0xFFFFFF | 0x4D000000, accent & 0xFFFFFF | 0x4D000000}, null, 0, accent & 0xFFFFFF | 0x99000000, 2 * d);
            default: return new ColorDrawable(accent & 0xFFFFFF | 0x4D000000);
        }
    }
    /** For ListView.setSelector and as the background of rows that take the focus. */
    public Drawable selector() {
        // K10s: 1.6 to 4.4: the framework draws that Android's highlight, pressed and held too, and picks the text colour
        if (kind == GREY || kind == GINGER || kind == HOLO) return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(night ? 0x4DFFFFFF : 0x1F000000), null, new ColorDrawable(0xFFFFFFFF));
        StateListDrawable s = new StateListDrawable();
        for (int st : new int[]{android.R.attr.state_pressed, android.R.attr.state_focused, android.R.attr.state_selected}) s.addState(new int[]{st}, selected());
        s.addState(new int[0], new ColorDrawable(0));
        return s;
    }

    // ---- surfaces: rows and cards, buttons, tiles, tabs, text fields

    public static final int CARD = 0, BUTTON = 1, TILE = 2, TAB = 3, FIELD = 4;
    /** False for today's Android: its screens keep their own shapes. */
    public boolean era() { return kind != STOCK; }
    /** Android 5 to 7. */
    public boolean material() { return kind == MATERIAL; }
    /** 1.x to 2.3 show a tile's state with a light under it, like their Power Control widget. */
    public boolean light() { return kind == GREY || kind == GINGER; }
    /** These wrote their buttons and tabs in capitals. */
    public boolean capitals() { return kind == HOLO || kind == MATERIAL; }
    /** Rows run edge to edge, tabs are marked by their own shape instead of a line. */
    public boolean flush() { return kind == GREY || kind == GINGER; }
    /** The highlighted tab is marked by its shape alone, without a line under it. */
    public boolean plain() { return kind == GREY || kind == G2005 || kind == G2010 || kind == FLIPPED; }
    /** Behind a whole screen that paints itself. */
    public int screen() {
        switch (kind) {
            case STOCK: return bg;
            case MATERIAL: return night ? 0xFF263238 : 0xFFECEFF1;
            case G2005: return shade(accent, .1f);
            case FLIPPED: return Flip.INK;
            default: return 0xFF000000;
        }
    }
    /** Text straight on the background of a screen. */
    public int screenText() { return kind == STOCK ? text | 0xFF000000 : kind == MATERIAL && !night ? 0xFF212121 : 0xFFFFFFFF; }

    /** lit = switched on, sel = the d-pad is on it. */
    public Drawable plate(int what, boolean lit, boolean sel) {
        int w = 0xFFFFFFFF, k = 0xFF000000, a = accent;
        switch (kind) {
            case GREY: case GINGER: {
                boolean g = kind == GREY;
                if (sel && what == CARD) return new Plate(row(), ROW, 0, 0, 0);   // K10s
                if (sel && what != FIELD) return new Plate(new int[]{mix(k, a, what == CARD ? .8f : .95f), mix(k, a, what == CARD ? .55f : .7f)}, null, what == CARD || what == TAB ? 0 : 3 * d, what == CARD ? 0 : mix(k, a, .4f), d);
                if (what == CARD) return g ? new Plate(new int[]{0xFFF6F6F6, 0xFFDADADA}, null, 0, 0, 0) : new Plate(new int[]{0xFF303030, 0xFF1B1B1B}, null, 0, 0, 0);
                if (what == BUTTON) return new Plate(g ? new int[]{0xFFF2F2F2, 0xFFB4B4B4} : new int[]{0xFFDADADA, 0xFF9E9E9E}, null, 3 * d, 0xFF555555, d);
                if (what == TILE) return new Plate(g ? new int[]{0xFF727272, 0xFF3C3C3C} : new int[]{0xFF383838, 0xFF121212}, null, 4 * d, g ? 0xFF9A9A9A : 0xFF505050, d);
                if (what == TAB) return lit ? new Plate(g ? new int[]{0xFFF2F2F2, 0xFFBDBDBD} : new int[]{0xFF5A5A5A, 0xFF2E2E2E}, null, 0, 0, 0) : new ColorDrawable(0);
                return new Plate(new int[]{0xFFE2E2E2, 0xFFFFFFFF}, null, 2 * d, sel ? a : 0xFF8A8A8A, (sel ? 2 : 1) * d);
            }
            case HOLO:
                if (what == TAB) return new ColorDrawable(0);
                if (what == FIELD) return new Plate(new int[]{0xFF141414, 0xFF141414}, null, 0, sel ? a : 0xFF606060, (sel ? 2 : 1) * d);
                if (sel && what == CARD) return new Plate(new int[]{mix(0xFF1A1A1A, a, .3f), mix(0xFF1A1A1A, a, .3f)}, null, 0, mix(0xFF1A1A1A, a, .6f), 2 * d);   // K10s
                if (sel) return new Plate(new int[]{mix(k, a, .5f), mix(k, a, .5f)}, null, what == BUTTON ? 2 * d : 0, what == BUTTON ? a : 0, d);
                int h = what == CARD ? 0xFF1A1A1A : what == TILE ? 0xFF262626 : 0xFF3A3A3A; return new Plate(new int[]{h, h}, null, what == BUTTON ? 2 * d : 0, what == BUTTON ? 0xFF565656 : 0, d);
            case MATERIAL: {
                int paper = night ? 0xFF37474F : 0xFFFFFFFF;
                if (what == TAB) return new ColorDrawable(0);
                if (what == FIELD) return new Plate(new int[]{paper, paper}, null, 2 * d, sel ? a : mix(paper, screenText(), .3f), (sel ? 2 : 1) * d);
                if (what == CARD) { int q = sel ? mix(paper, a, .35f) : paper; return new Plate(new int[]{q, q}, null, 2 * d, 0, 0); }
                return sel ? new Plate(new int[]{a & 0xFFFFFF | 0x55000000, a & 0xFFFFFF | 0x55000000}, null, what == TILE ? 200 * d : 2 * d, 0, 0) : new ColorDrawable(0);
            }
            case G2005: {
                int f = what == FIELD ? shade(a, .08f) : lit ? a : sel ? shade(a, .55f) : shade(a, .2f);
                return new Plate(new int[]{f, f}, null, 0, sel || lit ? sel && lit ? w : a : shade(a, .6f), (sel ? 2 : 1) * d);
            }
            case G2010: {
                float[] at = {0, .5f, .501f, 1};
                if (what == FIELD) return new Plate(new int[]{0xFF101010, 0xFF2A2A2A}, null, 5 * d, sel ? a : 0xFF8A8A8A, (sel ? 2 : 1) * d);
                if (what == TAB && !lit) return new ColorDrawable(0);
                if (lit || sel) return new Plate(new int[]{mix(a, w, .45f), a, shade(a, .72f), mix(shade(a, .85f), w, .12f)}, at, what == TAB ? 0 : 7 * d, sel && lit ? w : 0x99FFFFFF, (sel && lit ? 2 : 1) * d);
                return new Plate(new int[]{0xFF5C5C60, 0xFF3A3A3E, 0xFF1C1C1F, 0xFF2E2E32}, at, 7 * d, 0x55FFFFFF, d);
            }
            case KYOCERA:
                if (what == TAB) return lit ? new Plate(new int[]{0xFF45454B, 0xFF1C1C1F}, null, 0, 0, 0) : new ColorDrawable(0);
                if (what == FIELD) return new Plate(new int[]{0xFF0A0A0B, 0xFF1A1A1C}, null, 2 * d, sel ? a : 0x66FFFFFF, (sel ? 2 : 1) * d);
                if (lit) return new Plate(new int[]{mix(a, w, .15f), shade(a, .7f)}, null, 3 * d, sel ? w : 0x66FFFFFF, (sel ? 2 : 1) * d);
                if (sel) return new Plate(new int[]{shade(a, .62f), shade(a, .32f)}, null, 3 * d, a, d);
                return new Plate(new int[]{0xFF2E2E33, 0xFF141416}, null, 3 * d, 0x33FFFFFF, d);
            case FLIPPED: {
                float u = d / 1.4f;
                if (what == CARD) return new Plate(new int[]{0xFF26282A, 0xFF26282A}, null, 0, sel ? a : 0, 3 * d);
                if (what == TAB && !lit) return new ColorDrawable(0);
                if (what == FIELD) return new Flip.Plate(flip, Flip.WELL, sel, 8 * u, u, 2 * u);
                return new Flip.Plate(flip, lit || sel && what == BUTTON ? Flip.CAP : Flip.STEEL, sel, (what == TILE ? 12 : 9) * u, u, what == TAB ? 3 * u : what == TILE ? 9 * u : 5 * u);
            }
            default: int m = sel ? mix(bg, accent, .35f) : lit ? accent : mix(bg, text | 0xFF000000, .12f); return new Plate(new int[]{m, m}, null, 8 * d, 0, 0);
        }
    }
    /** The text or icon on a plate. */
    public int onPlate(int what, boolean lit, boolean sel) {
        switch (kind) {
            case GREY: if (what == CARD || what == TAB && lit) return sel ? on(accent) : 0xFF000000;
            case GINGER: if (what == CARD && sel) return on(accent);   // K10s
                return what == BUTTON || what == FIELD ? sel && what == BUTTON ? on(accent) : 0xFF000000 : 0xFFFFFFFF;
            case HOLO: return what == TILE ? lit ? sel ? 0xFFFFFFFF : accent : 0xFF9A9A9A : 0xFFFFFFFF;
            case MATERIAL: return what == BUTTON ? night ? accent : shade(accent, .8f) : what == TILE && !lit ? mix(screen(), screenText(), .45f) : what == TAB ? 0xFFFFFFFF : screenText();
            case G2005: return lit ? on(accent) : 0xFFFFFFFF;
            case G2010: return lit || sel ? on(accent) : 0xFFFFFFFF;
            case KYOCERA: return lit && what != TAB ? on(accent) : 0xFFFFFFFF;
            case FLIPPED: return what == CARD || what == FIELD || what == TAB && !lit ? 0xFFFFFFFF : lit || sel && what == BUTTON ? flip.on : Flip.INK;
            default: return lit && !sel ? on(accent) : text | 0xFF000000;
        }
    }
    /** The quieter text on it. */
    /** For the small second line of a list: dim, but as clear as the first one where the highlight is behind it. */
    public android.content.res.ColorStateList soft() { return new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_selected}, {}}, new int[]{text, dim}); }
    /** The second line on a plate, still readable when it is highlighted. */
    public int dimOnPlate(int what, boolean lit, boolean sel) { int t = onPlate(what, lit, sel); return mix(t, Color.luminance(t) > .5f ? 0xFF000000 : 0xFFFFFFFF, sel ? .12f : .32f); }
    /** For a Button or EditText. */
    public Drawable plates(int what) {
        StateListDrawable s = new StateListDrawable();
        for (int st : new int[]{android.R.attr.state_pressed, android.R.attr.state_focused}) s.addState(new int[]{st}, plate(what, false, true));
        s.addState(new int[0], plate(what, false, false)); return s;
    }
    /** Text colours that go with plates(). */
    public android.content.res.ColorStateList plateText(int what) {
        return new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_pressed}, {android.R.attr.state_focused}, {}}, new int[]{onPlate(what, false, true), onPlate(what, false, true), onPlate(what, false, false)});
    }

    /** Colours from top to bottom in a rounded box with an edge. */
    static final class Plate extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG); private final int[] colors; private final float[] at; private final float rad, w; private final int edge; private Shader s;
        /** A plate: a colour running from top to bottom, round corners, a thin edge. */
        Plate(int[] colors, float[] at, float rad, int edge, float w) { this.colors = colors; this.at = at; this.rad = rad; this.edge = edge; this.w = edge == 0 ? 0 : w; }
        /** The colours have to fit the new size. */
        @Override protected void onBoundsChange(Rect b) { s = new LinearGradient(0, b.top, 0, Math.max(b.top + 1, b.bottom), colors, at, Shader.TileMode.CLAMP); }
        /** Fills the plate, then draws the edge. */
        @Override public void draw(Canvas c) {
            Rect b = getBounds(); float h = w / 2, r = Math.min(rad, Math.min(b.width(), b.height()) / 2f);
            p.setStyle(Paint.Style.FILL); p.setColor(0xFF000000); p.setShader(s); c.drawRoundRect(b.left + h, b.top + h, b.right - h, b.bottom - h, r, r, p); p.setShader(null);
            if (w > 0) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setColor(edge); c.drawRoundRect(b.left + h, b.top + h, b.right - h, b.bottom - h, r, r, p); }
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** A darker version of a colour; 0 is black, 1 the colour itself. */
    static int shade(int c, float f) { return mix(0xFF000000, c, f); }
    /** Something between two colours; 0 is the first, 1 the second. */
    static int mix(int a, int b, float f) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * f), Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * f), Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }
    /** Black or white, whichever reads better on c. */
    public static int on(int c) { return Color.luminance(c) > .3f ? 0xFF000000 : 0xFFFFFFFF; }

    /** Colours from top to bottom with a line along one edge. */
    static final class Bar extends Drawable {
        private final Paint p = new Paint(Paint.DITHER_FLAG); private final int[] colors; private final float[] at; private final int line; private final float h; private final boolean top;
        /** A bar with a line along its top or bottom. */
        Bar(int[] colors, float[] at, int line, float h, boolean top) { this.colors = colors; this.at = at; this.line = line; this.h = h; this.top = top; }
        /** The colours have to fit the new size. */
        @Override protected void onBoundsChange(Rect b) { p.setShader(new LinearGradient(0, b.top, 0, Math.max(b.top + 1, b.bottom), colors, at, Shader.TileMode.CLAMP)); }
        /** Fills the bar, then draws the line. */
        @Override public void draw(Canvas c) {
            Rect b = getBounds(); p.setColor(0xFF000000); c.drawRect(b, p); if (h <= 0) return;
            Shader s = p.getShader(); p.setShader(null); p.setColor(line);
            if (top) c.drawRect(b.left, b.top, b.right, b.top + h, p); else c.drawRect(b.left, b.bottom - h, b.right, b.bottom, p);
            p.setShader(s);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ---- dressing the screens

    /** Call once from Application.onCreate. */
    public static void install(Application app) { app.registerActivityLifecycleCallbacks(new Dresser()); }

    /** Dresses every screen of an app in the theme, and starts it again when the theme changed meanwhile. */
    private static final class Dresser implements Application.ActivityLifecycleCallbacks {
        private final java.util.WeakHashMap<Activity, String> worn = new java.util.WeakHashMap<>();

        /** Before the screen is built, so everything it creates already has the colours. */
        @Override public void onActivityPreCreated(Activity a, Bundle b) {
            String era = era(a); int k = kind(era); worn.put(a, era);
            if (k == STOCK) return;
            TypedArray t = a.obtainStyledAttributes(new int[]{android.R.attr.windowIsFloating, android.R.attr.windowNoDisplay, android.R.attr.windowIsTranslucent, android.R.attr.windowNoTitle});
            boolean skip = t.getBoolean(0, false) || t.getBoolean(1, false) || t.getBoolean(2, false), bare = t.getBoolean(3, false); t.recycle();
            if (skip) return;
            boolean night = (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            if (dark(k) && !night) a.getTheme().applyStyle(bare ? android.R.style.Theme_DeviceDefault_NoActionBar : android.R.style.Theme_DeviceDefault, true);
            int s = a.getResources().getIdentifier("PonyLook." + STYLES[k], "style", a.getPackageName());
            if (s != 0) a.getTheme().applyStyle(s, true);
        }
        /** The title bar is there only after the screen was made. */
        @Override public void onActivityPostCreated(Activity a, Bundle b) {
            ActionBar bar = a.getActionBar(); if (bar == null || kind(era(a)) == STOCK) return;
            PonyLook l = new PonyLook(a); bar.setBackgroundDrawable(l.titleBar()); bar.setElevation(l.kind == MATERIAL ? 4 * l.d : 0);
        }
        /** The theme was changed in Kisekae while the app was open. */
        @Override public void onActivityStarted(Activity a) { String w = worn.get(a); if (w != null && !w.equals(era(a))) a.recreate(); }
        /** Not needed. */
        @Override public void onActivityCreated(Activity a, Bundle b) { }
        /** Not needed. */
        @Override public void onActivityResumed(Activity a) { }
        /** Not needed. */
        @Override public void onActivityPaused(Activity a) { }
        /** Not needed. */
        @Override public void onActivityStopped(Activity a) { }
        /** Not needed. */
        @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
        /** The screen is gone, so its theme needn't be remembered. */
        @Override public void onActivityDestroyed(Activity a) { worn.remove(a); }
    }
}
