package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Toast;

import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** PonyDroidOS: a keypad photo editor. Every change is a setting (rotation, flip, crop, colour, size), shown live on a
 *  screen-sized copy and applied to the full photo when saving, so the original is never touched unless asked.
 *  1 Rotate, 2 Flip, 3 Crop, 4 Adjust, 5 Filters, 6 Auto, 7 Resize, 0 Reset, # Save, Back = leave (asks first). */
public class PonyEditor extends Activity {
    // ---- the edit
    int rot;                     // quarter turns clockwise
    boolean flipH, flipV;
    RectF crop = new RectF(0, 0, 1, 1);   // in the rotated / flipped picture, 0..1
    float bright, contrast, sat, warmth;  // -1..1 each
    int filter;                  // index into FILTERS
    float[] auto;                // auto-enhance: per-channel scale and offset, or null
    float scale = 1;             // resize on save

    static final String[] FILTERS = {tr(R.string.pony_t_none), "B&W", tr(R.string.pony_sepia), tr(R.string.pony_vivid), tr(R.string.pony_cool), tr(R.string.pony_warm), tr(R.string.pony_vintage), tr(R.string.pony_faded), tr(R.string.pony_noir), tr(R.string.pony_punch)};
    static final String[] ADJ = {tr(R.string.pony_brightness), tr(R.string.pony_contrast), tr(R.string.pony_saturation), tr(R.string.pony_warmth)};
    static final String[] TOOLS = {tr(R.string.pony_t_1_rotate), tr(R.string.pony_t_2_flip), tr(R.string.pony_t_3_crop), tr(R.string.pony_t_4_adjust), tr(R.string.pony_t_5_filter), tr(R.string.pony_t_6_auto), tr(R.string.pony_t_7_resize), tr(R.string.pony_t_8_text), tr(R.string.pony_t_9_date), tr(R.string.pony_stickers), tr(R.string.pony_t_0_layers), tr(R.string.pony_save)};
    static final int REQ_STICKER = 31;

    /** A text or date stamp on the photo: one of 9 spots, size, colour, font, backdrop. Stays editable until saving. */
    static final class Layer {
        String text; boolean date; int spot = 8;   // 0..8, left to right, top to bottom (8 = bottom right)
        String dateFormat = "''yy MM dd";
        // stickers (emoji, GIF / image): free position (centre, 0..1), size of the shorter side, angle
        boolean sticker; String emoji; Bitmap bmp; float x = 0.5f, y = 0.5f, angle;
        float size = 0.06f;                          // of the picture's shorter side
        int colour, font, back;
    }
    static final int[] COLOURS = {0xFFFF8A1F, 0xFFFFFFFF, 0xFF000000, 0xFFFFE14D, 0xFFFF4F6D, 0xFF4FD7FF, 0xFF7CFF6B, 0xFFC78BFF};
    static final String[] COLOUR_NAMES = {tr(R.string.pony_film_orange), tr(R.string.pony_white), tr(R.string.pony_black), tr(R.string.pony_yellow), tr(R.string.pony_pink), tr(R.string.pony_cyan), tr(R.string.pony_lime), tr(R.string.pony_lilac)};
    static final String[] FONTS = {tr(R.string.pony_mono), tr(R.string.pony_sans), tr(R.string.pony_serif), tr(R.string.pony_condensed)};
    static final String[] BACKS = {tr(R.string.pony_no_backdrop), tr(R.string.pony_glow), tr(R.string.pony_dark_box), tr(R.string.pony_light_box), tr(R.string.pony_outline)};
    final java.util.List<Layer> layers = new java.util.ArrayList<>();
    Layer sel;

    // ---- the screen
    enum Mode { TOOLS, CROP, ADJUST, FILTER, LAYER }
    Mode mode = Mode.TOOLS;
    int adjIndex;
    RectF cropEdit;              // the frame while cropping
    float cropAspect;            // 0 = free
    Bitmap preview;              // screen-sized, unrotated
    Uri uri; String name, vol;
    boolean dirty;
    EditView view;
    final ExecutorService pool = Executors.newSingleThreadExecutor();
    final Handler main = new Handler(Looper.getMainLooper());

