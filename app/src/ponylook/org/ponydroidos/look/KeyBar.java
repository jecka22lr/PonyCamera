// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 PonyDroidOS
package org.ponydroidos.look;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The bar at the bottom that says which key does what: up to three keys, each on a plate in the accent colour. */
public final class KeyBar extends LinearLayout {
    private final PonyLook k;
    /** A bar made in code. */
    public KeyBar(Context c) { this(c, null); }
    /** The bar with up to three keys. Everything comes from the theme. */
    public KeyBar(Context c, AttributeSet a) {
        super(c, a); k = new PonyLook(c);
        setGravity(Gravity.CENTER_VERTICAL); setMinimumHeight(dp(52)); setPadding(dp(4), dp(6), dp(4), dp(5)); setBackground(k.keyBar());
        for (int i = 0; i < 3; i++) addView(cell(), new LayoutParams(0, dp(40), 1));
    }
    /** Screen pixels for a size that is the same on every screen. */
    private int dp(float x) { return Math.round(x * k.d); }

    /** One key with its meaning beside it. */
    private LinearLayout cell() {
        LinearLayout l = new LinearLayout(getContext()); l.setGravity(Gravity.CENTER); l.setPadding(dp(3), 0, dp(3), 0);
        TextView key = new TextView(getContext()), what = new TextView(getContext());
        key.setTextSize(17); key.setTypeface(key.getTypeface(), Typeface.BOLD); key.setGravity(Gravity.CENTER); key.setSingleLine(); key.setIncludeFontPadding(false);
        key.setMinWidth(dp(30)); key.setPadding(dp(6), 0, dp(6), 0);
        GradientDrawable g = new GradientDrawable(); g.setColor(k.accent); g.setCornerRadius(dp(15) * k.round); key.setBackground(g); key.setTextColor(PonyLook.on(k.accent));
        if (k.flip != null) { float u = k.d / 1.4f; key.setBackground(new Flip.Plate(k.flip, Flip.CAP, false, 6 * u, u, 3 * u)); key.setTypeface(Flip.bold()); key.setTextColor(k.flip.on); }   // K11a: glossy keys
        what.setTextColor(k.keyText()); what.setMaxLines(1); what.setEllipsize(TextUtils.TruncateAt.END); what.setGravity(Gravity.CENTER_VERTICAL); what.setIncludeFontPadding(false);
        what.setAutoSizeTextTypeUniformWithConfiguration(12, 18, 1, TypedValue.COMPLEX_UNIT_SP);
        l.addView(key, new LayoutParams(-2, dp(30)));
        LayoutParams p = new LayoutParams(0, dp(30), 1); p.setMarginStart(dp(6)); l.addView(what, p);
        return l;
    }

    /** Key and job in turns: "OK", "Play", "#", "Stop". A null key leaves its place empty. Without any the bar goes away, to leave the room to the keyboard. */
    public void set(CharSequence... s) {
        boolean any = false; for (int i = 0; i < s.length; i += 2) any |= s[i] != null;
        setVisibility(any ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 3; i++) {
            LinearLayout l = (LinearLayout) getChildAt(i); CharSequence key = i * 2 + 1 < s.length ? s[i * 2] : null;
            l.setVisibility(key == null ? View.INVISIBLE : View.VISIBLE); if (key == null) continue;
            ((TextView) l.getChildAt(0)).setText(key); ((TextView) l.getChildAt(1)).setText(s[i * 2 + 1]);
        }
    }
}
