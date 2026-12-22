package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.wallpaper.WallpaperService;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** PonyDroidOS wallpaper picker (Dec 20: one picker for the whole phone, replacing crDroid's, the cropper and the era
 *  homes' own). Opened by ACTION_SET_WALLPAPER (Settings, every home's Wallpaper item) and Kisekae.
 *  Without EXTRA_SOURCE: the list of sources. With it: a grid of that source's pictures. A picture opens PonyWallFrame;
 *  a live wallpaper is set straight away. Every step passes RESULT_OK back so the whole picker closes after setting. */
public class PonyWallpapers extends Activity {
    static final String EXTRA_SOURCE = "pony_source", EXTRA_TITLE = "pony_title";
    static final int REQ = 11;
    static final String[][] HOMES = {   // package, name: the era homes' own wallpaper sets
            {"org.ponydroidos.launcher.donut", tr(R.string.pony_android_1_6)}, {"org.ponydroidos.launcher.gingerbread", tr(R.string.pony_android_2_3)},
            {"org.ponydroidos.launcher.ics", tr(R.string.pony_android_4_0)}, {"org.ponydroidos.launcher.kitkat", tr(R.string.pony_android_4_4)},
            {"org.ponydroidos.launcher.lollipop", tr(R.string.pony_android_5_1)}, {"org.ponydroidos.launcher.nougat", tr(R.string.pony_android_7_1)}};
    static final String[] DONUT = {"lake", "sunset", "beach", "snow_leopard", "path", "sunrise", "mountain", "road",
            "jellyfish", "zanzibar", "blue", "grey", "green", "pink"};
    static final String KYOCERA = "org.ponydroidos.kyf42.wallpapers", CLASSICS = "/product/media/wallpapers/pony/";
    static final String[][] CLASSIC_NAMES = {{"android-1x", tr(R.string.pony_mono_lake_1_0_to_2_3)}, {"android-3x", tr(R.string.pony_honeycomb_3_x)},
            {"android-40", tr(R.string.pony_ice_cream_sandwich_4_0)}, {"android-44", tr(R.string.pony_kitkat_4_4)}, {"android-7", tr(R.string.pony_nougat_to_10)},
            {"android-12", tr(R.string.pony_material_you_12_and_later)}};

    /** One picture (or live wallpaper) in a grid. */
    static final class Item { String label; String file; String pkg; int res, thumbRes; ComponentName live; WallpaperInfo info; }

    final ExecutorService pool = Executors.newFixedThreadPool(2);
    final Handler main = new Handler(Looper.getMainLooper());
    final LruCache<String, Bitmap> thumbs = new LruCache<String, Bitmap>(4 * 1024 * 1024) {
        /** Counted by size, so the thumbnails never take more memory than allowed. */
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    final List<Item> items = new ArrayList<>();

    /** Where wallpapers come from, and the wallpapers of one place. */
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String source = getIntent().getStringExtra(EXTRA_SOURCE);
        if (source == null) sources(); else grid(source);
    }

    @Override protected void onDestroy() { super.onDestroy(); pool.shutdownNow(); }

