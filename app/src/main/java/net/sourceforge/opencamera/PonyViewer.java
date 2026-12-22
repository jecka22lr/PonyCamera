package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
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
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.exifinterface.media.ExifInterface;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** PonyDroidOS: the gallery's photo viewer. Left / right browse, up / down zoom, the d-pad pans while zoomed, 0 fits
 *  again, centre hides the bars (or plays a video). The filename and "3 / 18" sit on top, the actions on a key row at
 *  the bottom: 1 Share, 2 Edit, 3 Rotate, 4 Copy, 5 Rename, 6 Delete, 7 Info, 8 Set as, 9 Favourite, * More. */
public class PonyViewer extends Activity {
    /** Handed over by the gallery (too big for an Intent). */
    static List<PonyGallery.Item> sItems = new ArrayList<>();
    static final String EXTRA_INDEX = "index";

    private List<PonyGallery.Item> items;
    private int index;
    private Bitmap bmp; private int bmpFor = -1;
    private float zoom = 1, panX, panY;
    private boolean bars = true, favourite;
    private String favouriteFor;
    private PhotoView view;
    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Runnable afterGrant;   // an action waiting for the system's "allow changes" answer
    private static final int REQ_WRITE = 11, REQ_DELETE = 12, REQ_FAV = 13, REQ_EDIT = 14;
    private boolean slideshow;
    static boolean changed;   // tells the gallery to reload

    static final String[][] KEYS = {{"1", tr(R.string.pony_share_2)}, {"2", tr(R.string.pony_edit)}, {"3", tr(R.string.pony_rotate)}, {"4", tr(R.string.pony_copy)}, {"5", tr(R.string.pony_rename)},
            {"6", tr(R.string.pony_delete_2)}, {"7", tr(R.string.pony_info)}, {"8", tr(R.string.pony_set_as)}, {"9", tr(R.string.pony_favourite)}, {"*", tr(R.string.pony_more)}};

