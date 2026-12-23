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

    /** Everything that is drawn over the camera picture. */
    public PonyOverlay(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        setFocusable(false); setClickable(false);
        setWillNotDraw(false);
        look();
    }

    // ---- the theme: Kisekae's accent and font, and bars and badges in the style of the applied theme's Android
    private int accent = 0xFFFFB000, top = 0x99000000, bottom = 0x99000000, line = 0x33FFFFFF;
    private float lineDp = 1, round = 1;      // round: 1 = circles, 0 = square corners
    private boolean gloss;                    // a hard edge in the middle, like the glossy bars of 2010
    private Typeface face = Typeface.DEFAULT, bold = Typeface.DEFAULT_BOLD;
    private static final float SLIM = 0.86f;   // the small texts: the theme font, a little narrower
    /** The theme's accent, light enough for dark ground (Open Camera's own marks use it too). */
    public int accent() { return accent; }
    private static int seen; private static long seenAt;
    /** The theme's accent for the editor, the gallery and the frames, light enough for their dark ground. */
    public static int accentOf(Context c) {
        long now = android.os.SystemClock.uptimeMillis();
        if (seen != 0 && now - seenAt < 2000) return seen;
        android.content.res.TypedArray a = new android.view.ContextThemeWrapper(c, android.R.style.Theme_DeviceDefault).obtainStyledAttributes(new int[]{android.R.attr.colorAccent});
        int v = a.getColor(0, 0xFFFFB000) | 0xFF000000; a.recycle();
        for (int i = 0; i < 8 && Color.luminance(v) < 0.22f; i++) v = Color.rgb(Color.red(v) + (255 - Color.red(v)) / 5, Color.green(v) + (255 - Color.green(v)) / 5, Color.blue(v) + (255 - Color.blue(v)) / 5);
        seen = v; seenAt = now; return v;
    }
    /** Reads the theme again (on opening and when the camera comes back to the front). */
    public final void look() {
        try {
            Context d = new android.view.ContextThemeWrapper(getContext(), android.R.style.Theme_DeviceDefault);
            android.content.res.TypedArray a = d.obtainStyledAttributes(new int[]{android.R.attr.colorAccent});
            accent = a.getColor(0, 0xFFFFB000) | 0xFF000000; a.recycle();
            // it sits on dark bars: a dark accent is lightened until it can be read
            for (int i = 0; i < 8 && Color.luminance(accent) < 0.22f; i++)
                accent = Color.rgb(Color.red(accent) + (255 - Color.red(accent)) / 6, Color.green(accent) + (255 - Color.green(accent)) / 6, Color.blue(accent) + (255 - Color.blue(accent)) / 6);
            Typeface t = new android.widget.TextView(d).getTypeface();
            face = t == null ? Typeface.DEFAULT : t; bold = Typeface.create(face, Typeface.BOLD);
        } catch (Throwable ignored) { }
        String era = android.provider.Settings.System.getString(getContext().getContentResolver(), "pony_theme");
        top = bottom = 0x99000000; line = 0x33FFFFFF; lineDp = 1; round = 1; gloss = false;
        switch (era == null ? "" : era) {
            case "a16": case "a22": top = 0xE0686868; bottom = 0xE0303030; line = 0xFF9A9A9A; round = 0.45f; break;   // the grey menus of 1.x and 2.2
            case "a23": top = 0xE0303030; bottom = 0xE0080808; line = 0xFF4A4A4A; round = 0.45f; break;
            case "a32": case "a40": case "a44": top = bottom = 0xB3000000; line = accent; lineDp = 2; round = 0.15f; break;   // Holo
            case "g2005": top = bottom = shade(accent, 0.28f); line = accent; lineDp = 2; round = 0; break;
            case "g2010": top = shade(accent, 0.62f); bottom = shade(accent, 0.22f); line = 0x99FFFFFF; gloss = true; round = 0.6f; break;
            case "flipped": top = bottom = 0xE617181A; line = accent; lineDp = 2; round = 0.3f; break;
            case "kyf42": top = 0xE62A2A2E; bottom = 0xE6050506; line = 0x66FFFFFF; round = 0.3f; break;
        }
        lk = new org.ponydroidos.look.PonyLook(getContext()); keyBar = lk.keyBar();
        cap = lk.flip == null ? null : new org.ponydroidos.look.Flip.Plate(lk.flip, org.ponydroidos.look.Flip.CAP, false, 6 * dp / 1.4f, dp / 1.4f, 3 * dp / 1.4f);
        invalidate();
    }
    /** A darker or lighter colour. */
    private static int shade(int c, float f) { return Color.argb(0xE6, (int) (Color.red(c) * f), (int) (Color.green(c) * f), (int) (Color.blue(c) * f)); }
    /** A bar; edge = the side with the line towards the picture: 0 left, 1 top, 2 right, 3 bottom. */
    private void panel(Canvas c, RectF r, int edge) {
        p.setStyle(Paint.Style.FILL); p.setColor(Color.BLACK);
        if (top == bottom) p.setColor(top);
        else if (gloss) p.setShader(new android.graphics.LinearGradient(0, r.top, 0, r.bottom, new int[]{top, shade(accent, 0.42f), bottom, shade(accent, 0.34f)},
                new float[]{0, 0.5f, 0.501f, 1}, android.graphics.Shader.TileMode.CLAMP));
        else p.setShader(new android.graphics.LinearGradient(0, r.top, 0, r.bottom, top, bottom, android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(r, p); p.setShader(null);
        float w = lineDp * dp; p.setColor(line);
        if (edge == 0) c.drawRect(r.left, r.top, r.left + w, r.bottom, p);
        else if (edge == 1) c.drawRect(r.left, r.top, r.right, r.top + w, p);
        else if (edge == 2) c.drawRect(r.right - w, r.top, r.right, r.bottom, p);
        else c.drawRect(r.left, r.bottom - w, r.right, r.bottom, p);
    }
    // ---- the key bar
    private org.ponydroidos.look.PonyLook lk; private android.graphics.drawable.Drawable keyBar;
    /** The glossy key of the Flipped theme, null with the others. */
    private android.graphics.drawable.Drawable cap;
    /** Draws the plate of a key. */
    private void plate(Canvas c, String key, float x, float y, float w) {
        if (cap != null) { cap.setBounds(Math.round(x), Math.round(y - 15 * dp), Math.round(x + w), Math.round(y + 15 * dp)); cap.draw(c); p.setStyle(Paint.Style.FILL); p.setColor(lk.flip.on); }
        else {
            p.setStyle(Paint.Style.FILL); p.setColor(accent); c.drawRoundRect(new RectF(x, y - 15 * dp, x + w, y + 15 * dp), 15 * dp * lk.round, 15 * dp * lk.round, p);
            p.setColor(org.ponydroidos.look.PonyLook.on(accent));
        }
         p.setTypeface(bold); p.setTextScaleX(1); p.setTextSize(17 * dp); p.setTextAlign(Paint.Align.CENTER);
        c.drawText(key, x + w / 2, y + 6 * dp, p);
    }
    /** How wide that plate is. */
    private float plateWidth(String key) { p.setTypeface(bold); p.setTextScaleX(1); p.setTextSize(17 * dp); return Math.max(30 * dp, p.measureText(key) + 12 * dp); }
    /** The largest size up to 18 the word fits with. */
    private void fit(String word, float room) {
        p.setTypeface(face); p.setTextScaleX(1); p.setTextSize(18 * dp);
        float w = p.measureText(word); if (w > room) p.setTextSize(Math.max(10 * dp, 18 * dp * room / w));
    }
    /** Draws a key with what it does. */
    private void job(Canvas c, String key, String word, float l, float r, float y) {
        if (word.isEmpty()) return;
        float kw = showBadges ? plateWidth(key) : 0, gap = showBadges ? 6 * dp : 0;
        fit(word, r - l - kw - gap); float x = l + (r - l - kw - gap - p.measureText(word)) / 2, size = p.getTextSize();
        if (showBadges) plate(c, key, x, y, kw);
        p.setTypeface(face); p.setTextSize(size); p.setColor(lk.keyText()); p.setTextAlign(Paint.Align.LEFT); c.drawText(word, x + kw + gap, y + size * 0.36f, p);
    }
    /** The same, below each other, for a phone held sideways. */
    private void jobColumn(Canvas c, String key, String word, RectF bar, float top) {
        if (word.isEmpty()) return;
        if (showBadges) { float kw = plateWidth(key); plate(c, key, bar.centerX() - kw / 2, top + 15 * dp, kw); }
        fit(word, bar.width() - 6 * dp); p.setTextSize(Math.min(15 * dp, p.getTextSize())); p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.CENTER);
        c.drawText(word, bar.centerX(), top + 47 * dp, p);
    }
    // ---- one small list at the top left of the picture: mode, time and battery, ISO and shutter, space left
    private boolean hideList = true; private long listAt = android.os.SystemClock.uptimeMillis();
    private static final long LIST_MS = 4000;
    private java.util.function.Supplier<String> isoFn; private java.util.function.IntSupplier isoColor;
    /** Where the ISO number comes from. */
    public void setIso(java.util.function.Supplier<String> text, java.util.function.IntSupplier colour) { isoFn = text; isoColor = colour; }
    /** Settings > Viewfinder: the list goes away a few seconds after the last key, any key brings it back. */
    public void setHideList(boolean on) { hideList = on; showList(); }
    /** Shows the list again; it fades after a while. */
    public void showList() { listAt = android.os.SystemClock.uptimeMillis(); invalidate(); }
    private int battery = -1; private long batteryAt = -60000;
    /** Draws the list: time, battery, space left and so on. */
    private void list(Canvas c) {
        long age = android.os.SystemClock.uptimeMillis() - listAt;
        if (hideList && age > LIST_MS + FADE_MS) return;
        int a = 255; if (hideList && age > LIST_MS) { a = (int) (255 * (1 - (age - LIST_MS) / (float) FADE_MS)); postInvalidateOnAnimation(); }
        else if (hideList) postInvalidateDelayed(LIST_MS - age + 10);
        if (listAt + age - batteryAt >= 60000) { battery = getContext().getSystemService(android.os.BatteryManager.class).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY); batteryAt = listAt + age; }
        float x = Math.max(0, was[0]) + 10 * dp, y = Math.max(0, was[1]) + 22 * dp; if (was[1] > 0) y += 4 * dp;
        p.setTypeface(bold); p.setTextScaleX(1); p.setTextSize(15 * dp); p.setTextAlign(Paint.Align.LEFT);
        String iso = isoFn == null ? "" : isoFn.get();
        String[] t = {mode, android.text.format.DateFormat.getTimeFormat(getContext()).format(new java.util.Date()) + (battery > 0 ? "  " + battery + "%" : ""), iso == null ? "" : iso, showInfo ? info : ""};
        for (int i = 0; i < t.length; i++) {
            if (t[i].isEmpty()) continue;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3 * dp); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(Color.BLACK); p.setAlpha(a * 3 / 4); c.drawText(t[i], x, y, p);   // an edge to read on any scene
            p.setStyle(Paint.Style.FILL); p.setColor(i == 0 ? accent : i == 2 && isoColor != null ? isoColor.getAsInt() | 0xFF000000 : Color.WHITE); p.setAlpha(a); c.drawText(t[i], x, y, p);
            y += 19 * dp;
        }
        p.setAlpha(255);
    }
    private View picture; private final int[] was = {-1, -1, -1, -1};
    /** The view with the live picture: it gets the room the bars leave. */
    public void setPicture(View v) { picture = v; }
    /** Finds the free strips beside the picture, so nothing lies over it. */
    private void strips(RectF icons, RectF bar, boolean land, boolean iconsLeft) {
        if (picture == null || getWidth() == 0) return;
        float l = 0, t = 0, r = 0, b = 0;
        if (!land) { t = Math.max(icons == null ? 0 : icons.bottom, 50 * dp); b = bar.height(); }
        else if (iconsLeft) { l = icons.right; r = bar.width(); }
        else { l = bar.width(); r = icons == null ? 0 : getWidth() - icons.left; }
        int[] n = {Math.round(l), Math.round(t), Math.round(r), Math.round(b)};
        if (java.util.Arrays.equals(n, was)) return;
        System.arraycopy(n, 0, was, 0, 4);
        picture.post(() -> {
            android.view.ViewGroup.MarginLayoutParams m = (android.view.ViewGroup.MarginLayoutParams) picture.getLayoutParams();
            m.setMargins(n[0], n[1], n[2], n[3]); picture.setLayoutParams(m);
            picture.setTranslationX((n[0] - n[2]) / 2f); picture.setTranslationY((n[1] - n[3]) / 2f);   // it is centred on the whole screen
        });
    }
    /** The plate behind a key's name. */
    private void key(Canvas c, float x, float y, float r) {
        RectF q = new RectF(x - r, y - r, x + r, y + r);
        p.setStyle(Paint.Style.FILL); p.setColor(0xE6000000); c.drawRoundRect(q, r * round, r * round, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f * dp); p.setColor(accent); c.drawRoundRect(q, r * round, r * round, p);
    }
    @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) look(); }

    /** Which controls get their key drawn on them. */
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
    /** Where the dial is now. Done by time, as animations are switched off. */
    private float dialPos(long now) {
        float t = Math.min(1f, (now - turnAt) / (float) TURN_MS);
        t = 1 - (1 - t) * (1 - t);   // ease out
        return turnFrom + (stop - turnFrom) * t;
    }
    /** Whether the dial still shows. */
    private boolean dialVisible(long now) { return lastTurn >= 0 && now - lastTurn < HOLD_MS + FADE_MS; }

    /** The name of the mode. */
    public void setMode(String label) { String m = label.toUpperCase(Locale.ROOT); if (!m.equals(mode)) { mode = m; showList(); } }

    private long flashAt = -1;
    private boolean dark;
    /** K8z: lid closed: everything black (the outer screen is the viewfinder). */
    public void setDark(boolean d) { dark = d; invalidate(); }
    /** A white flash over the screen when a photo is taken. */
    public static volatile long lastFlash = -1;   // the outer viewfinder flashes too (Jecka, Dec 20)
    /** The white flash when a photo is taken. */
    public void flash() { flashAt = android.os.SystemClock.uptimeMillis(); lastFlash = flashAt; invalidate(); }

    private RectF lastIcons; private int lastW, lastH;
    private List<View> anchors; private String info = "";
    /** The controls to stay away from. */
    public void setChipAnchors(List<View> v) { anchors = v; invalidate(); }
    private boolean showBadges = true, showInfo = true;

    // ---- the soft-key bar (feature-phone style) and the zoom label
    private List<View> hidden;
    private long focusSince;
    private float zoom = 1, zoomMax = 1; private long zoomAt = -1; private boolean hasZoom;
    private boolean video, recording;
    /** The shutter / video / gallery touch buttons stay touchable but invisible: the soft-key bar stands in for them. */
    public void setHidden(List<View> v) { hidden = v; invalidate(); }
    /** The zoom changed. */
    public void zoomChanged(float r, float max, boolean show) { zoom = r; zoomMax = Math.max(1f, max); hasZoom = true; if (show) zoomAt = android.os.SystemClock.uptimeMillis(); invalidate(); }
    private java.util.function.BooleanSupplier videoFn, recFn;

    /** One quick setting in the top row: its key, a small title and the current value. */
    public static class Cell {
        final String key, title; final java.util.function.Supplier<String> value;
        /** One setting in the row at the top. */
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

    /** The space those controls take together. */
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

    private PonyLesson lesson;
    /** The lesson about focusing; null when there is none. */
    public void setLesson(PonyLesson l) { lesson = l; invalidate(); }
    public PonyLesson lesson() { return lesson != null && lesson.isOpen() ? lesson : null; }

    /** Draws it all. */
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
        postInvalidateDelayed(focusing || lesson() != null ? 120 : 500);   // follows photo / video / recording without hooks into the camera
        // ---- the key bar all our apps have: * on the left, the shutter in the middle. Upright along the bottom, on its
        //      side a column away from the icons. The picture gets the room between the bars: nothing lies over it.
        RectF icons = anchorRect();
        boolean land = getWidth() > getHeight();
        boolean iconsLeft = icons != null && icons.centerX() < getWidth() / 2f;
        RectF bar = land ? (iconsLeft ? new RectF(getWidth() - 72 * dp, 0, getWidth(), getHeight()) : new RectF(0, 0, 72 * dp, getHeight()))
                : new RectF(0, getHeight() - 52 * dp, getWidth(), getHeight());
        strips(icons, bar, land, iconsLeft);
        if (land) panel(c, bar, iconsLeft ? 0 : 2);
        else { keyBar.setBounds(0, (int) bar.top, getWidth(), getHeight()); keyBar.draw(c); }
        String leftKey = recording ? "◀" : "✱", leftWord = recording ? (paused ? tr(R.string.pony_resume) : tr(R.string.pony_pause)) : tr(R.string.pony_menu);
        String rightKey = recording ? "▶" : "6", rightWord = recording ? (canSnap ? tr(R.string.pony_photo_2) : "") : tr(R.string.pony_gallery);
        if (!land) {
            float half = getWidth() / 2f - 30 * dp;
            job(c, leftKey, leftWord, 4 * dp, half - 2 * dp, bar.centerY());
            job(c, rightKey, rightWord, getWidth() - half + 2 * dp, getWidth() - 4 * dp, bar.centerY());
        } else {   // key above its job
            jobColumn(c, recording ? rightKey : leftKey, recording ? rightWord : leftWord, bar, 10 * dp);
            jobColumn(c, recording ? leftKey : rightKey, recording ? leftWord : rightWord, bar, getHeight() - 62 * dp);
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
        if (lesson() != null && !recording) {
            float l = land && !iconsLeft ? bar.right : 0, r = land && iconsLeft ? bar.left : getWidth();
            lesson.draw(c, l, r, land ? getHeight() - 8 * dp : bar.top - 62 * dp, accent, face, bold);
        }
        // ---- "Focusing..." while the lens hunts for a shot (in the dark that can take a few seconds)
        if (focusing && android.os.SystemClock.uptimeMillis() - focusSince > 150) {
            int dots = (int) ((android.os.SystemClock.uptimeMillis() - focusSince) / 350 % 4);
            String fw = tr(R.string.pony_focusing, "...".substring(0, dots));
            p.setTypeface(face); p.setTextScaleX(1); p.setTextSize(16 * dp);
            float tw = p.measureText(tr(R.string.pony_focusing_2));
            float cy = land ? getHeight() - 40 * dp : bar.top - 34 * dp, cx = land ? getWidth() / 2f : getWidth() / 2f;
            p.setStyle(Paint.Style.FILL); p.setColor(0x99000000);
            c.drawRoundRect(new RectF(cx - tw / 2 - 12 * dp, cy - 19 * dp, cx + tw / 2 + 12 * dp, cy + 9 * dp), 14 * dp, 14 * dp, p);
            p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.LEFT);
            c.drawText(fw, cx - tw / 2, cy, p);
            p.setTextAlign(Paint.Align.LEFT);
        }
        if (paused) {   // recording paused: say so at the top of the picture
            p.setTypeface(bold); p.setTextScaleX(1); p.setTextSize(15 * dp); p.setColor(accent);
            p.setTextAlign(Paint.Align.CENTER); c.drawText(tr(R.string.pony_paused), getWidth() / 2f, getHeight() / 2f, p); p.setTextAlign(Paint.Align.LEFT);
        }
        // ---- the quick-settings row: over Open Camera's (now invisible) top icons, a cell per setting
        if (cells != null && !cells.isEmpty()) {
            RectF row = icons != null ? new RectF(icons) : new RectF(0, 0, getWidth(), 56 * dp);
            boolean column = icons != null && icons.height() > icons.width();
            if (!column) { row.left = 0; row.right = getWidth(); row.top = 0; row.bottom = Math.max(row.bottom, 50 * dp); }
            else { row.top = 0; row.bottom = getHeight(); if (iconsLeft) row.left = 0; else row.right = getWidth(); }
            panel(c, row, !column ? 3 : iconsLeft ? 2 : 0);
            int n = cells.size();
            for (int i = 0; i < n; i++) {
                Cell cell = cells.get(i);
                RectF r = column ? new RectF(row.left, row.top + row.height() * i / n, row.right, row.top + row.height() * (i + 1) / n)
                        : new RectF(row.left + row.width() * i / n, row.top, row.left + row.width() * (i + 1) / n, row.bottom);
                String v; try { v = cell.value.get(); } catch (Throwable e) { v = ""; }
                p.setTextAlign(Paint.Align.CENTER); p.setShadowLayer(2 * dp, 0, 0, Color.BLACK);
                p.setTypeface(face); p.setTextScaleX(SLIM); p.setTextSize(10 * dp); p.setColor(0xFFBBBBBB);
                String title = cell.title.toUpperCase(Locale.ROOT);
                float tw0 = p.measureText(title), max0 = r.width() - 4 * dp;
                if (tw0 > max0) p.setTextSize(10 * dp * max0 / tw0);   // wide theme fonts and long translations
                float low = column ? 5 * dp : 0;   // clear of the key plate
                c.drawText(title, r.centerX(), r.centerY() - 5 * dp + low, p);
                p.setTypeface(bold); p.setTextScaleX(SLIM); p.setTextSize(14 * dp); p.setColor(Color.WHITE);
                float vw = p.measureText(v), max = r.width() - 6 * dp;
                if (vw > max && vw > 0) p.setTextSize(14 * dp * max / vw);
                c.drawText(v, r.centerX(), r.centerY() + 11 * dp + low, p);
                p.clearShadowLayer();
                if (showBadges) {   // the key, top right of the cell
                    float bx2 = r.right - 9 * dp, by2 = r.top + 9 * dp, rr = 7 * dp;
                    key(c, bx2, by2, rr);
                    p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE);
                    p.setTypeface(bold); p.setTextScaleX(1); p.setTextSize(10 * dp);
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
        if (hasZoom && zoomMax > 1.01f && !(dialVisible(android.os.SystemClock.uptimeMillis()) && stops != null)) {   // the dial turns there
            float zx, zy;
            if (!land) { zx = 12 * dp; zy = bar.top - 10 * dp; }
            else if (iconsLeft) { zx = bar.left - 52 * dp; zy = getHeight() - 12 * dp; }
            else { zx = bar.right + 12 * dp; zy = getHeight() - 12 * dp; }
            p.setShadowLayer(2 * dp, 0, 0, Color.BLACK);
            p.setTypeface(bold); p.setTextScaleX(SLIM); p.setTextSize(10 * dp); p.setColor(0xFFDDDDDD);
            c.drawText(tr(R.string.pony_zoom), zx, zy - 15 * dp, p);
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
                p.setColor(accent); c.drawRect(x - 1.5f * dp, ky, x + 1.5f * dp, bottom, p);
                p.setColor(Color.WHITE); c.drawCircle(x, ky, 5 * dp, p);
                postInvalidateOnAnimation();
            }
        }
        // ---- the digit badges, bottom-right corner of each visible control
        if (badges != null && showBadges) {
            p.setTypeface(bold); p.setTextScaleX(1);
            p.setTextSize(11 * dp); p.setTextAlign(Paint.Align.CENTER);
            for (Badge b : badges) {
                if (b.v == null || b.v.getVisibility() != VISIBLE || !b.v.isShown() || b.v.getWidth() == 0) continue;
                if (!b.v.getGlobalVisibleRect(vis)) continue;   // the view as drawn (the zoom slider is rotated)
                float r = 8 * dp, x, y;
                if (b.key.equals("UD")) { x = vis.right - me[0] + r + 2 * dp; y = vis.top - me[1] + r; }   // beside the slider's top
                else { x = vis.right - me[0] - 7 * dp; y = vis.bottom - me[1] - 7 * dp; }
                x = Math.max(r + dp, Math.min(getWidth() - r - dp, x));   // never cut off by the screen edge
                y = Math.max(r + dp, Math.min(getHeight() - r - dp, y));
                key(c, x, y, r);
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
        list(c);
        // ---- the dial: the top of a big knurled wheel above the shutter, the chosen mode under the notch
        long now = android.os.SystemClock.uptimeMillis();
        if (!dialVisible(now) || stops == null) return;
        shown = dialPos(now);
        dialAlpha = now - lastTurn < HOLD_MS ? 1f : 1f - (now - lastTurn - HOLD_MS) / (float) FADE_MS;
        postInvalidateOnAnimation();   // keep drawing until it has faded
        int a = (int) (dialAlpha * 255);
        float w = getWidth(), R = w * 0.62f, cx = w / 2f, cy = getHeight() * 0.74f + R;
        float step = 24;   // degrees between stops
        c.save(); c.clipRect(land ? iconsLeft ? icons.right : bar.right : 0, 0, land ? iconsLeft ? bar.left : icons == null ? w : icons.left : w, land ? getHeight() : bar.top);   // not over the bars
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
        p.setColor((accent & 0xFFFFFF) | (a << 24));
        float ny = cy - R - 3 * dp;
        android.graphics.Path n = new android.graphics.Path();
        n.moveTo(cx - 7 * dp, ny - 8 * dp); n.lineTo(cx + 7 * dp, ny - 8 * dp); n.lineTo(cx, ny + 2 * dp); n.close();
        c.drawPath(n, p); c.restore();
    }
}
