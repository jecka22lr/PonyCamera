package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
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
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** PonyDroidOS: the sticker picker, on the system theme. Tabs 1 Emoji, 2 GIF, 3 Kaomoji, 4 Images (the d-pad moves
 *  in the grid, centre picks, Back cancels). Animated stickers and images animate here. Your own images live in
 *  Pictures/Stickers: "Add image" copies one there (any format: PNG, JPEG, GIF, WebP...), or drop files there. */
public class PonyStickers extends Activity {
    static final String KIND = "kind", VALUE = "value";
    static final String[] TABS = {tr(R.string.pony_emoji), "GIF", tr(R.string.pony_kaomoji), tr(R.string.pony_images)};
    static final String[] EMOJI = ("✨ 💖 💕 💗 💘 🌈 ⭐ 🌟 💫 🦋 🌸 🌷 🍓 🍒 🍭 🧁 🎀 💿 📼 📟 💾 📱 🎧 🎮 👾 🛼 🕶️ 💅 💄 👑 "
            + "🔥 💯 😎 🥺 😂 🤣 😍 🥰 😘 😜 🤪 😇 🤩 😭 😱 🙄 😴 🤍 🖤 💜 💙 💚 💛 🧡 ❤️ 💔 🐱 🐶 🐰 🐻 🐼 🐸 🦄 🌙 ☀️ ⚡ ❄️ "
            + "🎉 🎈 🎁 🍕 🍔 🍟 🍩 🍰 🥤 ☕ 🌍 🚀 ✌️ 🤘 👍 👌 🙏 💪 👀 💋 🎵 🎶 ✏️ 📸 💌 🔒 🗝️ 💎 🍀").split(" ");
    static final String[] KAOMOJI = {"(◕‿◕✿)", "(｡♥‿♥｡)", "ヽ(>∀<☆)ノ", "(＾▽＾)", "( ˘ ³˘)♥", "(✿◠‿◠)", "＼(^o^)／", "(•‿•)",
            "(=^･ω･^=)", "(´｡• ω •｡`)", "(╯°□°）╯︵ ┻━┻", "┬─┬ノ( º _ ºノ)", "¯\\_(ツ)_/¯", "(ಥ﹏ಥ)", "(T_T)", "(¬‿¬)",
            "(⌐■_■)", "ʕ•ᴥ•ʔ", "(っ˘ω˘ς )", "(*≧▽≦)", "(ᵔᴥᵔ)", "♪(´ε` )", "(ノ´ヮ`)ノ*: ･ﾟ", "(o^▽^o)", "( ͡° ͜ʖ ͡°)", "<3", "xD", "^_^"};
    static final String STICKER_DIR = tr(R.string.pony_pictures_stickers);
    static final int REQ_ADD = 21;

    int tab;
    TextView[] tabViews = new TextView[4];
    GridView grid;
    final List<Object> items = new ArrayList<>();   // String (emoji / kaomoji / asset path) or Uri (an image)
    final ExecutorService pool = Executors.newFixedThreadPool(2);
    final Handler main = new Handler(Looper.getMainLooper());
    final android.util.LruCache<Object, Drawable> pics = new android.util.LruCache<>(48);

