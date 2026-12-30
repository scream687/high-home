package app.carhome.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The home screen. All positions are in the units of {@link Logic.Grid}, which fits them to any display. */
public class HomeActivity extends Activity {
    private static final int LOCATION = 1, PICTURE = 2, SOUND = 3, HOME = 4, MIC = 5;
    private static final String NO_PAGE = "Press the home button and choose Car Home CarPlay";
    private static final int[] LIMITS = {0, 40, 50, 60, 70, 80, 90, 100, 110, 120, 130};

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService background = Executors.newSingleThreadExecutor();
    /** Its own thread: a weak connection can wait for minutes, and apps and voice must not wait with it. */
    private final ExecutorService online = Executors.newSingleThreadExecutor();
    private Palette p;
    private Typeface figures, bold, medium, light;
    /** Fills the window; root is drawn again inside it whenever the size changes. */
    private FrameLayout frame, dock;
    private FrameLayout root;
    private Logic.Grid grid = new Logic.Grid(1280, 660);
    private TextView clock, date, more, song, songState, aqi, wxTitle, wxText;
    /** The speed on the left, and the distance or fuel range on the right. */
    private final TextView[] label = new TextView[2], number = new TextView[2], unit = new TextView[2], rowTitle = new TextView[2];
    /** The scene behind the glass, and the voice control. */
    private android.graphics.Bitmap frost;
    private TextView askText;
    private View orb;
    private android.speech.tts.TextToSpeech speech;
    private boolean speaks;
    private final ImageView[] rowIcon = new ImageView[2];
    private TextView muteText;
    private ImageView prev, play, next, wxIcon, muteIcon, appsIcon;
    private TextView carPlayText, carPlayValue;
    private View aqiTile, wxPanel, weatherTile;
    private FrameLayout sheet;
    private String sheetName;
    /** The question whether Car Home may be the home screen. In front of everything else, and null when it is not asked. */
    private FrameLayout offer;

    private Media media;
    private Fuel fuel;
    private Weather weather;
    private boolean fuelLog;
    private boolean visible, fetching, reading, muted, showHidden;
    private long nextWeather, fuelRead, asked;

