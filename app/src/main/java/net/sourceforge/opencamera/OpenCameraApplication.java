package net.sourceforge.opencamera;

import android.app.Application;
import android.os.Process;
import android.util.Log;

/** We override the Application class to implement the workaround at
 *  https://issuetracker.google.com/issues/36972466#comment14 for Google bug crash. It seems ugly,
 *  but Google consider this a low priority despite calling these "bad behaviours" in applications!
 */
public class OpenCameraApplication extends Application {
    private static final String TAG = "OpenCameraApplication";

    private String ponyLocale;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(base);
        org.ponydroidos.t.Tr.init(this);   // PonyDroidOS: our own screens' texts
        ponyLocale = getResources().getConfiguration().getLocales().toLanguageTags();
    }

    /** PonyDroidOS: lists of texts are read once per process, so a new language starts a new one. */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if( !c.getLocales().toLanguageTags().equals(ponyLocale) ) Process.killProcess(Process.myPid());
    }

    @Override
    public void onCreate() {
        if( MyDebug.LOG )
            Log.d(TAG, "onCreate");
        super.onCreate();
        checkAppReplacingState();
    }

    private void checkAppReplacingState() {
        if( MyDebug.LOG )
            Log.d(TAG, "checkAppReplacingState");
        if( getResources() == null ) {
            Log.e(TAG, "app is replacing, kill");
            Process.killProcess(Process.myPid());
        }
    }
}
