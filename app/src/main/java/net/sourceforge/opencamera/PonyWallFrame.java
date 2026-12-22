package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** PonyDroidOS wallpaper picker, step 2: frame the picture for the screen with the d-pad, like the outer screen
 *  picture (d-pad moves the screen-shaped frame, 2 / 8 size, 0 whole picture, centre sets), then Home / Lock / Both.
 *  The picked part is scaled to exactly the screen's pixels here and handed to Android ready-made, so nothing gets
 *  blown up later (crDroid's picker saved preview-sized copies).
 *  Sources: a content Uri (data), a file (EXTRA_FILE), or a drawable in another package (EXTRA_PKG + EXTRA_RES). */
public class PonyWallFrame extends Activity {
    static final String EXTRA_FILE = "pony_file", EXTRA_PKG = "pony_pkg", EXTRA_RES = "pony_res", EXTRA_NAME = "pony_name";
    Bitmap src; float cx = 0.5f, cy = 0.5f, fw = 1f;   // frame centre (0..1 of the picture), size (1 = as big as fits)
    int sw, sh;                                        // the screen, in real pixels
    FrameView view;

    /** Picks the part of a photo for the wallpaper. */
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        DisplayMetrics m = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        sw = Math.min(m.widthPixels, m.heightPixels); sh = Math.max(m.widthPixels, m.heightPixels);
        try { src = load(); } catch (Throwable e) { src = null; }
        if (src == null) { Toast.makeText(this, tr(R.string.pony_couldnt_open_the_picture), Toast.LENGTH_SHORT).show(); finish(); return; }
        view = new FrameView(this); setContentView(view);
    }

    /** Decoded big enough for a sharp result (at least twice the screen where the picture has it), small enough for RAM. */
    Bitmap load() throws Exception {
        Intent i = getIntent();
        String file = i.getStringExtra(EXTRA_FILE), pkg = i.getStringExtra(EXTRA_PKG);
        if (pkg != null) {
            Resources r = getPackageManager().getResourcesForApplication(pkg);
            int id = i.getIntExtra(EXTRA_RES, 0);
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false;   // its own pixels, no density scaling
            return BitmapFactory.decodeResource(r, id, o);
        }
        ImageDecoder.Source s = file != null ? ImageDecoder.createSource(new java.io.File(file))
                : ImageDecoder.createSource(getContentResolver(), i.getData());
        final int limit = Math.max(2048, sh * 2);
        return ImageDecoder.decodeBitmap(s, (d, info, x) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight(), k = 1;
            while (Math.max(w, h) / (k * 2) >= limit) k *= 2;
            d.setTargetSampleSize(k); d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }

    /** The frame in picture pixels: screen-shaped, inside the picture. */
    RectF frame() {
        float aspect = sw / (float) sh;
        float h = Math.min(src.getHeight(), src.getWidth() / aspect) * fw, w = h * aspect;
        float x = Math.max(0, Math.min(src.getWidth() - w, cx * src.getWidth() - w / 2));
        float y = Math.max(0, Math.min(src.getHeight() - h, cy * src.getHeight() - h / 2));
        return new RectF(x, y, x + w, y + h);
    }

    /** The keys: move, larger, smaller, use it. */
    @Override public boolean onKeyDown(int k, KeyEvent e) {
        float step = 0.03f;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: cx = Math.max(0, cx - step); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: cx = Math.min(1, cx + step); break;
            case KeyEvent.KEYCODE_DPAD_UP: cy = Math.max(0, cy - step); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: cy = Math.min(1, cy + step); break;
            case KeyEvent.KEYCODE_2: fw = Math.min(1f, fw * 1.1f); break;
            case KeyEvent.KEYCODE_8: fw = Math.max(0.2f, fw / 1.1f); break;
            case KeyEvent.KEYCODE_0: fw = 1f; cx = cy = 0.5f; break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: ask(); return true;
            default: return super.onKeyDown(k, e);
        }
        view.invalidate();
        return true;
    }

    /** Asks: home screen, lock screen or both. */
    void ask() {
        new AlertDialog.Builder(this).setTitle(tr(R.string.pony_set_wallpaper))
                .setItems(new String[]{tr(R.string.pony_home_screen), tr(R.string.pony_lock_screen), tr(R.string.pony_home_and_lock_screens)}, (d, w) -> apply(
                        w == 0 ? WallpaperManager.FLAG_SYSTEM : w == 1 ? WallpaperManager.FLAG_LOCK
                                : WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK))
                .show();
    }

    /** Sets it in the background. */
    void apply(int which) {
        Toast.makeText(this, tr(R.string.pony_setting_wallpaper), Toast.LENGTH_SHORT).show();
        final RectF f = frame();
        new Thread(() -> {
            try {
                Bitmap out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
                Rect from = new Rect(Math.round(f.left), Math.round(f.top), Math.round(f.right), Math.round(f.bottom));
                new Canvas(out).drawBitmap(src, from, new Rect(0, 0, sw, sh), p);
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                out.compress(Bitmap.CompressFormat.PNG, 100, bo);   // lossless: no JPEG blur on top
                out.recycle();
                try (InputStream in = new ByteArrayInputStream(bo.toByteArray())) {
                    WallpaperManager.getInstance(this).setStream(in, null, true, which);
                }
                runOnUiThread(() -> { Toast.makeText(this, tr(R.string.pony_wallpaper_set), Toast.LENGTH_SHORT).show(); setResult(RESULT_OK); finish(); });
            } catch (Throwable t) {
                runOnUiThread(() -> Toast.makeText(this, tr(R.string.pony_couldnt_set_the_wallpaper), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    @Override protected void onDestroy() { super.onDestroy(); if (src != null) src.recycle(); }

    /** What draws the photo and the frame. */
    final class FrameView extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final float d = getResources().getDisplayMetrics().density;
        /** Makes the view. */
        FrameView(Context c) { super(c); setBackgroundColor(Color.BLACK); setFocusable(true); }
        /** Draws the photo with the frame. */
        @Override protected void onDraw(Canvas c) {
            float top = 36 * d, bottom = getHeight() - 44 * d;
            float s = Math.min(getWidth() / (float) src.getWidth(), (bottom - top) / src.getHeight());
            float ox = (getWidth() - src.getWidth() * s) / 2, oy = top + (bottom - top - src.getHeight() * s) / 2;
            float ex = ox + src.getWidth() * s, ey = oy + src.getHeight() * s;
            c.drawBitmap(src, null, new RectF(ox, oy, ex, ey), p);
            RectF f = frame(); RectF fs = new RectF(ox + f.left * s, oy + f.top * s, ox + f.right * s, oy + f.bottom * s);
            p.setColor(0x99000000);
            c.drawRect(ox, oy, ex, fs.top, p); c.drawRect(ox, fs.bottom, ex, ey, p);
            c.drawRect(ox, fs.top, fs.left, fs.bottom, p); c.drawRect(fs.right, fs.top, ex, fs.bottom, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * d); p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(getContext())); c.drawRect(fs, p); p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE); p.setTextSize(14 * d); p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            String name = getIntent().getStringExtra(EXTRA_NAME);
            c.drawText(name != null ? name : tr(R.string.pony_wallpaper), 12 * d, 24 * d, p);
            // a sharpness hint: how many picture pixels go into each screen pixel
            float ratio = f.height() / sh;
            p.setTextSize(11 * d); p.setColor(ratio < 0.75f ? 0xFFFFB000 : 0xFF9E9E9E); p.setTextAlign(Paint.Align.RIGHT);
            c.drawText(ratio < 0.75f ? tr(R.string.pony_picture_smaller_than_the_screen_soft) : tr(R.string.pony_sharp), getWidth() - 12 * d, 24 * d, p);
            p.setTextAlign(Paint.Align.CENTER); p.setTextSize(12 * d); p.setColor(0xFFCCCCCC);
            c.drawText(tr(R.string.pony_d_pad_moves_2_8_size_0), getWidth() / 2f, getHeight() - 16 * d, p);
            p.setTextAlign(Paint.Align.LEFT);
        }
    }
}
