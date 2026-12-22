package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** PonyDroidOS: sharing with a privacy check. Before photos go out, a system popup says what's inside them: with
 *  location or camera details, "Share without them / Share as it is / Cancel"; with none, it says so and OK goes on to
 *  the share sheet. Stripped copies are made in the cache (the originals keep everything) and shared from there. */
final class PonyShare {
    /** Only functions, nothing to make. */
    private PonyShare() { }
    static final String AUTHORITY_SUFFIX = ".share";
    // what goes when "without them" is picked: where, and what took it / when (orientation stays, or photos turn)
    static final String[] PRIVATE_TAGS = {
            ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF, ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD, ExifInterface.TAG_GPS_SPEED, ExifInterface.TAG_GPS_SPEED_REF, ExifInterface.TAG_GPS_IMG_DIRECTION,
            ExifInterface.TAG_GPS_IMG_DIRECTION_REF, ExifInterface.TAG_GPS_VERSION_ID, ExifInterface.TAG_GPS_MAP_DATUM,
            ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_SOFTWARE, ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT,
            ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_IMAGE_UNIQUE_ID, ExifInterface.TAG_CAMERA_OWNER_NAME, ExifInterface.TAG_BODY_SERIAL_NUMBER,
            ExifInterface.TAG_LENS_MAKE, ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_LENS_SERIAL_NUMBER, ExifInterface.TAG_USER_COMMENT,
            ExifInterface.TAG_MAKER_NOTE, ExifInterface.TAG_IMAGE_DESCRIPTION};

    /** Looks whether the photos say where and with what they were taken, and asks if they do. */
    static void share(Activity a, List<PonyGallery.Item> items) {
        new Thread(() -> {
            int withLoc = 0, withDetails = 0; String where = null, what = null;
            for (PonyGallery.Item i : items) {
                if (i.video || !"image/jpeg".equals(i.mime)) continue;
                try (InputStream in = a.getContentResolver().openInputStream(i.uri)) {
                    ExifInterface x = new ExifInterface(in);
                    double[] ll = x.getLatLong();
                    if (ll != null) { withLoc++; if (where == null) where = String.format(Locale.ROOT, "%.4f, %.4f", ll[0], ll[1]); }
                    String model = x.getAttribute(ExifInterface.TAG_MODEL), date = x.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
                    if (model != null || date != null || x.getAttribute(ExifInterface.TAG_MAKE) != null) {
                        withDetails++;
                        if (what == null) what = (model != null ? model : "") + (date != null ? (model != null ? ", " : "") + date : "");
                    }
                } catch (Throwable ignored) { }
            }
            final int loc = withLoc, det = withDetails; final String fWhere = where, fWhat = what;
            new Handler(Looper.getMainLooper()).post(() -> {
                if (a.isFinishing()) return;
                if (loc == 0 && det == 0) {
                    new AlertDialog.Builder(a).setTitle(tr(R.string.pony_share_2))
                            .setMessage(items.size() == 1 ? tr(R.string.pony_this_photo_has_no_location_or_camera) : tr(R.string.pony_these_have_no_location_or_camera_details))
                            .setPositiveButton(android.R.string.ok, (d, w) -> send(a, items, false))
                            .setNegativeButton(android.R.string.cancel, null).show();
                    return;
                }
                StringBuilder m = new StringBuilder();
                String n = items.size() == 1 ? tr(R.string.pony_this_photo) : tr(R.string.pony_some_of_these_photos);
                if (loc > 0) m.append(n).append(" " + tr(R.string.pony_says_where_it_was_taken)).append(fWhere != null && items.size() == 1 ? " (" + fWhere + ")" : "").append(".\n");
                if (det > 0) m.append(n).append(" " + tr(R.string.pony_names_the_camera_and_the_time)).append(fWhat != null && items.size() == 1 ? " (" + fWhat + ")" : "").append(".\n");
                m.append("\n" + tr(R.string.pony_share_without_these_details));
                new AlertDialog.Builder(a).setTitle(tr(R.string.pony_before_sharing)).setMessage(m.toString())
                        .setPositiveButton(tr(R.string.pony_without_them), (d, w) -> send(a, items, true))
                        .setNeutralButton(tr(R.string.pony_as_it_is), (d, w) -> send(a, items, false))
                        .setNegativeButton(android.R.string.cancel, null).show();
            });
        }).start();
    }

    /** Shares them, or copies without those details. */
    private static void send(Activity a, List<PonyGallery.Item> items, boolean strip) {
        if (!strip) { chooser(a, items, null); return; }
        Toast.makeText(a, tr(R.string.pony_preparing), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<Uri> out = new ArrayList<>();
            File dir = new File(a.getCacheDir(), "share");
            dir.mkdirs();
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 3600_000) f.delete();   // tidy last hour's
            for (PonyGallery.Item i : items) {
                if (i.video || !"image/jpeg".equals(i.mime)) { out.add(i.uri); continue; }
                try {
                    File f = new File(dir, i.name != null ? i.name : "photo.jpg");
                    try (InputStream in = a.getContentResolver().openInputStream(i.uri); OutputStream os = new FileOutputStream(f)) {
                        byte[] buf = new byte[64 * 1024]; int n;
                        while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                    }
                    ExifInterface x = new ExifInterface(f.getAbsolutePath());
                    for (String t : PRIVATE_TAGS) x.setAttribute(t, null);
                    x.saveAttributes();
                    out.add(FileProvider.getUriForFile(a, a.getPackageName() + AUTHORITY_SUFFIX, f));
                } catch (Throwable e) { out.add(null); }
            }
            new Handler(Looper.getMainLooper()).post(() -> {
                if (out.contains(null)) { Toast.makeText(a, tr(R.string.pony_couldnt_prepare_a_copy_nothing_was_shared), Toast.LENGTH_SHORT).show(); return; }
                chooser(a, items, out);
            });
        }).start();
    }

    /** Shows what they can be shared with. */
    private static void chooser(Activity a, List<PonyGallery.Item> items, List<Uri> uris) {
        if (uris == null) { uris = new ArrayList<>(); for (PonyGallery.Item i : items) uris.add(i.uri); }
        Intent i;
        if (uris.size() == 1) i = new Intent(Intent.ACTION_SEND).setType(items.get(0).mime).putExtra(Intent.EXTRA_STREAM, uris.get(0));
        else {
            boolean v = false, p = false;
            for (PonyGallery.Item it : items) { if (it.video) v = true; else p = true; }
            i = new Intent(Intent.ACTION_SEND_MULTIPLE).setType(v && p ? "*/*" : v ? "video/*" : "image/*")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(uris));
        }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        // the preview needs the permission too
        if (uris.size() == 1) i.setClipData(android.content.ClipData.newRawUri("", uris.get(0)));
        a.startActivity(Intent.createChooser(i, tr(R.string.pony_share_2)));
    }
}