    /** Shows one photo or video, large. */
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        items = new ArrayList<>(sItems);
        index = Math.max(0, Math.min(items.size() - 1, getIntent().getIntExtra(EXTRA_INDEX, 0)));
        if (Intent.ACTION_VIEW.equals(getIntent().getAction()) && getIntent().getData() != null) fromOtherApp(getIntent());
        view = new PhotoView(this);
        setContentView(view);
        if (items.isEmpty()) { finish(); return; }
        load();
    }

    @Override protected void onDestroy() { super.onDestroy(); pool.shutdownNow(); main.removeCallbacksAndMessages(null); }

    /** The one that is shown. */
    private PonyGallery.Item cur() { return items.get(index); }

    /** Another app asked to show a photo / video: show it, and browse its folder when it's one of the phone's. */
    private void fromOtherApp(Intent in) {
        Uri u = in.getData();
        items = new ArrayList<>(); index = 0;
        String rel = null, vol = null, name = null, mime = in.getType();
        if (MediaStore.AUTHORITY.equals(u.getAuthority())) {
            try (Cursor c = getContentResolver().query(u, new String[]{MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.VOLUME_NAME,
                    MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE}, null, null, null)) {
                if (c != null && c.moveToFirst()) { rel = c.getString(0); vol = c.getString(1); name = c.getString(2); if (c.getString(3) != null) mime = c.getString(3); }
            } catch (Throwable ignored) { }
        }
        if (rel != null) {   // the whole folder, newest first, starting on this one
            for (boolean video : new boolean[]{false, true}) {
                Uri base = video ? MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL) : MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL);
                try (Cursor c = getContentResolver().query(base, new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED,
                        MediaStore.MediaColumns.VOLUME_NAME, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE},
                        MediaStore.MediaColumns.RELATIVE_PATH + " = ?", new String[]{rel}, null)) {
                    while (c != null && c.moveToNext()) {
                        PonyGallery.Item i = new PonyGallery.Item();
                        i.vol = c.getString(2); i.video = video; i.date = c.getLong(1); i.name = c.getString(3); i.mime = c.getString(4); i.rel = rel;
                        i.uri = android.content.ContentUris.withAppendedId(video ? MediaStore.Video.Media.getContentUri(i.vol) : MediaStore.Images.Media.getContentUri(i.vol), c.getLong(0));
                        items.add(i);
                    }
                } catch (Throwable ignored) { }
            }
            items.sort((a, b) -> Long.compare(b.date, a.date));
            String id = u.getLastPathSegment();
            for (int k = 0; k < items.size(); k++) if (id != null && id.equals(items.get(k).uri.getLastPathSegment())) index = k;
        }
        if (items.isEmpty() || !id(items.get(index).uri).equals(id(u))) {   // not in the phone's media: just this one
            items.clear(); index = 0;
            PonyGallery.Item i = new PonyGallery.Item();
            i.uri = u; i.vol = vol; i.rel = rel;
            if (mime == null) mime = getContentResolver().getType(u);
            i.mime = mime != null ? mime : "image/*"; i.video = i.mime.startsWith("video/");
            if (name == null) try (Cursor c = getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst()) name = c.getString(0);
            } catch (Throwable ignored) { }
            i.name = name != null ? name : u.getLastPathSegment();
            items.add(i);
        }
    }
    /** The number Android knows it by. */
    private static String id(Uri u) { String s = u.getLastPathSegment(); return s == null ? "" : s; }

    /** Reads the photo in the background; an older one that arrives late is dropped. */
    private void load() {
        final int want = index; final PonyGallery.Item it = cur();
        zoom = 1; panX = panY = 0;
        pool.execute(() -> {
            Bitmap b = null;
            try {
                if (it.video) b = getContentResolver().loadThumbnail(it.uri, new android.util.Size(1280, 1280), null);
                else b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), it.uri), (d, info, src) -> {
                    int w = info.getSize().getWidth(), h = info.getSize().getHeight(), s = 1;
                    while (Math.max(w, h) / (s * 2) >= 1600) s *= 2;   // ~1600 px: sharp at 3x zoom, light on RAM
                    d.setTargetSampleSize(s);
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            } catch (Throwable ignored) { }
            boolean fav = false;
            try (Cursor c = getContentResolver().query(it.uri, new String[]{MediaStore.MediaColumns.IS_FAVORITE}, null, null, null)) {
                if (c != null && c.moveToFirst()) fav = c.getInt(0) == 1;
            } catch (Throwable ignored) { }
            final Bitmap fb = b; final boolean ffav = fav;
            main.post(() -> {
                if (want != index) return;
                if (bmp != null && bmp != fb) bmp.recycle();
                bmp = fb; bmpFor = want; favourite = ffav; favouriteFor = it.uri.toString();
                view.invalidate();
            });
        });
        view.invalidate();
    }

    /** To the next or the one before, and round at the ends. */
    private void go(int d) {
        if (items.size() < 2) return;
        index = (index + d + items.size()) % items.size();
        load();
    }

    // ------------------------------------------------------------ keys

    /** The keys: browse, zoom, look around, and one key for each thing in the bar. */
    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (slideshow && k != KeyEvent.KEYCODE_BACK) { stopSlideshow(); return true; }
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: if (zoom > 1) pan(1, 0); else go(-1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (zoom > 1) pan(-1, 0); else go(1); return true;
            case KeyEvent.KEYCODE_DPAD_UP: if (zoom > 1 && e.isLongPress()) pan(0, 1); else setZoom(Math.min(4f, zoom * 1.5f)); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: setZoom(Math.max(1f, zoom / 1.5f)); return true;
            case KeyEvent.KEYCODE_0: setZoom(1); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (e.getRepeatCount() != 0) return true;
                if (cur().video) openWith(false); else { bars = !bars; view.invalidate(); }
                return true;
            case KeyEvent.KEYCODE_1: share(); return true;
            case KeyEvent.KEYCODE_2: edit(); return true;
            case KeyEvent.KEYCODE_3: rotate(); return true;
            case KeyEvent.KEYCODE_4: copy(); return true;
            case KeyEvent.KEYCODE_5: rename(); return true;
            case KeyEvent.KEYCODE_6: delete(); return true;
            case KeyEvent.KEYCODE_7: info(); return true;
            case KeyEvent.KEYCODE_8: setAs(); return true;
            case KeyEvent.KEYCODE_9: favourite(); return true;
            case KeyEvent.KEYCODE_STAR: case KeyEvent.KEYCODE_MENU: more(); return true;
        }
        return super.onKeyDown(k, e);
    }

    /** Changes the size. */
    private void setZoom(float z) { if (z <= 1.01f) { z = 1; panX = panY = 0; } zoom = z; clampPan(); view.invalidate(); }
    /** Looks around in a photo that is larger than the screen. */
    private void pan(int dx, int dy) { float step = view.getWidth() * 0.15f; panX += dx * step; panY += dy * step; clampPan(); view.invalidate(); }
    /** Stops at the edges. */
    private void clampPan() {
        if (bmp == null) return;
        RectF r = fitRect(); float w = r.width() * zoom, h = r.height() * zoom;
        float mx = Math.max(0, (w - view.getWidth()) / 2), my = Math.max(0, (h - view.getHeight()) / 2);
        panX = Math.max(-mx, Math.min(mx, panX)); panY = Math.max(-my, Math.min(my, panY));
    }
    /** Where the photo is when it just fits. */
    private RectF fitRect() {
        float vw = view.getWidth(), vh = view.getHeight(), s = Math.min(vw / bmp.getWidth(), vh / bmp.getHeight());
        float w = bmp.getWidth() * s, h = bmp.getHeight() * s;
        return new RectF((vw - w) / 2, (vh - h) / 2, (vw + w) / 2, (vh + h) / 2);
    }

    // ------------------------------------------------------------ actions

    /** A short message. */
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    /** Shares it, after asking about place and camera details. */
    private void share() { PonyShare.share(this, java.util.Collections.singletonList(cur())); }   // with the privacy check

    /** Opens the editor. */
    private void edit() {
        if (cur().video) { toast(tr(R.string.pony_videos_cant_be_edited_here)); return; }
        startActivityForResult(new Intent(this, PonyEditor.class).setData(cur().uri).putExtra("name", cur().name)
                .putExtra("vol", cur().vol), REQ_EDIT);
    }

    /** Opens it in another app. */
    private void openWith(boolean chooser) {
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(cur().uri, cur().mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(chooser ? Intent.createChooser(i, tr(R.string.pony_open_with)) : i); } catch (Throwable e) { toast(tr(R.string.pony_no_app_can_open_this)); }
    }

    /** Uses the photo for something: wallpaper, contact, outer screen. */
    private void setAs() {
        if (cur().video) { toast(tr(R.string.pony_only_photos_can_be_set_as_a)); return; }
        final Intent i = new Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(cur().uri, cur().mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        new AlertDialog.Builder(this).setTitle(tr(R.string.pony_set_as)).setItems(new String[]{tr(R.string.pony_wallpaper), tr(R.string.pony_outer_screen_picture), tr(R.string.pony_contact_photo_other_apps)}, (d, w) -> {
            if (w == 0) startActivity(new Intent(this, PonyWallFrame.class).setData(cur().uri).putExtra(PonyWallFrame.EXTRA_NAME, cur().name));   // PonyDroidOS picker
            else if (w == 1) startActivity(new Intent(this, PonyOuterPick.class).setData(cur().uri));   // PonyDroidOS: framed for the outer screen
            else startActivity(Intent.createChooser(i, tr(R.string.pony_set_as)));
        }).show();
    }

    /** Runs an action that changes the file; if Android says we may not, asks the user (system dialog) and runs it after. */
    private void withWrite(Runnable r) {
        try { r.run(); }
        catch (SecurityException se) {
            try {
                afterGrant = r;
                android.app.PendingIntent pi = MediaStore.createWriteRequest(getContentResolver(), java.util.Collections.singletonList(cur().uri));
                startIntentSenderForResult(pi.getIntentSender(), REQ_WRITE, null, 0, 0, 0);
            } catch (Throwable e) { toast(tr(R.string.pony_not_allowed, e.getMessage())); }
        }
    }

    /** No quality loss: only the photo's orientation tag changes. */
    private void rotate() {
        if (cur().video || !"image/jpeg".equals(cur().mime)) { toast(tr(R.string.pony_rotate_works_on_jpeg_photos_edit_can)); return; }
        withWrite(() -> {
            try (android.os.ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(cur().uri, "rw")) {
                ExifInterface x = new ExifInterface(fd.getFileDescriptor());
                int o = x.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                int next;
                switch (o) {
                    case ExifInterface.ORIENTATION_ROTATE_90: next = ExifInterface.ORIENTATION_ROTATE_180; break;
                    case ExifInterface.ORIENTATION_ROTATE_180: next = ExifInterface.ORIENTATION_ROTATE_270; break;
                    case ExifInterface.ORIENTATION_ROTATE_270: next = ExifInterface.ORIENTATION_NORMAL; break;
                    default: next = ExifInterface.ORIENTATION_ROTATE_90;
                }
                x.setAttribute(ExifInterface.TAG_ORIENTATION, String.valueOf(next));
                x.saveAttributes();
            } catch (SecurityException se) { throw se; }
            catch (Throwable e) { toast(tr(R.string.pony_couldnt_rotate, e.getMessage())); return; }
            changed = true; load();
        });
    }

    /** Copies it to the phone or the memory card. */
    private void copy() {
        PonyGallery.Item it = cur();
        String other = MediaStore.VOLUME_EXTERNAL_PRIMARY.equals(it.vol) ? PonyGallery.sdVolume(this) : MediaStore.VOLUME_EXTERNAL_PRIMARY;
        if (other == null) { toast(tr(R.string.pony_no_microsd_card_to_copy_to)); return; }
        toast(MediaStore.VOLUME_EXTERNAL_PRIMARY.equals(other) ? tr(R.string.pony_copying_to_the_phone) : tr(R.string.pony_copying_to_the_microsd_card));
        pool.execute(() -> {
            boolean ok = PonyGallery.copyOne(this, it, other);
            main.post(() -> { toast(ok ? tr(R.string.pony_copied) : tr(R.string.pony_couldnt_copy)); changed = true; });
        });
    }

    /** Gives it another name; the ending stays. */
    private void rename() {
        final PonyGallery.Item it = cur();
        String name = it.name == null ? "" : it.name, ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) { ext = name.substring(dot); name = name.substring(0, dot); }
        final String extF = ext;
        final EditText in = new EditText(this);
        in.setSingleLine(); in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        in.setText(name); in.setSelectAllOnFocus(true);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0); box.addView(in);
        new AlertDialog.Builder(this).setTitle(tr(R.string.pony_rename)).setView(box)
                .setPositiveButton(tr(R.string.pony_rename), (d, w) -> {
                    String n = in.getText().toString().trim().replaceAll("[/\\\\:*?\"<>|]", "_");
                    if (n.isEmpty()) return;
                    withWrite(() -> {
                        ContentValues v = new ContentValues();
                        v.put(MediaStore.MediaColumns.DISPLAY_NAME, n + extF);
                        if (getContentResolver().update(it.uri, v, null, null) > 0) { it.name = n + extF; changed = true; view.invalidate(); }
                        else toast(tr(R.string.pony_couldnt_rename));
                    });
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    /** Deletes it; Android asks first. */
    private void delete() {
        try {
            android.app.PendingIntent pi = MediaStore.createDeleteRequest(getContentResolver(), java.util.Collections.singletonList(cur().uri));
            startIntentSenderForResult(pi.getIntentSender(), REQ_DELETE, null, 0, 0, 0);
        } catch (Throwable e) { toast(tr(R.string.pony_couldnt_delete, e.getMessage())); }
    }

    /** Makes it a favourite, or no longer; Android asks first. */
    private void favourite() {
        try {
            android.app.PendingIntent pi = MediaStore.createFavoriteRequest(getContentResolver(), java.util.Collections.singletonList(cur().uri), !favourite);
            startIntentSenderForResult(pi.getIntentSender(), REQ_FAV, null, 0, 0, 0);
        } catch (Throwable e) { toast(tr(R.string.pony_couldnt_change_favourite, e.getMessage())); }
    }

    /** Size, date, place and camera details. */
    private void info() {
        final PonyGallery.Item it = cur();
        pool.execute(() -> {
            List<String> lines = new ArrayList<>();
            lines.add(tr(R.string.pony_name, it.name));
            try (Cursor c = getContentResolver().query(it.uri, new String[]{MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.WIDTH,
                    MediaStore.MediaColumns.HEIGHT, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DATE_TAKEN}, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    lines.add(tr(R.string.pony_taken, java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(c.getLong(4) > 0 ? c.getLong(4) : it.date * 1000))));
                    lines.add(tr(R.string.pony_size, c.getInt(1), c.getInt(2), String.format(Locale.ROOT, ", %.1f MB", c.getLong(0) / 1e6)));
                    lines.add(tr(R.string.pony_where, MediaStore.VOLUME_EXTERNAL_PRIMARY.equals(it.vol) ? tr(R.string.pony_phone) : tr(R.string.pony_microsd), c.getString(3)));
                }
            } catch (Throwable ignored) { }
            if (!it.video) try (java.io.InputStream in = getContentResolver().openInputStream(it.uri)) {
                ExifInterface x = new ExifInterface(in);
                String make = x.getAttribute(ExifInterface.TAG_MAKE), model = x.getAttribute(ExifInterface.TAG_MODEL);
                if (model != null) lines.add(tr(R.string.pony_camera_2, make != null && !model.startsWith(make) ? make + " " : "", model));
                double et = x.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0);
                if (et > 0) lines.add(tr(R.string.pony_shutter, et >= 1 ? String.format(Locale.ROOT, "%.1f s", et) : "1/" + Math.round(1 / et) + " s"));
                String iso = x.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY);
                if (iso != null) lines.add("ISO: " + iso);
                double f = x.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0);
                if (f > 0) lines.add(String.format(Locale.ROOT, tr(R.string.pony_aperture_f_1f), f));
                double[] ll = x.getLatLong();
                if (ll != null) lines.add(String.format(Locale.ROOT, tr(R.string.pony_location_5f_5f), ll[0], ll[1]));
            } catch (Throwable ignored) { }
            main.post(() -> new AlertDialog.Builder(this).setTitle(tr(R.string.pony_info)).setItems(lines.toArray(new String[0]), null)
                    .setPositiveButton(android.R.string.ok, null).show());
        });
    }

    /** What has no key of its own. */
    private void more() {
        String[] l = {tr(R.string.pony_open_with_2), tr(R.string.pony_slideshow), tr(R.string.pony_back_to_the_camera)};
        new AlertDialog.Builder(this).setItems(l, (d, w) -> {
            if (w == 0) openWith(true);
            else if (w == 1) startSlideshow();
            else { setResult(RESULT_FIRST_USER); finish(); }
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private final Runnable slideNext = new Runnable() { @Override public void run() { if (!slideshow) return; go(1); main.postDelayed(this, 3500); } };
    /** Starts the slideshow. */
    private void startSlideshow() { slideshow = true; bars = false; view.invalidate(); toast(tr(R.string.pony_any_key_stops_the_slideshow)); main.postDelayed(slideNext, 3500); }
    /** Stops the slideshow. */
    private void stopSlideshow() { slideshow = false; main.removeCallbacks(slideNext); bars = true; view.invalidate(); }

    /** Android's answer: changed, renamed or deleted. */
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_WRITE && res == RESULT_OK && afterGrant != null) { Runnable r = afterGrant; afterGrant = null; r.run(); }
        else if (req == REQ_DELETE && res == RESULT_OK) {
            changed = true;
            items.remove(index);
            if (items.isEmpty()) { finish(); return; }
            if (index >= items.size()) index = items.size() - 1;
            load();
        }
        else if (req == REQ_FAV && res == RESULT_OK) { favourite = !favourite; changed = true; view.invalidate(); }
        else if (req == REQ_EDIT && res == RESULT_OK) { changed = true; toast(tr(R.string.pony_saved_as_a_copy)); }
    }

    // ------------------------------------------------------------ drawing

    /** What draws the photo and the bar. */
    final class PhotoView extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final float d = getResources().getDisplayMetrics().density;
        /** Makes the view. */
        PhotoView(Context c) { super(c); setBackgroundColor(Color.BLACK); setFocusable(true); }

        /** Draws the photo, and the bar when it is wanted. */
        @Override protected void onDraw(Canvas c) {
            if (bmp != null && bmpFor == index) {
                RectF r = fitRect();
                Matrix m = new Matrix();
                m.setRectToRect(new RectF(0, 0, bmp.getWidth(), bmp.getHeight()), r, Matrix.ScaleToFit.FILL);
                m.postScale(zoom, zoom, getWidth() / 2f, getHeight() / 2f);
                m.postTranslate(panX, panY);
                c.drawBitmap(bmp, m, p);
                if (cur().video) {   // a play mark
                    p.setColor(0xAA000000); c.drawCircle(getWidth() / 2f, getHeight() / 2f, 28 * d, p);
                    android.graphics.Path t = new android.graphics.Path();
                    float cx = getWidth() / 2f, cy = getHeight() / 2f;
                    t.moveTo(cx - 9 * d, cy - 14 * d); t.lineTo(cx - 9 * d, cy + 14 * d); t.lineTo(cx + 15 * d, cy); t.close();
                    p.setColor(Color.WHITE); c.drawPath(t, p);
                }
            } else {
                p.setColor(0xFF888888); p.setTextSize(14 * d); p.setTextAlign(Paint.Align.CENTER);
                c.drawText(tr(R.string.pony_loading), getWidth() / 2f, getHeight() / 2f, p);
            }
            if (!bars) return;
            // top: the filename and where we are
            float th = 40 * d;
            p.setColor(0x99000000); c.drawRect(0, 0, getWidth(), th, p);
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); p.setTextSize(14 * d); p.setColor(Color.WHITE);
            String pos = (index + 1) + " / " + items.size();
            p.setTextAlign(Paint.Align.RIGHT); c.drawText(pos, getWidth() - 12 * d, th / 2 + 5 * d, p);
            float room = getWidth() - 36 * d - p.measureText(pos) - (favourite ? 18 * d : 0);
            String name = cur().name == null ? "" : cur().name;
            p.setTextAlign(Paint.Align.LEFT);
            while (name.length() > 4 && p.measureText(name) > room) name = name.substring(0, name.length() - 2);
            if (cur().name != null && !name.equals(cur().name)) name = name + "…";
            c.drawText(name, 12 * d, th / 2 + 5 * d, p);
            if (favourite) { p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(getContext())); c.drawText("★", 12 * d + p.measureText(name) + 6 * d, th / 2 + 5 * d, p); }
            if (zoom > 1) { p.setColor(0xFFDDDDDD); p.setTextSize(12 * d); p.setTextAlign(Paint.Align.CENTER);
                c.drawText(String.format(Locale.ROOT, tr(R.string.pony_t_1f_d_pad_moves_0_fits), zoom), getWidth() / 2f, th + 18 * d, p); }
            // bottom: two rows of keys
            int perRow = 5; float rowH = 30 * d, top = getHeight() - rowH * 2;
            p.setColor(0x99000000); c.drawRect(0, top, getWidth(), getHeight(), p);
            p.setColor(0x33FFFFFF); c.drawRect(0, top, getWidth(), top + d, p);
            for (int i = 0; i < KEYS.length; i++) {
                int row = i / perRow, col = i % perRow;
                float cw = getWidth() / (float) perRow, x = col * cw, y = top + row * rowH;
                float bx = x + 11 * d, by = y + rowH / 2;
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.1f * d); p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(getContext())); c.drawCircle(bx, by, 7 * d, p);
                p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD)); p.setTextSize(10 * d);
                c.drawText(KEYS[i][0], bx, by + 3.5f * d, p);
                p.setTextAlign(Paint.Align.LEFT); p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL)); p.setTextSize(12 * d);
                String label = KEYS[i][1];
                if (label.equals("Favourite") && favourite) label = tr(R.string.pony_unfav);
                c.drawText(label, bx + 10 * d, by + 4 * d, p);
            }
        }
    }
}
