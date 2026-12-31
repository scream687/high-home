package app.carhome.launcher;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Finds the apps on this display. Car displays differ, so nothing here depends on one maker's apps. */
final class Apps {
    static final String FUEL = "fuellog.mileage", GOOGLE_MAPS = "com.google.android.apps.maps";
    static final int VIDEOS = 0, MUSIC = 1, THIRD = 2, BLUETOOTH = 3;
    private static final String[] MAPS = {GOOGLE_MAPS, "com.google.android.apps.mapslite", "com.waze", "com.mmi.maps", "app.organicmaps", "net.osmand", "net.osmand.plus"};
    private static final String[][] FIRST = {
        {"org.schabi.newpipe", "com.google.android.youtube", "InfinityLoop1309.NewPipeEnhanced", "org.videolan.vlc"},
        {"com.metrolist.music", "com.spotify.music", "com.google.android.apps.youtube.music", "com.jio.media.jiobeats", "com.gaana", "org.oxycblt.auxio"},
        {FUEL}, {},
    };
    /** Makers name their own apps differently, but nearly always with one of these words. */
    private static final Pattern[] LIKE = {
        Pattern.compile("video"), Pattern.compile("music"), Pattern.compile("radio|\\.fm(\\.|$)"), Pattern.compile("bluetooth|\\.bt(\\.|$)|btphone"),
    };
    private static final Map<String, Object[]> KNOWN = new HashMap<>();
    static {
        Object[][] k = {
            {FUEL, "Fuel log", R.drawable.ic_pump}, {"com.android.settings", "Settings", R.drawable.ic_settings}, {"com.android.vending", "Play Store", R.drawable.ic_store},
            {GOOGLE_MAPS, "Google Maps", R.drawable.ic_pin}, {"com.android.chrome", "Chrome", R.drawable.ic_web}, {"com.android.bluetooth", "Bluetooth", R.drawable.ic_bluetooth},
        };
        for (Object[] o : k) KNOWN.put((String) o[0], new Object[] {o[1], o[2]});
    }

    /** Words in an app's name or package, and the line sign for it. The first match wins. */
    private static final Object[][] SIGNS = {
        {"calcul", R.drawable.ic_l_calculator},
        {"calendar", R.drawable.ic_l_calendar},
        {"camera|dvr|dashcam", R.drawable.ic_l_camera},
        {"clock|alarm|deskclock", R.drawable.ic_l_timer},
        {"fuel|petrol|pump", R.drawable.ic_pump},
        {"diplay|carplay|autokit|zlink|android ?auto\\b|tlink", R.drawable.ic_carplay},
        {"radio|\\bfm\\b", R.drawable.ic_l_radio_l},
        {"metrolist|convx|spotify|gaana|saavn|jiobeats|wynk|soundcloud", R.drawable.ic_l_note},
        {"music|audio ?player|auxio", R.drawable.ic_music},
        {"equali[sz]er|autoeq|dsp|audiofx", R.drawable.ic_l_eq_l},
        {"sound|volume|audio", R.drawable.ic_l_sound_l},
        {"messag|sms|mms|whatsapp|telegram|signal|chat", R.drawable.ic_l_chat},
        {"mail", R.drawable.ic_l_mail},
        {"contact|people", R.drawable.ic_l_people},
        {"bluetooth|btphone", R.drawable.ic_bluetooth},
        {"phone|dialer|call", R.drawable.ic_o_phone},
        {"gallery|photo|picture|album|image", R.drawable.ic_l_photo},
        {"file|folder|explorer|documentsui", R.drawable.ic_l_folder},
        {"search|quicksearch", R.drawable.ic_l_search},
        {"weather", R.drawable.ic_l_sky},
        {"\\bmaps?\\b|navi|waze|osmand|mappls|sygic", R.drawable.ic_o_map},
        {"video|youtube|netflix|vlc|movie|hotstar|prime|player|newpipe", R.drawable.ic_l_play_l},
        {"\\btv\\b|cast|mirror", R.drawable.ic_l_tv_l},
        {"vending|store|market|aurora|f-?droid", R.drawable.ic_l_bag_l},
        {"browser|chrome|firefox|webview|internet|opera|edge", R.drawable.ic_l_globe_l},
        {"record|voice|assistant", R.drawable.ic_l_mic_l},
        {"note|docs|pdf|manual|office", R.drawable.ic_l_note_l},
        {"localsend|download|update|install", R.drawable.ic_l_down},
        {"wi-?fi|hotspot|network", R.drawable.ic_l_wifi_l},
        {"theme|wallpaper|launcher|car home", R.drawable.ic_l_paint},
        {"setting|config|tool", R.drawable.ic_o_gear},
    };

    /** A thin line sign in the style of the side bar, or 0 when the app is an unknown kind. */
    static int sign(String name, String pkg) {
        String s = (name + " " + pkg).toLowerCase(Locale.ROOT);
        for (Object[] o : SIGNS) if (Pattern.compile((String) o[0]).matcher(s).find()) return (Integer) o[1];
        return 0;
    }

    static final class App {
        String name, id;
        int icon;
        boolean hidden;
        Intent intent() { return Apps.intent(id); }
    }

    private Apps() {}

