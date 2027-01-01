package app.carhome.launcher;

/** Which of a display's own apps can go, and why the rest should stay. Checked against an HCN display (AB8163, Android 9). */
final class Factory {
    static final class App {
        final String pkg, name, why;
        /** True when nothing in the car can miss it, false when it depends on what the driver uses. */
        final boolean safe;
        App(boolean safe, String pkg, String name, String why) { this.safe = safe; this.pkg = pkg; this.name = name; this.why = why; }
    }

    /** Those that can run by themselves come first: only they can slow the display down. */
    static final App[] ALL = {
        new App(true, "com.adups.fota", "Adups updater", "Known for sending data. May stop system updates"),
        new App(true, "com.adups.fota.sysoper", "Adups helper", "Only works for the Adups updater"),
        new App(true, "com.mediatek.mtklogger", "MediaTek logger", "Records faults for the factory"),
        new App(true, "com.google.android.feedback", "Google feedback", "Only sends error reports"),
        new App(true, "com.mediatek.ygps", "GPS test", "A factory test page. GPS works without it"),
        new App(true, "com.google.android.apps.pdfviewer", "PDF viewer", "Not needed in a car"),
        new App(true, "com.hcn.autouserguide", "User guide", "The display's manual"),
        new App(true, "com.android.galaxy4", "Black hole wallpaper", "A moving wallpaper. Slow if it was chosen"),
        new App(true, "com.android.wallpaper.holospiral", "Spiral wallpaper", "A moving wallpaper. Slow if it was chosen"),
        new App(false, "carhome.launcher", "Old Car Home", "A second home screen that also runs all the time"),
        new App(false, "com.convx.music", "Convx", "Metrolist does the same and is much smaller"),
        new App(false, "com.android.chrome", "Chrome", "Heavy. Install EinkBro in Get apps first"), // Android then uses its own web engine, com.google.android.webview.
        new App(false, "com.baidu.map.location", "Baidu location", "A Chinese location service. Check your maps after"),
        new App(false, "com.abfota.systemUpdate", "System update", "Turn off only if you never update the display"),
        new App(false, "org.fdroid.fdroid", "F-Droid", "An app store that checks for updates"),
        new App(false, "com.termux", "Termux", "Remove this last, once all is set up"),
    };

    /** The owner uses these, so they are neither offered nor closed. */
    private static final java.util.List<String> KEPT = java.util.Arrays.asList("com.google.android.youtube", "com.google.android.apps.maps", "com.spotify.music", "com.apple.android.music");

    private Factory() {}

    static App find(String pkg) {
        for (App a : ALL) if (a.pkg.equals(pkg)) return a;
        return null;
    }

    /** Why an app that is not offered should stay on. */
    static String needed(String pkg) {
        if (KEPT.contains(pkg)) return "Apps you chose to keep";
        if (pkg.equals("com.android.launcher3")) return "The factory home screen, to go back to if High Home ever fails";
        if (pkg.startsWith("com.hcn.auto.theme.")) return "The factory home screen's looks. They don't run by themselves";
        if (pkg.startsWith("com.hcn.") || pkg.startsWith("com.auto.") || pkg.startsWith("com.autochips.")) return "The car's own parts: radio, sound, camera, steering buttons";
        if (pkg.equals("com.mediatek") || pkg.startsWith("com.mediatek.")) return "The main chip's own parts";
        if (pkg.equals("android") || pkg.startsWith("android.") || pkg.startsWith("com.android.") || pkg.startsWith("com.google.android.")) return "Android and Google parts that other apps use";
        return "Not known to High Home, so better left on";
    }
}