    // ---- Life ----
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        bold = font("inter_semibold.ttf", "sans-serif-medium");
        medium = font("inter_medium.ttf", "sans-serif-medium");
        figures = bold;
        light = font("inter_light.ttf", "sans-serif-light");
        Logic.units = Store.prefs(this).getInt("units", Logic.METRIC);
        Logic.h24 = android.text.format.DateFormat.is24HourFormat(this);
        media = new Media(this, this::showMedia);
        fuel = Fuel.saved(this);
        fuelLog = Fuel.installed(this);
        weather = Weather.saved(this);
        DriveService.log(this);
        frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        // Newer Android draws apps behind its own bars; keep clear of them.
        frame.setOnApplyWindowInsetsListener((v, i) -> {
            v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
            return i;
        });
        frame.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> main.post(this::fit));
        setContentView(frame);
        if (Store.prefs(this).getBoolean("muted", false)) volume(true); // The power went while muted.
        Store.prefs(this).edit().putBoolean("muted", false).apply();
        Welcome.maybe(getApplicationContext());
    }

    /** Lays the screen out again if the room for it changed: first start, turned, or split screen. */
    private void fit() {
        int w = frame.getWidth() - frame.getPaddingLeft() - frame.getPaddingRight(), h = frame.getHeight() - frame.getPaddingTop() - frame.getPaddingBottom();
        if (w <= 0 || h <= 0 || root != null && root.getTag().equals(w + "x" + h)) return;
        String open = sheetName;
        grid = new Logic.Grid(w, h);
        build();
        root.setTag(w + "x" + h);
        if (!Store.prefs(this).getBoolean("set up", false)) openSettings();
        else if ("All apps".equals(open)) openApps();
        else if ("Settings".equals(open)) openSettings();
        else if (CarPlay.NAME.equals(open)) openCarPlay();
        // Asked once, and never on the move. After that it is a line in Settings.
        if (offer == null && !Store.prefs(this).getBoolean("home asked", false) && DriveService.trip.mode != Logic.Trip.DRIVE && !Home.on(this)) offerHome();
    }

    private Typeface font(String file, String otherwise) {
        try { return Typeface.createFromAsset(getAssets(), file); } catch (RuntimeException e) { return Typeface.create(otherwise, otherwise.endsWith("condensed") ? Typeface.BOLD : Typeface.NORMAL); }
    }

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        Install.asked = 0; // The driver is back from it.
        Logic.h24 = android.text.format.DateFormat.is24HourFormat(this);
        DriveService.start(this);
        DriveService.onChange = this::showCar;
        media.start();
        boolean had = fuelLog;
        fuelLog = Fuel.installed(this);
        boolean other = had != fuelLog; // An app came or went.
        if (root != null && (other || "Settings".equals(sheetName))) {
            boolean settings = "Settings".equals(sheetName);
            if (other) { build(); fitTag(); }
            if (settings) openSettings();
        }
        if (offer != null && Home.on(this)) closeOffer();
        CarPlay.onChange = this::showCarPlay;
        if (CarPlay.NAME.equals(sheetName)) openCarPlay();
        showCarPlay();
        if (CarPlay.startNow(this)) go(CarPlay.open(this));
        if (fuelLog && SystemClock.elapsedRealtime() > fuelRead) readFuel();
        if (!fuelLog) DriveService.log(this).forgetBefore(Store.now() - 40 * 86400000L);
        main.removeCallbacks(everySecond);
        main.post(everySecond);
    }

    /** Android removes an app a moment after its question closes, so the list is read again then. */
    @Override public void onWindowFocusChanged(boolean on) {
        super.onWindowFocusChanged(on);
        if (on && "Speed up".equals(sheetName)) main.postDelayed(() -> { if (visible && "Speed up".equals(sheetName)) openCleanUp(); }, 2500);
    }

    @Override protected void onPause() {
        visible = false;
        DriveService.onChange = CarPlay.onChange = null;
        main.removeCallbacks(everySecond);
        media.stop();
        super.onPause();
        if (Ears.on) { Ears.stop(); quiet(IDLE); }
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); closeSheet(); }

    @Override protected void onDestroy() {
        if (muted) muted(false);
        getSystemService(AudioManager.class).abandonAudioFocus(focus);
        background.shutdown();
        online.shutdownNow();
        if (speech != null) { speech.shutdown(); speech = null; }
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code == MIC) { if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) tapAsk(); else answer("Allow the microphone first"); return; }
        DriveService.start(this);
        // An answer this quick means Android showed nothing, because it was refused for good. Only the system's own page can allow it now.
        if (SystemClock.elapsedRealtime() - asked < 500 && !located() && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            go(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", getPackageName(), null)));
        }
        nextWeather = 0;
        if ("Settings".equals(sheetName)) openSettings();
    }

    private boolean located() { return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED; }

    @Override public void onBackPressed() { if (offer != null) closeOffer(); else closeSheet(); }

    private final Runnable everySecond = new Runnable() {
        @Override public void run() {
            if (!visible) return;
            main.postDelayed(this, 1000 - SystemClock.elapsedRealtime() % 1000);
            if (root == null) return;
            if (wantLight() != p.light) rebuild();
            showCar();
            if (Install.percent >= 0 || CarPlay.NAME.equals(sheetName) || "Settings".equals(sheetName)) showCarPlay();
            long t = SystemClock.elapsedRealtime();
            if (t > nextWeather && !fetching) fetchWeather();
        }
    };

    // ---- Background work ----
    private void readFuel() {
        if (reading) return;
        reading = true;
        background.execute(() -> {
            Fuel f = Fuel.read(getApplicationContext());
            main.post(() -> {
                reading = false;
                fuelRead = SystemClock.elapsedRealtime() + (f == null ? 0 : 30 * 60000);
                if (f == null) return;
                fuel = f;
                if (f.has("as_of")) DriveService.log(this).forgetBefore(f.time("as_of"));
                showCar();
            });
        });
    }

    private void fetchWeather() {
        double[] at = place();
        if (at == null) { nextWeather = SystemClock.elapsedRealtime() + 10000; showWeather(); return; }
        fetching = true;
        online.execute(() -> {
            Weather w = Weather.fetch(getApplicationContext(), at[0], at[1]);
            main.post(() -> {
                fetching = false;
                // Offline right after startup is normal: the connection takes a moment.
                nextWeather = SystemClock.elapsedRealtime() + (w == null ? 20000 : 15 * 60000);
                if (w != null) weather = w;
                showWeather();
            });
        });
    }

    /** Last known position, else the one saved before, else null. */
    private double[] place() {
        Location best = null;
        try {
            LocationManager m = getSystemService(LocationManager.class);
            for (String provider : m.getProviders(true)) {
                Location l = m.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getElapsedRealtimeNanos() > best.getElapsedRealtimeNanos())) best = l;
            }
        } catch (SecurityException e) { /* Not allowed yet. */ }
        if (best != null) Store.prefs(this).edit().putFloat("lat", (float) best.getLatitude()).putFloat("lon", (float) best.getLongitude()).apply();
        if (!Store.prefs(this).contains("lat")) return null;
        return new double[] {Store.prefs(this).getFloat("lat", 0), Store.prefs(this).getFloat("lon", 0)};
    }

    /** Light by day and dark by night. The button overrides that until the next sunrise or sunset. */
    private boolean wantLight() {
        boolean day = Store.prefs(this).getBoolean("day", false);
        if (Store.clockSet(this)) {
            int hour = java.time.LocalTime.now().getHour();
            boolean now = Store.prefs(this).contains("lat") ? Logic.isDay(Store.now(), Store.prefs(this).getFloat("lat", 0), Store.prefs(this).getFloat("lon", 0)) : hour >= 7 && hour < 18;
            if (now != day || !Store.prefs(this).contains("day")) Store.prefs(this).edit().putBoolean("day", now).remove("light").apply();
            day = now;
        }
        return Store.prefs(this).getBoolean("light", day);
    }

    // ---- Building blocks ----
    private int px(float units) { return Math.round(units * grid.scale); }

    private <V extends View> V put(ViewGroup in, V v, int x, int y, int w, int h) {
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(Math.max(1, px(x + w) - px(x)), Math.max(1, px(y + h) - px(y)));
        l.leftMargin = px(x);
        l.topMargin = px(y);
        in.addView(v, l);
        return v;
    }

    private FrameLayout panel(ViewGroup in, int x, int y, int w, int h) { return glass(in, x, y, w, h, 30, p.panel); }

    /** A piece of glass with a bright edge. x and y are places on the screen, so what is behind it fits. */
    private FrameLayout glass(ViewGroup in, int x, int y, int w, int h, int radius, int tint) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable(), edge = new GradientDrawable();
        g.setColor(tint);
        g.setCornerRadius(px(radius));
        f.setBackground(g);
        f.setClipToOutline(true);
        put(f, new Glass(this, frost, tint, px(x), px(y), px(grid.w), px(grid.h)), 0, 0, w, h);
        edge.setCornerRadius(px(radius));
        edge.setStroke(Math.max(1, px(2)), p.edge);
        View rim = new View(this);
        rim.setBackground(edge);
        put(f, rim, 0, 0, w, h);
        return put(in, f, x, y, w, h);
    }

    /** An app icon: a coloured rounded square with a white sign. */
    private FrameLayout tile(ViewGroup in, int x, int y, int size, int colour, int sign) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {colour, shade(colour)});
        g.setCornerRadius(px(size * .235f));
        f.setBackground(g);
        f.setClipToOutline(true);
        icon(f, sign, Math.round(size * .22f), Math.round(size * .22f), Math.round(size * .56f), Color.WHITE);
        return put(in, f, x, y, size, size);
    }

    private static int shade(int c) { return 0xFF000000 | (c >> 16 & 255) * 7 / 10 << 16 | (c >> 8 & 255) * 7 / 10 << 8 | (c & 255) * 7 / 10; }

    private TextView text(ViewGroup in, String s, int x, int y, int w, int h, int size, Typeface face, int colour, int gravity) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        t.setTypeface(face);
        t.setTextColor(colour);
        t.setIncludeFontPadding(false);
        t.setLetterSpacing(size > 60 ? -.035f : size > 30 ? -.02f : 0);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(gravity | Gravity.CENTER_VERTICAL);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return put(in, t, x, y, w, h);
    }

    private ImageView icon(ViewGroup in, int res, int x, int y, int size, int colour) {
        ImageView i = new ImageView(this);
        i.setScaleType(ImageView.ScaleType.FIT_CENTER);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(colour));
        return put(in, i, x, y, size, size);
    }

    private FrameLayout button(ViewGroup in, String label, int x, int y, int w, int h, Runnable tap) {
        FrameLayout b = new FrameLayout(this);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x4796786E), null, new ColorDrawable(Color.WHITE)));
        b.setContentDescription(label);
        b.setOnClickListener(v -> tap.run());
        return put(in, b, x, y, w, h);
    }

    private void line(ViewGroup in, int x, int y, int w, int h) {
        View v = new View(this);
        v.setBackgroundColor(p.line);
        put(in, v, x, y, w, h);
    }

    private static void set(TextView t, String s) { if (!TextUtils.equals(t.getText(), s)) t.setText(s); }

    private static void tint(ImageView i, int colour) { i.setImageTintList(ColorStateList.valueOf(colour)); }

    // ---- The screen ----
    /** Draws everything again in new colours or units, keeping an open sheet open. */
    private void rebuild() {
        String open = sheetName;
        Object size = root.getTag();
        build();
        root.setTag(size);
        if ("Settings".equals(open)) openSettings(); else if ("All apps".equals(open)) openApps(); else if (CarPlay.NAME.equals(open)) openCarPlay(); else if ("Speed up".equals(open)) openCleanUp();
    }

    private void build() {
        p = new Palette(wantLight());
        sheet = null;
        sheetName = null;
        root = new FrameLayout(this);
        root.setTag("");
        root.setBackgroundColor(p.bg);
        frame.setBackgroundColor(p.light ? Color.BLACK : p.bg);

        // One still picture behind everything, and the car on it. Nothing here moves, so a slow display has little to draw.
        int w = grid.w, h = grid.h, gap = 12, left = 124, side = 300, cards = 188;
        boolean tall = w - left - 350 - 270 - 3 * gap < 320; // No room for the song beside the other two cards.
        int by = h - gap - cards - (tall ? cards + gap : 0), ay = by - 88, mid = (left + w - side - gap) / 2;
        int shape = Store.prefs(this).getInt("car shape", CarArt.PHOTO), high = Math.min(ay - 104, Math.round((w - left - side - 60) * .56f)), wide = Math.round(high / .73f), cx = mid - wide / 2, cy = ay - 2 - high;
        int scene = p.light ? R.drawable.scene_day : R.drawable.scene_night;
        frost = Glass.frost(getResources(), scene, shape == CarArt.PHOTO ? R.drawable.exter : 0, cx / (float) w, cy / (float) h, wide / (float) w, high / (float) h);
        picture(root, scene, 0, 0, w, h, ImageView.ScaleType.FIT_XY);
        car(root, shape, Store.prefs(this).getInt("car colour", 0), cx, cy, wide, high);
        button(root, "Choose your car", cx, Math.max(140, cy), wide, high - Math.max(0, 140 - cy), this::openCar);

        // The dock.
        dock = glass(root, gap, gap, 100, h - 2 * gap, 34, p.glass);
        rail(0, CarPlay.NAME, R.drawable.ic_carplay, 0xFF1F7A4D, this::tapCarPlay).setOnLongClickListener(v -> { openCarPlay(); return true; });
        appButton(1, Apps.BLUETOOTH, "Phone", R.drawable.ic_phone, 0xFF28B14C);
        appButton(2, Apps.MUSIC, "Music", R.drawable.ic_music, 0xFFF5344B);
        rail(3, "Map", R.drawable.ic_maps, 0xFF1E86F0, this::openMaps);
        appButton(4, Apps.THIRD, fuelLog ? "Fuel log" : "Radio", fuelLog ? R.drawable.ic_pump : R.drawable.ic_radio, 0xFFEB7A12);
        appButton(5, Apps.VIDEOS, "Videos", R.drawable.ic_video, 0xFF16A3B5);
        appsIcon = (ImageView) ((ViewGroup) rail(6, "All apps", R.drawable.ic_apps, 0xFF7C858E, () -> { if (sheet != null) closeSheet(); else openApps(); }).getChildAt(0)).getChildAt(0);

        clock = text(root, "", left + 16, 14, 300, 84, 80, light, p.ink, Gravity.START);
        date = text(root, "", left + 20, 98, 340, 30, 23, medium, p.soft, Gravity.START);

        // Top right: the weather, and the air quality in its own colour.
        int rx = w - gap - side;
        FrameLayout sky = glass(root, rx, gap, side, 100, 30, p.glass);
        wxPanel = put(sky, new View(this), 0, 0, side, 100);
        weatherTile = button(sky, "Weather", 0, 0, side, 100, this::openWeather);
        wxIcon = icon((ViewGroup) weatherTile, R.drawable.ic_cloud, 18, 27, 46, p.ink);
        wxTitle = text((ViewGroup) weatherTile, "", 78, 12, 216, 48, 42, medium, p.ink, Gravity.START);
        wxText = text((ViewGroup) weatherTile, "", 78, 60, 140, 28, 20, medium, p.soft, Gravity.START);
        FrameLayout air = button(sky, "Air quality", side - 82, 16, 68, 68, this::openWeather);
        aqiTile = put(air, new View(this), 0, 0, 68, 68);
        aqi = text(air, "", 0, 8, 68, 32, 28, bold, p.ink, Gravity.CENTER);
        text(air, "AQI", 0, 40, 68, 20, 16, bold, p.ink, Gravity.CENTER);

        // Six round-cornered keys, as in a phone's control centre.
        int key = 114, kx = w - gap - 2 * key - gap, ky = gap + 100 + gap, kh = Math.min(114, (by - ky - 3 * gap) / 3);
        place("Home", R.drawable.ic_home, kx, ky, key, kh);
        place("Work", R.drawable.ic_work, kx + key + gap, ky, key, kh);
        for (int i = 0; i < 2; i++) {
            int n = i;
            FrameLayout b = button(glass(root, kx + i * (key + gap), ky + kh + gap, key, kh, 28, p.glass), "", 0, 0, key, kh, () -> tapRow(n));
            rowIcon[i] = icon(b, R.drawable.ic_pump, (key - 38) / 2, kh / 2 - 37, 38, p.ink);
            rowTitle[i] = text(b, "", 3, kh / 2 + 8, key - 6, 24, 17, medium, p.ink, Gravity.CENTER);
        }
        FrameLayout look = button(glass(root, kx, ky + 2 * (kh + gap), key, kh, 28, p.glass), p.light ? "Dark" : "Light", 0, 0, key, kh, () -> {
            Store.prefs(this).edit().putBoolean("light", !p.light).apply();
            rebuild();
        });
        icon(look, p.light ? R.drawable.ic_moon : R.drawable.ic_sun, (key - 38) / 2, kh / 2 - 37, 38, p.ink);
        text(look, p.light ? "Dark" : "Light", 3, kh / 2 + 8, key - 6, 24, 17, medium, p.ink, Gravity.CENTER);
        FrameLayout sound = button(glass(root, kx + key + gap, ky + 2 * (kh + gap), key, kh, 28, p.glass), "Mute", 0, 0, key, kh, this::mute);
        muteIcon = icon(sound, R.drawable.ic_sound, (key - 38) / 2, kh / 2 - 37, 38, p.ink);
        muteText = text(sound, "", 3, kh / 2 + 8, key - 6, 24, 17, medium, p.ink, Gravity.CENTER);

        // Tap and speak.
        int aw = Math.min(480, w - left - side - 40);
        FrameLayout ask = button(glass(root, mid - aw / 2, ay, aw, 76, 38, p.glass), "Tap and speak", 0, 0, aw, 76, this::tapAsk);
        orb = tile(ask, 10, 10, 56, 0xFF2BA7B8, R.drawable.ic_mic);
        ((GradientDrawable) orb.getBackground()).setCornerRadius(px(28));
        askText = text(ask, IDLE, 82, 0, aw - 106, 76, 25, medium, p.ink, Gravity.START);

        // Three cards along the bottom.
        int all = w - left - gap, one = tall ? (all - gap) / 2 : 350, two = tall ? one : 270;
        FrameLayout go = glass(root, left, by, one, cards, 34, p.glass), phone = glass(root, left + one + gap, by, two, cards, 34, p.glass);
        int half = one / 2 + 14;
        label[0] = text(go, "", 26, 20, half - 30, 28, 20, medium, p.soft, Gravity.START);
        number[0] = text(go, "", 24, 46, half - 26, 88, 84, light, p.ink, Gravity.START);
        unit[0] = text(go, "", 26, 138, half - 30, 28, 21, medium, p.ink, Gravity.START);
        label[1] = text(go, "", half, 20, one - half - 14, 28, 20, medium, p.soft, Gravity.START);
        number[1] = text(go, "", half, 58, one - half - 14, 48, 36, medium, p.ink, Gravity.START);
        more = text(go, "", half, 112, one - half - 14, 54, 19, medium, p.soft, Gravity.START);
        more.setSingleLine(false);
        more.setGravity(Gravity.BOTTOM | Gravity.START);
        button(go, "Figures", 0, 0, one, cards, () -> { if (!fuelLog) openCar(); else if (fuel.has("litres_left")) nearby(fuel.cng() ? "CNG station" : "fuel station"); else openFuel("refuel"); });
        FrameLayout car = button(phone, "Open CarPlay", 0, 0, two, cards, this::tapCarPlay);
        car.setOnLongClickListener(v -> { openCarPlay(); return true; });
        tile(car, 24, 22, 68, 0xFF1F7A4D, R.drawable.ic_carplay);
        text(car, CarPlay.NAME, 26, 102, two - 40, 38, 30, bold, p.ink, Gravity.START);
        carPlayText = text(car, "", 26, 140, two - 40, 28, 20, medium, p.soft, Gravity.START);

        int mx = tall ? left : left + one + two + 2 * gap, mw = w - gap - mx, my = tall ? by + cards + gap : by, third = (mw - 40) / 3;
        FrameLayout music = glass(root, mx, my, mw, cards, 34, p.glass);
        tile(music, 24, 22, 68, 0xFFF5344B, R.drawable.ic_music);
        FrameLayout now = button(music, "Open the music app", 0, 0, mw, 102, this::openPlayer);
        song = text(now, "", 108, 22, mw - 126, 36, 26, bold, p.ink, Gravity.START);
        songState = text(now, "", 108, 58, mw - 126, 28, 20, medium, p.soft, Gravity.START);
        prev = icon(button(music, "Previous song", 20, 102, third, 80, () -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)), R.drawable.ic_prev, (third - 48) / 2, 14, 48, p.ink);
        play = icon(button(music, "Play or pause", 20 + third, 102, third, 80, () -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)), R.drawable.ic_play, (third - 56) / 2, 10, 56, p.ink);
        next = icon(button(music, "Next song", 20 + 2 * third, 102, third, 80, () -> key(KeyEvent.KEYCODE_MEDIA_NEXT)), R.drawable.ic_next, (third - 48) / 2, 14, 48, p.ink);

        frame.removeAllViews();
        frame.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (offer != null) offerHome(); // Still waiting for an answer.
        showCar();
        showWeather();
        showMedia();
        showMute();
        showCarPlay();
    }

    private FrameLayout rail(int n, String name, int icon, int colour, Runnable tap) {
        int step = (grid.h - 40) / 7, size = Math.min(70, step - 14);
        FrameLayout b = button(dock, name, 0, 8 + n * step, 100, step, tap);
        tile(b, (100 - size) / 2, (step - size) / 2, size, colour, icon);
        return b;
    }

    private ImageView picture(ViewGroup in, int res, int x, int y, int w, int h, ImageView.ScaleType fit) {
        ImageView i = new ImageView(this);
        i.setScaleType(fit);
        i.setImageResource(res);
        return put(in, i, x, y, w, h);
    }

    private void car(ViewGroup in, int shape, int colour, int x, int y, int w, int h) {
        if (shape == CarArt.PHOTO) { picture(in, R.drawable.exter, x, y, w, h, ImageView.ScaleType.FIT_CENTER); return; }
        CarArt art = shape < 0 ? CarArt.chosen(this) : new CarArt(shape, colour, null);
        float k = Math.min(w / 236f, h / 118f), dx = (w - 236 * k) / 2, dy = h - 118 * k, s = grid.scale;
        put(in, new View(this) {
            @Override protected void onDraw(android.graphics.Canvas c) { c.scale(s, s); c.translate(dx, dy); c.scale(k, k); art.draw(c, 0, 0, 255); }
        }, x, y, w, h);
    }

    /** One of the four buttons the driver can point at any app: hold it to change. */
    private void appButton(int n, int slot, String name, int icon, int colour) {
        String chosen = Store.prefs(this).getString("button " + slot, null), label = name;
        Drawable own = null;
        if (chosen != null && chosen.equals(Apps.button(this, slot))) {
            try {
                android.content.pm.ActivityInfo a = getPackageManager().getActivityInfo(ComponentName.unflattenFromString(chosen), 0);
                label = a.loadLabel(getPackageManager()).toString();
                own = a.loadIcon(getPackageManager());
            } catch (PackageManager.NameNotFoundException e) { /* Removed since: the usual app takes over. */ }
        }
        FrameLayout b = rail(n, label, icon, colour, () -> openButton(slot, name));
        if (own != null) { ImageView i = (ImageView) ((ViewGroup) b.getChildAt(0)).getChildAt(0); i.setImageTintList(null); i.setImageDrawable(own); }
        b.setOnLongClickListener(v -> { chooseButton(slot, name); return true; });
    }

    private void openButton(int slot, String name) {
        String id = Apps.button(this, slot);
        if (id != null && Apps.pkg(id).equals(Apps.FUEL)) { openFuel(null); return; }
        if (id != null && go(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName.unflattenFromString(id)))) return;
        if (slot == Apps.BLUETOOTH && go(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))) return;
        chooseButton(slot, name);
    }

    private void chooseButton(int slot, String name) {
        openPicker("App for " + name, a -> {
            Store.prefs(this).edit().putString("button " + slot, a.id).apply();
            rebuild();
            say("Hold the button to change it");
        });
    }

    // ---- What it shows ----
    private static String figure(double v, int decimals) { return String.format(Locale.ROOT, "%." + decimals + "f", v); }

    private void showCar() {
        if (root == null) return;
        Logic.Trip t = DriveService.trip;
        boolean drive = t.mode == Logic.Trip.DRIVE;
        int limit = Store.prefs(this).getInt("limit", 0);
        double v = Logic.dist(DriveService.kmh), kmpl = fuelLog ? fuel.kmpl() : 0, since = 0;
        boolean over = limit > 0 && v > limit;
        figure(0, over ? "Limit " + limit : "Speed", v < 0 ? "--" : String.valueOf(Math.round(v)), v < 0 ? "no GPS" : Logic.speedUnit(), over);
        boolean set = Store.clockSet(this);
        java.time.ZonedDateTime now = java.time.Instant.ofEpochMilli(Store.now()).atZone(java.time.ZoneId.systemDefault());
        set(clock, set ? now.format(java.time.format.DateTimeFormatter.ofPattern(Logic.h24 ? "HH:mm" : "h:mm", Locale.ROOT)) : "--:--");
        set(date, set ? now.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)) : "Waiting for the time");
        String tripKm = figure(Logic.dist(t.km), 1) + " " + Logic.distUnit(), minutes = t.minutes() + " min";

        if (fuelLog) {
            since = fuel.has("as_of") ? DriveService.log(this).since(fuel.time("as_of")) : 0;
            double litres = fuel.litres(since);
            boolean cng = fuel.cng();
            boolean known = !Double.isNaN(litres);
            double km = known ? litres * kmpl : 0;
            boolean low = known && (kmpl > 0 ? km < 60 : litres < (cng ? 2 : 5));
            figure(1, !known ? "Fuel" : low ? cng ? "Low CNG" : "Low fuel" : kmpl > 0 ? "Range" : cng ? "CNG left" : "Fuel left",
                !known ? "--" : String.valueOf(Math.round(kmpl > 0 ? Logic.dist(km) : Logic.volume(litres, cng))), !known ? "" : kmpl > 0 ? Logic.distUnit() : Logic.volumeUnit(cng), low);
            boolean service = fuel.has("service_km_left");
            double left = fuel.num("service_km_left") - since;
            set(more, !known ? "Tap to add a refuel" : t.mode != Logic.Trip.READY ? tripKm + " trip, " + minutes : service ? Math.abs(Math.round(Logic.dist(left))) + " " + Logic.distUnit() + (left < 0 ? " service late" : " to service") : "");
        } else {
            long midnight = now.toLocalDate().atStartOfDay(now.getZone()).toInstant().toEpochMilli();
            Logic.DriveLog log = DriveService.log(this);
            String week = Math.round(Logic.dist(log.since(midnight - 6 * 86400000L))) + " " + Logic.distUnit() + " this week";
            if (t.mode != Logic.Trip.READY) { figure(1, "This trip", figure(Logic.dist(t.km), 1), Logic.distUnit(), false); set(more, minutes + ", " + week); }
            else { figure(1, "Today", String.valueOf(Math.round(Logic.dist(log.since(midnight)))), Logic.distUnit(), false); set(more, week); }
        }

        long timer = Store.prefs(this).getLong("parked", 0);
        if (drive && timer != 0) { Store.prefs(this).edit().remove("parked").apply(); timer = 0; }
        if (drive) {
            row(0, "Fuel station", "Nearest on the map", R.drawable.ic_pump, false);
            row(1, "Parking", "Nearest on the map", R.drawable.ic_park, false);
            return;
        }
        if (timer != 0) {
            long gone = Store.now() - timer;
            row(0, gone < 0 ? "Parked" : "Parked " + Logic.timer(gone), "Tap to stop", R.drawable.ic_clock, false);
        } else if (t.mode == Logic.Trip.PARKED || !fuelLog) {
            row(0, "Parking timer", "Tap to start", R.drawable.ic_clock, false);
        } else {
            long zone = TimeZone.getDefault().getOffset(Store.now());
            String ago = fuel.has("last_fill") && Store.clockSet(this) ? Logic.ago(Store.now() + zone, fuel.time("last_fill") + zone) : "";
            row(0, "Log fuel", ago.isEmpty() ? "Add a refuel" : "Last filled " + ago, R.drawable.ic_pump, false);
        }
        String service = fuel.text("service_status"), paper = fuel.text("doc_status");
        if (!fuelLog) {
            row(1, "Fuel station", "Nearest on the map", R.drawable.ic_pump, false);
        } else if (!paper.isEmpty() && (!paper.equals("OK") || service.isEmpty() || service.equals("OK"))) {
            row(1, fuel.text("doc_title"), Logic.expiry((long) fuel.num("doc_days_left")), R.drawable.ic_paper, !paper.equals("OK"));
        } else if (!service.isEmpty()) {
            row(1, fuel.text("service_title"), service.equals("OVERDUE") ? "Overdue" : service.equals("DUE_SOON") ? "Due soon" : "Not due yet", R.drawable.ic_car, !service.equals("OK"));
        } else {
            row(1, "Papers", "Add the dates in Fuel log", R.drawable.ic_paper, false);
        }
    }

    private void figure(int n, String name, String value, String of, boolean warn) {
        set(label[n], name);
        set(number[n], n == 0 || of.isEmpty() ? value : value + " " + of);
        if (n == 0) set(unit[0], of);
        label[n].setTextColor(warn ? p.warn : p.soft);
        number[n].setTextColor(warn ? p.warn : p.ink);
    }

    private void row(int n, String title, String sub, int icon, boolean warn) {
        if (!TextUtils.equals(rowTitle[n].getText(), title)) {
            rowTitle[n].setText(title);
            rowIcon[n].setImageResource(icon);
            ((View) rowTitle[n].getParent()).setContentDescription(title + ", " + sub);
        }
        rowTitle[n].setTextColor(warn ? p.warn : p.ink);
        tint(rowIcon[n], warn ? p.warn : p.ink);
    }

    private void tapRow(int n) {
        boolean drive = DriveService.trip.mode == Logic.Trip.DRIVE;
        if (drive || n == 1 && !fuelLog) { nearby(drive && n == 1 ? "parking" : "fuel station"); return; }
        if (n == 1) { openFuel("reminders"); return; }
        if (Store.prefs(this).getLong("parked", 0) != 0) Store.prefs(this).edit().remove("parked").apply();
        else if (DriveService.trip.mode == Logic.Trip.PARKED || !fuelLog) Store.prefs(this).edit().putLong("parked", Store.now()).apply();
        else { openFuel("refuel"); return; }
        showCar();
    }

    private int drawable(String icon) { return getResources().getIdentifier("ic_" + icon, "drawable", R.class.getPackage().getName()); }

    private void showWeather() {
        if (root == null) return;
        Weather w = weather;
        long age = w == null ? Long.MAX_VALUE : Math.max(0, Store.now() - w.at);
        // Until the clock is set, the age is unknown, so an old reading is not passed off as a new one.
        if (w == null || age > 2 * 3600000L || !Store.clockSet(this)) w = null;
        boolean known = w != null && w.aqi > 0, alert = w != null && w.sky.alert != null && age < 3600000L, old = w != null && age > 30 * 60000L;
        int band = known ? Logic.band(w.aqi, w.india ? Logic.AQI_TOP : Logic.US_TOP) : 0;
        String word = known ? (w.india ? Logic.AQI_WORD : Logic.US_WORD)[band] : "not known";
        GradientDrawable tile = new GradientDrawable();
        tile.setCornerRadius(px(18));
        tile.setColor(known ? Logic.AQI_COLOUR[band] : p.pill);
        aqiTile.setBackground(tile);
        int on = known && band < 4 ? 0xFF10181B : known ? Color.WHITE : p.ink;
        for (int i = 1; i < 3; i++) ((TextView) ((ViewGroup) aqiTile.getParent()).getChildAt(i)).setTextColor(on);
        set(aqi, known ? String.valueOf(w.aqi) : "--");
        wxPanel.setBackgroundColor(alert ? p.warn : Color.TRANSPARENT);
        boolean small = w == null || alert;
        ((FrameLayout.LayoutParams) wxTitle.getLayoutParams()).topMargin = px(small ? 22 : 12);
        wxTitle.getLayoutParams().height = px(small ? 34 : 48);
        wxTitle.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(small ? 22 : 42));
        wxTitle.setText(w == null ? "Weather" : alert ? w.sky.alert : Logic.deg(w.temp));
        wxText.setText(w == null ? (fetching ? "Loading" : !located() && !Store.prefs(this).contains("lat") ? "Needs location" : "No internet") : old && !alert ? age / 60000 + " min ago" : w.sky.alert != null && !alert ? "" : w.sky.text);
        ((View) aqiTile.getParent()).setVisibility(alert ? View.GONE : View.VISIBLE); // The warning needs the room.
        wxTitle.setTextColor(alert ? p.warnInk : p.ink);
        wxText.setTextColor(alert ? p.warnInk : p.soft);
        wxIcon.setImageResource(drawable(w == null ? "offline" : w.sky.icon));
        tint(wxIcon, alert ? p.warnInk : p.ink);
        weatherTile.setContentDescription((known ? "Air quality " + w.aqi + ", " + word : "Air quality not known") + ". " + wxTitle.getText() + ", " + wxText.getText());
    }

    private void showMedia() {
        if (root == null) return;
        MediaController m = media.allowed ? media.current() : null;
        boolean on = m != null ? Media.playing(m) : !media.allowed && getSystemService(AudioManager.class).isMusicActive();
        if (!media.allowed) {
            set(song, "Show song names");
            set(songState, "Tap to allow");
        } else if (m == null) {
            set(song, "Nothing playing");
            set(songState, media.lastApp().isEmpty() ? "Play music in any app" : "Play opens " + Apps.name(this, media.lastApp()));
        } else {
            String title = Media.title(m), app = Apps.name(this, m.getPackageName());
            set(song, title == null ? app : title);
            set(songState, (muted ? "Muted in " : on ? "Playing in " : "Paused in ") + app);
        }
        play.setImageResource(on && !muted ? R.drawable.ic_pause : R.drawable.ic_play);
        tint(prev, !media.allowed || Media.can(m, PlaybackState.ACTION_SKIP_TO_PREVIOUS) ? p.ink : p.dot);
        tint(next, !media.allowed || Media.can(m, PlaybackState.ACTION_SKIP_TO_NEXT) ? p.ink : p.dot);
    }

    private void showMute() {
        if (root == null) return;
        ((View) muteIcon.getParent()).setContentDescription(muted ? "Unmute" : "Mute");
        muteIcon.setImageResource(muted ? R.drawable.ic_muted : R.drawable.ic_sound);
        set(muteText, muted ? "Muted" : "Sound");
        tint(muteIcon, muted ? p.warn : p.ink);
    }

    // ---- Voice: tap, speak, done ----
    private static final String IDLE = "Tap and speak";

    private void tapAsk() {
        if (Ears.on) { Ears.stop(); quiet(IDLE); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, MIC); return; }
        if (speech == null) speech = new android.speech.tts.TextToSpeech(getApplicationContext(), ok -> { if (ok == 0 && speech != null) speaks = speech.setLanguage(new Locale("en", "IN")) >= 0; });
        else speech.stop();
        if (!muted) getSystemService(AudioManager.class).requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT); // Music waits meanwhile.
        set(askText, "Getting ready");
        background.execute(() -> {
            List<String> names = new java.util.ArrayList<>(java.util.Arrays.asList("Music", "Radio", "Videos", "Phone", "Maps"));
            for (Apps.App a : Apps.list(getApplicationContext(), true)) names.add(a.name);
            main.post(() -> { if (visible) Ears.listen(this, Orders.sentences(names), new Ears.Heard() {
                @Override public void hearing(boolean ready, float loud, String words) {
                    set(askText, words.isEmpty() ? "Listening" : words);
                    orb.setScaleX(1 + loud * .22f);
                    orb.setScaleY(1 + loud * .22f);
                }
                @Override public void done(String words) {
                    quiet(IDLE);
                    if (words == null) answer("I can't use the microphone"); else if (words.isEmpty()) answer("Didn't catch that, try again"); else obey(Orders.read(words, names));
                }
            }); else quiet(IDLE); });
        });
    }

    private void quiet(String show) {
        set(askText, show);
        orb.setScaleX(1);
        orb.setScaleY(1);
        if (!muted) getSystemService(AudioManager.class).abandonAudioFocus(focus);
    }

    /** Shown, and said aloud if the display has a voice. */
    private void answer(String s) {
        set(askText, s);
        main.postDelayed(() -> { if (!Ears.on && TextUtils.equals(askText.getText(), s)) set(askText, IDLE); }, 7000);
        if (speaks && !muted) speech.speak(s, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "a");
    }

    private void obey(Orders.Order o) {
        AudioManager am = getSystemService(AudioManager.class);
        boolean playing = am.isMusicActive();
        switch (o.what) {
            case "play": if (!playing) key(KeyEvent.KEYCODE_MEDIA_PLAY); answer("Playing"); break;
            case "pause": key(KeyEvent.KEYCODE_MEDIA_PAUSE); answer("Paused"); break;
            case "next": key(KeyEvent.KEYCODE_MEDIA_NEXT); answer("Next song"); break;
            case "previous": key(KeyEvent.KEYCODE_MEDIA_PREVIOUS); answer("Previous song"); break;
            case "mute": if (!muted) mute(); answer("Muted"); break;
            case "unmute": if (muted) mute(); answer("Sound on"); break;
            case "louder": case "quieter":
                for (int i = 0; i < 2; i++) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, o.what.equals("louder") ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
                answer(o.what.equals("louder") ? "Louder" : "Quieter"); break;
            case "carplay": answer("Opening CarPlay"); tapCarPlay(); break;
            case "home": case "work": {
                String name = o.what.equals("home") ? "Home" : "Work", to = Store.prefs(this).getString("place " + name, null);
                if (to == null) { answer("Tell me where " + o.what + " is first"); choosePlace(name); } else { answer("Going to " + o.what); map(Apps.directions(this, to), to); }
                break;
            }
            case "go": answer("Looking for " + o.with); nearby(o.with); break;
            case "fuel": answer("Finding fuel nearby"); nearby("fuel station"); break;
            case "parking": answer("Finding parking nearby"); nearby("parking"); break;
            case "timer": case "timer off": {
                boolean start = o.what.equals("timer"), on = Store.prefs(this).getLong("parked", 0) != 0;
                if (!start) Store.prefs(this).edit().remove("parked").apply(); else if (!on) Store.prefs(this).edit().putLong("parked", Store.now()).apply();
                showCar();
                answer(start ? on ? "The timer is already on" : "Parking timer started" : "Parking timer stopped"); break;
            }
            case "weather": answer(weather == null ? "No weather yet" : wxTitle.getText() + ", " + wxText.getText()); break;
            case "air": answer(weather == null || weather.aqi <= 0 ? "Air quality isn't known yet" : "Air quality is " + aqi.getText()); break;
            case "time": answer("It's " + clock.getText()); break;
            case "speed": answer(DriveService.kmh < 0 ? "No GPS signal yet" : number[0].getText() + " " + Logic.speedUnit()); break;
            case "trip": answer(number[1].getText() + ", " + label[1].getText().toString().toLowerCase(Locale.ROOT)); break;
            case "dark": case "light":
                Store.prefs(this).edit().putBoolean("light", o.what.equals("light")).apply();
                rebuild();
                answer(o.what.equals("light") ? "Light mode" : "Dark mode"); break;
            case "apps": openApps(); break;
            case "settings": openSettings(); break;
            case "cancel": if (sheet != null) closeSheet(); break;
            case "help": openVoiceHelp(); break;
            case "open": openNamed(o.with); break;
            default: answer("I can't do that yet. Try \"help\"");
        }
    }

    private void openNamed(String name) {
        answer("Opening " + name);
        switch (name) {
            case "Music": openButton(Apps.MUSIC, name); return;
            case "Radio": openButton(Apps.THIRD, name); return;
            case "Videos": openButton(Apps.VIDEOS, name); return;
            case "Phone": openButton(Apps.BLUETOOTH, name); return;
            case "Maps": openMaps(); return;
        }
        background.execute(() -> {
            for (Apps.App a : Apps.list(getApplicationContext(), true)) if (a.name.equals(name)) { main.post(() -> { if (!go(a.intent())) say("Couldn't open " + name); }); return; }
        });
    }

    private void openVoiceHelp() {
        words(openSheet("What you can say"),
            "\u201cTake me home\u201d, \u201cTake me to work\u201d, \u201cNavigate to\u201d and a place",
            "\u201cFind a petrol pump\u201d, \u201cFind parking\u201d, \u201cStart the parking timer\u201d",
            "\u201cPlay music\u201d, \u201cPause\u201d, \u201cNext song\u201d, \u201cVolume up\u201d, \u201cMute\u201d",
            "\u201cOpen CarPlay\u201d, \u201cOpen radio\u201d, or open and any app\u2019s name",
            "\u201cHow is the weather?\u201d, \u201cWhat time is it?\u201d, \u201cHow far have I driven?\u201d",
            "\u201cDark mode\u201d, \u201cLight mode\u201d, \u201cSettings\u201d, \u201cCancel\u201d",
            "It works without internet, in English. Your voice never leaves this display.");
    }

    // ---- CarPlay, with the separate app DiPlay or another one the display has ----
    private void showCarPlay() {
        if (visible && Install.message != null) { Toast.makeText(this, Install.message, Toast.LENGTH_LONG).show(); Install.message = null; }
        if (visible && Install.question != null) {
            // Not while Android installs it, because a second yes would break that. An older question must close first, or Android shows that one again.
            if (!Install.running(this, Install.asksFor) && go(Install.question.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK))) Install.asked = SystemClock.elapsedRealtime();
            Install.question = null;
        }
        if (carPlayValue != null && CarPlay.NAME.equals(sheetName)) set(carPlayValue, carPlayValue());
        if (carPlayText == null) return;
        boolean loading = CarPlay.app(this).equals(CarPlay.APP) && Install.percent(CarPlay.APP) >= 0;
        set(carPlayText, loading ? "Loading " + Install.percent + "%" : CarPlay.open(this) != null ? "Tap to open" : Install.running(this, CarPlay.APP) ? "Installing" : "Tap to set up");
    }

    private void tapCarPlay() {
        Intent i = CarPlay.open(this);
        if (i == null || !go(i)) openCarPlay(); else if (muted) say("The sound is still muted");
    }

    private String carPlayValue() {
        return Install.percent(CarPlay.APP) >= 0 ? Install.percent + "%" : !Apps.installed(this, CarPlay.APP) ? Install.running(this, CarPlay.APP) ? "Installing" : "Install" : CarPlay.app(this).equals(CarPlay.APP) ? "Open" : "Use this";
    }

    private void openCarPlay() {
        FrameLayout s = openSheet(CarPlay.NAME);
        boolean ours = CarPlay.app(this).equals(CarPlay.APP);
        settingY = 98;
        carPlayValue = setting(s, "DiPlay", "CarPlay without a dongle, 20 MB from GitHub", carPlayValue(), () -> {
            if (Install.percent(CarPlay.APP) >= 0) return;
            if (!Apps.installed(this, CarPlay.APP)) { useForCarPlay(CarPlay.APP); Install.start(this); }
            else if (ours) tapCarPlay();
            else useForCarPlay(CarPlay.APP);
        });
        setting(s, "Use another app", "For a dongle, such as AutoKit or ZLink", ours ? "Choose" : CarPlay.name(this), () -> openPicker("Choose an app", a -> useForCarPlay(Apps.pkg(a.id).equals(CarPlay.APP) ? CarPlay.APP : a.id)));
        setting(s, "Open when the car starts", "Goes straight to CarPlay", CarPlay.atStart(this) ? "On" : "Off", () -> { CarPlay.atStart(this, !CarPlay.atStart(this)); openCarPlay(); });
        setting(s, "How to connect", "Wireless, or by cable", "Read", this::openCarPlayHelp);
    }

    private void openCarPlayHelp() {
        words(openSheet("Connect an iPhone"),
            "1. While parked, switch off the iPhone's own hotspot. Keep its Wi-Fi and Bluetooth on.",
            "2. In this display's Android settings, switch Bluetooth on. Pair the iPhone.",
            "3. Open DiPlay and allow what it asks for.",
            "4. In DiPlay's Settings, Connection, choose Wi-Fi Direct. Then tap Connect phone.",
            "5. If that fails, choose the car hotspot there, or use a USB data cable.",
            "If Android's Bluetooth switch turns itself off, wireless can't work with DiPlay on this display. A cable or a dongle still can.");
    }

    private void useForCarPlay(String app) {
        Store.prefs(this).edit().putString("carplay app", app).apply();
        build();
        fitTag();
        openCarPlay();
    }

    private void openPlayer() {
        if (!media.allowed) {
            allowSongs();
            return;
        }
        MediaController m = media.current();
        openApp(m == null ? media.lastApp() : m.getPackageName());
    }

    private void openApp(String pkg) {
        if (pkg.isEmpty()) { openButton(Apps.MUSIC, "Music"); return; }
        if (pkg.equals("com.android.bluetooth")) { openButton(Apps.BLUETOOTH, "Bluetooth"); return; }
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null || !go(i)) openButton(Apps.MUSIC, "Music");
    }

    private void allowSongs() {
        if (!go(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) say("This display's settings have no page for notification access");
    }

    private void key(int code) {
        boolean sent = media.press(code);
        if (sent || code != KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) return;
        // Nothing was playing. If the last player does not wake up by itself, open it.
        main.postDelayed(() -> {
            if (visible && !Media.playing(media.current()) && !getSystemService(AudioManager.class).isMusicActive()) openApp(media.lastApp());
        }, 2500);
    }

    /**
     * Mute holds audio focus: players pause, then resume when it is released. Many car displays refuse volume changes
     * from added apps, so this works where a volume mute would not. The volume is muted too, where that is allowed.
     */
    private final AudioManager.OnAudioFocusChangeListener focus = change -> {
        // Something else was started on purpose, so we are no longer muting. Short prompts give focus back by themselves.
        if (change == AudioManager.AUDIOFOCUS_LOSS) muted(false);
    };

    private void mute() {
        AudioManager am = getSystemService(AudioManager.class);
        if (muted) { am.abandonAudioFocus(focus); muted(false); return; }
        muted(am.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
    }

    private void volume(boolean on) {
        try {
            getSystemService(AudioManager.class).adjustStreamVolume(AudioManager.STREAM_MUSIC, on ? AudioManager.ADJUST_UNMUTE : AudioManager.ADJUST_MUTE, 0);
        } catch (RuntimeException e) { /* Not allowed here: pausing the player is enough. */ }
    }

    private void muted(boolean on) {
        muted = on;
        volume(!on);
        Store.prefs(this).edit().putBoolean("muted", on).apply();
        showMute();
        showMedia();
    }

    // ---- Opening things ----
    private void say(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void openMaps() {
        String m = Apps.maps(this);
        Intent i = m != null ? getPackageManager().getLaunchIntentForPackage(m) : new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0"));
        if (i == null || !go(i)) say("Install a maps app first, such as Google Maps");
    }

    private boolean go(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | (Intent.ACTION_MAIN.equals(i.getAction()) ? Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED : 0)));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void openFuel(String page) {
        fuelRead = 0; // Something may have been added, so ask again on the way back.
        Intent i = new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(Apps.FUEL, "app.fuellog.MainActivity")).putExtra("dark", !p.light);
        if (page != null) i.putExtra("open", page);
        if (!go(i)) say("Fuel log isn't installed");
    }

    private void nearby(String what) { map(Apps.search(this, what), what); }

    /** If the chosen app can't show places, any other maps app may. */
    private void map(Intent i, String to) {
        if (!go(i) && !go(Apps.place(to))) say("Install a maps app first, such as Google Maps");
    }

    /** Work and Home: directions to a place saved here, or to the one saved in the maps app. Hold to change. */
    private void place(String name, int icon, int x, int y, int w, int h) {
        FrameLayout b = button(glass(root, x, y, w, h, 28, p.glass), name, 0, 0, w, h, () -> {
            String to = Store.prefs(this).getString("place " + name, null);
            if (to == null) choosePlace(name);
            else map(Apps.directions(this, to), to);
        });
        b.setOnLongClickListener(v -> { choosePlace(name); return true; });
        icon(b, icon, (w - 38) / 2, h / 2 - 37, 38, p.ink);
        text(b, name, 3, h / 2 + 8, w - 6, 24, 17, medium, p.ink, Gravity.CENTER);
    }

    private void choosePlace(String name) {
        FrameLayout s = openSheet("Where is " + name.toLowerCase(Locale.ROOT) + "?");
        choice(s, 98, "The car is there now", "Save this place", R.drawable.ic_pin, () -> {
            Location l = null;
            try { l = getSystemService(LocationManager.class).getLastKnownLocation(LocationManager.GPS_PROVIDER); } catch (RuntimeException e) { /* Handled below. */ }
            if (l == null || SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos() > 60_000_000_000L) say(located() ? "No GPS signal here. Try again outside" : "Allow location in Settings first");
            else savePlace(name, String.format(Locale.ROOT, "%.6f,%.6f", l.getLatitude(), l.getLongitude()));
        });
        choice(s, 240, "Use my maps app", "Searches for the place you saved there as " + name, R.drawable.ic_maps, () -> savePlace(name, name));
    }

    private void choice(FrameLayout in, int y, String title, String sub, int icon, Runnable tap) {
        int w = grid.sheet[2];
        FrameLayout b = button(in, title, 0, y, w, 140, tap);
        text(b, title, 32, 32, w - 180, 42, 34, bold, p.ink, Gravity.START);
        text(b, sub, 32, 76, w - 180, 30, 24, medium, p.soft, Gravity.START);
        icon(b, icon, w - 100, 38, 64, p.accent);
        line(in, 0, y + 140, w, 2);
    }

    private void savePlace(String name, String to) {
        Store.prefs(this).edit().putString("place " + name, to).apply();
        closeSheet();
        say(name + " saved. Hold the button to change it");
    }

    // ---- Sheets over the larger side of the screen ----
    private FrameLayout openSheet(String name) {
        boolean again = name.equals(sheetName);
        if (sheet != null) { root.removeView(sheet); sheet = null; }
        sheetName = name;
        int w = grid.sheet[2];
        sheet = panel(root, grid.sheet[0], grid.sheet[1], w, grid.sheet[3]);
        sheet.setClickable(true);
        text(sheet, name, 32, 12, name.equals("All apps") ? 290 : w - 150, 72, 52, figures, p.ink, Gravity.START);
        icon(button(sheet, "Close", w - 100, 0, 100, 96, this::closeSheet), R.drawable.ic_close, 29, 27, 42, p.accent);
        line(sheet, w - 102, 0, 2, 96);
        line(sheet, 0, 96, w, 2);
        if (!again) {
            sheet.setAlpha(0);
            sheet.setTranslationY(px(40));
            sheet.animate().alpha(1).translationY(0).setDuration(300).setInterpolator(new PathInterpolator(.3f, .7f, .25f, 1)).withLayer();
        }
        appsIcon.setImageResource(R.drawable.ic_close);
        return sheet;
    }

    private void closeSheet() {
        if (sheet == null) return;
        FrameLayout s = sheet;
        Store.prefs(this).edit().putBoolean("set up", true).apply(); // Settings is the first page until then, so it has been seen.
        sheet = null;
        sheetName = null;
        s.animate().alpha(0).translationY(px(40)).setDuration(200).withLayer().withEndAction(() -> { if (s.getParent() != null) ((ViewGroup) s.getParent()).removeView(s); });
        appsIcon.setImageResource(R.drawable.ic_apps);
    }

    private void openWeather() {
        if (weather == null || Store.now() - weather.at > 2 * 3600000L) {
            nextWeather = 0;
            say(place() == null ? "Allow location in Settings to see the weather here" : "Needs internet. Trying again");
            return;
        }
        FrameLayout s = openSheet("Next few hours");
        int n = weather.hours.length, all = grid.sheet[2], h = grid.sheet[3], top = 98 + (h - 98 - 420) / 2;
        for (int i = 0; i < n; i++) {
            int w = all / n, x = i * w;
            if (i > 0) line(s, x, 98, 2, h - 158);
            text(s, weather.hours[i][0], x, top, w, 34, 26, medium, p.soft, Gravity.CENTER);
            icon(s, drawable(weather.hours[i][1]), x + (w - 72) / 2, top + 80, 72, p.accent);
            text(s, weather.hours[i][2], x, top + 200, w, 60, 54, figures, p.ink, Gravity.CENTER);
            text(s, weather.hours[i][3], x + 4, top + 280, w - 8, 30, 21, medium, p.soft, Gravity.CENTER);
        }
        line(s, 0, h - 60, all, 2);
        text(s, "Weather and air quality from Open-Meteo.com", 32, h - 48, all - 64, 36, 20, medium, p.soft, Gravity.START);
    }

    // ---- The question whether Car Home may be the home screen ----
    private void offerHome() {
        if (offer != null) frame.removeView(offer);
        offer = new FrameLayout(this);
        offer.setBackgroundColor(0xB3000000);
        offer.setClickable(true); // Nothing behind it can be tapped.
        frame.addView(offer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        int all = Math.round((frame.getWidth() - frame.getPaddingLeft() - frame.getPaddingRight()) / grid.scale), high = Math.round((frame.getHeight() - frame.getPaddingTop() - frame.getPaddingBottom()) / grid.scale);
        int w = 800, h = 376, way = Home.way(this);
        FrameLayout card = panel(offer, (all - w) / 2, (high - h) / 2, w, h);
        text(card, "Make Car Home your home screen?", 40, 32, w - 80, 60, 40, figures, p.ink, Gravity.START);
        text(card, "It then opens by itself when the display starts.", 40, 104, w - 80, 34, 26, medium, p.soft, Gravity.START);
        text(card, "Your old home screen stays on the display.", 40, 142, w - 80, 34, 26, medium, p.soft, Gravity.START);
        text(card, way == Home.QUESTION ? "Next, tap Car Home CarPlay, then Set as default." : way == Home.LIST ? "Next, tap Car Home CarPlay, then Always." : "Next, choose Car Home CarPlay in the settings.", 40, 196, w - 80, 36, 28, bold, p.accent, Gravity.START);
        FrameLayout yes = solid(card, 40, 260, 460, 84, p.accent), no = solid(card, 516, 260, w - 556, 84, p.line);
        text(button(yes, "Yes, use Car Home", 0, 0, 460, 84, () -> {
            closeOffer();
            asked = SystemClock.elapsedRealtime();
            if (!Home.ask(this, HOME)) say(NO_PAGE);
        }), "Yes, use Car Home", 0, 0, 460, 84, 32, bold, p.bg, Gravity.CENTER);
        text(button(no, "Not now", 0, 0, w - 556, 84, () -> { closeOffer(); say("You can change this in Settings"); }), "Not now", 0, 0, w - 556, 84, 32, bold, p.ink, Gravity.CENTER);
    }

    private FrameLayout solid(ViewGroup in, int x, int y, int w, int h, int colour) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(colour);
        g.setCornerRadius(px(24));
        f.setBackground(g);
        f.setClipToOutline(true);
        return put(in, f, x, y, w, h);
    }

    private void closeOffer() {
        Store.prefs(this).edit().putBoolean("home asked", true).apply();
        frame.removeView(offer);
        offer = null;
    }

    // ---- Settings, which is also the first thing a new user sees ----
    private int settingY;

    private void openSettings() {
        ScrollView old = sheet == null || !"Settings".equals(sheetName) ? null : sheet.findViewWithTag("list");
        int at = old == null ? 0 : old.getScrollY();
        FrameLayout s = openSheet("Settings"), list = new FrameLayout(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setTag("list");
        scroll.addView(list);
        settingY = 0;
        setting(list, "Location", "For speed, distance and local weather", located() ? "On" : "Allow", () -> {
            asked = SystemClock.elapsedRealtime();
            if (!located()) requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION);
        });
        setting(list, "Song names", "Needs notification access. No notification is read", media.allowed ? "On" : "Allow", this::allowSongs);
        boolean isHome = Home.on(this);
        setting(list, "Home screen", "Open Car Home when the display starts", isHome ? "On" : "Choose", () -> { if (!isHome) offerHome(); else if (!Home.page(this)) say(NO_PAGE); });
        setting(list, CarPlay.NAME, "Maps, music and calls from your iPhone", CarPlay.open(this) != null ? "Ready" : "Set up", this::openCarPlay);
        int shape = Store.prefs(this).getInt("car shape", CarArt.PHOTO);
        setting(list, "Your car", "Shape and colour, or your own picture", shape == CarArt.PHOTO ? "Exter" : shape < 0 ? "Your picture" : CarArt.COLOUR[Store.prefs(this).getInt("car colour", 0)] + " " + CarArt.SHAPE[shape].toLowerCase(Locale.ROOT).replace("suv", "SUV"), this::openCar);
        setting(list, "Speed up this display", "Remove apps you don't use", "Open", this::openCleanUp);
        setting(list, "Units", "Fuel log itself always uses km, litres and kg", Logic.UNITS[Logic.units], () -> {
            Logic.units = (Logic.units + 1) % Logic.UNITS.length;
            Store.prefs(this).edit().putInt("units", Logic.units).remove("limit").apply();
            weather = Weather.saved(this);
            rebuild();
        });
        int limit = Store.prefs(this).getInt("limit", 0);
        setting(list, "Speed warning", "The speed turns amber above this", limit == 0 ? "Off" : limit + " " + Logic.speedUnit(), () -> {
            int i = 0;
            while (i < LIMITS.length - 1 && LIMITS[i] != limit) i++;
            Store.prefs(this).edit().putInt("limit", LIMITS[(i + 1) % LIMITS.length]).apply();
            openSettings();
        });
        String maps = Apps.maps(this);
        setting(list, "Maps app", "Used by Map, Work, Home and nearby places", maps == null ? "Choose" : Apps.name(this, maps), () -> openPicker("Maps app", a -> {
            Store.prefs(this).edit().putString("maps", Apps.pkg(a.id)).apply();
            build();
            fitTag();
            openSettings();
        }));
        setting(list, "Voice control", "Tap the microphone, then speak", "What to say", this::openVoiceHelp);
        setting(list, "Welcome voice", "Plays once when the car starts", new String[] {"Off", "Spoken", "Your recording"}[Welcome.choice(this)], this::openVoice);
        setting(list, "About and privacy", "What leaves this display, and credits", "Open", this::openAbout);
        list.setMinimumHeight(px(settingY));
        put(s, scroll, 0, 98, grid.sheet[2], grid.sheet[3] - 98);
        if (at > 0) scroll.post(() -> scroll.scrollTo(0, at));
    }

    private void fitTag() { root.setTag((frame.getWidth() - frame.getPaddingLeft() - frame.getPaddingRight()) + "x" + (frame.getHeight() - frame.getPaddingTop() - frame.getPaddingBottom())); }

    /** Returns the word on the right. */
    private TextView setting(FrameLayout in, String title, String sub, String value, Runnable tap) {
        int w = grid.sheet[2], y = settingY;
        FrameLayout b = button(in, title + ", " + value, 0, y, w, 104, tap);
        text(b, title, 32, 18, w - 370, 36, 30, bold, p.ink, Gravity.START);
        text(b, sub, 32, 56, w - 370, 28, 21, medium, p.soft, Gravity.START);
        TextView v = text(b, value, w - 332, 0, 300, 104, 26, bold, value.equals("On") ? p.soft : p.accent, Gravity.END);
        line(in, 0, y + 104, w, 2);
        settingY += 106;
        return v;
    }

    private void saveCar(int shape, int colour) {
        Store.prefs(this).edit().putInt("car shape", shape).putInt("car colour", colour).apply();
        build();
        fitTag();
        openCar();
    }

    private void openCar() {
        int w = grid.sheet[2], h = grid.sheet[3], shape = Store.prefs(this).getInt("car shape", CarArt.PHOTO), colour = Store.prefs(this).getInt("car colour", 0), third = w / 4;
        boolean own = shape == -1;
        FrameLayout s = openSheet("Your car");
        for (int i = 0; i < 4; i++) {
            int n = i == 0 ? CarArt.PHOTO : i - 1;
            String name = i == 0 ? "Exter" : CarArt.SHAPE[n];
            FrameLayout b = button(s, name, i * third, 98, third, 212, () -> saveCar(n, colour));
            car(b, n, colour, (third - 190) / 2, 20, 190, 128);
            text(b, name, 0, 160, third, 34, 26, bold, n == shape ? p.ink : p.soft, Gravity.CENTER);
            if (n == shape) mark(s, i * third + third / 2 - 40, 302, 80);
        }
        line(s, 0, 310, w, 2);
        int step = (w - 40) / 8;
        for (int i = 0; i < 8; i++) {
            int n = i;
            FrameLayout b = button(s, CarArt.COLOUR[i], 20 + i * step, 312, step, 152, () -> saveCar(Math.max(0, shape), n));
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(CarArt.PAINT[i]);
            g.setStroke(px(2), p.line);
            View dot = new View(this);
            dot.setBackground(g);
            put(b, dot, (step - 60) / 2, 28, 60, 60);
            text(b, CarArt.COLOUR[i], 0, 100, step, 30, 21, bold, shape >= 0 && n == colour ? p.ink : p.soft, Gravity.CENTER);
            if (shape >= 0 && n == colour) mark(s, 20 + i * step + step / 2 - 30, 456, 60);
        }
        line(s, 0, 464, w, 2);
        FrameLayout b = button(s, "Use your own picture", 0, 466, w, Math.min(162, h - 466), () -> pick(PICTURE, "image/*"));
        text(b, "Use your own picture", 32, 40, w - 180, 40, 32, bold, p.ink, Gravity.START);
        text(b, own ? "In use now. Tap to change it" : "A picture with a clear background looks best", 32, 84, w - 180, 30, 23, medium, p.soft, Gravity.START);
        icon(b, R.drawable.ic_plus, w - 96, 49, 60, p.accent);
    }

    private void mark(ViewGroup in, int x, int y, int w) {
        View v = new View(this);
        v.setBackgroundColor(p.accent);
        put(in, v, x, y, w, 6);
    }

    private void openVoice() {
        FrameLayout s = openSheet("Welcome voice");
        choice(s, 98, "Off", "No sound when the car starts", R.drawable.ic_muted, () -> voice(Welcome.OFF));
        choice(s, 240, "Spoken by this display", "\u201cWelcome aboard. All systems are ready.\u201d", R.drawable.ic_sound, () -> voice(Welcome.SPOKEN));
        choice(s, 382, "Your own recording", "Choose a short sound file", R.drawable.ic_plus, () -> pick(SOUND, "audio/*"));
    }

    private void voice(int choice) {
        Store.prefs(this).edit().putInt("voice", choice).apply();
        openSettings();
        if (choice != Welcome.OFF && !muted) Welcome.play(getApplicationContext(), () -> say(choice == Welcome.OWN ? "This display can't play that file" : "This display has no voice installed. Use your own recording"));
    }

    /** Android lets no app remove others by itself: each one opens Android's own question or page. */
    private void openCleanUp() {
        FrameLayout s = openSheet("Speed up"), list = new FrameLayout(this);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        settingY = 0;
        for (String[] a : Apps.EXTRA) {
            Boolean ours = Apps.removable(this, a[0]);
            if (ours == null) continue;
            setting(list, a[1], a[2], ours ? "Remove" : "Turn off", () -> {
                if (!go(new Intent(ours ? Intent.ACTION_DELETE : android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", a[0], null)))) say("This display didn't open that page");
            });
        }
        if (settingY == 0) setting(list, "All clean", "Nothing left to remove here", "Done", this::closeSheet);
        list.setMinimumHeight(px(settingY));
        put(s, scroll, 0, 98, grid.sheet[2], grid.sheet[3] - 98);
    }

    private void openAbout() {
        words(openSheet("About and privacy"),
            "No account, no ads and no tracking. Your trips, places and settings stay on this display.",
            "For weather, your position to about 1 km goes to Open-Meteo.com (data licence CC BY 4.0).",
            "Work, Home and nearby places open in your maps app, which then knows where you go.",
            "Only Install contacts GitHub, when you tap it. Notification access only shows the song.",
            "Speed comes from GPS. Trust your car's own speedometer.",
            "Based on Car Home 1.3.0 by Tanmay Pandey, MIT licence. This is a changed, personal copy.",
            "Exter photo: Connect2Sam, Wikimedia Commons, CC BY 3.0. Cut out, painted white and the plate blanked.",
            "Voice: Vosk, Apache 2.0. Letters: Inter, OFL. Signs: Framework7 Icons, MIT.",
            "DiPlay (GPL-3.0) is a separate, unofficial app. Apple made or approved neither.");
    }

    /** A page of text. */
    private void words(FrameLayout s, String... lines) {
        TextView t = text(s, TextUtils.join("\n\n", lines), 32, 112, grid.sheet[2] - 64, grid.sheet[3] - 124, 22, medium, p.ink, Gravity.START);
        t.setSingleLine(false);
        t.setGravity(Gravity.TOP | Gravity.START);
    }

    // ---- The driver's own picture and sound, copied into this app so the original can be moved ----
    private void pick(int what, String type) {
        try {
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type), what);
        } catch (RuntimeException e) {
            say("This display has no app for choosing files");
        }
    }

    @Override protected void onActivityResult(int what, int result, Intent data) {
        if (what == HOME) {
            // As with location: an answer this quick means Android didn't ask, because it was refused before.
            if (result != RESULT_OK && SystemClock.elapsedRealtime() - asked < 500 && !Home.page(this)) say(NO_PAGE);
            return;
        }
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri from = data.getData();
        background.execute(() -> {
            boolean ok = what == PICTURE ? copyPicture(from) : copySound(from);
            main.post(() -> {
                if (root == null) build(); // Android closed the app while the file was being chosen.
                if (!ok) say(what == PICTURE ? "Couldn't open that picture" : "Couldn't use that file. Choose a sound under 5 MB");
                else if (what == PICTURE) saveCar(-1, Store.prefs(this).getInt("car colour", 0));
                else voice(Welcome.OWN);
            });
        });
    }

    private boolean copyPicture(android.net.Uri from) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(from)) { BitmapFactory.decodeStream(in, null, o); }
            if (o.outWidth <= 0) return false;
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 1400) o.inSampleSize *= 2;
            Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(from)) { b = BitmapFactory.decodeStream(in, null, o); }
            if (b == null) return false;
            float k = Math.min(1, 700f / Math.max(b.getWidth(), b.getHeight()));
            b = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
            File part = new File(getFilesDir(), "part");
            try (OutputStream out = new FileOutputStream(part)) { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
            return part.renameTo(CarArt.file(this));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private boolean copySound(android.net.Uri from) {
        File part = new File(getFilesDir(), "part");
        try (InputStream in = getContentResolver().openInputStream(from); OutputStream out = new FileOutputStream(part)) {
            byte[] b = new byte[16384];
            long all = 0;
            for (int n; (n = in.read(b)) > 0; ) {
                all += n;
                if (all > 5_000_000) return false;
                out.write(b, 0, n);
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return part.renameTo(Welcome.file(this));
    }

    // ---- All apps ----
    private void openApps() {
        showHidden = false;
        FrameLayout s = openSheet("All apps");
        int w = grid.sheet[2];
        toggle(s, w - 550, () -> showHidden ? "Hide extras" : "Show hidden", () -> { showHidden = !showHidden; loadApps(s); });
        toggle(s, w - 326, () -> "Settings", this::openSettings);
        loadApps(s);
    }

    private void toggle(ViewGroup in, int x, java.util.function.Supplier<String> label, Runnable tap) {
        TextView[] t = new TextView[1];
        FrameLayout b = button(in, label.get(), x, 0, 224, 96, () -> { tap.run(); t[0].setText(label.get()); });
        t[0] = text(b, label.get(), 0, 0, 224, 96, 22, bold, p.accent, Gravity.CENTER);
    }

    /** Asked for each time, so new installs appear by themselves. Hold an app to hide it or bring it back. */
    private void loadApps(FrameLayout s) {
        load(s, showHidden, a -> { closeSheet(); if (!go(a.intent())) say("Couldn't open " + a.name); }, a -> {
            Set<String> hidden = Apps.hidden(this);
            boolean hide = hidden.add(a.id);
            if (!hide) hidden.remove(a.id);
            Store.prefs(this).edit().putStringSet("hidden", hidden).apply();
            say(a.name + (hide ? " hidden. Find it under Show hidden" : " is back"));
            loadApps(s);
        });
    }

    private void openPicker(String title, java.util.function.Consumer<Apps.App> chosen) { load(openSheet(title), true, chosen, null); }

    private void load(FrameLayout s, boolean all, java.util.function.Consumer<Apps.App> tap, java.util.function.Consumer<Apps.App> hold) {
        background.execute(() -> {
            List<Apps.App> list = Apps.list(getApplicationContext(), all);
            main.post(() -> { if (sheet == s) showApps(s, list, tap, hold); });
        });
    }

    private void showApps(FrameLayout s, List<Apps.App> list, java.util.function.Consumer<Apps.App> tap, java.util.function.Consumer<Apps.App> hold) {
        View old = s.findViewWithTag("list");
        if (old != null) s.removeView(old);
        int w = grid.sheet[2], columns = w / 170, cw = w / columns;
        GridView g = new GridView(this);
        g.setTag("list");
        g.setNumColumns(columns);
        g.setSelector(new ColorDrawable(Color.TRANSPARENT));
        g.setPadding(0, px(6), 0, px(28));
        g.setClipToPadding(false);
        g.setVerticalFadingEdgeEnabled(true);
        g.setFadingEdgeLength(px(56));
        g.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return list.size(); }
            @Override public Object getItem(int n) { return list.get(n); }
            @Override public long getItemId(int n) { return n; }
            @Override public View getView(int n, View v, ViewGroup parent) {
                Apps.App a = list.get(n);
                FrameLayout cell = new FrameLayout(HomeActivity.this);
                cell.setLayoutParams(new GridView.LayoutParams(px(cw), px(152)));
                FrameLayout b = button(cell, a.name, 0, 0, cw, 152, () -> tap.accept(a));
                if (hold != null) b.setOnLongClickListener(x -> { hold.accept(a); return true; });
                FrameLayout t = a.own == null ? tile(b, (cw - 76) / 2, 18, 76, 0xFF5B7C8D, a.icon) : tile(b, (cw - 76) / 2, 18, 76, 0xFFFFFFFF, R.drawable.ic_apps);
                if (a.own != null) {
                    ((GradientDrawable) t.getBackground()).setColor(0xFFF4F6F7);
                    t.removeAllViews();
                    ImageView i = icon(t, R.drawable.ic_apps, 9, 9, 58, Color.WHITE);
                    i.setImageTintList(null);
                    i.setImageDrawable(a.own);
                }
                text(b, a.name, 6, 103, cw - 12, 28, 23, bold, a.hidden ? p.soft : p.ink, Gravity.CENTER);
                if (a.hidden) b.setAlpha(.5f);
                return cell;
            }
        });
        put(s, g, 0, 98, w, grid.sheet[3] - 98);
    }
}
