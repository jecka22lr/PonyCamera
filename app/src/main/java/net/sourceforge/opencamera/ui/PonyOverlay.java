package net.sourceforge.opencamera.ui;

import static org.ponydroidos.t.Tr.*;
import net.sourceforge.opencamera.R;


import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewTreeObserver;

import java.util.List;
import java.util.Locale;

/** PonyDroidOS: drawn over the camera. A digit badge on each on-screen control (the key that presses it), a small
 *  mode chip, and a DSLR-style mode dial that turns into view while the d-pad turns the mode wheel. Touch passes
 *  through; it never takes focus. */
public class PonyOverlay extends View {
    /** The controls that get a badge: view, and the key shown on it. */
    public static class Badge { final View v; final String key; public Badge(View v, String key) { this.v = v; this.key = key; } }

    private List<Badge> badges;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] me = new int[2];
    private final android.graphics.Rect vis = new android.graphics.Rect();
    private final float dp;
    private List<String> stops; private int stop; private float shown;   // the dial: labels, chosen, animated position
    private float dialAlpha;   // 0 hidden .. 1 shown
    private String mode = "AUTO";

    public PonyOverlay(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        setFocusable(false); setClickable(false);
        setWillNotDraw(false);
    }

    public void setBadges(List<Badge> b) {
        badges = b;
        for (Badge x : b) if (x.v != null)   // controls move and hide: redraw when their layout changes
            x.v.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override public void onGlobalLayout() { invalidate(); }
            });
        invalidate();
    }

    /** The wheel moved: show the dial turning from the old stop to the new one, then fade it out. Timed by hand
     *  (SystemClock), not with animators: the ROM runs with animations off, which makes animators jump to their end. */
    public void showDial(List<String> labels, int index, int dir) {
        long now = android.os.SystemClock.uptimeMillis();
        boolean wasShown = dialVisible(now) && stops != null && stops.size() == labels.size();
        turnFrom = wasShown ? dialPos(now) : index - dir;
        stops = labels; stop = index; turnAt = now; lastTurn = now;
        invalidate();
    }

    private float turnFrom; private long turnAt, lastTurn = -1;
    private static final long TURN_MS = 220, HOLD_MS = 2200, FADE_MS = 350;
    private float dialPos(long now) {
        float t = Math.min(1f, (now - turnAt) / (float) TURN_MS);
        t = 1 - (1 - t) * (1 - t);   // ease out
        return turnFrom + (stop - turnFrom) * t;
    }
    private boolean dialVisible(long now) { return lastTurn >= 0 && now - lastTurn < HOLD_MS + FADE_MS; }

    public void setMode(String label) { mode = label.toUpperCase(Locale.ROOT); invalidate(); }

    private long flashAt = -1;
    private boolean dark;
    /** K8z: lid closed: everything black (the outer screen is the viewfinder). */
    public void setDark(boolean d) { dark = d; invalidate(); }
    /** A white flash over the screen when a photo is taken. */
    public static volatile long lastFlash = -1;   // the outer viewfinder flashes too (Jecka, Dec 20)
    public void flash() { flashAt = android.os.SystemClock.uptimeMillis(); lastFlash = flashAt; invalidate(); }

    private RectF lastIcons; private int lastW, lastH;
    private List<View> anchors; private String info = "";
    public void setChipAnchors(List<View> v) { anchors = v; invalidate(); }
    private boolean showBadges = true, showInfo = true;

    // ---- the soft-key bar (feature-phone style) and the zoom label
    private List<View> hidden;
    private long focusSince;
    private float zoom = 1, zoomMax = 1; private long zoomAt = -1; private boolean hasZoom;
    private boolean video, recording;
    /** The shutter / video / gallery touch buttons stay touchable but invisible: the soft-key bar stands in for them. */
    public void setHidden(List<View> v) { hidden = v; invalidate(); }
    public void zoomChanged(float r, float max, boolean show) { zoom = r; zoomMax = Math.max(1f, max); hasZoom = true; if (show) zoomAt = android.os.SystemClock.uptimeMillis(); invalidate(); }
    private java.util.function.BooleanSupplier videoFn, recFn;

    /** One quick setting in the top row: its key, a small title and the current value. */
    public static class Cell {
        final String key, title; final java.util.function.Supplier<String> value;
        public Cell(String key, String title, java.util.function.Supplier<String> value) { this.key = key; this.title = title; this.value = value; }
    }
    private List<Cell> cells;
    /** The top row of quick settings, where Open Camera's icons were (a column when the phone is on its side). */
    public void setTopRow(List<Cell> c) { cells = c; invalidate(); }
    /** Where the bar asks whether it's in video mode / recording (checked as it draws, a couple of times a second). */
    public void setState(java.util.function.BooleanSupplier isVideo, java.util.function.BooleanSupplier isRecording) { videoFn = isVideo; recFn = isRecording; invalidate(); }
    private java.util.function.BooleanSupplier pausedFn, snapFn, focusFn;
    private boolean paused, canSnap, focusing;
    /** While recording the bar shows the d-pad's jobs (left pause / resume, right photo); "Focusing..." while it focuses. */
    public void setRecKeys(java.util.function.BooleanSupplier isPaused, java.util.function.BooleanSupplier canSnapshot,
                           java.util.function.BooleanSupplier isFocusing) { pausedFn = isPaused; snapFn = canSnapshot; focusFn = isFocusing; invalidate(); }
    /** Settings > Viewfinder: Key hints, Space left. */
    public void setOptions(boolean badgesOn, boolean infoOn) { showBadges = badgesOn; showInfo = infoOn; invalidate(); }
    /** A small line under the chip: free space and how many photos / how much video fits. */
    public void setInfo(String s) { if (!s.equals(info)) { info = s; invalidate(); } }

    /** Where the top icons are (a row in portrait, a column when rotated), as one rectangle; null if none show. */
    private float measure(String s, float sizeDp) { float old = p.getTextSize(); p.setTextSize(sizeDp * dp); float w = p.measureText(s); p.setTextSize(old); return w; }

    private RectF anchorRect() {
        if (anchors == null) return null;
        RectF u = null; android.graphics.Rect r = new android.graphics.Rect();
        for (View v : anchors) {
            if (v == null || !v.isShown() || !v.getGlobalVisibleRect(r)) continue;
            RectF f = new RectF(r.left - me[0], r.top - me[1], r.right - me[0], r.bottom - me[1]);
            if (u == null) u = f; else u.union(f);
        }
        // Open Camera hides its icons during a shot: everything stays where it was instead of jumping for a moment
        if (u != null) { lastIcons = new RectF(u); lastW = getWidth(); lastH = getHeight(); }
        else if (lastIcons != null && lastW == getWidth() && lastH == getHeight()) u = new RectF(lastIcons);
        return u;
    }

    @Override protected void onDraw(Canvas c) {
        getLocationOnScreen(me);
        if (dark) { c.drawColor(Color.BLACK); return; }   // K8z: lid closed: nothing to look at in here
        if (flashAt >= 0) {   // the shutter flash: full white, fading out over 180 ms
            long t = android.os.SystemClock.uptimeMillis() - flashAt;
            if (t < 180) { c.drawColor(Color.argb((int) (230 * (1 - t / 180f)), 255, 255, 255)); postInvalidateOnAnimation(); }
            else flashAt = -1;
        }
        if (hidden != null) for (View v : hidden) if (v != null && v.getAlpha() != 0f) v.setAlpha(0f);
        try { video = videoFn != null && videoFn.getAsBoolean(); recording = recFn != null && recFn.getAsBoolean(); } catch (Throwable ignored) { }
        try {
            paused = recording && pausedFn != null && pausedFn.getAsBoolean(); canSnap = snapFn != null && snapFn.getAsBoolean();
            boolean f = focusFn != null && focusFn.getAsBoolean();
            if (f && !focusing) focusSince = android.os.SystemClock.uptimeMillis();
            focusing = f;
        } catch (Throwable ignored) { }
        postInvalidateDelayed(focusing ? 120 : 500);   // follows photo / video / recording without hooks into the camera
        // ---- the soft-key bar: Gallery | camera | Menu, like a feature phone's softkey row over the d-pad. Portrait: along
        //      the bottom. Landscape: a column on the side away from the icons (the d-pad's side), text still level.
        RectF icons = anchorRect();
        boolean land = getWidth() > getHeight();
        boolean iconsLeft = icons != null && icons.centerX() < getWidth() / 2f;
        RectF bar = land ? (iconsLeft ? new RectF(getWidth() - 72 * dp, 0, getWidth(), getHeight()) : new RectF(0, 0, 72 * dp, getHeight()))
                : new RectF(0, getHeight() - 46 * dp, getWidth(), getHeight());
        p.setStyle(Paint.Style.FILL); p.setColor(0x99000000);
        c.drawRect(bar, p);
        p.setColor(0x33FFFFFF);
        if (!land) c.drawRect(bar.left, bar.top, bar.right, bar.top + dp, p);
        else if (iconsLeft) c.drawRect(bar.left, 0, bar.left + dp, getHeight(), p);
        else c.drawRect(bar.right - dp, 0, bar.right, getHeight(), p);
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); p.setTextSize(14 * dp); p.setColor(Color.WHITE);
        String leftWord = recording ? (paused ? tr(R.string.pony_resume) : tr(R.string.pony_pause)) : tr(R.string.pony_gallery);
        String rightWord = recording ? (canSnap ? tr(R.string.pony_photo_2) : "") : tr(R.string.pony_menu);
        if (!land) {
            float ty = bar.centerY() + 5 * dp;
            p.setTextAlign(Paint.Align.LEFT); c.drawText(leftWord, 14 * dp, ty, p);
            p.setTextAlign(Paint.Align.RIGHT); c.drawText(rightWord, getWidth() - 14 * dp, ty, p);
            if (showBadges && !recording) {   // the keys, small, after the words
                p.setTextSize(11 * dp); p.setColor(0xFFFFB000);
                p.setTextAlign(Paint.Align.LEFT); c.drawText("6", 14 * dp + measure(tr(R.string.pony_gallery), 14) + 5 * dp, ty, p);
                p.setTextAlign(Paint.Align.RIGHT); c.drawText("*", getWidth() - 14 * dp - measure(tr(R.string.pony_menu), 14) - 5 * dp, ty, p);
            }
        } else {
            p.setTextAlign(Paint.Align.CENTER);
            if (recording) p.setTextSize(12 * dp);
            c.drawText(recording ? (canSnap ? tr(R.string.pony_photo_2) : "") : tr(R.string.pony_menu), bar.centerX(), 30 * dp, p);
            c.drawText(recording ? (paused ? tr(R.string.pony_resume) : tr(R.string.pony_pause)) : tr(R.string.pony_gallery), bar.centerX(), getHeight() - 24 * dp, p);
            p.setTextSize(14 * dp);
            if (showBadges && !recording) {
                p.setTextSize(11 * dp); p.setColor(0xFFFFB000);
                c.drawText("*", bar.centerX(), 45 * dp, p);
                c.drawText("6", bar.centerX(), getHeight() - 9 * dp, p);
            }
        }
        float bx = bar.centerX(), by = bar.centerY();
        p.setTextAlign(Paint.Align.LEFT);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * dp); p.setColor(Color.WHITE);
        c.drawRoundRect(new RectF(bx - 26 * dp, by - 15 * dp, bx + 26 * dp, by + 15 * dp), 15 * dp, 15 * dp, p);
        p.setStyle(Paint.Style.FILL);
        if (recording) { p.setColor(0xFFE53935); c.drawRect(bx - 6 * dp, by - 6 * dp, bx + 6 * dp, by + 6 * dp, p); }   // stop
        else if (video) {   // a little video camera
            p.setColor(Color.WHITE);
            c.drawRoundRect(new RectF(bx - 11 * dp, by - 6 * dp, bx + 3 * dp, by + 6 * dp), 2 * dp, 2 * dp, p);
            android.graphics.Path t = new android.graphics.Path();
            t.moveTo(bx + 4 * dp, by - 1 * dp); t.lineTo(bx + 11 * dp, by - 6 * dp); t.lineTo(bx + 11 * dp, by + 6 * dp); t.lineTo(bx + 4 * dp, by + 1 * dp); t.close();
            c.drawPath(t, p);
            p.setColor(0xFFE53935); c.drawCircle(bx - 7 * dp, by - 2 * dp, 1.6f * dp, p);
        } else {   // a little camera
            p.setColor(Color.WHITE);
            c.drawRoundRect(new RectF(bx - 11 * dp, by - 6 * dp, bx + 11 * dp, by + 8 * dp), 2.5f * dp, 2.5f * dp, p);
            c.drawRect(bx - 4 * dp, by - 9 * dp, bx + 4 * dp, by - 5 * dp, p);
            p.setColor(Color.BLACK); c.drawCircle(bx, by + 1 * dp, 4.5f * dp, p);
            p.setColor(Color.WHITE); c.drawCircle(bx, by + 1 * dp, 2.5f * dp, p);
        }
        // ---- "Focusing..." while the lens hunts for a shot (in the dark that can take a few seconds)
        if (focusing && android.os.SystemClock.uptimeMillis() - focusSince > 150) {
            int dots = (int) ((android.os.SystemClock.uptimeMillis() - focusSince) / 350 % 4);
            String fw = tr(R.string.pony_focusing, "...".substring(0, dots));
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); p.setTextSize(16 * dp);
            float tw = p.measureText(tr(R.string.pony_focusing_2));
            float cy = land ? getHeight() - 40 * dp : bar.top - 34 * dp, cx = land ? getWidth() / 2f : getWidth() / 2f;
            p.setStyle(Paint.Style.FILL); p.setColor(0x99000000);
            c.drawRoundRect(new RectF(cx - tw / 2 - 12 * dp, cy - 19 * dp, cx + tw / 2 + 12 * dp, cy + 9 * dp), 14 * dp, 14 * dp, p);
            p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.LEFT);
            c.drawText(fw, cx - tw / 2, cy, p);
            p.setTextAlign(Paint.Align.LEFT);
        }
        if (paused) {   // recording paused: say so at the top of the picture
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); p.setTextSize(15 * dp); p.setColor(0xFFFFB000);
            p.setTextAlign(Paint.Align.CENTER); c.drawText("PAUSED", getWidth() / 2f, getHeight() / 2f, p); p.setTextAlign(Paint.Align.LEFT);
        }
        // ---- the quick-settings row: over Open Camera's (now invisible) top icons, a cell per setting
        if (cells != null && !cells.isEmpty()) {
            RectF row = icons != null ? new RectF(icons) : new RectF(0, 0, getWidth(), 56 * dp);
            boolean column = icons != null && icons.height() > icons.width();
            if (!column) { row.left = 0; row.right = getWidth(); row.top = 0; row.bottom = Math.max(row.bottom, 50 * dp); }
            else { row.top = 0; row.bottom = getHeight(); if (iconsLeft) row.left = 0; else row.right = getWidth(); }
            p.setStyle(Paint.Style.FILL); p.setColor(0x80000000); c.drawRect(row, p);
            int n = cells.size();
            for (int i = 0; i < n; i++) {
                Cell cell = cells.get(i);
                RectF r = column ? new RectF(row.left, row.top + row.height() * i / n, row.right, row.top + row.height() * (i + 1) / n)
                        : new RectF(row.left + row.width() * i / n, row.top, row.left + row.width() * (i + 1) / n, row.bottom);
                String v; try { v = cell.value.get(); } catch (Throwable e) { v = ""; }
                p.setTextAlign(Paint.Align.CENTER); p.setShadowLayer(2 * dp, 0, 0, Color.BLACK);
                p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL)); p.setTextSize(10 * dp); p.setColor(0xFFBBBBBB);
                c.drawText(cell.title.toUpperCase(Locale.ROOT), r.centerX(), r.centerY() - 5 * dp, p);
                p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD)); p.setTextSize(14 * dp); p.setColor(Color.WHITE);
                float vw = p.measureText(v), max = r.width() - 6 * dp;
                if (vw > max && vw > 0) p.setTextSize(14 * dp * max / vw);
                c.drawText(v, r.centerX(), r.centerY() + 11 * dp, p);
                p.clearShadowLayer();
                if (showBadges) {   // the key, top right of the cell
                    float bx2 = r.right - 9 * dp, by2 = r.top + 9 * dp, rr = 7 * dp;
                    p.setStyle(Paint.Style.FILL); p.setColor(0xE6000000); c.drawCircle(bx2, by2, rr, p);
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.1f * dp); p.setColor(0xFFFFB000); c.drawCircle(bx2, by2, rr, p);
                    p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE);
                    p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD)); p.setTextSize(10 * dp);
                    c.drawText(cell.key, bx2, by2 + 3.5f * dp, p);
                }
                if (i > 0) {   // thin dividers
                    p.setColor(0x33FFFFFF);
                    if (column) c.drawRect(r.left + 8 * dp, r.top, r.right - 8 * dp, r.top + dp, p);
                    else c.drawRect(r.left, r.top + 8 * dp, r.left + dp, r.bottom - 8 * dp, p);
                }
            }
            p.setTextAlign(Paint.Align.LEFT);
        }
        // ---- the zoom: a small label in the free corner next to the bar (portrait: above it on the left; landscape:
        //      bottom, just inside the bar); its slider only while zooming (about 1.5 s)
        if (hasZoom && zoomMax > 1.01f) {
            float zx, zy;
            if (!land) { zx = 12 * dp; zy = bar.top - 10 * dp; }
            else if (iconsLeft) { zx = bar.left - 52 * dp; zy = getHeight() - 12 * dp; }
            else { zx = bar.right + 12 * dp; zy = getHeight() - 12 * dp; }
            p.setShadowLayer(2 * dp, 0, 0, Color.BLACK);
            p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD)); p.setTextSize(10 * dp); p.setColor(0xFFDDDDDD);
            c.drawText("ZOOM", zx, zy - 15 * dp, p);
            p.setTextSize(15 * dp); p.setColor(Color.WHITE);
            c.drawText(String.format(Locale.ROOT, "%.1f×", zoom), zx, zy, p);
            p.clearShadowLayer();
            long now = android.os.SystemClock.uptimeMillis();
            if (zoomAt >= 0 && now - zoomAt < 1500) {
                float len = Math.min(140 * dp, zy - 15 * dp - 50 * dp);
                float bottom = zy - 30 * dp, top = bottom - len, x = zx + 8 * dp;
                float f = (zoom - 1f) / (zoomMax - 1f);
                p.setColor(0x66000000); c.drawRoundRect(new RectF(x - 7 * dp, top - 7 * dp, x + 7 * dp, bottom + 7 * dp), 7 * dp, 7 * dp, p);
                p.setColor(0x88FFFFFF); c.drawRect(x - 1 * dp, top, x + 1 * dp, bottom, p);
                float ky = bottom - f * (bottom - top);
                p.setColor(0xFFFFB000); c.drawRect(x - 1.5f * dp, ky, x + 1.5f * dp, bottom, p);
                p.setColor(Color.WHITE); c.drawCircle(x, ky, 5 * dp, p);
                postInvalidateOnAnimation();
            }
        }
        // ---- the digit badges, bottom-right corner of each visible control
        if (badges != null && showBadges) {
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            p.setTextSize(11 * dp); p.setTextAlign(Paint.Align.CENTER);
            for (Badge b : badges) {
                if (b.v == null || b.v.getVisibility() != VISIBLE || !b.v.isShown() || b.v.getWidth() == 0) continue;
                if (!b.v.getGlobalVisibleRect(vis)) continue;   // the view as drawn (the zoom slider is rotated)
                float r = 8 * dp, x, y;
                if (b.key.equals("UD")) { x = vis.right - me[0] + r + 2 * dp; y = vis.top - me[1] + r; }   // beside the slider's top
                else { x = vis.right - me[0] - 7 * dp; y = vis.bottom - me[1] - 7 * dp; }
                x = Math.max(r + dp, Math.min(getWidth() - r - dp, x));   // never cut off by the screen edge
                y = Math.max(r + dp, Math.min(getHeight() - r - dp, y));
                p.setStyle(Paint.Style.FILL); p.setColor(0xE6000000); c.drawCircle(x, y, r, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f * dp); p.setColor(0xFFFFB000); c.drawCircle(x, y, r, p);
                p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE);
                if (b.key.equals("UD")) {   // up / down: two small arrows
                    android.graphics.Path t = new android.graphics.Path();
                    t.moveTo(x, y - 5 * dp); t.lineTo(x - 3.5f * dp, y - 1 * dp); t.lineTo(x + 3.5f * dp, y - 1 * dp); t.close();
                    t.moveTo(x, y + 5 * dp); t.lineTo(x - 3.5f * dp, y + 1 * dp); t.lineTo(x + 3.5f * dp, y + 1 * dp); t.close();
                    c.drawPath(t, p);
                }
                else c.drawText(b.key, x, y + 4 * dp, p);
            }
        }
        // ---- the mode chip, top left under the status line
        p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        p.setTextSize(13 * dp); p.setTextAlign(Paint.Align.LEFT);
        float tw = p.measureText(mode), cw = tw + 16 * dp, ch = 22 * dp;
        RectF ar = anchorRect(), chip;
        boolean chipLeftAligned = false;
        if (ar != null && ar.height() > ar.width()) {   // icons in a column (rotated): beside it, under the status text
            float top = getHeight() * 0.22f;
            if (ar.centerX() < getWidth() / 2f) { chip = new RectF(ar.right + 10 * dp, top, ar.right + 10 * dp + cw, top + ch); chipLeftAligned = true; }
            else chip = new RectF(ar.left - 10 * dp - cw, top, ar.left - 10 * dp, top + ch);
        } else {   // icons in a row: under its right end
            float right = ar != null ? ar.right - 6 * dp : getWidth() - 10 * dp, top = (ar != null ? ar.bottom : getHeight() * 0.12f) + 22 * dp;
            chip = new RectF(right - cw, top, right, top + ch);
        }
        p.setStyle(Paint.Style.FILL); p.setColor(0xB3000000); c.drawRoundRect(chip, 11 * dp, 11 * dp, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1 * dp); p.setColor(0xFFFFB000); c.drawRoundRect(chip, 11 * dp, 11 * dp, p);
        p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); c.drawText(mode, chip.left + 8 * dp, chip.bottom - 6 * dp, p);
        if (showInfo && !info.isEmpty()) {   // free space / shots left, right-aligned under the chip, with a soft shadow to read on any scene
            p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL)); p.setTextSize(12 * dp);
            p.setTextAlign(chipLeftAligned ? Paint.Align.LEFT : Paint.Align.RIGHT);
            p.setShadowLayer(2 * dp, 0, 0, Color.BLACK);
            c.drawText(info, chipLeftAligned ? chip.left : chip.right, chip.bottom + 15 * dp, p);
            p.clearShadowLayer(); p.setTextAlign(Paint.Align.LEFT);
        }
        // ---- the dial: the top of a big knurled wheel above the shutter, the chosen mode under the notch
        long now = android.os.SystemClock.uptimeMillis();
        if (!dialVisible(now) || stops == null) return;
        shown = dialPos(now);
        dialAlpha = now - lastTurn < HOLD_MS ? 1f : 1f - (now - lastTurn - HOLD_MS) / (float) FADE_MS;
        postInvalidateOnAnimation();   // keep drawing until it has faded
        int a = (int) (dialAlpha * 255);
        float w = getWidth(), R = w * 0.62f, cx = w / 2f, cy = getHeight() * 0.74f + R;
        float step = 24;   // degrees between stops
        p.setAlpha(a);
        p.setStyle(Paint.Style.FILL); p.setColor(Color.argb((int) (a * 0.85f), 20, 20, 22));
        c.drawCircle(cx, cy, R, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * dp); p.setColor(Color.argb(a, 150, 150, 155));
        c.drawCircle(cx, cy, R, p);
        // knurling on the rim, turning with the dial
        p.setStrokeWidth(1 * dp); p.setColor(Color.argb((int) (a * 0.6f), 200, 200, 205));
        float base = -shown * step;
        for (float d = -60; d <= 60; d += 4) {
            double t = Math.toRadians(-90 + d + (base % 4));
            float x1 = cx + (float) Math.cos(t) * (R - 7 * dp), y1 = cy + (float) Math.sin(t) * (R - 7 * dp);
            float x2 = cx + (float) Math.cos(t) * (R - 1 * dp), y2 = cy + (float) Math.sin(t) * (R - 1 * dp);
            c.drawLine(x1, y1, x2, y2, p);
        }
        // the labels, set round the wheel
        p.setStyle(Paint.Style.FILL); p.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < stops.size(); i++) {
            float ang = (i - shown) * step;
            if (Math.abs(ang) > 62) continue;
            boolean cur = i == stop && Math.abs(ang) < step / 2;
            p.setTextSize((cur ? 15 : 12) * dp);
            p.setColor(cur ? Color.argb(a, 255, 255, 255) : Color.argb((int) (a * (1 - Math.abs(ang) / 75f)), 190, 190, 195));
            c.save();
            c.rotate(ang, cx, cy);
            c.drawText(stops.get(i).toUpperCase(Locale.ROOT), cx, cy - R + 26 * dp, p);
            c.restore();
        }
        // the notch the chosen mode sits under
        p.setColor(Color.argb(a, 255, 176, 0));
        float ny = cy - R - 3 * dp;
        android.graphics.Path n = new android.graphics.Path();
        n.moveTo(cx - 7 * dp, ny - 8 * dp); n.lineTo(cx + 7 * dp, ny - 8 * dp); n.lineTo(cx, ny + 2 * dp); n.close();
        c.drawPath(n, p);
    }
}
