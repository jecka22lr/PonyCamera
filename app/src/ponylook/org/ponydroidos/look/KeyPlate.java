// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 PonyDroidOS
package org.ponydroidos.look;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.style.ReplacementSpan;

/** A key's name inside a text, on the same accent plate as in the key bar. */
public final class KeyPlate extends ReplacementSpan {
    private final PonyLook k; private final float px;
    /** Draws a letter as a key, in the middle of a text. */
    public KeyPlate(PonyLook k, float sp, android.content.res.Resources r) { this.k = k; px = sp * r.getDisplayMetrics().scaledDensity; }
    /** The letters on the key: a bit bolder. */
    private Paint paint(Paint p) { Paint q = new Paint(p); q.setTextSize(px); q.setTypeface(Typeface.create(p.getTypeface(), Typeface.BOLD)); return q; }
    /** How wide the key gets; never narrower than it is tall. */
    private float wide(Paint q, CharSequence s, int a, int b) { return Math.max(px * 1.45f, q.measureText(s, a, b) + px * .6f); }
    /** Tells the text how much room the key takes. */
    @Override public int getSize(Paint p, CharSequence s, int a, int b, Paint.FontMetricsInt f) { if (f != null) p.getFontMetricsInt(f); return Math.round(wide(paint(p), s, a, b)); }
    /** Draws the key and what is on it. */
    @Override public void draw(Canvas c, CharSequence s, int a, int b, float x, int top, int y, int bottom, Paint p) {
        Paint q = paint(p); float w = wide(q, s, a, b), mid = y + (p.ascent() + p.descent()) / 2, h = px * .74f, r = px * .5f * k.round;
        if (k.flip != null) { k.flip.key(c, Flip.CAP, x, mid - h, x + w, mid + h, px * .3f, k.d / 1.4f); q.setColor(k.flip.on); c.drawText(s, a, b, x + (w - q.measureText(s, a, b)) / 2, mid - (q.ascent() + q.descent()) / 2, q); return; }   // K11a: a glossy key
        q.setColor(k.accent); c.drawRoundRect(x, mid - h, x + w, mid + h, r, r, q);
        q.setColor(PonyLook.on(k.accent)); c.drawText(s, a, b, x + (w - q.measureText(s, a, b)) / 2, mid - (q.ascent() + q.descent()) / 2, q);
    }
}