    /** The stickers, to choose one. */
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle(tr(R.string.pony_stickers_2));
        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout tabs = new LinearLayout(this);
        for (int i = 0; i < 4; i++) {
            TextView t = new TextView(this, null, 0, android.R.style.Widget_DeviceDefault_Button_Borderless_Colored);
            t.setText((i + 1) + " " + TABS[i]); t.setGravity(Gravity.CENTER); t.setAllCaps(false);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            final int ti = i; t.setOnClickListener(v -> show(ti));
            tabs.addView(t, new LinearLayout.LayoutParams(0, (int) (44 * d), 1));
            tabViews[i] = t;
        }
        root.addView(tabs);
        grid = new GridView(this);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing((int) (4 * d)); grid.setHorizontalSpacing((int) (4 * d));
        grid.setPadding((int) (6 * d), 0, (int) (6 * d), 0);
        grid.setDrawSelectorOnTop(false);
        grid.setOnItemClickListener((p, v, pos, id) -> pick(pos));
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        show(getSharedPreferences("pony_stickers", MODE_PRIVATE).getInt("tab", 0));
    }

    @Override protected void onDestroy() { super.onDestroy(); pool.shutdownNow(); }

    /** 1 to 4 go to a tab. */
    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (k >= KeyEvent.KEYCODE_1 && k <= KeyEvent.KEYCODE_4) { show(k - KeyEvent.KEYCODE_1); return true; }
        return super.onKeyDown(k, e);
    }

    /** Shows a tab, and remembers it. */
    void show(int t) {
        tab = t;
        getSharedPreferences("pony_stickers", MODE_PRIVATE).edit().putInt("tab", t).apply();
        for (int i = 0; i < 4; i++) { tabViews[i].setAlpha(i == t ? 1f : 0.55f); tabViews[i].setSelected(i == t); }
        items.clear();
        if (t == 0) { for (String s : EMOJI) if (!s.isEmpty()) items.add(s); grid.setNumColumns(5); }
        else if (t == 1) {
            try { for (String f : getAssets().list("stickers")) items.add("stickers/" + f); } catch (Exception ignored) { }
            grid.setNumColumns(4);
        }
        else if (t == 2) { java.util.Collections.addAll(items, KAOMOJI); grid.setNumColumns(2); }
        else { items.add(tr(R.string.pony_add)); loadImages(); grid.setNumColumns(3); }
        grid.setAdapter(new Adapter());
        grid.requestFocus();
    }

    /** Finds the user's own stickers. */
    void loadImages() {
        String[] cols = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.VOLUME_NAME};
        try (Cursor c = getContentResolver().query(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), cols,
                MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?", new String[]{STICKER_DIR + "%"}, MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            while (c != null && c.moveToNext())
                items.add(android.content.ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(c.getString(1)), c.getLong(0)));
        } catch (Throwable ignored) { }
    }

    /** Takes a sticker, or adds a new one. */
    void pick(int pos) {
        Object o = items.get(pos);
        if ("+add".equals(o)) {
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), REQ_ADD);
            return;
        }
        String kind = tab == 0 ? "emoji" : tab == 1 ? "asset" : tab == 2 ? "kaomoji" : "image";
        setResult(RESULT_OK, new Intent().putExtra(KIND, kind).putExtra(VALUE, o.toString()));
        finish();
    }

    /** "Add image": copies the picked file into Pictures/Stickers as it is (so animated ones stay animated). */
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_ADD || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri src = data.getData();
        pool.execute(() -> {
            boolean ok = false;
            try {
                String mime = getContentResolver().getType(src); if (mime == null) mime = "image/png";
                String name = "sticker_" + System.currentTimeMillis();
                try (Cursor c = getContentResolver().query(src, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (c != null && c.moveToFirst() && c.getString(0) != null) name = c.getString(0);
                }
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name); v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, STICKER_DIR);
                Uri dst = getContentResolver().insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
                if (dst != null) try (InputStream in = getContentResolver().openInputStream(src); OutputStream out = getContentResolver().openOutputStream(dst)) {
                    byte[] buf = new byte[64 * 1024]; int n; while ((n = in.read(buf)) > 0) out.write(buf, 0, n); ok = true;
                }
            } catch (Throwable ignored) { }
            final boolean fok = ok;
            main.post(() -> { Toast.makeText(this, fok ? tr(R.string.pony_added_to_your_stickers) : tr(R.string.pony_couldnt_add_that_image), Toast.LENGTH_SHORT).show(); if (tab == 3) show(3); });
        });
    }

    /** Decodes a sticker for the grid (animated if it is), small. */
    static Drawable decodeSmall(android.content.Context c, Object o, int size) throws java.io.IOException {
        ImageDecoder.Source src = o instanceof Uri ? ImageDecoder.createSource(c.getContentResolver(), (Uri) o)
                : ImageDecoder.createSource(c.getAssets(), o.toString());
        return ImageDecoder.decodeDrawable(src, (dec, info, s) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            float k = Math.min(1f, size / (float) Math.max(w, h));
            dec.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
        });
    }

    /** Turns the stickers into squares. */
    final class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }
        /** Fills a square; moving stickers move. */
        @Override public View getView(int pos, View conv, ViewGroup parent) {
            float d = getResources().getDisplayMetrics().density;
            Object o = items.get(pos);
            if (tab == 0 || tab == 2 || "+add".equals(o)) {
                TextView t = conv instanceof TextView ? (TextView) conv : new TextView(PonyStickers.this);
                t.setGravity(Gravity.CENTER);
                t.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) ((tab == 2 ? 52 : 58) * d)));
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, tab == 0 ? 28 : tab == 2 ? 16 : 14);
                t.setText("+add".equals(o) ? tr(R.string.pony_add_image) : o.toString());
                return t;
            }
            ImageView iv = conv instanceof ImageView ? (ImageView) conv : new ImageView(PonyStickers.this);
            int h = (int) (78 * d);
            iv.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER); iv.setPadding((int) (6 * d), (int) (6 * d), (int) (6 * d), (int) (6 * d));
            iv.setTag(o);
            Drawable cached = pics.get(o);
            iv.setImageDrawable(cached);
            if (cached instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) cached).start();
            if (cached == null) pool.execute(() -> {
                try {
                    Drawable dr = decodeSmall(PonyStickers.this, o, (int) (96 * d));
                    pics.put(o, dr);
                    main.post(() -> {
                        if (!o.equals(iv.getTag())) return;
                        iv.setImageDrawable(dr);
                        if (dr instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) dr).start();   // GIF / WebP move here
                    });
                } catch (Throwable ignored) { }
            });
            return iv;
        }
    }
}