    /** The wallpaper is set, so this page is done too. */
    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ && res == RESULT_OK) { setResult(RESULT_OK); finish(); }   // set: close the whole picker
    }

    // ------------------------------------------------------------------ the sources
    void sources() {
        setTitle(tr(R.string.pony_wallpapers));
        final List<String[]> rows = new ArrayList<>();   // label, summary, source
        rows.add(new String[]{tr(R.string.pony_your_photos), tr(R.string.pony_any_album_in_the_gallery), "photos"});
        rows.add(new String[]{tr(R.string.pony_android_classics), tr(R.string.pony_the_wallpapers_our_themes_use), "classics"});
        if (installed(KYOCERA)) rows.add(new String[]{tr(R.string.pony_kyocera), tr(R.string.pony_the_gratinas_own_wallpapers), "res:" + KYOCERA});
        for (String[] h : HOMES) if (installed(h[0]) && !resItems(h[0]).isEmpty())
            rows.add(new String[]{h[1], tr(R.string.pony_from_the_home, h[1]), "res:" + h[0]});
        rows.add(new String[]{tr(R.string.pony_live_wallpapers), tr(R.string.pony_moving_wallpapers_they_use_more_battery_and), "live"});
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<String[]>(this, android.R.layout.simple_list_item_2, android.R.id.text1, rows) {
            /** Fills a row. */
            @Override public View getView(int pos, View v, ViewGroup parent) {
                v = super.getView(pos, v, parent);
                ((TextView) v.findViewById(android.R.id.text1)).setText(rows.get(pos)[0]);
                ((TextView) v.findViewById(android.R.id.text2)).setText(rows.get(pos)[1]);
                return v;
            }
        });
        list.setOnItemClickListener((p, v, pos, id) -> {
            String[] r = rows.get(pos);
            if (r[2].equals("photos")) startActivityForResult(new Intent(this, PonyAlbums.class).putExtra(PonyAlbums.EXTRA_WALL, true), REQ);
            else startActivityForResult(new Intent(this, PonyWallpapers.class).putExtra(EXTRA_SOURCE, r[2]).putExtra(EXTRA_TITLE, r[0]), REQ);
        });
        setContentView(list);
    }

    /** Whether an app is there. */
    boolean installed(String pkg) {
        try { getPackageManager().getApplicationInfo(pkg, 0); return true; } catch (Throwable e) { return false; }
    }

    // ------------------------------------------------------------------ one source's grid
    void grid(String source) {
        setTitle(getIntent().getStringExtra(EXTRA_TITLE));
        if (source.equals("classics")) items.addAll(classicItems());
        else if (source.equals("live")) items.addAll(liveItems());
        else if (source.startsWith("res:")) items.addAll(resItems(source.substring(4)));
        if (items.isEmpty()) { Toast.makeText(this, tr(R.string.pony_nothing_here), Toast.LENGTH_SHORT).show(); finish(); return; }
        float d = getResources().getDisplayMetrics().density;
        GridView g = new GridView(this);
        g.setNumColumns(3); g.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        g.setHorizontalSpacing((int) (4 * d)); g.setVerticalSpacing((int) (4 * d));
        g.setPadding((int) (4 * d), (int) (4 * d), (int) (4 * d), (int) (4 * d)); g.setClipToPadding(false);
        g.setDrawSelectorOnTop(true);
        g.setAdapter(new Adapter());
        g.setOnItemClickListener((p, v, pos, id) -> pick(items.get(pos)));
        setContentView(g);
    }

    /** Takes a wallpaper. */
    void pick(Item i) {
        if (i.live != null) {
            new AlertDialog.Builder(this).setTitle(i.label).setMessage(tr(R.string.pony_use_this_live_wallpaper_on_the_home))
                    .setPositiveButton(tr(R.string.pony_set), (dl, w) -> setLive(i.live)).setNegativeButton(tr(R.string.pony_cancel), null).show();
            return;
        }
        Intent f = new Intent(this, PonyWallFrame.class).putExtra(PonyWallFrame.EXTRA_NAME, i.label);
        if (i.file != null) f.putExtra(PonyWallFrame.EXTRA_FILE, i.file);
        else f.putExtra(PonyWallFrame.EXTRA_PKG, i.pkg).putExtra(PonyWallFrame.EXTRA_RES, i.res);
        startActivityForResult(f, REQ);
    }

    /** WallpaperManager.setWallpaperComponent is a system API (SET_WALLPAPER_COMPONENT, we're platform-signed). */
    void setLive(ComponentName cn) {
        try {
            WallpaperManager.class.getMethod("setWallpaperComponent", ComponentName.class).invoke(WallpaperManager.getInstance(this), cn);
            Toast.makeText(this, tr(R.string.pony_wallpaper_set), Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK); finish();
        } catch (Throwable e) { Toast.makeText(this, tr(R.string.pony_couldnt_set_the_live_wallpaper), Toast.LENGTH_SHORT).show(); }
    }

    /** The wallpapers of older Androids that come with the ROM. */
    List<Item> classicItems() {
        List<Item> l = new ArrayList<>();
        File[] fs = new File(CLASSICS).listFiles();
        if (fs == null) return l;
        Arrays.sort(fs);
        for (String[] n : CLASSIC_NAMES) for (File f : fs) {
            String base = f.getName().replaceAll("\\.[^.]*$", "");
            if (!base.equals(n[0])) continue;
            Item i = new Item(); i.label = n[1]; i.file = f.getPath(); l.add(i);
        }
        return l;
    }

    /** The wallpapers listed in another package's resources: partner_wallpapers (Kyocera), wallpapers + extra_wallpapers
     *  (Launcher / Launcher2 / Launcher3 ports, which kept their original resource package names). */
    List<Item> resItems(String pkg) {
        List<Item> l = new ArrayList<>();
        try {
            Resources r = getPackageManager().getResourcesForApplication(pkg);
            String[] resPkgs = {pkg, "com.android.launcher", "com.android.launcher2", "com.android.launcher3"};
            for (String rp : resPkgs) {
                for (String arr : new String[]{"partner_wallpapers", "wallpapers", "extra_wallpapers"}) {
                    int a = r.getIdentifier(arr, "array", rp);
                    if (a == 0) continue;
                    for (String name : r.getStringArray(a)) {
                        int id = r.getIdentifier(name, "drawable", rp);
                        if (id == 0) continue;
                        Item i = new Item(); i.pkg = pkg; i.res = id; i.thumbRes = r.getIdentifier(name + "_small", "drawable", rp);
                        i.label = name.replace("wallpaper_", "").replace("kyf42_wp_", "").replace('_', ' ');
                        l.add(i);
                    }
                }
                if (!l.isEmpty()) break;
            }
            if (l.isEmpty() && pkg.endsWith(".donut")) {   // the 1.6 home lists its wallpapers in code, not in an array
                for (String n : DONUT) {
                    int id = r.getIdentifier("wallpaper_" + n, "drawable", "com.android.launcher");
                    if (id == 0) continue;
                    Item i = new Item(); i.pkg = pkg; i.res = id; i.label = n.replace('_', ' ');
                    i.thumbRes = r.getIdentifier("wallpaper_" + n + "_small", "drawable", "com.android.launcher");
                    l.add(i);
                }
            }
        } catch (Throwable ignored) { }
        return l;
    }

    /** The moving wallpapers. */
    List<Item> liveItems() {
        List<Item> l = new ArrayList<>();
        PackageManager pm = getPackageManager();
        for (ResolveInfo ri : pm.queryIntentServices(new Intent(WallpaperService.SERVICE_INTERFACE), PackageManager.GET_META_DATA)) {
            try {
                WallpaperInfo wi = new WallpaperInfo(this, ri);
                Item i = new Item(); i.info = wi; i.live = wi.getComponent(); i.label = String.valueOf(wi.loadLabel(pm));
                if ("com.android.systemui".equals(wi.getPackageName())) continue;   // the plain picture wallpaper itself
                l.add(i);
            } catch (Throwable ignored) { }
        }
        return l;
    }

    /** A small picture of a wallpaper. */
    Bitmap thumb(Item i, int size) {
        try {
            if (i.info != null) {
                Drawable dr = i.info.loadThumbnail(getPackageManager());
                if (dr == null) dr = i.info.loadIcon(getPackageManager());
                if (dr instanceof BitmapDrawable) return ((BitmapDrawable) dr).getBitmap();
                Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                dr.setBounds(0, 0, size, size); dr.draw(new android.graphics.Canvas(b)); return b;
            }
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            Resources r = i.pkg != null ? getPackageManager().getResourcesForApplication(i.pkg) : null;
            int res = i.thumbRes != 0 ? i.thumbRes : i.res;
            if (r != null) BitmapFactory.decodeResource(r, res, o); else BitmapFactory.decodeFile(i.file, o);
            int k = 1;
            while (Math.min(o.outWidth, o.outHeight) / (k * 2) >= size) k *= 2;
            o.inJustDecodeBounds = false; o.inSampleSize = k; o.inScaled = false;
            return r != null ? BitmapFactory.decodeResource(r, res, o) : BitmapFactory.decodeFile(i.file, o);
        } catch (Throwable e) { return null; }
    }

    /** Turns the wallpapers into squares. */
    final class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int p) { return items.get(p); }
        @Override public long getItemId(int p) { return p; }
        /** Fills a square with picture and name. */
        @Override public View getView(int pos, View v, ViewGroup parent) {
            float d = getResources().getDisplayMetrics().density;
            LinearLayout box; ImageView img; TextView t;
            if (v == null) {
                box = new LinearLayout(PonyWallpapers.this); box.setOrientation(LinearLayout.VERTICAL);
                img = new ImageView(PonyWallpapers.this); img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                box.addView(img, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (120 * d)));
                t = new TextView(PonyWallpapers.this); t.setSingleLine(true); t.setGravity(Gravity.CENTER);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                box.addView(t);
                box.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else box = (LinearLayout) v;
            img = (ImageView) box.getChildAt(0); t = (TextView) box.getChildAt(1);
            final Item it = items.get(pos);
            t.setText(it.label);
            final String key = it.label + it.res + it.file;
            Bitmap c = thumbs.get(key);
            img.setImageBitmap(c);
            img.setTag(key);
            if (c == null) {
                final ImageView target = img; final int size = (int) (120 * d);
                pool.execute(() -> {
                    Bitmap bm = thumb(it, size);
                    if (bm == null) return;
                    thumbs.put(key, bm);
                    main.post(() -> { if (key.equals(target.getTag())) target.setImageBitmap(bm); });
                });
            }
            return box;
        }
    }
}