    /** The photo editor. The photo itself never changes: saving makes a new one. */
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        uri = getIntent().getData(); name = getIntent().getStringExtra("name"); vol = getIntent().getStringExtra("vol");
        view = new EditView(this);
        setContentView(view);
        pool.execute(() -> {
            try {
                Bitmap bm = decode(1200);
                main.post(() -> { preview = bm; view.invalidate(); });
            } catch (Throwable e) { main.post(() -> { toast(tr(R.string.pony_couldnt_open_the_photo)); finish(); }); }
        });
    }

    @Override protected void onDestroy() { super.onDestroy(); pool.shutdownNow(); }

    /** Reads the photo, not larger than this. Editing uses a small copy, saving the large one. */
    Bitmap decode(int maxSide) throws java.io.IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri), (d, info, src) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight(), s = 1;
            if (maxSide > 0) while (Math.max(w, h) / (s * 2) >= maxSide) s *= 2;
            d.setTargetSampleSize(s);
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            d.setMutableRequired(false);
        });
    }

    /** A short message. */
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ------------------------------------------------------------ the colour part, as one ColorMatrix

    /** All colour changes in one step. */
    ColorMatrix colour() {
        ColorMatrix m = new ColorMatrix();
        if (auto != null) m.postConcat(new ColorMatrix(new float[]{auto[0], 0, 0, 0, auto[1], 0, auto[2], 0, 0, auto[3], 0, 0, auto[4], 0, auto[5], 0, 0, 0, 1, 0}));
        float c = 1 + contrast * 0.6f, t = (1 - c) * 128 + bright * 70;
        m.postConcat(new ColorMatrix(new float[]{c, 0, 0, 0, t, 0, c, 0, 0, t, 0, 0, c, 0, t, 0, 0, 0, 1, 0}));
        ColorMatrix s = new ColorMatrix(); s.setSaturation(1 + sat); m.postConcat(s);
        float w = warmth * 25;
        m.postConcat(new ColorMatrix(new float[]{1, 0, 0, 0, w, 0, 1, 0, 0, w * 0.3f, 0, 0, 1, 0, -w, 0, 0, 0, 1, 0}));
        m.postConcat(filterMatrix(filter));
        return m;
    }

    /** The colours of a filter. */
    static ColorMatrix filterMatrix(int f) {
        ColorMatrix m = new ColorMatrix();
        switch (FILTERS[f]) {
            case "B&W": m.setSaturation(0); break;
            case "Sepia": m.setSaturation(0); m.postConcat(new ColorMatrix(new float[]{1, 0, 0, 0, 30, 0, 1, 0, 0, 10, 0, 0, 1, 0, -25, 0, 0, 0, 1, 0})); break;
            case "Vivid": m.setSaturation(1.5f); m.postConcat(contrastM(1.12f)); break;
            case "Cool": m.set(new float[]{0.95f, 0, 0, 0, -8, 0, 1, 0, 0, 0, 0, 0, 1.08f, 0, 14, 0, 0, 0, 1, 0}); break;
            case "Warm": m.set(new float[]{1.08f, 0, 0, 0, 12, 0, 1.02f, 0, 0, 4, 0, 0, 0.9f, 0, -10, 0, 0, 0, 1, 0}); break;
            case "Vintage": m.setSaturation(0.6f); m.postConcat(new ColorMatrix(new float[]{0.9f, 0, 0, 0, 30, 0, 0.85f, 0, 0, 25, 0, 0, 0.7f, 0, 20, 0, 0, 0, 1, 0})); break;
            case "Faded": m.setSaturation(0.75f); m.postConcat(new ColorMatrix(new float[]{0.8f, 0, 0, 0, 40, 0, 0.8f, 0, 0, 40, 0, 0, 0.8f, 0, 45, 0, 0, 0, 1, 0})); break;
            case "Noir": m.setSaturation(0); m.postConcat(contrastM(1.5f)); break;
            case "Punch": m.setSaturation(1.35f); m.postConcat(contrastM(1.3f)); break;
        }
        return m;
    }
    /** More or less contrast. */
    static ColorMatrix contrastM(float c) { float t = (1 - c) * 128; return new ColorMatrix(new float[]{c, 0, 0, 0, t, 0, c, 0, 0, t, 0, 0, c, 0, t, 0, 0, 0, 1, 0}); }

    /** Auto-enhance: stretch each channel so its darkest 0.5 % goes black and its brightest 0.5 % goes white. */
    float[] measureAuto(Bitmap b) {
        int[] hr = new int[256], hg = new int[256], hb = new int[256];
        int w = b.getWidth(), h = b.getHeight(), step = Math.max(1, (int) Math.sqrt(w * (double) h / 40000));
        int n = 0;
        for (int y = 0; y < h; y += step) for (int x = 0; x < w; x += step) {
            int px = b.getPixel(x, y); hr[(px >> 16) & 255]++; hg[(px >> 8) & 255]++; hb[px & 255]++; n++;
        }
        float[] out = new float[6]; int[][] hs = {hr, hg, hb};
        for (int ch = 0; ch < 3; ch++) {
            int lo = 0, hi = 255, acc = 0, cut = Math.max(1, n / 200);
            while (lo < 255 && (acc += hs[ch][lo]) < cut) lo++;
            acc = 0;
            while (hi > 0 && (acc += hs[ch][hi]) < cut) hi--;
            if (hi - lo < 30) { lo = 0; hi = 255; }
            float sc = 255f / (hi - lo);
            sc = Math.min(sc, 1.8f);   // gentle
            out[ch * 2] = sc; out[ch * 2 + 1] = -lo * sc;
        }
        return out;
    }

    // ------------------------------------------------------------ the geometry part

    /** The source picture turned and flipped (no crop yet), as a matrix from source pixels to the turned picture. */
    Matrix turn(int w, int h) {
        Matrix m = new Matrix();
        m.postScale(flipH ? -1 : 1, flipV ? -1 : 1, w / 2f, h / 2f);
        m.postRotate(rot * 90, w / 2f, h / 2f);
        RectF r = new RectF(0, 0, w, h); m.mapRect(r);
        m.postTranslate(-r.left, -r.top);
        return m;
    }
    /** How wide the photo is after turning. */
    int turnedW(Bitmap b) { return rot % 2 == 0 ? b.getWidth() : b.getHeight(); }
    /** How high the photo is after turning. */
    int turnedH(Bitmap b) { return rot % 2 == 0 ? b.getHeight() : b.getWidth(); }

    /** The whole edit applied to a picture: turn, flip, crop, colour, resize. */
    Bitmap render(Bitmap src, float resize) {
        int tw = turnedW(src), th = turnedH(src);
        RectF c = new RectF(crop.left * tw, crop.top * th, crop.right * tw, crop.bottom * th);
        int ow = Math.max(1, Math.round(c.width() * resize)), oh = Math.max(1, Math.round(c.height() * resize));
        Bitmap out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Matrix m = turn(src.getWidth(), src.getHeight());
        m.postTranslate(-c.left, -c.top);
        m.postScale(resize, resize);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(colour()));
        cv.drawBitmap(src, m, p);
        drawLayers(cv, 0, 0, ow, oh, false);
        return out;
    }

    // ------------------------------------------------------------ keys

    /** The keys, for the tool that is open. */
    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (preview == null) return super.onKeyDown(k, e);
        switch (mode) {
            case CROP: return cropKey(k) || super.onKeyDown(k, e);
            case ADJUST: return adjustKey(k) || super.onKeyDown(k, e);
            case FILTER: return filterKey(k) || super.onKeyDown(k, e);
            case LAYER: return layerKey(k) || super.onKeyDown(k, e);
            default: break;
        }
        switch (k) {
            case KeyEvent.KEYCODE_1: rot = (rot + 1) % 4; crop.set(0, 0, 1, 1); changed(); return true;
            case KeyEvent.KEYCODE_2:
                new AlertDialog.Builder(this).setTitle(tr(R.string.pony_flip)).setItems(new String[]{tr(R.string.pony_left_right), tr(R.string.pony_upside_down)}, (d, w) -> {
                    if (w == 0) flipH = !flipH; else flipV = !flipV; changed();
                }).show();
                return true;
            case KeyEvent.KEYCODE_3: startCrop(); return true;
            case KeyEvent.KEYCODE_4: mode = Mode.ADJUST; view.invalidate(); return true;
            case KeyEvent.KEYCODE_5: mode = Mode.FILTER; view.invalidate(); return true;
            case KeyEvent.KEYCODE_6: auto = auto == null ? measureAuto(preview) : null; changed(); toast(auto == null ? tr(R.string.pony_auto_enhance_off) : tr(R.string.pony_auto_enhanced)); return true;
            case KeyEvent.KEYCODE_7: resizeMenu(); return true;
            case KeyEvent.KEYCODE_8: askText(null); return true;
            case KeyEvent.KEYCODE_9: addDate(); return true;
            case KeyEvent.KEYCODE_STAR: startActivityForResult(new android.content.Intent(this, PonyStickers.class), REQ_STICKER); return true;
            case KeyEvent.KEYCODE_0:   // pick a placed stamp / sticker to change it
                if (layers.isEmpty()) { toast(tr(R.string.pony_nothing_placed_yet_8_text_9_date)); return true; }
                sel = layers.get((layers.indexOf(sel) + 1) % layers.size()); mode = Mode.LAYER; view.invalidate(); return true;
            case KeyEvent.KEYCODE_POUND: case KeyEvent.KEYCODE_DPAD_CENTER: save(); return true;
        }
        return super.onKeyDown(k, e);
    }

    /** Something changed: draw again. */
    void changed() { dirty = true; view.invalidate(); }

    /** Back leaves the tool first, and asks before changes are lost. */
    @Override public void onBackPressed() {
        if (mode != Mode.TOOLS) { mode = Mode.TOOLS; view.invalidate(); return; }
        if (!dirty) { super.onBackPressed(); return; }
        new AlertDialog.Builder(this).setTitle(tr(R.string.pony_edited_photo))
                .setItems(new String[]{tr(R.string.pony_save_a_copy), tr(R.string.pony_leave_without_saving), tr(R.string.pony_undo_all_changes), tr(R.string.pony_keep_editing)}, (d, w) -> {
                    if (w == 0) save();
                    else if (w == 1) finish();
                    else if (w == 2) { undoAll(); toast(tr(R.string.pony_all_changes_undone)); }
                }).show();
    }

    /** Back to the photo as it was. */
    void undoAll() {
        rot = 0; flipH = flipV = false; crop.set(0, 0, 1, 1); bright = contrast = sat = warmth = 0; filter = 0; auto = null; scale = 1;
        for (Layer l : layers) if (l.bmp != null) l.bmp.recycle();
        layers.clear(); sel = null; dirty = false; view.invalidate();
    }

    // ------------------------------------------------------------ stickers
    @Override protected void onActivityResult(int req, int res, android.content.Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_STICKER || res != RESULT_OK || data == null) return;
        String kind = data.getStringExtra(PonyStickers.KIND), v = data.getStringExtra(PonyStickers.VALUE);
        if (kind == null || v == null) return;
        Layer target = pendingReplace; pendingReplace = null;
        if (kind.equals("kaomoji")) {   // a text stamp: colour, font, backdrop like the others
            Layer l = target != null && !target.sticker ? target : new Layer();
            l.text = v; l.font = 1; l.back = 2; l.colour = 1; l.spot = 4; l.size = 0.07f;
            if (!layers.contains(l)) { if (target != null) layers.set(layers.indexOf(target), l); else layers.add(l); }
            sel = l; mode = Mode.LAYER; changed(); return;
        }
        Layer l = new Layer(); l.sticker = true; l.size = 0.28f;
        if (target != null && target.sticker) { l.x = target.x; l.y = target.y; l.size = target.size; l.angle = target.angle; }
        if (kind.equals("emoji")) l.emoji = v;
        else {
            try {
                Object src = kind.equals("asset") ? v : android.net.Uri.parse(v);
                ImageDecoder.Source so = src instanceof android.net.Uri ? ImageDecoder.createSource(getContentResolver(), (android.net.Uri) src)
                        : ImageDecoder.createSource(getAssets(), (String) src);
                l.bmp = ImageDecoder.decodeBitmap(so, (dec, info, s2) -> {   // the first frame of an animated one, up to 512 px
                    int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                    float k = Math.min(1f, 512f / Math.max(w, h));
                    dec.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
                    dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            } catch (Throwable e) { toast(tr(R.string.pony_couldnt_open_that_sticker)); return; }
        }
        if (target != null) { int i = layers.indexOf(target); if (target.bmp != null) target.bmp.recycle(); layers.set(i, l); }
        else layers.add(l);
        sel = l; mode = Mode.LAYER; changed();
    }
    Layer pendingReplace;

    // sticker keys: d-pad moves, 2 / 8 size, 1 / 3 turn, 5 swap, 0 remove, * next, centre done
    boolean stickerKey(int k, Layer l) {
        float step = 0.03f;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: l.x = Math.max(0, l.x - step); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: l.x = Math.min(1, l.x + step); break;
            case KeyEvent.KEYCODE_DPAD_UP: l.y = Math.max(0, l.y - step); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: l.y = Math.min(1, l.y + step); break;
            case KeyEvent.KEYCODE_2: l.size = Math.min(1.2f, l.size * 1.12f); break;
            case KeyEvent.KEYCODE_8: l.size = Math.max(0.04f, l.size / 1.12f); break;
            case KeyEvent.KEYCODE_1: l.angle -= 15; break;
            case KeyEvent.KEYCODE_3: l.angle += 15; break;
            case KeyEvent.KEYCODE_5: pendingReplace = l; startActivityForResult(new android.content.Intent(this, PonyStickers.class), REQ_STICKER); return true;
            case KeyEvent.KEYCODE_0: layers.remove(l); if (l.bmp != null) l.bmp.recycle(); sel = null; mode = Mode.TOOLS; changed(); toast(tr(R.string.pony_removed)); return true;
            case KeyEvent.KEYCODE_STAR: sel = layers.get((layers.indexOf(l) + 1) % layers.size()); break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: mode = Mode.TOOLS; break;
            default: return false;
        }
        dirty = true; view.invalidate();
        return true;
    }

    // crop: pick a shape, then the d-pad moves the frame, 2 / 8 grow / shrink it, centre applies
    void startCrop() {
        String[] l = {tr(R.string.pony_free_as_it_is_now), tr(R.string.pony_square_1_1), "4:3", "3:4", "16:9", "9:16"};
        float[] a = {0, 1, 4 / 3f, 3 / 4f, 16 / 9f, 9 / 16f};
        new AlertDialog.Builder(this).setTitle(tr(R.string.pony_crop_shape)).setItems(l, (d, w) -> {
            cropAspect = a[w];
            float tw = turnedW(preview), th = turnedH(preview);
            RectF r = new RectF(crop);
            if (cropAspect > 0) {   // the biggest frame of that shape, centred
                float pw = tw, ph = th;
                if (pw / ph > cropAspect) pw = ph * cropAspect; else ph = pw / cropAspect;
                r.set((tw - pw) / 2 / tw, (th - ph) / 2 / th, (tw + pw) / 2 / tw, (th + ph) / 2 / th);
            }
            cropEdit = r; crop.set(0, 0, 1, 1); mode = Mode.CROP; view.invalidate();
            toast(tr(R.string.pony_d_pad_moves_2_bigger_8_smaller));
        }).show();
    }
    /** The keys while cropping. */
    boolean cropKey(int k) {
        float step = 0.03f;
        RectF r = cropEdit;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: r.offset(-Math.min(step, r.left), 0); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: r.offset(Math.min(step, 1 - r.right), 0); break;
            case KeyEvent.KEYCODE_DPAD_UP: r.offset(0, -Math.min(step, r.top)); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: r.offset(0, Math.min(step, 1 - r.bottom)); break;
            case KeyEvent.KEYCODE_2: case KeyEvent.KEYCODE_8: {
                float f = k == KeyEvent.KEYCODE_2 ? 1.06f : 1 / 1.06f;
                float cx = r.centerX(), cy = r.centerY(), w = Math.min(1, r.width() * f), h = Math.min(1, r.height() * f);
                if (w < 0.1f || h < 0.1f) break;
                if (cropAspect > 0 && (w >= 1 || h >= 1)) { float s = Math.min(1 / (r.width() * f), 1 / (r.height() * f)); w = r.width() * f * s; h = r.height() * f * s; }
                r.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2);
                if (r.left < 0) r.offset(-r.left, 0); if (r.right > 1) r.offset(1 - r.right, 0);
                if (r.top < 0) r.offset(0, -r.top); if (r.bottom > 1) r.offset(0, 1 - r.bottom);
                break;
            }
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: crop.set(r); mode = Mode.TOOLS; changed(); return true;
            default: return false;
        }
        view.invalidate();
        return true;
    }

    // adjust: up / down pick, left / right change, centre done
    boolean adjustKey(int k) {
        float[] v = {bright, contrast, sat, warmth};
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: adjIndex = (adjIndex + ADJ.length - 1) % ADJ.length; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: adjIndex = (adjIndex + 1) % ADJ.length; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
                v[adjIndex] = Math.max(-1, Math.min(1, v[adjIndex] + (k == KeyEvent.KEYCODE_DPAD_RIGHT ? 0.05f : -0.05f)));
                if (Math.abs(v[adjIndex]) < 0.001f) v[adjIndex] = 0;
                bright = v[0]; contrast = v[1]; sat = v[2]; warmth = v[3]; dirty = true; break;
            case KeyEvent.KEYCODE_0: v[adjIndex] = 0; bright = v[0]; contrast = v[1]; sat = v[2]; warmth = v[3]; break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: mode = Mode.TOOLS; break;
            default: return false;
        }
        view.invalidate();
        return true;
    }

    // filters: left / right flip through them, live; centre keeps it
    boolean filterKey(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: filter = (filter + FILTERS.length - 1) % FILTERS.length; dirty = true; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: filter = (filter + 1) % FILTERS.length; dirty = true; break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: mode = Mode.TOOLS; break;
            default: return false;
        }
        view.invalidate();
        return true;
    }

    // ------------------------------------------------------------ text and date stamps
    void askText(Layer edit) {
        final android.widget.EditText in = new android.widget.EditText(this);
        in.setSingleLine(false); in.setMaxLines(3);
        in.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        if (edit != null) { in.setText(edit.text); in.setSelection(in.length()); }
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0); box.addView(in);
        new AlertDialog.Builder(this).setTitle(edit == null ? tr(R.string.pony_text) : tr(R.string.pony_change_text)).setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String t = in.getText().toString().trim();
                    if (t.isEmpty()) return;
                    Layer l = edit;
                    if (l == null) { l = new Layer(); l.colour = 1; l.font = 1; l.back = 2; l.spot = 7; layers.add(l); }
                    l.text = t; sel = l; mode = Mode.LAYER; changed();
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    /** The film-camera date: '26 12 19 in orange, bottom right, from when the photo was taken. */
    void addDate() {
        long when = System.currentTimeMillis();
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            androidx.exifinterface.media.ExifInterface x = new androidx.exifinterface.media.ExifInterface(in);
            String dt = x.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL);
            if (dt != null) when = new java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.ROOT).parse(dt).getTime();
        } catch (Throwable ignored) { }
        Layer l = new Layer();
        l.date = true; l.text = new java.text.SimpleDateFormat("''yy MM dd", Locale.ROOT).format(new java.util.Date(when));
        l.colour = 0; l.font = 0; l.back = 1; l.spot = 8; l.size = 0.055f;
        layers.add(l); sel = l; mode = Mode.LAYER; changed();
    }

    // stamp keys: d-pad moves it between the 9 spots, 2 / 8 size, 1 colour, 3 font, 4 backdrop, 5 text / date style,
    // 0 removes it, * the next stamp, centre done
    boolean layerKey(int k) {
        Layer l = sel;
        if (l == null) { mode = Mode.TOOLS; view.invalidate(); return true; }
        if (l.sticker) return stickerKey(k, l);
        int col = l.spot % 3, row = l.spot / 3;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: col = Math.max(0, col - 1); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: col = Math.min(2, col + 1); break;
            case KeyEvent.KEYCODE_DPAD_UP: row = Math.max(0, row - 1); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: row = Math.min(2, row + 1); break;
            case KeyEvent.KEYCODE_2: l.size = Math.min(0.3f, l.size * 1.15f); break;
            case KeyEvent.KEYCODE_8: l.size = Math.max(0.02f, l.size / 1.15f); break;
            case KeyEvent.KEYCODE_1: l.colour = (l.colour + 1) % COLOURS.length; toast(COLOUR_NAMES[l.colour]); break;
            case KeyEvent.KEYCODE_3: l.font = (l.font + 1) % FONTS.length; toast(FONTS[l.font]); break;
            case KeyEvent.KEYCODE_4: l.back = (l.back + 1) % BACKS.length; toast(BACKS[l.back]); break;
            case KeyEvent.KEYCODE_5:
                if (!l.date) { askText(l); return true; }
                String[] f = {"''yy MM dd", "yyyy-MM-dd", tr(R.string.pony_dd_mm_yyyy), tr(R.string.pony_dd_mmm_yyyy), "yyyy.MM.dd HH:mm"};
                l.dateFormat = f[(java.util.Arrays.asList(f).indexOf(l.dateFormat) + 1) % f.length];
                l.text = new java.text.SimpleDateFormat(l.dateFormat, Locale.ROOT).format(dateOf());
                break;
            case KeyEvent.KEYCODE_0: layers.remove(l); sel = null; mode = Mode.TOOLS; changed(); toast(tr(R.string.pony_removed)); return true;
            case KeyEvent.KEYCODE_STAR: sel = layers.get((layers.indexOf(l) + 1) % layers.size()); break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: mode = Mode.TOOLS; break;
            default: return false;
        }
        l.spot = row * 3 + col; dirty = true;
        view.invalidate();
        return true;
    }

    /** When the photo was taken, for the date stamp. */
    java.util.Date dateOf() {
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            androidx.exifinterface.media.ExifInterface x = new androidx.exifinterface.media.ExifInterface(in);
            String dt = x.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL);
            if (dt != null) return new java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.ROOT).parse(dt);
        } catch (Throwable ignored) { }
        return new java.util.Date();
    }

    /** One of the fonts for text. */
    static Typeface face(int f) {
        switch (f) {
            case 0: return Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
            case 2: return Typeface.create(Typeface.SERIF, Typeface.BOLD);
            case 3: return Typeface.create("sans-serif-condensed", Typeface.BOLD);
            default: return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
        }
    }

    /** Draws the stamps into a picture of w x h at (x0, y0); shared by the screen preview and the save. */
    void drawLayers(Canvas c, float x0, float y0, float w, float h, boolean showSel) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float shortSide = Math.min(w, h), margin = shortSide * 0.04f;
        for (Layer l : layers) {
            if (l.sticker) {   // emoji / image sticker: centred on (x, y), size of the shorter side, turned
                float side = l.size * shortSide, cx = x0 + l.x * w, cy = y0 + l.y * h;
                c.save(); c.rotate(l.angle, cx, cy);
                RectF box;
                if (l.bmp != null) {
                    float k = side / Math.max(l.bmp.getWidth(), l.bmp.getHeight());
                    float bw = l.bmp.getWidth() * k, bh = l.bmp.getHeight() * k;
                    box = new RectF(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2);
                    Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);
                    if (l.bmp.getWidth() <= 64) bp.setFilterBitmap(false);   // pixel stickers stay crisp
                    c.drawBitmap(l.bmp, null, box, bp);
                } else {
                    p.setTypeface(Typeface.DEFAULT); p.setTextSize(side * 0.85f); p.setTextAlign(Paint.Align.CENTER); p.setColor(Color.BLACK);
                    Paint.FontMetrics fm = p.getFontMetrics();
                    c.drawText(l.emoji, cx, cy - (fm.ascent + fm.descent) / 2, p);
                    p.setTextAlign(Paint.Align.LEFT);
                    box = new RectF(cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2);
                }
                if (showSel && l == sel) {
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
                    p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(PonyEditor.this)); p.setPathEffect(new android.graphics.DashPathEffect(new float[]{8, 6}, 0));
                    c.drawRect(box, p); p.setPathEffect(null); p.setStyle(Paint.Style.FILL);
                }
                c.restore();
                continue;
            }
            p.setTypeface(face(l.font)); p.setTextSize(Math.max(6, l.size * shortSide));
            String[] lines = l.text.split("\n");
            float lw = 0; for (String ln : lines) lw = Math.max(lw, p.measureText(ln));
            Paint.FontMetrics fm = p.getFontMetrics();
            float lh = fm.descent - fm.ascent, bh = lh * lines.length, pad = p.getTextSize() * 0.25f;
            int col = l.spot % 3, row = l.spot / 3;
            float bx = col == 0 ? x0 + margin : col == 1 ? x0 + (w - lw) / 2 : x0 + w - margin - lw;
            float by = row == 0 ? y0 + margin : row == 1 ? y0 + (h - bh) / 2 : y0 + h - margin - bh;
            int colour = COLOURS[l.colour];
            if (l.back == 2 || l.back == 3) {
                p.setColor(l.back == 2 ? 0x99000000 : 0xBBFFFFFF);
                c.drawRoundRect(new RectF(bx - pad, by - pad, bx + lw + pad, by + bh + pad), pad, pad, p);
            }
            for (int i = 0; i < lines.length; i++) {
                float ty = by + i * lh - fm.ascent;
                if (l.back == 4) {   // outline
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(p.getTextSize() * 0.12f);
                    p.setColor((colour & 0xFFFFFF) < 0x808080 ? Color.WHITE : Color.BLACK); c.drawText(lines[i], bx, ty, p);
                    p.setStyle(Paint.Style.FILL);
                }
                if (l.back == 1) p.setShadowLayer(p.getTextSize() * 0.35f, 0, 0, colour);   // the film-date glow
                p.setColor(colour); c.drawText(lines[i], bx, ty, p);
                p.clearShadowLayer();
            }
            if (showSel && l == sel) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
                p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(PonyEditor.this)); p.setPathEffect(new android.graphics.DashPathEffect(new float[]{8, 6}, 0));
                c.drawRect(bx - pad * 1.5f, by - pad * 1.5f, bx + lw + pad * 1.5f, by + bh + pad * 1.5f, p);
                p.setPathEffect(null); p.setStyle(Paint.Style.FILL);
            }
        }
    }

    /** Makes the saved photo smaller. */
    void resizeMenu() {
        String[] l = {tr(R.string.pony_full_size), "75 %", "50 %", "25 %"};
        float[] s = {1, 0.75f, 0.5f, 0.25f};
        new AlertDialog.Builder(this).setTitle(tr(R.string.pony_size_when_saved)).setItems(l, (d, w) -> { scale = s[w]; changed(); toast(tr(R.string.pony_saves_at, l[w])); }).show();
    }

    // ------------------------------------------------------------ save: the full photo, as a copy next to it

    /** Applies everything to the large photo and saves it as a new one. */
    void save() {
        if (mode != Mode.TOOLS) mode = Mode.TOOLS;
        toast(tr(R.string.pony_saving));
        pool.execute(() -> {
            Bitmap full = null, out = null;
            try {
                full = decode(4096);
                out = render(full, scale);
                full.recycle(); full = null;
                String base = name == null ? "IMG" : name.replaceFirst("\\.[^.]*$", "");
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, base + "_edit.jpg");
                v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/Camera");
                Uri dst = getContentResolver().insert(MediaStore.Images.Media.getContentUri(vol != null ? vol : MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
                if (dst == null) throw new java.io.IOException("no place to save");
                try (OutputStream os = getContentResolver().openOutputStream(dst)) { out.compress(Bitmap.CompressFormat.JPEG, 92, os); }
                main.post(() -> { setResult(RESULT_OK); finish(); });
            } catch (Throwable e) {
                final String why = e instanceof OutOfMemoryError ? tr(R.string.pony_not_enough_memory_try_a_smaller_size) : e.getMessage();
                main.post(() -> toast(tr(R.string.pony_couldnt_save, why)));
            } finally {
                if (full != null) full.recycle();
                if (out != null) out.recycle();
            }
        });
    }

    // ------------------------------------------------------------ drawing

    /** What draws the photo and the tools. */
    final class EditView extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final float d = getResources().getDisplayMetrics().density;
        /** Makes the view. */
        EditView(Context c) { super(c); setBackgroundColor(Color.BLACK); setFocusable(true); }

        /** Draws the photo as it will be, and the open tool. */
        @Override protected void onDraw(Canvas c) {
            if (preview == null) return;
            float top = 40 * d, bottom = getHeight() - (mode == Mode.TOOLS ? 92 * d : 56 * d);
            // the picture: in crop mode the whole turned picture with the frame, else the edited result
            int tw = turnedW(preview), th = turnedH(preview);
            RectF shown = mode == Mode.CROP ? new RectF(0, 0, 1, 1) : crop;
            float pw = shown.width() * tw, ph = shown.height() * th;
            float s = Math.min(getWidth() / pw, (bottom - top) / ph);
            float ox = (getWidth() - pw * s) / 2, oy = top + (bottom - top - ph * s) / 2;
            Matrix m = turn(preview.getWidth(), preview.getHeight());
            m.postTranslate(-shown.left * tw, -shown.top * th);
            m.postScale(s, s); m.postTranslate(ox, oy);
            c.save(); c.clipRect(ox, oy, ox + pw * s, oy + ph * s);
            p.setColorFilter(new ColorMatrixColorFilter(colour()));
            c.drawBitmap(preview, m, p);
            p.setColorFilter(null);
            if (mode != Mode.CROP) drawLayers(c, ox, oy, pw * s, ph * s, mode == Mode.LAYER);
            c.restore();
            if (mode == Mode.CROP && cropEdit != null) {
                RectF f = new RectF(ox + cropEdit.left * tw * s, oy + cropEdit.top * th * s, ox + cropEdit.right * tw * s, oy + cropEdit.bottom * th * s);
                p.setColor(0x99000000);
                c.drawRect(ox, oy, ox + pw * s, f.top, p); c.drawRect(ox, f.bottom, ox + pw * s, oy + ph * s, p);
                c.drawRect(ox, f.top, f.left, f.bottom, p); c.drawRect(f.right, f.top, ox + pw * s, f.bottom, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * d); p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(getContext())); c.drawRect(f, p);
                p.setStrokeWidth(d); p.setColor(0x66FFFFFF);
                for (int i = 1; i < 3; i++) { c.drawLine(f.left + f.width() * i / 3, f.top, f.left + f.width() * i / 3, f.bottom, p); c.drawLine(f.left, f.top + f.height() * i / 3, f.right, f.top + f.height() * i / 3, p); }
                p.setStyle(Paint.Style.FILL);
            }
            // top bar
            p.setColor(0x99000000); c.drawRect(0, 0, getWidth(), top, p);
            p.setColor(Color.WHITE); p.setTextSize(14 * d); p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            p.setTextAlign(Paint.Align.LEFT);
            String title = mode == Mode.CROP ? tr(R.string.pony_crop_d_pad_moves_2_8_size) : mode == Mode.ADJUST ? tr(R.string.pony_adjust_pick_change_centre)
                    : mode == Mode.FILTER ? tr(R.string.pony_filter_choose_centre_keeps_it)
                    : mode == Mode.LAYER ? (sel != null && sel.sticker ? tr(R.string.pony_sticker_d_pad_moves_centre_done) : tr(R.string.pony_stamp_d_pad_moves_centre_done))
                    : tr(R.string.pony_edit_0_undo_all_back_leaves);
            c.drawText(title, 12 * d, top / 2 + 5 * d, p);
            // bottom
            p.setColor(0x99000000); c.drawRect(0, bottom, getWidth(), getHeight(), p);
            p.setColor(0x33FFFFFF); c.drawRect(0, bottom, getWidth(), bottom + d, p);
            if (mode == Mode.TOOLS) {
                int per = 4; float rowH = 30 * d;
                for (int i = 0; i < TOOLS.length; i++) {
                    float cw = getWidth() / (float) per, x = (i % per) * cw, y = bottom + (i / per) * rowH;
                    String key = TOOLS[i].substring(0, 1), label = TOOLS[i].substring(2);
                    if (label.equals(tr(R.string.pony_auto)) && auto != null) label = tr(R.string.pony_auto_2);
                    if (label.equals("Resize") && scale < 1) label = Math.round(scale * 100) + " %";
                    float bx = x + 11 * d, by = y + rowH / 2;
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.1f * d); p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(getContext())); c.drawCircle(bx, by, 7 * d, p);
                    p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.CENTER);
                    p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD)); p.setTextSize(10 * d); c.drawText(key, bx, by + 3.5f * d, p);
                    p.setTextAlign(Paint.Align.LEFT); p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL)); p.setTextSize(12 * d);
                    c.drawText(label, bx + 10 * d, by + 4 * d, p);
                }
            } else if (mode == Mode.ADJUST) {
                float[] v = {bright, contrast, sat, warmth};
                p.setTextSize(14 * d); p.setTextAlign(Paint.Align.CENTER); p.setColor(Color.WHITE);
                c.drawText(ADJ[adjIndex] + String.format(Locale.ROOT, "  %+d", Math.round(v[adjIndex] * 100)), getWidth() / 2f, bottom + 20 * d, p);
                float x0 = 30 * d, x1 = getWidth() - 30 * d, y = bottom + 38 * d, mid = (x0 + x1) / 2;
                p.setColor(0x66FFFFFF); c.drawRect(x0, y - d, x1, y + d, p);
                float kx = mid + v[adjIndex] * (x1 - x0) / 2;
                p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(getContext())); c.drawRect(Math.min(mid, kx), y - 1.5f * d, Math.max(mid, kx), y + 1.5f * d, p);
                p.setColor(Color.WHITE); c.drawCircle(kx, y, 6 * d, p);
            } else if (mode == Mode.LAYER) {
                String[][] k2 = sel != null && sel.sticker
                        ? new String[][]{{"2", tr(R.string.pony_bigger)}, {"8", tr(R.string.pony_smaller)}, {"1", tr(R.string.pony_turn_left)}, {"3", tr(R.string.pony_turn_right)}, {"5", tr(R.string.pony_swap)}, {"0", tr(R.string.pony_remove)}, {"*", tr(R.string.pony_next)}}
                        : new String[][]{{"1", tr(R.string.pony_colour)}, {"2", tr(R.string.pony_bigger)}, {"8", tr(R.string.pony_smaller)}, {"3", tr(R.string.pony_font)}, {"4", tr(R.string.pony_backdrop)},
                        {"5", sel != null && sel.date ? tr(R.string.pony_format) : tr(R.string.pony_edit_text)}, {"0", tr(R.string.pony_remove)}, {"*", tr(R.string.pony_next)}};
                int per = 4; float rowH = 26 * d;
                for (int i = 0; i < k2.length; i++) {
                    float cw = getWidth() / (float) per, x = (i % per) * cw, y = bottom + (i / per) * rowH;
                    float bx = x + 11 * d, by = y + rowH / 2 + 2 * d;
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.1f * d); p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(getContext())); c.drawCircle(bx, by, 7 * d, p);
                    p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.CENTER);
                    p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD)); p.setTextSize(10 * d); c.drawText(k2[i][0], bx, by + 3.5f * d, p);
                    p.setTextAlign(Paint.Align.LEFT); p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL)); p.setTextSize(12 * d);
                    c.drawText(k2[i][1], bx + 10 * d, by + 4 * d, p);
                }
            } else if (mode == Mode.FILTER) {
                p.setTextSize(15 * d); p.setTextAlign(Paint.Align.CENTER); p.setColor(Color.WHITE);
                String prev = FILTERS[(filter + FILTERS.length - 1) % FILTERS.length], next = FILTERS[(filter + 1) % FILTERS.length];
                c.drawText("◀  " + FILTERS[filter] + "  ▶", getWidth() / 2f, bottom + 22 * d, p);
                p.setTextSize(11 * d); p.setColor(0xFFAAAAAA);
                c.drawText(prev + "   ·   " + next, getWidth() / 2f, bottom + 42 * d, p);
            } else {
                p.setTextSize(13 * d); p.setTextAlign(Paint.Align.CENTER); p.setColor(Color.WHITE);
                c.drawText(tr(R.string.pony_centre_crops_back_cancels), getWidth() / 2f, bottom + 30 * d, p);
            }
            p.setTextAlign(Paint.Align.LEFT);
        }
    }
}
