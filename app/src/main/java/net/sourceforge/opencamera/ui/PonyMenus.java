package net.sourceforge.opencamera.ui;

import static org.ponydroidos.t.Tr.*;


import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.view.ContextThemeWrapper;

import net.sourceforge.opencamera.MainActivity;
import net.sourceforge.opencamera.PreferenceKeys;
import net.sourceforge.opencamera.R;
import net.sourceforge.opencamera.cameracontroller.CameraController;
import net.sourceforge.opencamera.preview.Preview;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** PonyDroidOS: the camera's menus as plain system dialogs (the phone's own look and theme, d-pad friendly).
 *  * opens the quick menu, 2 the exposure menu. Each row shows its current value; picking a row opens a list. */
public final class PonyMenus {
    /** Only functions, nothing to make. */
    private PonyMenus() { }

    /** A system-themed context, so dialogs follow the phone's theme and accent (Kisekae). */
    public static Context sys(Context c) { return new ContextThemeWrapper(c, android.R.style.Theme_DeviceDefault_Dialog_Alert); }

    /** One line of a menu. */
    interface Row { String label(); void open(); }

    /** Shows a menu. */
    private static void menu(MainActivity a, String title, List<Row> rows) {
        String[] items = new String[rows.size()];
        for (int i = 0; i < items.length; i++) items[i] = rows.get(i).label();
        new AlertDialog.Builder(sys(a)).setTitle(title)
                .setItems(items, (d, w) -> rows.get(w).open())
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    /** A list of choices with the current one ticked; back returns to the menu it came from. */
    private static void choose(MainActivity a, String title, String[] labels, int current, java.util.function.IntConsumer pick, Runnable back) {
        new AlertDialog.Builder(sys(a)).setTitle(title)
                .setSingleChoiceItems(labels, current, (d, w) -> { d.dismiss(); pick.accept(w); })
                .setNegativeButton(android.R.string.cancel, (d, w) -> { if (back != null) back.run(); })
                .show();
    }

    /** Turns a name from the camera into something to read. */
    private static String nice(String v, String prefix) {
        if (v == null) return "";
        if (prefix != null && v.startsWith(prefix)) v = v.substring(prefix.length());
        v = v.replace('_', ' ');
        return v.isEmpty() ? v : Character.toUpperCase(v.charAt(0)) + v.substring(1);
    }

    /** The camera's settings. */
    private static SharedPreferences sp(Context c) { return PreferenceManager.getDefaultSharedPreferences(c); }

    // ------------------------------------------------------------ rows

    /** The flash. */
    static Row flash(MainActivity a, Runnable back) {
        return new Row() {
            public String label() { return tr(R.string.pony_flash, nice(a.getPreview().getCurrentFlashValue(), "flash_")); }
            public void open() {
                List<String> v = a.getPreview().getSupportedFlashValues();
                if (v == null || v.isEmpty()) { a.getPreview().showToast(tr(R.string.pony_no_flash_on_this_camera), true); return; }
                String[] l = new String[v.size()];
                for (int i = 0; i < l.length; i++) l[i] = nice(v.get(i), "flash_");
                choose(a, tr(R.string.pony_flash_2), l, v.indexOf(a.getPreview().getCurrentFlashValue()), w -> a.getPreview().updateFlash(v.get(w)), back);
            }
        };
    }

    /** The timer. */
    static Row timer(MainActivity a, Runnable back) {
        return new Row() {
            /** The names to choose from. */
            String[] e() { return a.getResources().getStringArray(R.array.preference_timer_entries); }
            /** What each of them is called in the settings. */
            String[] v() { return a.getResources().getStringArray(R.array.preference_timer_values); }
            /** Which one is chosen now. */
            int cur() { return java.util.Arrays.asList(v()).indexOf(sp(a).getString(PreferenceKeys.TimerPreferenceKey, "0")); }
            public String label() { int i = cur(); return tr(R.string.pony_self_timer_2, i >= 0 ? e()[i] : tr(R.string.pony_t_off)); }
            public void open() {
                choose(a, tr(R.string.pony_self_timer), e(), cur(), w -> sp(a).edit().putString(PreferenceKeys.TimerPreferenceKey, v()[w]).apply(), back);
            }
        };
    }

    /** The lines over the picture. */
    static Row grid(MainActivity a, Runnable back) {
        return new Row() {
            /** The names to choose from. */
            String[] e() { return a.getResources().getStringArray(R.array.preference_grid_entries); }
            /** What each of them is called in the settings. */
            String[] v() { return a.getResources().getStringArray(R.array.preference_grid_values); }
            /** Which one is chosen now. */
            int cur() { return java.util.Arrays.asList(v()).indexOf(sp(a).getString(PreferenceKeys.ShowGridPreferenceKey, "preference_grid_none")); }
            public String label() { int i = cur(); return tr(R.string.pony_grid_2, i >= 0 ? e()[i] : tr(R.string.pony_t_none)); }
            public void open() {
                choose(a, tr(R.string.pony_grid), e(), cur(), w -> { sp(a).edit().putString(PreferenceKeys.ShowGridPreferenceKey, v()[w]).apply(); a.updateForSettings(false); }, back);
            }
        };
    }

    /** The size of photos. */
    static Row size(MainActivity a, Runnable back) {
        return new Row() {
            public String label() {
                CameraController.Size s = a.getPreview().getCurrentPictureSize();
                return tr(R.string.pony_photo_size_2, s == null ? "-" : s.width + "×" + s.height + mp(s));
            }
            public void open() {
                List<CameraController.Size> sizes = a.getPreview().getSupportedPictureSizes(true);
                if (sizes == null || sizes.isEmpty()) return;
                CameraController.Size cur = a.getPreview().getCurrentPictureSize();
                String[] l = new String[sizes.size()]; int ci = -1;
                for (int i = 0; i < l.length; i++) {
                    CameraController.Size s = sizes.get(i);
                    l[i] = s.width + "×" + s.height + mp(s);
                    if (cur != null && s.width == cur.width && s.height == cur.height) ci = i;
                }
                choose(a, tr(R.string.pony_photo_size), l, ci, w -> {
                    a.getApplicationInterface().setCameraResolutionPref(sizes.get(w).width, sizes.get(w).height);
                    a.updateForSettings(true);
                }, back);
            }
        };
    }
    /** The size in megapixels. */
    private static String mp(CameraController.Size s) { return String.format(Locale.ROOT, "  (%.1f MP)", s.width * (double) s.height / 1e6); }

    /** How bright photos get. */
    static Row exposure(MainActivity a, Runnable back) {
        return new Row() {
            /** How large one step is. */
            float step() { return a.getPreview().getExposureStep(); }
            /** A number of steps as it is written on cameras. */
            String ev(int v) { float e = v * step(); return (e > 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", e); }
            public String label() { return tr(R.string.pony_exposure, a.getPreview().supportsExposures() ? ev(a.getPreview().getCurrentExposure()) : "-"); }
            public void open() {
                Preview p = a.getPreview();
                if (!p.supportsExposures()) return;
                int min = p.getMinimumExposure(), max = p.getMaximumExposure();
                int every = Math.max(1, Math.round(0.5f / Math.max(0.01f, step())));   // half-stop steps keep the list short
                List<Integer> vals = new ArrayList<>();
                for (int v = min; v <= max; v++) if (v % every == 0) vals.add(v);
                if (!vals.contains(0)) vals.add(0);
                java.util.Collections.sort(vals);
                String[] l = new String[vals.size()];
                for (int i = 0; i < l.length; i++) l[i] = ev(vals.get(i)) + " EV";
                choose(a, tr(R.string.pony_exposure_2), l, vals.indexOf(p.getCurrentExposure()), w -> {
                    p.setExposure(vals.get(w));
                    a.getApplicationInterface().setExposureCompensationPref(vals.get(w));
                }, back);
            }
        };
    }

    /** How sensitive the camera is to light. */
    static Row iso(MainActivity a, Runnable back) {
        return new Row() {
            /** What is chosen now. */
            String cur() { return sp(a).getString(PreferenceKeys.ISOPreferenceKey, "auto"); }
            public String label() { String c = cur(); return "ISO: " + ("auto".equals(c) ? tr(R.string.pony_auto) : c); }
            public void open() {
                Preview p = a.getPreview();
                List<String> vals = new ArrayList<>();
                vals.add("auto");
                if (p.supportsISORange()) {
                    for (int v : new int[]{100, 200, 400, 800, 1600, 3200, 6400})
                        if (v >= p.getMinimumISO() && v <= p.getMaximumISO()) vals.add(String.valueOf(v));
                } else if (p.getSupportedISOs() != null) {
                    for (String v : p.getSupportedISOs()) if (!v.equalsIgnoreCase("auto") && !vals.contains(v)) vals.add(v);
                }
                String[] l = new String[vals.size()];
                for (int i = 0; i < l.length; i++) l[i] = "auto".equals(vals.get(i)) ? tr(R.string.pony_auto) : vals.get(i).replace("ISO", "");
                choose(a, "ISO", l, vals.indexOf(cur()), w -> {
                    a.getApplicationInterface().setISOPref(vals.get(w));
                    a.updateForSettings(true);
                }, back);
            }
        };
    }

    /** Which part of the picture decides how bright it gets. */
    static Row metering(MainActivity a, Runnable back) {
        return new Row() {
            final String[] v = {"centre", "whole"}, l = {tr(R.string.pony_centre_for_a_subject_in_the_middle), tr(R.string.pony_whole_frame)};
            /** Which one is chosen now. */
            int cur() { return "whole".equals(sp(a).getString("pony_metering", "centre")) ? 1 : 0; }
            public String label() { return tr(R.string.pony_metering_2, cur() == 0 ? tr(R.string.pony_centre) : tr(R.string.pony_whole_frame)); }
            public void open() {
                choose(a, tr(R.string.pony_metering), l, cur(), w -> {
                    sp(a).edit().putString("pony_metering", v[w]).apply();
                    net.sourceforge.opencamera.MyApplicationInterface.ponyMetering(a);
                }, back);
            }
        };
    }

    /** The colour of the light. */
    static Row whiteBalance(MainActivity a, Runnable back) {
        return new Row() {
            /** What is chosen now. */
            String cur() { return sp(a).getString(PreferenceKeys.WhiteBalancePreferenceKey, "auto"); }
            public String label() { return tr(R.string.pony_white_balance, nice(cur(), null)); }
            public void open() {
                List<String> v = a.getPreview().getSupportedWhiteBalances();
                if (v == null || v.isEmpty()) return;
                v = new ArrayList<>(v); v.remove("manual");   // manual needs a slider: settings has it
                final List<String> vals = v;
                String[] l = new String[vals.size()];
                for (int i = 0; i < l.length; i++) l[i] = nice(vals.get(i), null);
                choose(a, tr(R.string.pony_white_balance_2), l, vals.indexOf(cur()), w -> {
                    a.getApplicationInterface().setWhiteBalancePref(vals.get(w));
                    a.updateForSettings(true);
                }, back);
            }
        };
    }

    /** The way of focusing. */
    static Row focus(MainActivity a, Runnable back) {
        return new Row() {
            public String label() { return tr(R.string.pony_focus, nice(a.getPreview().getCurrentFocusValue(), "focus_mode_")); }
            public void open() {
                List<String> v = a.getPreview().getSupportedFocusValues();
                if (v == null || v.isEmpty()) return;
                String[] l = new String[v.size()];
                for (int i = 0; i < l.length; i++) l[i] = nice(v.get(i), "focus_mode_");
                choose(a, tr(R.string.pony_focus_2), l, v.indexOf(a.getPreview().getCurrentFocusValue()), w -> a.getPreview().updateFocus(v.get(w), false, true), back);
            }
        };
    }

    /** A line that just does something. */
    static Row action(String label, Runnable r) {
        return new Row() { public String label() { return label; } public void open() { r.run(); } };
    }

    // ------------------------------------------------------------ the two menus

    /** 7: the photo size list straight away. */
    public static void sizeMenu(MainActivity a) { if (a.getPreview().getCameraController() != null) size(a, null).open(); }

    /** 2: exposure, ISO, white balance, self-timer. */
    public static void exposureMenu(MainActivity a) {
        if (a.getPreview().getCameraController() == null) return;
        Runnable again = () -> exposureMenu(a);
        List<Row> rows = new ArrayList<>();
        if (a.getPreview().supportsExposures()) rows.add(exposure(a, again));
        rows.add(iso(a, again));
        rows.add(metering(a, again));
        rows.add(whiteBalance(a, again));
        rows.add(timer(a, again));
        menu(a, tr(R.string.pony_exposure_2), rows);
    }

    /** *: the quick menu. */
    public static void quickMenu(MainActivity a) {
        if (a.getPreview().getCameraController() == null) return;
        Runnable again = () -> quickMenu(a);
        List<Row> rows = new ArrayList<>();
        List<String> fl = a.getPreview().getSupportedFlashValues();
        if (fl != null && fl.size() > 1) rows.add(flash(a, again));   // no flash modes, no row
        rows.add(timer(a, again));
        if (!a.getPreview().isVideo()) rows.add(size(a, again));
        rows.add(exposure(a, again));
        rows.add(iso(a, again));
        rows.add(whiteBalance(a, again));
        rows.add(focus(a, again));
        rows.add(grid(a, again));
        rows.add(action(a.getPreview().isExposureLocked() ? tr(R.string.pony_unlock_exposure) : tr(R.string.pony_lock_exposure), () -> a.clickedExposureLock(a.findViewById(R.id.exposure_lock))));
        rows.add(action(tr(R.string.pony_scan_a_qr_code), () -> a.getMainUI().ponyStartQr()));
        rows.add(action(tr(R.string.pony_gallery), () -> a.clickedGallery(null)));
        rows.add(action(tr(R.string.pony_all_settings), a::openSettings));
        menu(a, tr(R.string.pony_camera), rows);
    }
}