    static Intent intent(String id) { return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName.unflattenFromString(id)); }

    static List<ResolveInfo> all(Context c) {
        List<ResolveInfo> out = new ArrayList<>(c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0));
        out.removeIf(r -> r.activityInfo.packageName.equals(c.getPackageName()));
        return out;
    }

    static String id(ResolveInfo r) { return new ComponentName(r.activityInfo.packageName, r.activityInfo.name).flattenToString(); }

    static Set<String> hidden(Context c) { return new HashSet<>(Store.prefs(c).getStringSet("hidden", new HashSet<>())); }

    /** Slow with many apps: not for the main thread. */
    static List<App> list(Context c, boolean withHidden) {
        PackageManager pm = c.getPackageManager();
        Set<String> hidden = hidden(c);
        List<App> out = new ArrayList<>();
        for (ResolveInfo r : all(c)) {
            App a = new App();
            a.id = id(r);
            a.hidden = hidden.contains(a.id);
            if (a.hidden && !withHidden) continue;
            Object[] k = KNOWN.get(r.activityInfo.packageName);
            a.name = k != null ? (String) k[0] : r.loadLabel(pm).toString();
            if (a.name.trim().isEmpty()) a.name = r.activityInfo.packageName; // Some apps have no name, and the grid needs a first letter.
            a.icon = sign(a.name, r.activityInfo.packageName);
            out.add(a);
        }
        out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    static String name(Context c, String pkg) {
        Object[] k = KNOWN.get(pkg);
        if (k != null) return (String) k[0];
        try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (PackageManager.NameNotFoundException e) { return "another app"; }
    }

    static String pkg(String id) { return id.substring(0, id.indexOf('/')); }

    static boolean installed(Context c, String pkg) { return c.getPackageManager().getLaunchIntentForPackage(pkg) != null; }

    /** The app for one of the four buttons: the driver's choice, else a likely one, else null. */
    static String button(Context c, int slot) {
        List<ResolveInfo> all = all(c);
        String chosen = Store.prefs(c).getString("button " + slot, null);
        if (chosen != null) for (ResolveInfo r : all) if (id(r).equals(chosen)) return chosen;
        for (String pkg : FIRST[slot]) for (ResolveInfo r : all) if (r.activityInfo.packageName.equals(pkg)) return id(r);
        for (ResolveInfo r : all) if (LIKE[slot].matcher(r.activityInfo.packageName.toLowerCase(Locale.ROOT)).find()) return id(r);
        return null;
    }

    /** The package used for maps, or null to let Android choose. */
    static String maps(Context c) {
        String chosen = Store.prefs(c).getString("maps", null);
        return chosen != null && installed(c, chosen) ? chosen : anyMap(c);
    }

    /** A known maps app, or null to let Android choose. */
    static String anyMap(Context c) {
        for (String m : MAPS) if (installed(c, m)) return m;
        return null;
    }

    static Intent search(Context c, String what) { return place(what).setPackage(maps(c)); }

    static Intent place(String to) { return new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(to))); }

    /** Turn-by-turn where the maps app allows it; other apps show the place first. */
    static Intent directions(Context c, String to) {
        String m = maps(c);
        boolean point = to.matches("-?[0-9.]+,-?[0-9.]+");
        if (GOOGLE_MAPS.equals(m) || "com.google.android.apps.mapslite".equals(m)) return new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(to))).setPackage(m);
        if ("com.waze".equals(m) && point) return new Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?ll=" + to + "&navigate=yes")).setPackage(m);
        return new Intent(Intent.ACTION_VIEW, Uri.parse(point ? "geo:" + to + "?q=" + to : "geo:0,0?q=" + Uri.encode(to))).setPackage(m);
    }

    static final int GONE = 0, OFF = 1, TURN_OFF = 2, REMOVE = 3;

    /** Whether an app is here and on, and if so whether it can be removed or, being part of the display, only turned off. */
    static int state(Context c, String pkg) {
        try {
            ApplicationInfo a = c.getPackageManager().getApplicationInfo(pkg, 0);
            return !a.enabled ? OFF : (a.flags & ApplicationInfo.FLAG_SYSTEM) != 0 ? TURN_OFF : REMOVE;
        } catch (PackageManager.NameNotFoundException e) { return GONE; }
    }

    /** What this home screen uses the app for, or null. */
    static String use(Context c, String pkg) {
        if (pkg.equals(maps(c))) return "High Home uses this for Map, Work and Home";
        String[] names = {"Videos", "Music", "third", "Phone"};
        for (int i = 0; i < names.length; i++) { String id = button(c, i); if (id != null && pkg.equals(pkg(id))) return "High Home's " + names[i] + " button opens this"; }
        return null;
    }

    /** Closes what the offered apps do in the background. Android spares the one that is playing, and any may start again. */
    static void quit(Context c) {
        ActivityManager m = c.getSystemService(ActivityManager.class);
        for (Factory.App a : Factory.ALL) if (state(c, a.pkg) >= TURN_OFF) m.killBackgroundProcesses(a.pkg);
    }

    /** The apps to leave on, by reason. Slow: not for the main thread. */
    static Map<String, Set<String>> needed(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, Set<String>> out = new TreeMap<>();
        for (ApplicationInfo a : pm.getInstalledApplications(0))
            if ((a.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && Factory.find(a.packageName) == null)
                out.computeIfAbsent(Factory.needed(a.packageName), k -> new TreeSet<>()).add(a.loadLabel(pm).toString());
        return out;
    }
}
