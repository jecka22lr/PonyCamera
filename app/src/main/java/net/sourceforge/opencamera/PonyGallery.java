package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** PonyDroidOS: the camera's own gallery. A lean 3-wide grid of every photo and video in DCIM/Camera, on the
 *  microSD card and the phone. Centre opens one; * (or menu / #) opens the menu: Select, Select all, and with a
 *  selection Share, Copy to the other storage, Delete. Hold centre on a photo to start selecting from it. */
public class PonyGallery extends Activity {
    /** One photo or video. */
    static final class Item { Uri uri; boolean video; long date; String vol; String name; String mime; String rel; }
    /** Which album: a folder path from the albums screen (EXTRA_BUCKET), or none = the camera's own DCIM/Camera. */
    static final String EXTRA_BUCKET = "bucket", EXTRA_TITLE = "title";
    private String bucket, albumTitle;

    private final List<Item> items = new ArrayList<>();
    private final Set<Uri> selected = new LinkedHashSet<>();
    private boolean selecting;
    private GridView grid;
    private Adapter adapter;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<Uri, Bitmap> thumbs = new LruCache<Uri, Bitmap>(6 * 1024 * 1024) {   // 6 MB of thumbnails
        /** Counted by size, so the thumbnails never take more memory than allowed. */
        @Override protected int sizeOf(Uri k, Bitmap b) { return b.getByteCount(); }
    };
    private static final int REQ_DELETE = 7;

    /** One album as a grid that works with the d-pad. */
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        bucket = getIntent().getStringExtra(EXTRA_BUCKET);
        albumTitle = getIntent().getStringExtra(EXTRA_TITLE);
        if (bucket == null && albumTitle == null) albumTitle = tr(R.string.pony_camera);
        grid = new GridView(this);
        grid.setNumColumns(3);
        int gap = (int) (2 * getResources().getDisplayMetrics().density);
        grid.setHorizontalSpacing(gap); grid.setVerticalSpacing(gap);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setDrawSelectorOnTop(true);
        adapter = new Adapter();
        grid.setAdapter(adapter);
        final boolean wall = getIntent().getBooleanExtra(PonyAlbums.EXTRA_WALL, false);   // PonyDroidOS: wallpaper picker
        grid.setOnItemClickListener((p, v, pos, id) -> {
            if (wall) {
                Item it = items.get(pos);
                if (it.video) { Toast.makeText(this, tr(R.string.pony_pick_a_photo), Toast.LENGTH_SHORT).show(); return; }
                startActivityForResult(new Intent(this, PonyWallFrame.class).setData(it.uri).putExtra(PonyWallFrame.EXTRA_NAME, it.name), PonyWallpapers.REQ);
                return;
            }
            if (selecting) { toggle(pos); return; }
            PonyViewer.sItems = new ArrayList<>(items);   // the viewer browses the same list
            startActivity(new Intent(this, PonyViewer.class).putExtra(PonyViewer.EXTRA_INDEX, pos));
        });
        grid.setOnItemLongClickListener((p, v, pos, id) -> { selecting = true; toggle(pos); return true; });
        setContentView(grid);
        load();
    }

    @Override protected void onDestroy() { super.onDestroy(); pool.shutdownNow(); }

    /** Reads the album again if the viewer changed something. */
    @Override protected void onResume() {
        super.onResume();
        if (PonyViewer.changed) { PonyViewer.changed = false; thumbs.evictAll(); load(); }   // renamed / rotated / edited / deleted
    }

    /** How many there are, or how many are picked. */
    private void title() {
        String n = items.size() + (items.size() == 1 ? " item" : " items");
        setTitle(selecting ? selected.size() + " selected" : albumTitle != null ? albumTitle + "  ·  " + n : n);
    }

    /** Reads the album in the background. */
    private void load() {
        pool.execute(() -> {
            List<Item> found = new ArrayList<>();
            query(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), false, found);
            query(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), true, found);
            found.sort((a, b) -> Long.compare(b.date, a.date));
            main.post(() -> {
                items.clear(); items.addAll(found); selected.retainAll(uris(items));
                adapter.notifyDataSetChanged(); title();
                if (items.isEmpty()) Toast.makeText(this, tr(R.string.pony_no_photos_yet), Toast.LENGTH_SHORT).show();
            });
        });
    }

    /** Only the addresses of these items. */
    private static List<Uri> uris(List<Item> l) { List<Uri> u = new ArrayList<>(); for (Item i : l) u.add(i.uri); return u; }

    /** Adds the photos or videos of one storage. */
    private void query(Uri base, boolean video, List<Item> out) {
        String[] cols = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.VOLUME_NAME,
                MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.RELATIVE_PATH};
        String where = bucket != null ? MediaStore.MediaColumns.RELATIVE_PATH + " = ?" : MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?";   // an album = a folder (on the phone and the card)
        String[] args = {bucket != null ? bucket : tr(R.string.pony_dcim_camera_2)};
        try (Cursor c = getContentResolver().query(base, cols, where, args, null)) {
            if (c == null) return;
            while (c.moveToNext()) {
                Item i = new Item();
                i.vol = c.getString(2); i.video = video; i.date = c.getLong(1); i.name = c.getString(3); i.mime = c.getString(4); i.rel = c.getString(5);
                Uri volUri = video ? MediaStore.Video.Media.getContentUri(i.vol) : MediaStore.Images.Media.getContentUri(i.vol);
                i.uri = ContentUris.withAppendedId(volUri, c.getLong(0));
                out.add(i);
            }
        } catch (Throwable ignored) { }
    }

    /** Opens one in the viewer. */
    private void open(Item i) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(i.uri, i.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (Throwable e) { Toast.makeText(this, tr(R.string.pony_no_app_can_open_this), Toast.LENGTH_SHORT).show(); }
    }

    /** Picks one, or no longer. */
    private void toggle(int pos) {
        Uri u = items.get(pos).uri;
        if (!selected.remove(u)) selected.add(u);
        adapter.notifyDataSetChanged(); title();
    }

    // ------------------------------------------------------------ the menu (*, menu or #)

    /** The menu key. */
    @Override public boolean onKeyUp(int keyCode, KeyEvent e) {
        if (keyCode == KeyEvent.KEYCODE_STAR || keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_POUND) { menu(); return true; }
        return super.onKeyUp(keyCode, e);
    }

    /** Back ends picking first. */
    @Override public void onBackPressed() {
        if (selecting) { selecting = false; selected.clear(); adapter.notifyDataSetChanged(); title(); return; }
        super.onBackPressed();
    }

    /** The menu for what is picked, or for the one that is highlighted. */
    private void menu() {
        List<String> labels = new ArrayList<>(); List<Runnable> acts = new ArrayList<>();
        int pos = grid.getSelectedItemPosition();
        List<Item> targets = new ArrayList<>();
        if (selecting) { for (Item i : items) if (selected.contains(i.uri)) targets.add(i); }
        else if (pos >= 0 && pos < items.size()) targets.add(items.get(pos));
        if (!selecting) {
            labels.add(tr(R.string.pony_select)); acts.add(() -> { selecting = true; if (pos >= 0) toggle(pos); else title(); });
            labels.add(tr(R.string.pony_select_all)); acts.add(() -> { selecting = true; selected.clear(); selected.addAll(uris(items)); adapter.notifyDataSetChanged(); title(); });
        } else {
            boolean all = selected.size() == items.size();
            labels.add(all ? tr(R.string.pony_select_none) : tr(R.string.pony_select_all));
            acts.add(() -> { selected.clear(); if (!all) selected.addAll(uris(items)); adapter.notifyDataSetChanged(); title(); });
        }
        if (!targets.isEmpty()) {
            String n = targets.size() == 1 ? "" : " (" + targets.size() + ")";
            labels.add(tr(R.string.pony_share, n)); acts.add(() -> share(targets));
            boolean onSd = !MediaStore.VOLUME_EXTERNAL_PRIMARY.equals(targets.get(0).vol);
            String other = onSd ? MediaStore.VOLUME_EXTERNAL_PRIMARY : sdVolume();
            if (other != null) { labels.add((onSd ? tr(R.string.pony_copy_to_phone) : tr(R.string.pony_copy_to_microsd)) + n); acts.add(() -> copy(targets, other)); }
            labels.add(tr(R.string.pony_delete, n)); acts.add(() -> delete(targets));
        }
        if (selecting) { labels.add(tr(R.string.pony_done_selecting)); acts.add(this::onBackPressed); }
        if (!selecting && bucket == null) { labels.add(tr(R.string.pony_all_albums)); acts.add(() -> startActivity(new Intent(this, PonyAlbums.class))); }
        new AlertDialog.Builder(this).setItems(labels.toArray(new String[0]), (d, w) -> acts.get(w).run())
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    /** The memory card, or null. */
    private String sdVolume() { return sdVolume(this); }

    /** The memory card, or null. */
    static String sdVolume(android.content.Context c) {
        android.os.storage.StorageManager sm = c.getSystemService(android.os.storage.StorageManager.class);
        for (android.os.storage.StorageVolume v : sm.getStorageVolumes())
            if (v.isRemovable() && android.os.Environment.MEDIA_MOUNTED.equals(v.getState()) && v.getMediaStoreVolumeName() != null
                    && !MediaStore.VOLUME_EXTERNAL_PRIMARY.equals(v.getMediaStoreVolumeName()))   // PonyDroidOS: a card used as internal storage is not another place
                return v.getMediaStoreVolumeName();
        return null;
    }

    /** Shares them, after asking about place and camera details. */
    private void share(List<Item> t) {
        if (t.size() > 0) { PonyShare.share(this, t); return; }   // PonyDroidOS: with the privacy check
        Intent i;
        if (t.size() == 1) i = new Intent(Intent.ACTION_SEND).setType(t.get(0).mime).putExtra(Intent.EXTRA_STREAM, t.get(0).uri);
        else {
            ArrayList<Uri> u = new ArrayList<>(uris(t));
            boolean anyVideo = false, anyPhoto = false;
            for (Item x : t) { if (x.video) anyVideo = true; else anyPhoto = true; }
            i = new Intent(Intent.ACTION_SEND_MULTIPLE).setType(anyVideo && anyPhoto ? "*/*" : anyVideo ? "video/*" : "image/*")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, u);
        }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i, tr(R.string.pony_share_2)));
    }

    /** Deletes them; Android asks first. */
    private void delete(List<Item> t) {
        try {   // the system's own confirmation (it also covers photos another app took)
            android.app.PendingIntent pi = MediaStore.createDeleteRequest(getContentResolver(), uris(t));
            startIntentSenderForResult(pi.getIntentSender(), REQ_DELETE, null, 0, 0, 0);
        } catch (Throwable e) { Toast.makeText(this, tr(R.string.pony_couldnt_delete, e.getMessage()), Toast.LENGTH_SHORT).show(); }
    }

    /** Android's answer to deleting. */
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_DELETE && res == RESULT_OK) { selecting = false; selected.clear(); load(); }
        if (req == PonyWallpapers.REQ && res == RESULT_OK) { setResult(RESULT_OK); finish(); }   // wallpaper set
    }

    /** Copies them to the phone or the memory card. */
    private void copy(List<Item> t, String vol) {
        Toast.makeText(this, tr(R.string.pony_copying, t.size()), Toast.LENGTH_SHORT).show();
        pool.execute(() -> {
            int ok = 0; ContentResolver cr = getContentResolver();
            for (Item i : t) {
                if (copyOne(this, i, vol)) ok++;
            }
            final int done = ok;
            main.post(() -> { Toast.makeText(this, tr(R.string.pony_copied_of, done, t.size()), Toast.LENGTH_SHORT).show(); load(); });
        });
    }

    /** Copies one photo / video into DCIM/Camera on another storage. */
    static boolean copyOne(android.content.Context ctx, Item i, String vol) {
        ContentResolver cr = ctx.getContentResolver();
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, i.name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, i.mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, i.rel != null ? i.rel : tr(R.string.pony_dcim_camera_3));   // the same folder on the other storage
            Uri dst = cr.insert(i.video ? MediaStore.Video.Media.getContentUri(vol) : MediaStore.Images.Media.getContentUri(vol), v);
            if (dst == null) return false;
            try (InputStream in = cr.openInputStream(i.uri); OutputStream out = cr.openOutputStream(dst)) {
                byte[] buf = new byte[64 * 1024]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            return true;
        } catch (Throwable e) { return false; }
    }

    // ------------------------------------------------------------ the grid

    /** A square tile: the thumbnail, a play mark for videos, a tick when selected. */
    final class Tile extends ImageView {
        boolean video, ticked, dimmed;
        /** One square of the grid. */
        Tile() { super(PonyGallery.this); setScaleType(ScaleType.CENTER_CROP); setBackgroundColor(0xFF202024); }
        @Override protected void onMeasure(int w, int h) { super.onMeasure(w, w); }
        /** Draws the picture with the marks for video, picked and highlighted. */
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float d = getResources().getDisplayMetrics().density;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (video) {
                p.setColor(0xCC000000); c.drawCircle(14 * d, getHeight() - 14 * d, 9 * d, p);
                android.graphics.Path t = new android.graphics.Path();
                t.moveTo(11 * d, getHeight() - 19 * d); t.lineTo(11 * d, getHeight() - 9 * d); t.lineTo(19 * d, getHeight() - 14 * d); t.close();
                p.setColor(Color.WHITE); c.drawPath(t, p);
            }
            if (dimmed) { p.setColor(0x66000000); c.drawRect(0, 0, getWidth(), getHeight(), p); }
            if (ticked) {
                p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(getContext())); c.drawCircle(getWidth() - 13 * d, 13 * d, 9 * d, p);
                p.setColor(Color.BLACK); p.setStrokeWidth(2 * d); p.setStyle(Paint.Style.STROKE);
                c.drawLine(getWidth() - 17 * d, 13 * d, getWidth() - 14 * d, 16 * d, p);
                c.drawLine(getWidth() - 14 * d, 16 * d, getWidth() - 9 * d, 10 * d, p);
                p.setStyle(Paint.Style.STROKE); p.setColor(net.sourceforge.opencamera.ui.PonyOverlay.accentOf(getContext())); p.setStrokeWidth(3 * d);
                c.drawRect(1.5f * d, 1.5f * d, getWidth() - 1.5f * d, getHeight() - 1.5f * d, p);
            }
        }
    }

    /** Turns the items into squares. */
    final class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }
        /** Fills a square; the picture comes when it is ready. */
        @Override public View getView(int pos, View convert, ViewGroup parent) {
            Tile t = convert instanceof Tile ? (Tile) convert : new Tile();
            t.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            Item it = items.get(pos);
            t.video = it.video; t.ticked = selecting && selected.contains(it.uri); t.dimmed = selecting && !t.ticked;
            t.setTag(it.uri);
            Bitmap b = thumbs.get(it.uri);
            t.setImageBitmap(b);
            if (b == null) pool.execute(() -> {
                try {
                    Bitmap bm = getContentResolver().loadThumbnail(it.uri, new Size(192, 192), null);
                    thumbs.put(it.uri, bm);
                    main.post(() -> { if (it.uri.equals(t.getTag())) t.setImageBitmap(bm); });
                } catch (Throwable ignored) { }
            });
            t.invalidate();
            return t;
        }
    }
}
