// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 PonyDroidOS
package net.sourceforge.opencamera.ui;

import static org.ponydroidos.t.Tr.tr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import net.sourceforge.opencamera.R;
import net.sourceforge.opencamera.preview.Preview;

/**
 * PonyDroidOS: teaches the two presses of OK (focus, then shoot) with the real camera: a card below the focus square that follows what the lens does.
 * Shown the first time, and from the camera's settings. CLR closes it.
 */
public final class PonyLesson {
    public static final String DONE = "pony_lesson_done";
    private static final int FOCUS = 0, SHOOT = 1, MORE = 2; private static final long GREEN_MS = 4000, MORE_MS = 12000;
    private final Context c; private final Preview preview; private final Runnable ended; private final TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG); private final float dp;
    private int step = FOCUS; private long since = SystemClock.uptimeMillis(); private boolean open = true;

    public PonyLesson(Context c, Preview preview, Runnable ended) { this.c = c; this.preview = preview; this.ended = ended; dp = c.getResources().getDisplayMetrics().density; }
    /** Whether it was never seen. */
    public static boolean wanted(Context c) { return !PreferenceManager.getDefaultSharedPreferences(c).getBoolean(DONE, false); }
    public boolean isOpen() { return open; }
    /** Closes it for good. */
    public void close() { if (!open) return; open = false; PreferenceManager.getDefaultSharedPreferences(c).edit().putBoolean(DONE, true).apply(); ended.run(); }
    /** A photo is being taken. */
    public void shot() { if (step != MORE) { step = MORE; since = SystemClock.uptimeMillis(); } }

    /** Draws the card at the bottom of the picture. */
    void draw(Canvas canvas, float left, float right, float bottom, int accent, Typeface face, Typeface bold) {
        long now = SystemClock.uptimeMillis(); boolean mine = preview.ponyFocusAt > since; int result = mine ? preview.ponyFocusResult : 0; boolean green = result == 1 && now - preview.ponyFocusAt < GREEN_MS;
        if (step == MORE && now - since > MORE_MS) { android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper()); h.post(this::close); return; }
        if (step != MORE) step = green ? SHOOT : FOCUS;
        String head = tr(step == MORE ? R.string.pony_lesson_done : step == SHOOT ? R.string.pony_lesson_green : result == 2 ? R.string.pony_lesson_red : result == 1 ? R.string.pony_lesson_late : R.string.pony_lesson_focus);
        String text = tr(step == MORE ? R.string.pony_lesson_done_text : step == SHOOT ? R.string.pony_lesson_green_text : result == 2 ? R.string.pony_lesson_red_text : result == 1 ? R.string.pony_lesson_late_text : R.string.pony_lesson_focus_text);
        int w = (int) (right - left - 40 * dp); StaticLayout a = words(head, 17, accent, bold, w), b = words(text, 14, 0xFFFFFFFF, face, w), e = words(tr(R.string.pony_lesson_close), 12, 0xFFB8BCC0, face, w);
        float h = a.getHeight() + b.getHeight() + e.getHeight() + 28 * dp, top = bottom - h; Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(0xD9101112);
        canvas.drawRoundRect(new RectF(left + 8 * dp, top, right - 8 * dp, bottom), 8 * dp, 8 * dp, p); canvas.save(); canvas.translate(left + 20 * dp, top + 9 * dp);
        for (StaticLayout l : new StaticLayout[]{a, b, e}) { t.setTextSize(l == a ? 17 * dp : l == b ? 14 * dp : 12 * dp); t.setColor(l == a ? accent : l == b ? 0xFFFFFFFF : 0xFFB8BCC0); t.setTypeface(l == a ? bold : face); l.draw(canvas); canvas.translate(0, l.getHeight() + 5 * dp); } canvas.restore();
    }
    /** A paragraph as wide as the card. */
    private StaticLayout words(String s, float size, int colour, Typeface f, int w) { t.setTextSize(size * dp); t.setColor(colour); t.setTypeface(f); return StaticLayout.Builder.obtain(s, 0, s.length(), t, w).build(); }
}
