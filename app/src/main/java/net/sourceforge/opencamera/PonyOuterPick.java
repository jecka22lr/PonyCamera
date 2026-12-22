package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Toast;

/** PonyDroidOS: frame a photo for the outer screen (128 x 36). The d-pad moves the frame, 2 / 8 size it, 4 / 6 make it
 *  darker / brighter; underneath, exactly how the outer screen will show it (dithered). Centre sends it to Outer Lab,
 *  which adds a "Picture" screen and shows it. */
public class PonyOuterPick extends Activity {
    static final int OW = 128, OH = 36;
    static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
    Bitmap src; float cx = 0.5f, cy = 0.5f, fw = 1f; int bright;   // frame centre (0..1), width (of the photo's), brightness
    PickView view;

    /** Picks the part of a photo for the outer screen. */
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Uri uri = getIntent().getData();
        try {
            src = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri), (d, info, s) -> {
                int w = info.getSize().getWidth(), h = info.getSize().getHeight(), k = 1;
                while (Math.max(w, h) / (k * 2) >= 1200) k *= 2;
                d.setTargetSampleSize(k); d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        } catch (Throwable e) { Toast.makeText(this, tr(R.string.pony_couldnt_open_the_photo), Toast.LENGTH_SHORT).show(); finish(); return; }
        view = new PickView(this); setContentView(view);
    }

    /** The frame in photo pixels (always 128:36, inside the photo). */
    RectF frame() {
        float w = Math.min(fw * src.getWidth(), src.getHeight() * OW / (float) OH);
        float h = w * OH / OW;
        float x = Math.max(0, Math.min(src.getWidth() - w, cx * src.getWidth() - w / 2));
        float y = Math.max(0, Math.min(src.getHeight() - h, cy * src.getHeight() - h / 2));
        return new RectF(x, y, x + w, y + h);
    }

    /** That part as the outer screen's grey picture. */
    byte[] gray() {
        RectF f = frame();
        Bitmap crop = Bitmap.createBitmap(src, (int) f.left, (int) f.top, Math.max(1, (int) f.width()), Math.max(1, (int) f.height()));
        Bitmap s = Bitmap.createScaledBitmap(crop, OW, OH, true);
        int[] px = new int[OW * OH]; s.getPixels(px, 0, OW, 0, 0, OW, OH);
        byte[] g = new byte[OW * OH];
        for (int i = 0; i < g.length; i++) {
            int c = px[i], v = (((c >> 16) & 255) * 77 + ((c >> 8) & 255) * 150 + (c & 255) * 29) >> 8;
            g[i] = (byte) Math.max(0, Math.min(255, v + bright * 12));
        }
        if (crop != src) crop.recycle(); s.recycle();
        return g;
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
            case KeyEvent.KEYCODE_8: fw = Math.max(0.15f, fw / 1.1f); break;
            case KeyEvent.KEYCODE_4: bright = Math.max(-8, bright - 1); break;
            case KeyEvent.KEYCODE_6: bright = Math.min(8, bright + 1); break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                sendBroadcast(new Intent("org.ponydroidos.outerlab.PICTURE").setPackage("org.ponydroidos.outerlab").putExtra("gray", gray()));
                Toast.makeText(this, tr(R.string.pony_on_the_outer_screen_now_outer_lab), Toast.LENGTH_SHORT).show();
                finish(); return true;
            default: return super.onKeyDown(k, e);
        }
        view.invalidate();
        return true;
    }

    /** What draws the photo and the preview. */
    final class PickView extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final float d = getResources().getDisplayMetrics().density;
        /** Makes the view. */
        PickView(Context c) { super(c); setBackgroundColor(Color.BLACK); setFocusable(true); }
        /** Draws the photo with the frame, and below it how the outer screen will show it. */
        @Override protected void onDraw(Canvas c) {
            float top = 36 * d, bottom = getHeight() - 150 * d;
            float s = Math.min(getWidth() / (float) src.getWidth(), (bottom - top) / src.getHeight());
            float ox = (getWidth() - src.getWidth() * s) / 2, oy = top + (bottom - top - src.getHeight() * s) / 2;
            c.drawBitmap(src, null, new RectF(ox, oy, ox + src.getWidth() * s, oy + src.getHeight() * s), p);
            RectF f = frame(); RectF fs = new RectF(ox + f.left * s, oy + f.top * s, ox + f.right * s, oy + f.bottom * s);
            p.setColor(0x99000000);
            c.drawRect(ox, oy, ox + src.getWidth() * s, fs.top, p); c.drawRect(ox, fs.bottom, ox + src.getWidth() * s, oy + src.getHeight() * s, p);
            c.drawRect(ox, fs.top, fs.left, fs.bottom, p); c.drawRect(fs.right, fs.top, ox + src.getWidth() * s, fs.bottom, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * d); p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(getContext())); c.drawRect(fs, p); p.setStyle(Paint.Style.FILL);
            // the title and the keys
            p.setColor(Color.WHITE); p.setTextSize(14 * d); p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            c.drawText(tr(R.string.pony_outer_screen_picture), 12 * d, 24 * d, p);
            // the preview: exactly the outer screen's dither, 3x
            byte[] g = gray(); float k = Math.min(3 * d, (getWidth() - 24 * d) / OW), px0 = (getWidth() - OW * k) / 2, py0 = bottom + 18 * d;
            p.setColor(0xFF222222); c.drawRect(px0 - 4 * d, py0 - 4 * d, px0 + OW * k + 4 * d, py0 + OH * k + 4 * d, p);
            p.setColor(Color.WHITE);
            for (int y = 0; y < OH; y++) for (int x = 0; x < OW; x++)
                if ((g[y * OW + x] & 255) > BAYER[(y & 3) * 4 + (x & 3)] * 16 + 8) c.drawRect(px0 + x * k, py0 + y * k, px0 + (x + 1) * k, py0 + (y + 1) * k, p);
            p.setTextSize(12 * d); p.setColor(0xFFCCCCCC); p.setTextAlign(Paint.Align.CENTER);
            c.drawText(tr(R.string.pony_d_pad_moves_2_8_size_4), getWidth() / 2f, py0 + OH * k + 26 * d, p);
            p.setTextAlign(Paint.Align.LEFT);
        }
    }
}
