package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.widget.Toast;

import java.io.OutputStream;

/** PonyDroidOS: Document mode (the dial's "Document"): after each photo, a cleaned copy next to it (<name>_doc.jpg):
 *  cropped to the paper (the bright area), black text on white (contrast stretched between the darkest and brightest
 *  tenth). The original photo stays as it is. */
final class PonyDoc {
    /** Only functions, nothing to make. */
    private PonyDoc() { }

    /** Turns a photo of a page into a clean page, as a new picture beside the photo. */
    static void process(Context c, Uri uri) {
        new Thread(() -> {
            String done = null;
            Bitmap b = null, out = null;
            try {
                Thread.sleep(400);   // let the saver finish
                b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), uri), (d, info, s) -> {
                    int w = info.getSize().getWidth(), h = info.getSize().getHeight(), k = 1;
                    while (Math.max(w, h) / (k * 2) >= 2000) k *= 2;
                    d.setTargetSampleSize(k); d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
                int w = b.getWidth(), h = b.getHeight();
                int[] px = new int[w * h]; b.getPixels(px, 0, w, 0, 0, w, h);
                byte[] g = new byte[w * h]; int[] hist = new int[256];
                for (int i = 0; i < px.length; i++) {
                    int p = px[i], v = (((p >> 16) & 255) * 77 + ((p >> 8) & 255) * 150 + (p & 255) * 29) >> 8;
                    g[i] = (byte) v; hist[v]++;
                }
                // Otsu: what counts as paper
                int total = w * h; double sum = 0; for (int i = 0; i < 256; i++) sum += i * (double) hist[i];
                double sumB = 0, best = -1; int wB = 0, th = 128;
                for (int t = 0; t < 256; t++) {
                    wB += hist[t]; if (wB == 0) continue; int wF = total - wB; if (wF == 0) break;
                    sumB += t * (double) hist[t]; double mB = sumB / wB, mF = (sum - sumB) / wF, between = (double) wB * wF * (mB - mF) * (mB - mF);
                    if (between > best) { best = between; th = t; }
                }
                // the paper's box: rows / columns that are mostly bright
                int top = 0, bottom = h - 1, left = 0, right = w - 1;
                while (top < h - 1 && brightShare(g, w, h, top, true, th) < 0.35) top++;
                while (bottom > top && brightShare(g, w, h, bottom, true, th) < 0.35) bottom--;
                while (left < w - 1 && brightShare(g, w, h, left, false, th) < 0.35) left++;
                while (right > left && brightShare(g, w, h, right, false, th) < 0.35) right--;
                if (right - left < w / 4 || bottom - top < h / 4) { top = 0; bottom = h - 1; left = 0; right = w - 1; }   // no clear paper: keep it all
                // levels: the darkest tenth goes black, the brightest tenth white
                int[] h2 = new int[256]; int n = 0;
                for (int y = top; y <= bottom; y += 2) for (int x = left; x <= right; x += 2) { h2[g[y * w + x] & 255]++; n++; }
                int lo = 0, hi = 255, acc = 0;
                while (lo < 255 && (acc += h2[lo]) < n / 10) lo++;
                acc = 0; while (hi > 0 && (acc += h2[hi]) < n / 10) hi--;
                if (hi - lo < 20) { lo = 0; hi = 255; }
                int ow = right - left + 1, oh = bottom - top + 1;
                int[] o = new int[ow * oh];
                for (int y = 0; y < oh; y++) for (int x = 0; x < ow; x++) {
                    int v = g[(y + top) * w + x + left] & 255;
                    v = Math.max(0, Math.min(255, (v - lo) * 255 / (hi - lo)));
                    v = v > 200 ? 255 : v;   // clean paper
                    o[y * ow + x] = 0xFF000000 | (v << 16) | (v << 8) | v;
                }
                out = Bitmap.createBitmap(o, ow, oh, Bitmap.Config.ARGB_8888);
                // next to the original
                String name = "IMG", rel = tr(R.string.pony_dcim_camera), vol = MediaStore.VOLUME_EXTERNAL_PRIMARY;
                try (Cursor cur = c.getContentResolver().query(uri, new String[]{MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.VOLUME_NAME}, null, null, null)) {
                    if (cur != null && cur.moveToFirst()) { name = cur.getString(0); rel = cur.getString(1); vol = cur.getString(2); }
                }
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name.replaceFirst("\\.[^.]*$", "") + "_doc.jpg");
                v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg"); v.put(MediaStore.MediaColumns.RELATIVE_PATH, rel);
                Uri dst = c.getContentResolver().insert(MediaStore.Images.Media.getContentUri(vol), v);
                try (OutputStream os = c.getContentResolver().openOutputStream(dst)) { out.compress(Bitmap.CompressFormat.JPEG, 90, os); }
                done = tr(R.string.pony_document_saved);
                if( "doc".equals(android.preference.PreferenceManager.getDefaultSharedPreferences(c).getString("pony_doc_keep", "ask")) ) {
                    try { c.getContentResolver().delete(uri, null, null); } catch (Throwable ignored) { }   // only the document (our own file)
                }
            } catch (Throwable e) { done = tr(R.string.pony_couldnt_make_the_document_copy); }
            finally { if (b != null) b.recycle(); if (out != null) out.recycle(); }
            final String msg = done;
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(c, msg, Toast.LENGTH_SHORT).show());
        }).start();
    }

    /** How much of a row or column is as bright as paper. */
    private static double brightShare(byte[] g, int w, int h, int idx, boolean row, int th) {
        int n = 0, b = 0;
        if (row) for (int x = 0; x < w; x += 4) { n++; if ((g[idx * w + x] & 255) > th) b++; }
        else for (int y = 0; y < h; y += 4) { n++; if ((g[y * w + idx] & 255) > th) b++; }
        return n == 0 ? 0 : b / (double) n;
    }
}
