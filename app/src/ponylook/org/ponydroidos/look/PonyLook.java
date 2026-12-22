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
    static final int STOCK = 0, GREY = 1, GINGER = 2, HOLO = 3, MATERIAL = 4, G2005 = 5, G2010 = 6, KYOCERA = 7;

    public final int accent, text, dim, bg, barText;
    /** Corner size of small plates, 0 = square, 1 = round. */
    public final float round;
    final int kind; final float d; final boolean night;

    public PonyLook(Context c) {
        kind = kind(era(c)); d = c.getResources().getDisplayMetrics().density;
        TypedArray a = c.obtainStyledAttributes(new int[]{android.R.attr.colorAccent, android.R.attr.textColorPrimary, android.R.attr.textColorSecondary, android.R.attr.colorBackground});
        accent = a.getColor(0, 0xFF607D8B) | 0xFF000000; text = a.getColor(1, 0xFFFFFFFF); dim = a.getColor(2, 0xFFB0B0B0); bg = a.getColor(3, 0xFF000000) | 0xFF000000; a.recycle();
        night = Color.luminance(bg) < 0.4f;
        barText = kind == STOCK ? text : 0xFFFFFFFF;
        round = kind == HOLO ? 0.12f : kind == G2005 ? 0 : kind == STOCK || kind == MATERIAL ? 0.35f : 0.3f;
    }

    static String era(Context c) { String s = Settings.System.getString(c.getContentResolver(), THEME); return s == null ? "" : s; }
    static int kind(String era) {
        switch (era) {
            case "a16": case "a22": return GREY;
            case "a23": return GINGER;
            case "a32": case "a40": case "a44": return HOLO;
            case "a51": case "a71": return MATERIAL;
            case "g2005": return G2005;
            case "g2010": return G2010;
            case "kyf42": return KYOCERA;
            default: return STOCK;
        }
    }
    private static final String[] STYLES = {null, "Grey", "Ginger", "Holo", "Material", "G2005", "G2010", "Kyocera"};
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
            default: int b = mix(bg, night ? 0xFFFFFFFF : 0xFF000000, night ? .07f : .05f); return new Bar(new int[]{b, b}, null, mix(b, night ? 0xFFFFFFFF : 0xFF000000, .12f), d, true);
        }
    }
    /** The text on keyBar(). */
    public int keyText() { return kind == STOCK || kind == MATERIAL ? text : 0xFFFFFFFF; }
    private Drawable gloss(boolean top) {
        return new Bar(new int[]{shade(accent, .62f), shade(accent, .42f), shade(accent, .22f), shade(accent, .34f)}, new float[]{0, .5f, .501f, 1}, 0x99FFFFFF, d, top);
    }

    /** What marks the row the d-pad is on. */
    public Drawable selected() {
        switch (kind) {
            case GREY: case GINGER: return new Bar(new int[]{mix(0xFF000000, accent, .72f), mix(0xFF000000, accent, .45f)}, null, 0, 0, false);
            case G2010: return gloss(false);
            case G2005: return new ColorDrawable(shade(accent, .55f));
            case HOLO: return new ColorDrawable(accent & 0xFFFFFF | 0x80000000);
            default: return new ColorDrawable(accent & 0xFFFFFF | 0x4D000000);
        }
    }
    /** For ListView.setSelector and as the background of rows that take the focus. */
    public Drawable selector() {
        StateListDrawable s = new StateListDrawable();
        for (int st : new int[]{android.R.attr.state_pressed, android.R.attr.state_focused, android.R.attr.state_selected}) s.addState(new int[]{st}, selected());
        s.addState(new int[0], new ColorDrawable(0));
        return s;
    }

    static int shade(int c, float f) { return mix(0xFF000000, c, f); }
    static int mix(int a, int b, float f) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * f), Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * f), Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }
    /** Black or white, whichever reads better on c. */
    public static int on(int c) { return Color.luminance(c) > .3f ? 0xFF000000 : 0xFFFFFFFF; }

    /** Colours from top to bottom with a line along one edge. */
    static final class Bar extends Drawable {
        private final Paint p = new Paint(Paint.DITHER_FLAG); private final int[] colors; private final float[] at; private final int line; private final float h; private final boolean top;
        Bar(int[] colors, float[] at, int line, float h, boolean top) { this.colors = colors; this.at = at; this.line = line; this.h = h; this.top = top; }
        @Override protected void onBoundsChange(Rect b) { p.setShader(new LinearGradient(0, b.top, 0, Math.max(b.top + 1, b.bottom), colors, at, Shader.TileMode.CLAMP)); }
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
        @Override public void onActivityPostCreated(Activity a, Bundle b) {
            ActionBar bar = a.getActionBar(); if (bar == null || kind(era(a)) == STOCK) return;
            PonyLook l = new PonyLook(a); bar.setBackgroundDrawable(l.titleBar()); bar.setElevation(l.kind == MATERIAL ? 4 * l.d : 0);
        }
        /** The theme was changed in Kisekae while the app was open. */
        @Override public void onActivityStarted(Activity a) { String w = worn.get(a); if (w != null && !w.equals(era(a))) a.recreate(); }
        @Override public void onActivityCreated(Activity a, Bundle b) { }
        @Override public void onActivityResumed(Activity a) { }
        @Override public void onActivityPaused(Activity a) { }
        @Override public void onActivityStopped(Activity a) { }
        @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
        @Override public void onActivityDestroyed(Activity a) { worn.remove(a); }
    }
}
