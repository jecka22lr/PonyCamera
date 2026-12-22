package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** PonyDroidOS Gallery: every folder with photos or videos (Camera, Screenshots, Downloads, messaging apps...), on the
 *  phone and the microSD card together, as a 2-wide grid of covers with names and counts. Centre opens one; * goes to
 *  the camera. The system theme throughout (Kisekae / era themes). Started from the Gallery icon in the app drawer. */
public class PonyAlbums extends Activity {
    static final String EXTRA_WALL = "pony_wall";   // PonyDroidOS: picking a photo for the wallpaper picker
    boolean wall;
    /** One album. */
    static final class Album { String path, name; int count; long newest; Uri cover; }
    final List<Album> albums = new ArrayList<>();
    GridView grid; Adapter adapter;
    final ExecutorService pool = Executors.newFixedThreadPool(2);
    final Handler main = new Handler(Looper.getMainLooper());
    final android.util.LruCache<Uri, Bitmap> covers = new android.util.LruCache<Uri, Bitmap>(4 * 1024 * 1024) {
        /** Counted by size, so the covers never take more memory than allowed. */
        @Override protected int sizeOf(Uri k, Bitmap b) { return b.getByteCount(); }
    };

    /** All albums. Also used to pick a photo for the wallpaper. */
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        wall = getIntent().getBooleanExtra(EXTRA_WALL, false);
        setTitle(wall ? tr(R.string.pony_pick_a_photo) : tr(R.string.pony_gallery));
        float d = getResources().getDisplayMetrics().density;
        grid = new GridView(this);
        grid.setNumColumns(2); grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing((int) (6 * d)); grid.setHorizontalSpacing((int) (6 * d));
        grid.setPadding((int) (6 * d), (int) (6 * d), (int) (6 * d), (int) (6 * d));
        grid.setClipToPadding(false);
        adapter = new Adapter(); grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, pos, id) -> {
            Album a = albums.get(pos);
            Intent g = new Intent(this, PonyGallery.class).putExtra(PonyGallery.EXTRA_BUCKET, a.path).putExtra(PonyGallery.EXTRA_TITLE, a.name);
            if (wall) startActivityForResult(g.putExtra(EXTRA_WALL, true), PonyWallpapers.REQ); else startActivity(g);
        });
        setContentView(grid);
    }

    @Override protected void onResume() { super.onResume(); load(); }

    /** The wallpaper is set, so this page is done too. */
    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (wall && req == PonyWallpapers.REQ && res == RESULT_OK) { setResult(RESULT_OK); finish(); }   // wallpaper set
    }
    @Override protected void onDestroy() { super.onDestroy(); pool.shutdownNow(); }

    /** The menu key goes to the camera. */
    @Override public boolean onKeyUp(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_STAR || k == KeyEvent.KEYCODE_MENU) {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            return true;
        }
        return super.onKeyUp(k, e);
    }

    /** Reads the albums in the background. */
    void load() {
        pool.execute(() -> {
            Map<String, Album> m = new LinkedHashMap<>();
            scan(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), false, m);
            scan(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), true, m);
            List<Album> l = new ArrayList<>(m.values());
            l.sort((x, y) -> {   // Camera first, then Screenshots, then the most recent
                int rx = rank(x), ry = rank(y);
                return rx != ry ? Integer.compare(rx, ry) : Long.compare(y.newest, x.newest);
            });
            main.post(() -> {
                albums.clear(); albums.addAll(l); adapter.notifyDataSetChanged();
                setTitle(tr(R.string.pony_gallery_2, l.size(), l.size() == 1 ? " album" : " albums"));
            });
        });
    }
    /** Camera first, then screenshots, then the rest. */
    static int rank(Album a) { return a.path.equalsIgnoreCase("DCIM/Camera/") ? 0 : a.name.equalsIgnoreCase("Screenshots") ? 1 : 2; }

    /** Adds the photos or videos of one storage to their albums. */
    void scan(Uri base, boolean video, Map<String, Album> m) {
        String[] cols = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.VOLUME_NAME};
        try (Cursor c = getContentResolver().query(base, cols, null, null, null)) {
            while (c != null && c.moveToNext()) {
                String path = c.getString(1);
                if (path == null || path.startsWith(PonyStickers.STICKER_DIR)) continue;   // the sticker folder isn't an album
                Album a = m.get(path);
                if (a == null) {
                    a = new Album(); a.path = path;
                    String t = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
                    a.name = t.substring(t.lastIndexOf('/') + 1);
                    if (a.name.equals("Download")) a.name = tr(R.string.pony_downloads);
                    m.put(path, a);
                }
                a.count++;
                long when = c.getLong(2);
                if (when >= a.newest) {
                    a.newest = when;
                    a.cover = ContentUris.withAppendedId(video ? MediaStore.Video.Media.getContentUri(c.getString(3)) : MediaStore.Images.Media.getContentUri(c.getString(3)), c.getLong(0));
                }
            }
        } catch (Throwable ignored) { }
    }

    /** Turns the albums into squares. */
    final class Adapter extends BaseAdapter {
        @Override public int getCount() { return albums.size(); }
        @Override public Object getItem(int i) { return albums.get(i); }
        @Override public long getItemId(int i) { return i; }
        /** Fills a square with cover and name. */
        @Override public View getView(int pos, View conv, ViewGroup parent) {
            float d = getResources().getDisplayMetrics().density;
            LinearLayout box; ImageView iv; TextView name, count;
            if (conv instanceof LinearLayout) {
                box = (LinearLayout) conv; iv = (ImageView) box.getChildAt(0); name = (TextView) box.getChildAt(1); count = (TextView) box.getChildAt(2);
            } else {
                box = new LinearLayout(PonyAlbums.this); box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding((int) (4 * d), (int) (4 * d), (int) (4 * d), (int) (6 * d));
                iv = new ImageView(PonyAlbums.this) {
                    @Override protected void onMeasure(int w, int h) { super.onMeasure(w, w); }   // square covers
                };
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackgroundColor(0x22808080);
                name = new TextView(PonyAlbums.this); name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15); name.setSingleLine(); name.setPadding(0, (int) (4 * d), 0, 0);
                name.setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Medium); name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                count = new TextView(PonyAlbums.this); count.setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Small);
                box.addView(iv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                box.addView(name); box.addView(count);
                box.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                box.setGravity(Gravity.START);
            }
            Album a = albums.get(pos);
            name.setText(a.name);
            count.setText(a.count + (a.count == 1 ? " item" : " items"));
            iv.setTag(a.cover);
            Bitmap bm = a.cover == null ? null : covers.get(a.cover);
            iv.setImageBitmap(bm);
            if (bm == null && a.cover != null) {
                final Uri u = a.cover; final ImageView fiv = iv;
                pool.execute(() -> {
                    try {
                        Bitmap t = getContentResolver().loadThumbnail(u, new android.util.Size(256, 256), null);
                        covers.put(u, t);
                        main.post(() -> { if (u.equals(fiv.getTag())) fiv.setImageBitmap(t); });
                    } catch (Throwable ignored) { }
                });
            }
            return box;
        }
    }
}
