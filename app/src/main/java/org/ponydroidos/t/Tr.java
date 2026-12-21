package org.ponydroidos.t;

import android.content.Context;

/** PonyDroidOS: every text a person reads comes from res/values/strings.xml through here. English is the source, translations sit next to it. */
public final class Tr {
    private static Context sApp;

    /** From OpenCameraApplication, before anything else runs. */
    public static void init(Context app) { sApp = app; }

    public static String tr(int id) { return sApp.getString(id); }

    /** Blanks are filled as plain text. A translation with a broken blank shows the text without it instead of crashing. */
    public static String tr(int id, Object... a) {
        String[] s = new String[a.length];
        for (int i = 0; i < a.length; i++) s[i] = String.valueOf(a[i]);
        try { return sApp.getString(id, (Object[]) s); }
        catch (java.util.IllegalFormatException e) { return sApp.getString(id); }
    }

    /** One, few, many: each language has its own forms. */
    public static String trn(int id, int n, Object... a) {
        String[] s = new String[a.length];
        for (int i = 0; i < a.length; i++) s[i] = String.valueOf(a[i]);
        try { return sApp.getResources().getQuantityString(id, n, (Object[]) s); }
        catch (java.util.IllegalFormatException e) { return sApp.getResources().getQuantityString(id, n); }
    }
}
