package app.carhome.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

/**
 * CarPlay. A separate app shows the iPhone's screen: DiPlay, which High Home fetches if the driver asks, or one the
 * display already has, such as AutoKit with a dongle. High Home only opens it. None of its code is in here.
 */
final class CarPlay {
    static final String NAME = "CarPlay", APP = "com.shihab.diplay";
    /** DiPlay 0.2.23. Raise all three together: only exactly this file is ever installed. */
    static final String FILE = "https://github.com/shihabal3amri/DiPlay/releases/download/v0.2.23/DiPlay-0.2.23.apk";
    static final String SHA256 = "689a9183f13b02399780069f7268361594e2964cc28709ce958d45ea97e3baed";
    static final int SIZE = 20310390;

    /** Runs on the main thread after Install changed. Set by the home screen that is in front. */
    static Runnable onChange;

    private CarPlay() {}

    /** The app behind the button: the one the driver chose, else DiPlay. */
    static String app(Context c) {
        String chosen = Store.prefs(c).getString("carplay app", APP);
        if (!chosen.equals(APP)) for (ResolveInfo r : Apps.all(c)) if (Apps.id(r).equals(chosen)) return chosen;
        return APP;
    }

    static String name(Context c) {
        String app = app(c);
        if (app.equals(APP)) return "DiPlay";
        PackageManager pm = c.getPackageManager();
        try { return pm.getActivityInfo(ComponentName.unflattenFromString(app), 0).loadLabel(pm).toString(); } catch (PackageManager.NameNotFoundException e) { return NAME; }
    }

    /** Opens that app. Null when it is not on the display. */
    static Intent open(Context c) {
        String app = app(c);
        return app.equals(APP) ? c.getPackageManager().getLaunchIntentForPackage(APP) : Apps.intent(app);
    }

    static boolean atStart(Context c) { return Store.prefs(c).getBoolean("carplay start", false); }

    static void atStart(Context c, boolean on) { Store.prefs(c).edit().putBoolean("carplay start", on).putInt("carplay boot", boot(c)).apply(); }

    /** True once after each start of the display, if the driver switched that on. */
    static boolean startNow(Context c) {
        int boot = boot(c);
        if (!atStart(c) || boot < 0 || boot == Store.prefs(c).getInt("carplay boot", -1) || open(c) == null) return false;
        Store.prefs(c).edit().putInt("carplay boot", boot).commit(); // Written now: the power can go without warning.
        return true;
    }

    private static int boot(Context c) { return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1); }

    static void changed() { if (onChange != null) onChange.run(); }
}
