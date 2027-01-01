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
    private static final String NO_PAGE = "Press the home button and choose High Home";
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
    private TextView clock, date, source, song, songState, gone, whole, aqi, temp, speed, speedUnit, distance, phoneText, vehicleText, volumeText;
    /** The two lines about the car that change with the time of day and the trip, and the distance: shown on the Vehicle page. */
    private final String[] rowTitle = {"", ""}, rowSub = {"", ""};
    private String trip = "", tripName = "", more = "";
    private boolean rowWarn;
    private float played;
    private TextView askText;
    private View orb;
    private android.speech.tts.TextToSpeech speech;
    private boolean speaks;
    private ImageView prev, play, next, art, muteIcon, appsIcon, gpsIcon, phoneIcon;
    private View bar, phoneDot;
    private TextView carPlayText, carPlayValue;
    private View weatherTile;
    private FrameLayout sheet;
    private String sheetName;
    /** The question whether High Home may be the home screen. In front of everything else, and null when it is not asked. */
    private FrameLayout offer;

    private Media media;
    private Fuel fuel;
    private Weather weather;
    private boolean fuelLog;
    private static final String FACTORY = "Factory apps", HIDE = "Hide apps";
    private boolean visible, fetching, reading, muted, showHidden;
    private long nextWeather, fuelRead, asked;

    // ---- Life ----
    /** The newest home screen. Two were once open at the same time despite singleTask; how is not known. A new one closes the one before. */
    private static HomeActivity open;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Store.prefs(this).edit().remove("ai key").apply(); // 4.9.0 kept one for an AI on the internet.
        if (open != null) open.finishAndRemoveTask();
        open = this;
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
        if (Logic.storageLow(getFilesDir().getUsableSpace())) Toast.makeText(this, "Storage is almost full, so settings may be lost. See Settings", Toast.LENGTH_LONG).show();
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
        if (FACTORY.equals(sheetName)) openFactory();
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
        if (on && FACTORY.equals(sheetName)) main.postDelayed(() -> { if (visible && FACTORY.equals(sheetName)) openFactory(); }, 2500);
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
        if (open == this) open = null;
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
            if (SystemClock.elapsedRealtime() / 1000 % 3 == 0) showMute(); // The knob and the phone change these without telling.
            if (wantLight() != p.light) rebuild();
            showCar();
            if (Install.percent >= 0 || CarPlay.NAME.equals(sheetName) || GET.equals(sheetName) || "Settings".equals(sheetName)) showCarPlay();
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

    private static final int DARK = 0, LIGHT = 1, AUTO = 2;

    /** Dark unless the driver chose light, or light by day only. */
    private boolean wantLight() {
        int look = Store.prefs(this).getInt("look", DARK);
        if (look != AUTO) return look == LIGHT;
        if (!Store.clockSet(this)) return p != null && p.light;
        int hour = java.time.LocalTime.now().getHour();
        return Store.prefs(this).contains("lat") ? Logic.isDay(Store.now(), Store.prefs(this).getFloat("lat", 0), Store.prefs(this).getFloat("lon", 0)) : hour >= 7 && hour < 18;
    }

    private void look(int look) { Store.prefs(this).edit().putInt("look", look).apply(); rebuild(); }

    // ---- Building blocks ----
    private int px(float units) { return Math.round(units * grid.scale); }

    private <V extends View> V put(ViewGroup in, V v, int x, int y, int w, int h) {
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(Math.max(1, px(x + w) - px(x)), Math.max(1, px(y + h) - px(y)));
        l.leftMargin = px(x);
        l.topMargin = px(y);
        in.addView(v, l);
        return v;
    }

    /** A dark card with a hairline edge. */
    private FrameLayout panel(ViewGroup in, int x, int y, int w, int h) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {p.panel, p.panel2});
        g.setCornerRadius(px(22));
        f.setBackground(g);
        f.setClipToOutline(true);
        return put(in, f, x, y, w, h);
    }

    /** The hairline goes on last, over any picture in the card. */
    private void rim(FrameLayout f, int w, int h) {
        GradientDrawable edge = new GradientDrawable();
        edge.setCornerRadius(px(22));
        edge.setStroke(Math.max(1, px(1.5f)), p.edge);
        View v = new View(this);
        v.setBackground(edge);
        put(f, v, 0, 0, w, h);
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
        if ("Settings".equals(open)) openSettings(); else if ("All apps".equals(open)) openApps(); else if (CarPlay.NAME.equals(open)) openCarPlay(); else if (FACTORY.equals(open)) openFactory(); else if (HIDE.equals(open)) openHide();
    }

    private void build() {
        p = new Palette(wantLight());
        sheet = null;
        sheetName = null;
        root = new FrameLayout(this);
        root.setTag("");
        root.setBackgroundColor(p.bg);
        frame.setBackgroundColor(p.light ? Color.BLACK : p.bg);

        // Still pictures only: nothing moves here, so a slow display has little to draw.
        int w = grid.w, h = grid.h, gap = 18, left = 130, all = w - left - gap, top = 72, foot = 84, tiles = 112;
        boolean stack = h > w * .8f; // A tall or square display: the cards go below each other.
        int free = h - top - foot - 3 * gap - (stack ? 2 * tiles + 2 * gap : tiles), hero = stack ? free / 2 : free;
        int one = stack ? all : Math.round(all * .442f), two = stack ? all : all - one - gap, x2 = stack ? left : left + one + gap, y2 = stack ? top + hero + gap : top, y3 = y2 + hero + gap;

        // The line along the top.
        clock = text(root, "", 42, 14, 142, 44, 26, medium, p.ink, Gravity.START);
        line(root, 190, 20, 2, 32);
        date = text(root, "", 214, 14, 260, 44, 24, medium, p.soft, Gravity.START);
        weatherTile = button(root, "Weather", w - 298, 4, 280, 64, this::openWeather);
        aqi = text((ViewGroup) weatherTile, "", 0, 10, 112, 44, 20, bold, p.soft, Gravity.CENTER);
        gpsIcon = icon((ViewGroup) weatherTile, R.drawable.ic_o_map, 132, 19, 26, p.dot);
        temp = text((ViewGroup) weatherTile, "", 172, 10, 92, 44, 25, medium, p.ink, Gravity.END);

        // The rail.
        int rails = h - top - 54;
        dock = panel(root, gap, top, 92, rails);
        View here = new View(this);
        here.setBackgroundColor(p.pill);
        put(dock, here, 0, 0, 92, rails / 6);
        View red = new View(this);
        red.setBackgroundColor(RED);
        put(dock, red, 0, 0, 5, rails / 6);
        rail(0, "Home screen", R.drawable.ic_o_home, p.ink, this::closeSheet);
        appButton(1, Apps.MUSIC, "Music", R.drawable.ic_music);
        appButton(2, Apps.BLUETOOTH, "Phone", R.drawable.ic_o_phone);
        rail(3, "Navigation", R.drawable.ic_o_map, p.soft, this::openMaps);
        appsIcon = (ImageView) rail(4, "All apps", R.drawable.ic_o_apps, p.soft, () -> { if (sheet != null) closeSheet(); else openApps(); }).getChildAt(0);
        rail(5, "Settings", R.drawable.ic_o_gear, p.soft, this::openSettings);
        rim(dock, 92, rails);

        music(panel(root, left, top, one, hero), one, hero);
        mode(panel(root, x2, y2, two, hero), two, hero);

        int across = stack ? 2 : 4, tw = (all - (across - 1) * gap) / across;
        for (int i = 0; i < 4; i++) {
            int n = i;
            Runnable[] tap = {this::openGo, () -> openButton(Apps.BLUETOOTH, "Phone"), this::tapCarPlay, this::openVehicle};
            FrameLayout card = panel(root, left + i % across * (tw + gap), y3 + i / across * (tiles + gap), tw, tiles);
            FrameLayout b = button(card, new String[] {"Go to a place", "Bluetooth phone", "Open CarPlay", "Vehicle"}[i], 0, 0, tw, tiles, () -> tap[n].run());
            icon(b, new int[] {R.drawable.ic_nav, R.drawable.ic_phone, R.drawable.ic_carplay, R.drawable.ic_car}[i], 24, 37, 38, p.ink);
            text(b, new String[] {"Navigation", "Phone", CarPlay.NAME, "Vehicle"}[i], 80, 24, tw - 116, 34, 23, medium, p.ink, Gravity.START);
            TextView sub = text(b, i == 0 ? "Home, work, fuel" : "", i == 1 ? 96 : 80, 58, tw - (i == 1 ? 132 : 116), 28, 18, medium, p.soft, Gravity.START);
            if (i == 1) {
                phoneText = sub;
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                phoneDot = put(b, new View(this), 81, 69, 8, 8);
                phoneDot.setBackground(g);
            } else if (i == 2) carPlayText = sub; else if (i == 3) vehicleText = sub;
            icon(b, R.drawable.ic_go, tw - 36, 45, 22, p.soft);
            if (i == 2) b.setOnLongClickListener(v -> { openCarPlay(); return true; });
            rim(card, tw, tiles);
        }
        foot(w, h, foot);

        frame.removeAllViews();
        frame.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (offer != null) offerHome(); // Still waiting for an answer.
        showCar();
        showWeather();
        showMedia();
        showMute();
        showCarPlay();
    }

    private static final int RED = 0xFFE3202E, ON_ART = 0xFFF4F4F5, SOFT_ON_ART = 0xFFA6A7AB;

    /** A picture that fills a card from the right, at the top or the bottom, cut off where it is too big. */
    private void fill(FrameLayout card, int res, int w, int h, float pw, float ph, boolean bottom) {
        float k = Math.max(w / pw, h / ph);
        int iw = Math.round(pw * k), ih = Math.round(ph * k);
        picture(card, res, w - iw, bottom ? h - ih : 0, iw, ih, ImageView.ScaleType.FIT_XY);
    }

    private void music(FrameLayout card, int w, int h) {
        fill(card, R.drawable.card_music, w, h, 632, 500, false);
        FrameLayout now = button(card, "Open the music app", 0, 0, w, h - 160, this::openPlayer);
        int y = Math.max(20, (h - 160 - 132) / 2);
        FrameLayout cover = tile(now, 30, y + 4, 84, 0xFF0B0B0C, R.drawable.ic_slashes);
        art = (ImageView) cover.getChildAt(0);
        source = text(now, "", 136, y, w - 160, 30, 20, medium, ON_ART, Gravity.START);
        song = text(now, "", 136, y + 46, w - 160, 42, 29, bold, ON_ART, Gravity.START);
        songState = text(now, "", 136, y + 92, w - 160, 32, 21, medium, SOFT_ON_ART, Gravity.START);
        float s = grid.scale;
        bar = put(card, new View(this) {
            @Override protected void onDraw(android.graphics.Canvas c) {
                android.graphics.Paint a = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                float end = getWidth() - 8 * s, mid = getHeight() / 2f, at = 8 * s + (end - 8 * s) * Math.max(0, played);
                a.setColor(0x40FFFFFF);
                c.drawRoundRect(new android.graphics.RectF(8 * s, mid - 2 * s, end, mid + 2 * s), 2 * s, 2 * s, a);
                if (played < 0) return;
                a.setColor(ON_ART);
                c.drawRoundRect(new android.graphics.RectF(8 * s, mid - 2 * s, at, mid + 2 * s), 2 * s, 2 * s, a);
                c.drawCircle(at, mid, 6.5f * s, a);
            }
        }, 22, h - 160, w - 44, 24);
        gone = text(card, "", 30, h - 134, 90, 26, 17, medium, SOFT_ON_ART, Gravity.START);
        whole = text(card, "", w - 120, h - 134, 90, 26, 17, medium, SOFT_ON_ART, Gravity.END);
        int step = (w - 24) / 5, y0 = h - 104;
        media(card, 0, step, y0, Apps.THIRD, fuelLog ? "Fuel log" : "Radio", fuelLog ? R.drawable.ic_pump : R.drawable.ic_radio);
        prev = icon(button(card, "Previous song", 12 + step, y0, step, 92, () -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)), R.drawable.ic_first, (step - 32) / 2, 30, 32, ON_ART);
        FrameLayout b = button(card, "Play or pause", 12 + 2 * step, y0, step, 92, () -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xFF2A2B2F);
        put(b, new View(this), (step - 72) / 2, 10, 72, 72).setBackground(g);
        play = icon(b, R.drawable.ic_play, (step - 34) / 2, 29, 34, ON_ART);
        next = icon(button(card, "Next song", 12 + 3 * step, y0, step, 92, () -> key(KeyEvent.KEYCODE_MEDIA_NEXT)), R.drawable.ic_last, (step - 32) / 2, 30, 32, ON_ART);
        media(card, 4, step, y0, Apps.VIDEOS, "Videos", R.drawable.ic_video);
        rim(card, w, h);
    }

    /** Radio and videos, at the ends of the music buttons. Hold one to point it at another app. */
    private void media(FrameLayout card, int n, int step, int y, int slot, String name, int icon) {
        FrameLayout b = button(card, name, 12 + n * step, y, step, 92, () -> openButton(slot, name));
        icon(b, icon, (step - 30) / 2, 31, 30, SOFT_ON_ART);
        b.setOnLongClickListener(v -> { chooseButton(slot, name); return true; });
    }

    private void mode(FrameLayout card, int w, int h) {
        int shape = Store.prefs(this).getInt("car shape", CarArt.SPORT), y = Math.max(16, h / 2 - 118);
        fill(card, shape == CarArt.SPORT ? R.drawable.card_car : R.drawable.card_stripe, w, h, 801, 514, true);
        if (shape != CarArt.SPORT) { int cw = w * 54 / 100, ch = Math.min(h - 40, cw * 73 / 100); car(card, shape, Store.prefs(this).getInt("car colour", 0), w - cw - 16, h - ch - 14, cw, ch); }
        button(card, "Choose your car", w / 2, 0, w - w / 2, h, this::openCar);
        text(card, "Drive Mode", 34, y, 220, 32, 22, medium, SOFT_ON_ART, Gravity.START);
        picture(card, R.drawable.sportline, 31, y + 40, 206, 51, ImageView.ScaleType.FIT_XY);
        FrameLayout b = button(card, "Change Mode", 34, y + 138, 188, 60, this::openMode);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(24));
        g.setStroke(Math.max(1, px(1.5f)), 0x80FFFFFF);
        put(b, new View(this), 0, 6, 188, 48).setBackground(g);
        text(b, "Change Mode", 22, 6, 132, 48, 19, medium, ON_ART, Gravity.START);
        icon(b, R.drawable.ic_go, 156, 21, 18, ON_ART);
        rim(card, w, h);
    }

    /** The curved strip along the bottom: sound, voice and speed. This display can't reach the car's air conditioning. */
    private void foot(int w, int h, int high) {
        float s = grid.scale;
        put(root, new View(this) {
            @Override protected void onDraw(android.graphics.Canvas c) {
                c.scale(s, s);
                android.graphics.Path a = new android.graphics.Path();
                a.moveTo(112, high);
                a.cubicTo(150, high - 4, 150, 2, 204, 2);
                a.lineTo(w - 104, 2);
                a.cubicTo(w - 54, 2, w - 54, high - 4, w - 14, high);
                android.graphics.Paint q = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                q.setColor(p.panel2);
                c.drawPath(a, q);
                q.setStyle(android.graphics.Paint.Style.STROKE);
                q.setStrokeWidth(1.5f);
                q.setColor(p.edge);
                c.drawPath(a, q);
            }
        }, 0, h - high, w, high);
        View grip = new View(this);
        grip.setBackgroundColor(p.dot);
        put(root, grip, (left(w) + right(w)) / 2 - 28, h - high, 56, 3);
        int y = h - high + 6, tall = high - 8, l = left(w), r = right(w), all = r - l, a = l + 74, c = Math.min(214, all / 5), m = a + c, e = r - 74, n = e - c;
        muteIcon = icon(button(root, "Mute", l, y, 74, tall, this::mute), R.drawable.ic_sound, 21, 22, 32, p.soft);
        icon(button(root, "Quieter", a, y, c / 3, tall, () -> louder(false)), R.drawable.ic_minus, (c / 3 - 24) / 2, 26, 24, p.soft);
        volumeText = text(button(root, "Equaliser", a + c / 3, y, c - 2 * (c / 3), tall, this::openSound), "", 0, 0, c - 2 * (c / 3), tall, 25, medium, p.ink, Gravity.CENTER);
        icon(button(root, "Louder", m - c / 3, y, c / 3, tall, () -> louder(true)), R.drawable.ic_plus, (c / 3 - 24) / 2, 26, 24, p.soft);
        FrameLayout ask = button(root, IDLE, m, y, n - m, tall, this::tapAsk);
        orb = tile(ask, 18, 14, 48, 0xFF33343A, R.drawable.ic_mic);
        ((GradientDrawable) orb.getBackground()).setCornerRadius(px(24));
        askText = text(ask, IDLE, 80, 0, n - m - 86, tall, 21, medium, p.soft, Gravity.START);
        FrameLayout go = button(root, "Speed", n, y, c, tall, this::openVehicle);
        speed = text(go, "", 10, 0, c / 2 - 6, tall, 34, medium, p.ink, Gravity.END);
        speedUnit = text(go, "", c / 2 + 12, 3, c / 2 - 16, tall, 19, medium, p.soft, Gravity.START);
        icon(button(root, "Change light", e, y, 74, tall, () -> look(p.light ? DARK : LIGHT)), p.light ? R.drawable.ic_moon : R.drawable.ic_sun, 21, 22, 32, p.soft);
        for (int x : new int[] {a, m, n, e}) line(root, x, y + 18, 2, tall - 36);
    }

    private static int left(int w) { return 206; }
    private static int right(int w) { return w - 106; }

    /** The display's own equaliser: only the maker's app reaches its sound chip. */
    private void openSound() {
        Intent own = getPackageManager().getLaunchIntentForPackage("com.hcn.autoeq");
        if ((own == null || !go(own)) && !go(new Intent("android.media.action.DISPLAY_AUDIO_EFFECT_CONTROL_PANEL"))) say("No equaliser on this display");
    }

    private void louder(boolean up) {
        if (muted) { mute(); return; }
        getSystemService(AudioManager.class).adjustStreamVolume(AudioManager.STREAM_MUSIC, up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        showMute();
    }

    private FrameLayout rail(int n, String name, int icon, int colour, Runnable tap) {
        int step = (grid.h - 126) / 6;
        FrameLayout b = button(dock, name, 0, n * step, 92, step, tap);
        icon(b, icon, 29, (step - 34) / 2, 34, colour);
        return b;
    }

    private ImageView picture(ViewGroup in, int res, int x, int y, int w, int h, ImageView.ScaleType fit) {
        ImageView i = new ImageView(this);
        i.setScaleType(fit);
        i.setImageResource(res);
        return put(in, i, x, y, w, h);
    }

    private void car(ViewGroup in, int shape, int colour, int x, int y, int w, int h) {
        if (shape == CarArt.SPORT) { FrameLayout f = put(in, new FrameLayout(this), x, y, w, h); fill(f, R.drawable.card_car, w, h, 801, 514, true); return; }
        if (shape == CarArt.PHOTO) { picture(in, R.drawable.exter, x, y, w, h, ImageView.ScaleType.FIT_CENTER); return; }
        CarArt art = shape < 0 ? CarArt.chosen(this) : new CarArt(shape, colour, null);
        float k = Math.min(w / 236f, h / 118f), dx = (w - 236 * k) / 2, dy = h - 118 * k, s = grid.scale;
        put(in, new View(this) {
            @Override protected void onDraw(android.graphics.Canvas c) { c.scale(s, s); c.translate(dx, dy); c.scale(k, k); art.draw(c, 0, 0, 255); }
        }, x, y, w, h);
    }

    /** One of the four buttons the driver can point at any app: hold it to change. */
    private void appButton(int n, int slot, String name, int icon) {
        String chosen = Store.prefs(this).getString("button " + slot, null), label = name;
        if (chosen != null && chosen.equals(Apps.button(this, slot))) {
            try {
                android.content.pm.ActivityInfo a = getPackageManager().getActivityInfo(ComponentName.unflattenFromString(chosen), 0);
                label = a.loadLabel(getPackageManager()).toString();
                int sign = Apps.sign(label, a.packageName);
                if (sign != 0) icon = sign;
            } catch (PackageManager.NameNotFoundException e) { /* Removed since: the usual app takes over. */ }
        }
        FrameLayout b = rail(n, label, icon, p.soft, () -> openButton(slot, name));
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
        set(speed, v < 0 ? "--" : String.valueOf(Math.round(v)));
        set(speedUnit, v < 0 ? "no GPS" : Logic.speedUnit());
        speed.setTextColor(over ? p.warn : p.ink);
        speedUnit.setTextColor(over ? p.warn : p.soft);
        tint(gpsIcon, v < 0 ? p.dot : p.ink);
        rowWarn = false;
        showProgress();
        boolean set = Store.clockSet(this);
        java.time.ZonedDateTime now = java.time.Instant.ofEpochMilli(Store.now()).atZone(java.time.ZoneId.systemDefault());
        set(clock, set ? now.format(java.time.format.DateTimeFormatter.ofPattern(Logic.h24 ? "HH:mm" : "h:mm a", Locale.ROOT)) : "--:--");
        set(date, set ? now.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)) : "Setting the time");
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
            more = !known ? "Tap to add a refuel" : t.mode != Logic.Trip.READY ? tripKm + " trip, " + minutes : service ? Math.abs(Math.round(Logic.dist(left))) + " " + Logic.distUnit() + (left < 0 ? " service late" : " to service") : "";
        } else {
            long midnight = now.toLocalDate().atStartOfDay(now.getZone()).toInstant().toEpochMilli();
            Logic.DriveLog log = DriveService.log(this);
            String week = Math.round(Logic.dist(log.since(midnight - 6 * 86400000L))) + " " + Logic.distUnit() + " this week";
            if (t.mode != Logic.Trip.READY) { figure(1, "This trip", figure(Logic.dist(t.km), 1), Logic.distUnit(), false); more = minutes + ", " + week; }
            else { figure(1, "Today", String.valueOf(Math.round(Logic.dist(log.since(midnight)))), Logic.distUnit(), false); more = week; }
        }

        long timer = Store.prefs(this).getLong("parked", 0);
        if (drive && timer != 0) { Store.prefs(this).edit().remove("parked").apply(); timer = 0; }
        if (drive) {
            row(0, "Fuel station", "Nearest on the map", false);
            row(1, "Parking", "Nearest on the map", false);
            return;
        }
        if (timer != 0) {
            long gone = Store.now() - timer;
            row(0, gone < 0 ? "Parked" : "Parked " + Logic.timer(gone), "Tap to stop", false);
        } else if (t.mode == Logic.Trip.PARKED || !fuelLog) {
            row(0, "Parking timer", "Tap to start", false);
        } else {
            long zone = TimeZone.getDefault().getOffset(Store.now());
            String ago = fuel.has("last_fill") && Store.clockSet(this) ? Logic.ago(Store.now() + zone, fuel.time("last_fill") + zone) : "";
            row(0, "Log fuel", ago.isEmpty() ? "Add a refuel" : "Last filled " + ago, false);
        }
        String service = fuel.text("service_status"), paper = fuel.text("doc_status");
        if (!fuelLog) {
            row(1, "Fuel station", "Nearest on the map", false);
        } else if (!paper.isEmpty() && (!paper.equals("OK") || service.isEmpty() || service.equals("OK"))) {
            row(1, fuel.text("doc_title"), Logic.expiry((long) fuel.num("doc_days_left")), !paper.equals("OK"));
        } else if (!service.isEmpty()) {
            row(1, fuel.text("service_title"), service.equals("OVERDUE") ? "Overdue" : service.equals("DUE_SOON") ? "Due soon" : "Not due yet", !service.equals("OK"));
        } else {
            row(1, "Papers", "Add the dates in Fuel log", false);
        }
    }

    private void figure(int n, String name, String value, String of, boolean warn) {
        tripName = name;
        trip = of.isEmpty() ? value : value + " " + of;
        rowWarn |= warn;
    }

    private void row(int n, String title, String sub, boolean warn) {
        rowTitle[n] = title;
        rowSub[n] = sub;
        if (n == 0) return; // The second line comes last, so everything is known now.
        boolean parked = rowTitle[0].startsWith("Parked");
        set(vehicleText, warn ? title : parked && !rowWarn ? rowTitle[0] : tripName + " " + trip);
        vehicleText.setTextColor(warn || rowWarn ? p.warn : p.soft);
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

    /** The weather in a few words, and whether it is a warning. */
    private String sky = "Weather not known yet";

    private void showWeather() {
        if (root == null) return;
        Weather w = weather;
        long age = w == null ? Long.MAX_VALUE : Math.max(0, Store.now() - w.at);
        // Until the clock is set, the age is unknown, so an old reading is not passed off as a new one.
        if (w == null || age > 2 * 3600000L || !Store.clockSet(this)) w = null;
        boolean known = w != null && w.aqi > 0, alert = w != null && w.sky.alert != null && age < 3600000L;
        int band = known ? Logic.band(w.aqi, w.india ? Logic.AQI_TOP : Logic.US_TOP) : 0;
        set(aqi, alert ? w.sky.alert : known ? "AQI " + w.aqi : "");
        aqi.setTextColor(alert ? p.warn : known && !p.light && band < 4 ? Logic.AQI_COLOUR[band] : p.ink);
        set(temp, w == null ? "--\u00b0" : Logic.deg(w.temp));
        sky = w == null ? "Weather not known yet" : Logic.deg(w.temp) + ", " + w.sky.text;
        weatherTile.setContentDescription((known ? "Air quality " + w.aqi + ", " + (w.india ? Logic.AQI_WORD : Logic.US_WORD)[band] : "Air quality not known") + ". " + sky);
    }

    private static String minutes(long ms) { return ms / 60000 + ":" + String.format(Locale.ROOT, "%02d", ms / 1000 % 60); }

    private void showProgress() {
        MediaController m = media.allowed ? media.current() : null;
        long all = Media.length(m), at = Math.min(Media.at(m), all);
        float now = all > 0 && at >= 0 ? at / (float) all : -1;
        set(gone, now < 0 ? "" : minutes(at));
        set(whole, now < 0 ? "" : minutes(all));
        if (now == played) return;
        played = now;
        bar.invalidate();
    }

    private void showMedia() {
        if (root == null) return;
        MediaController m = media.allowed ? media.current() : null;
        boolean on = m != null ? Media.playing(m) : !media.allowed && getSystemService(AudioManager.class).isMusicActive();
        if (!media.allowed) {
            set(source, "Music");
            set(song, "Show song names");
            set(songState, "Tap to allow");
        } else if (m == null) {
            set(source, "Music");
            set(song, "Nothing playing");
            set(songState, media.lastApp().isEmpty() ? "Play music in any app" : "Play opens " + Apps.name(this, media.lastApp()));
        } else {
            String title = Media.title(m), app = Apps.name(this, m.getPackageName());
            set(song, title == null ? app : title);
set(source, muted ? app + ", muted" : app);
            String by = Media.artist(m);
            set(songState, by != null ? by : on ? "Playing" : "Paused");
        }
        Bitmap cover = Media.cover(m);
        FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) art.getLayoutParams();
        int full = px(84), inset = cover != null ? 0 : px(18);
        l.width = l.height = full - 2 * inset;
        l.leftMargin = l.topMargin = inset;
        art.setLayoutParams(l);
        art.setImageTintList(cover != null ? null : ColorStateList.valueOf(RED));
        if (cover != null) art.setImageBitmap(cover); else art.setImageResource(R.drawable.ic_slashes);
        showProgress();
        play.setImageResource(on && !muted ? R.drawable.ic_pause : R.drawable.ic_play);
        tint(prev, !media.allowed || Media.can(m, PlaybackState.ACTION_SKIP_TO_PREVIOUS) ? ON_ART : 0xFF66676B);
        tint(next, !media.allowed || Media.can(m, PlaybackState.ACTION_SKIP_TO_NEXT) ? ON_ART : 0xFF66676B);
    }

    private void showMute() {
        if (root == null) return;
        ((View) muteIcon.getParent()).setContentDescription(muted ? "Unmute" : "Mute");
        muteIcon.setImageResource(muted ? R.drawable.ic_muted : R.drawable.ic_sound);
        set(volumeText, muted ? "Muted" : String.valueOf(getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_MUSIC)));
        tint(muteIcon, muted ? p.warn : p.soft);
        boolean phone = phoneOn();
        set(phoneText, phone ? "Connected" : "Not connected");
        ((GradientDrawable) phoneDot.getBackground()).setColor(phone ? 0xFF7ED957 : p.dot);
    }

    /** Whether a phone is on this display's own Bluetooth. 11 and 16 are Android's numbers for a car display's music and calls. */
    private boolean phoneOn() {
        try {
            android.bluetooth.BluetoothAdapter b = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
            if (b != null) for (int kind : new int[] {11, 16, 1, 2}) if (b.getProfileConnectionState(kind) == 2) return true;
        } catch (RuntimeException e) { /* Not allowed to know. */ }
        return false;
    }

    // ---- Voice: tap, speak, done ----
    private static final String IDLE = "Tap to talk";

    private void tapAsk() {
        if (Ears.on) { Ears.stop(); quiet(IDLE); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, MIC); return; }
        if (!Voice.ready(this)) { getVoice(); return; }
        if (speech == null) speech = new android.speech.tts.TextToSpeech(getApplicationContext(), ok -> { if (ok == 0 && speech != null) speaks = speech.setLanguage(new Locale("en", "IN")) >= 0; });
        else speech.stop();
        if (!muted) getSystemService(AudioManager.class).requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT); // Music waits meanwhile.
        set(askText, "Getting ready");
        background.execute(() -> {
            List<String> names = new java.util.ArrayList<>(java.util.Arrays.asList("Music", "Radio", "Videos", "Phone", "Maps"));
            for (Apps.App a : Apps.list(getApplicationContext(), true)) names.add(a.name);
            main.post(() -> { if (visible) Ears.listen(this, names, new Ears.Heard() {
                @Override public void hearing(float loud) {
                    set(askText, "Listening");
                    orb.setScaleX(1 + loud * .22f);
                    orb.setScaleY(1 + loud * .22f);
                }
                @Override public void done(String words) {
                    quiet(IDLE);
                    if (words == null) answer("I can't use the microphone"); else if (words.isEmpty()) answer("Didn't catch that, try again"); else {
                        Orders.Order o = Orders.read(words, names);
                        if (o.what.equals("unknown") && Needle.here(HomeActivity.this)) askNeedle(words); else obey(o);
                    }
                }
            }); else quiet(IDLE); });
        });
    }

    private boolean voiceOffered;

    /** The first tap says what it costs, as it may use the phone's data. The second fetches it. */
    private void getVoice() {
        if (Voice.percent >= 0) return;
        if (!voiceOffered) {
            voiceOffered = true;
            say("Voice control needs one " + Voice.left(this) / 1000000 + " MB download. Tap the microphone again to get it");
            return;
        }
        Voice.get(this, () -> {
            set(askText, Voice.percent >= 0 ? "Loading " + Voice.percent + "%" : IDLE);
            if (Voice.percent < 0 && visible) say(Voice.ready(this) ? "Voice control is ready. Tap the microphone and speak" : "Couldn't download it. Check the internet, the date and the free space");
        });
    }

    private void quiet(String show) {
        set(askText, show);
        orb.setScaleX(1);
        orb.setScaleY(1);
        if (!muted) getSystemService(AudioManager.class).abandonAudioFocus(focus);
    }

    private static final String MEANT = "Did you mean?";

    /** Needle is often wrong, so it only ever asks. Nothing happens without a tap on Yes. */
    private void askNeedle(String words) {
        int mine = ++needleTurn;
        set(askText, "Thinking");
        new Thread(() -> { // Its own, as it takes seconds and must not hold up the rest.
            Orders.Order o = Needle.guess(this, words);
            main.post(() -> {
                if (mine != needleTurn || !visible || Ears.on) return;
                if (o == null) { obey(new Orders.Order("unknown", "")); return; }
                set(askText, IDLE);
                showMeant(o);
                if (speaks && !muted) speech.speak("Did you mean: " + Needle.question(o), android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "n");
            });
        }).start();
    }

    private void showMeant(Orders.Order o) {
        FrameLayout s = openSheet(MEANT);
        settingY = 98;
        setting(s, Needle.question(o), "Do this now", "Yes", () -> { closeSheet(); obey(o); });
        setting(s, "Something else", "Nothing happens", "No", this::closeSheet);
        main.postDelayed(() -> { if (sheet == s) closeSheet(); }, 12000);
    }

    /** Counts the sentences, so a late guess at an earlier one is dropped. */
    private int needleTurn;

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
                showMute();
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
            case "weather": answer(sky); break;
            case "air": answer(weather == null || weather.aqi <= 0 ? "Air quality isn't known yet" : "Air quality is " + weather.aqi); break;
            case "time": answer("It's " + clock.getText()); break;
            case "speed": answer(DriveService.kmh < 0 ? "No GPS signal yet" : speed.getText() + " " + Logic.speedUnit()); break;
            case "trip": answer(trip + ", " + tripName.toLowerCase(Locale.ROOT)); break;
            case "dark": case "light":
                look(o.what.equals("light") ? LIGHT : DARK);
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
            "\u201cGhar le chalo\u201d, \u201cGaana badlo\u201d, \u201cAwaaz kam karo\u201d, \u201cPetrol pump kahan hai\u201d",
            "\u201cTake me home\u201d, \u201cTake me to work\u201d, \u201cNavigate to\u201d and a place",
            "\u201cFind a petrol pump\u201d, \u201cFind parking\u201d, \u201cStart the parking timer\u201d",
            "\u201cPlay music\u201d, \u201cPause\u201d, \u201cNext song\u201d, \u201cVolume up\u201d, \u201cMute\u201d",
            "\u201cOpen CarPlay\u201d, \u201cOpen radio\u201d, or open and any app\u2019s name",
            "\u201cHow is the weather?\u201d, \u201cWhat time is it?\u201d, \u201cHow far have I driven?\u201d",
            "\u201cDark mode\u201d, \u201cLight mode\u201d, \u201cSettings\u201d, \u201cCancel\u201d",
            "Say it your own way, in Hindi, English or both. After one download it works without internet, and your voice never leaves this display.");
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
        if (GET.equals(sheetName)) for (int i = 0; i < Get.ALL.length; i++) if (getValues[i] != null) set(getValues[i], getValue(Get.ALL[i][Get.PKG]));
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

    private static final String GET = "Get apps";
    private final TextView[] getValues = new TextView[Get.ALL.length];

    private String getValue(String pkg) {
        return Install.percent(pkg) >= 0 ? Install.percent + "%" : Apps.installed(this, pkg) ? "Open" : Install.running(this, pkg) ? "Installing" : "Install";
    }

    private void openGet() {
        FrameLayout s = openSheet(GET);
        settingY = 98;
        for (int i = 0; i < Get.ALL.length; i++) {
            String[] a = Get.ALL[i];
            String pkg = a[Get.PKG];
            getValues[i] = setting(s, a[Get.NAME], a[Get.ABOUT], getValue(pkg), () -> {
                if (Apps.installed(this, pkg)) {
                    Intent open = getPackageManager().getLaunchIntentForPackage(pkg);
                    if (open == null || !go(open)) say(a[Get.NAME] + " didn't open");
                } else if (Install.percent >= 0) say("Wait for the other download first");
                else Install.start(this, pkg, a[Get.FILE], Integer.parseInt(a[Get.SIZE]), a[Get.SHA256]);
            });
        }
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
    private void goTo(String name) {
        String to = Store.prefs(this).getString("place " + name, null);
        if (to == null) choosePlace(name); else map(Apps.directions(this, to), to);
    }

    private void openGo() {
        FrameLayout s = openSheet("Navigation");
        settingY = 98;
        for (String name : new String[] {"Home", "Work"}) {
            boolean known = Store.prefs(this).contains("place " + name);
            View row = (View) setting(s, name, known ? "Hold to change the place" : "Not chosen yet", known ? "Go" : "Choose", () -> goTo(name)).getParent();
            row.setOnLongClickListener(v -> { choosePlace(name); return true; });
        }
        setting(s, "Fuel station", "Nearest on the map", "Find", () -> nearby("fuel station"));
        setting(s, "Parking", "Nearest on the map", "Find", () -> nearby("parking"));
        setting(s, "Map", "Opens your maps app", "Open", this::openMaps);
    }

    private void openVehicle() {
        FrameLayout s = openSheet("Vehicle");
        settingY = 98;
        setting(s, tripName, more.isEmpty() ? "Measured by GPS" : more, trip, () -> { if (fuelLog) openFuel(null); else openVehicle(); });
        for (int i = 0; i < 2; i++) { int n = i; setting(s, rowTitle[i], rowSub[i], "Open", () -> { tapRow(n); if ("Vehicle".equals(sheetName)) openVehicle(); }); }
        setting(s, "Your car", "The picture on the home screen", "Change", this::openCar);
        setting(s, FACTORY, "Quit or turn off the ones you don't need", "Open", this::openFactory);
    }

    /** Changes how the screen looks. It can't change how the car drives, and says so. */
    private void openMode() {
        FrameLayout s = openSheet("Change Mode");
        int look = Store.prefs(this).getInt("look", DARK);
        settingY = 98;
        setting(s, "Sportline", "Always dark", look == DARK ? "On" : "Choose", () -> { look(DARK); closeSheet(); });
        setting(s, "Sportline Light", "Easier to read in strong sun", look == LIGHT ? "On" : "Choose", () -> { look(LIGHT); closeSheet(); });
        setting(s, "Automatic", "Light by day, dark by night", look == AUTO ? "On" : "Choose", () -> { look(AUTO); closeSheet(); });
        text(s, "This changes the screen only, not the engine or gearbox.", 32, 440, grid.sheet[2] - 64, 40, 22, medium, p.soft, Gravity.START);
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
        clock.setVisibility(View.GONE); // The page would cut it in half.
        return sheet;
    }

    private void closeSheet() {
        if (sheet == null) return;
        FrameLayout s = sheet;
        Store.prefs(this).edit().putBoolean("set up", true).apply(); // Settings is the first page until then, so it has been seen.
        sheet = null;
        sheetName = null;
        s.animate().alpha(0).translationY(px(40)).setDuration(200).withLayer().withEndAction(() -> { if (s.getParent() != null) ((ViewGroup) s.getParent()).removeView(s); });
        appsIcon.setImageResource(R.drawable.ic_o_apps);
        clock.setVisibility(View.VISIBLE);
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

    // ---- The question whether High Home may be the home screen ----
    private void offerHome() {
        if (offer != null) frame.removeView(offer);
        offer = new FrameLayout(this);
        offer.setBackgroundColor(0xB3000000);
        offer.setClickable(true); // Nothing behind it can be tapped.
        frame.addView(offer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        int all = Math.round((frame.getWidth() - frame.getPaddingLeft() - frame.getPaddingRight()) / grid.scale), high = Math.round((frame.getHeight() - frame.getPaddingTop() - frame.getPaddingBottom()) / grid.scale);
        int w = 800, h = 376, way = Home.way(this);
        FrameLayout card = panel(offer, (all - w) / 2, (high - h) / 2, w, h);
        text(card, "Make High Home your home screen?", 40, 32, w - 80, 60, 40, figures, p.ink, Gravity.START);
        text(card, "It then opens by itself when the display starts.", 40, 104, w - 80, 34, 26, medium, p.soft, Gravity.START);
        text(card, "Your old home screen stays on the display.", 40, 142, w - 80, 34, 26, medium, p.soft, Gravity.START);
        text(card, way == Home.QUESTION ? "Next, tap High Home, then Set as default." : way == Home.LIST ? "Next, tap High Home, then Always." : "Next, choose High Home in the settings.", 40, 196, w - 80, 36, 28, bold, p.accent, Gravity.START);
        FrameLayout yes = solid(card, 40, 260, 460, 84, p.accent), no = solid(card, 516, 260, w - 556, 84, p.line);
        text(button(yes, "Yes, use High Home", 0, 0, 460, 84, () -> {
            closeOffer();
            asked = SystemClock.elapsedRealtime();
            if (!Home.ask(this, HOME)) say(NO_PAGE);
        }), "Yes, use High Home", 0, 0, 460, 84, 32, bold, p.bg, Gravity.CENTER);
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
        setting(list, "Home screen", "Open High Home when the display starts", isHome ? "On" : "Choose", () -> { if (!isHome) offerHome(); else if (!Home.page(this)) say(NO_PAGE); });
        setting(list, CarPlay.NAME, "Maps, music and calls from your iPhone", CarPlay.open(this) != null ? "Ready" : "Set up", this::openCarPlay);
        setting(list, "Get apps", "EinkBro browser, NewPipe, Metrolist and more", "Open", this::openGet);
        int shape = Store.prefs(this).getInt("car shape", CarArt.SPORT);
        setting(list, "Your car", "Shape and colour, or your own picture", shape == CarArt.SPORT ? "Sportline" : shape == CarArt.PHOTO ? "Exter" : shape < 0 ? "Your picture" : CarArt.COLOUR[Store.prefs(this).getInt("car colour", 0)] + " " + CarArt.SHAPE[shape].toLowerCase(Locale.ROOT).replace("suv", "SUV"), this::openCar);
        setting(list, FACTORY, "Quit or turn off the ones you don't need", "Open", this::openFactory);
        setting(list, HIDE, "Keep apps you never open out of All apps", Apps.hidden(this).size() + " hidden", this::openHide);
        long free = getFilesDir().getUsableSpace();
        setting(list, "Storage", Logic.storageLow(free) ? "Almost full: apps crash and settings are lost" : "Apps crash and settings are lost when it is full", Logic.storage(free), () -> {
            if (!go(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) && !go(new Intent(Settings.ACTION_SETTINGS))) say("Open Storage in Android's settings");
        });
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
        setting(list, "Sound", "Opens this display's own equaliser", "Open", this::openSound);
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
        int w = grid.sheet[2], h = grid.sheet[3], shape = Store.prefs(this).getInt("car shape", CarArt.SPORT), colour = Store.prefs(this).getInt("car colour", 0), third = w / 5;
        boolean own = shape == -1;
        FrameLayout s = openSheet("Your car");
        for (int i = 0; i < 5; i++) {
            int n = i == 0 ? CarArt.SPORT : i == 1 ? CarArt.PHOTO : i - 2;
            String name = i == 0 ? "Sportline" : i == 1 ? "Exter" : CarArt.SHAPE[n];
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

    /** Android lets no app turn off others by itself: each one opens Android's own question or page. */
    private void openFactory() {
        ScrollView old = sheet == null || !FACTORY.equals(sheetName) ? null : sheet.findViewWithTag("list");
        int at = old == null ? 0 : old.getScrollY();
        FrameLayout s = openSheet(FACTORY), list = new FrameLayout(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setTag("list");
        scroll.addView(list);
        settingY = 0;
        setting(list, "Quit them all now", "Closes them until something starts them again", "Quit", () -> {
            Apps.quit(this);
            say("Closed what was running in the background");
        });
        factory(list, "Safe to turn off", a -> a.safe, false);
        factory(list, "Your choice", a -> !a.safe, false);
        factory(list, "Turned off", a -> true, true);
        heading(list, "Leave these on");
        setting(list, "Needed apps", "Radio, camera, steering buttons and Android itself", "See why", this::openNeeded);
        setting(list, HIDE, "For apps that must stay on but you never open", "Choose", this::openHide);
        list.setMinimumHeight(px(settingY));
        put(s, scroll, 0, 98, grid.sheet[2], grid.sheet[3] - 98);
        if (at > 0) scroll.post(() -> scroll.scrollTo(0, at));
    }

    private void factory(FrameLayout list, String title, java.util.function.Predicate<Factory.App> which, boolean off) {
        boolean first = true;
        for (Factory.App a : Factory.ALL) {
            int state = Apps.state(this, a.pkg);
            if (state == Apps.GONE || off != (state == Apps.OFF) || !which.test(a)) continue;
            if (first) heading(list, title);
            first = false;
            String use = off ? null : Apps.use(this, a.pkg);
            boolean remove = state == Apps.REMOVE;
            setting(list, a.name, use != null ? use : a.why, off ? "Turn on" : remove ? "Remove" : "Turn off", () -> {
                if (!go(new Intent(remove ? Intent.ACTION_DELETE : Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", a.pkg, null)))) say("This display didn't open that page");
                else if (!remove) Toast.makeText(this, off ? "Tap Enable, then go back" : "Tap Disable, then go back. If it is grey, this display doesn't allow it", Toast.LENGTH_LONG).show();
            });
        }
    }

    private void heading(FrameLayout in, String title) {
        text(in, title, 32, settingY + 26, grid.sheet[2] - 64, 32, 24, bold, p.accent, Gravity.START);
        line(in, 0, settingY + 70, grid.sheet[2], 2);
        settingY += 72;
    }

    private void openNeeded() {
        FrameLayout s = openSheet("Needed apps");
        background.execute(() -> {
            StringBuilder all = new StringBuilder();
            for (java.util.Map.Entry<String, Set<String>> e : Apps.needed(getApplicationContext()).entrySet()) all.append(e.getKey()).append(":\n").append(TextUtils.join(", ", e.getValue())).append("\n\n");
            main.post(() -> {
                if (sheet != s) return;
                ScrollView scroll = new ScrollView(this);
                FrameLayout page = new FrameLayout(this);
                TextView t = text(page, all.toString().trim(), 32, 16, grid.sheet[2] - 64, 100, 24, medium, p.ink, Gravity.START);
                t.setSingleLine(false);
                t.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
                page.setPadding(0, 0, 0, px(32));
                scroll.addView(page);
                put(s, scroll, 0, 98, grid.sheet[2], grid.sheet[3] - 98);
            });
        });
    }

    /** Every app, the hidden ones pale. A tap hides one or brings it back, and the list stays where it is. */
    private void openHide() {
        FrameLayout s = openSheet(HIDE);
        load(s, true, a -> {
            hide(a);
            a.hidden = !a.hidden;
            GridView g = s.findViewWithTag("list");
            ((BaseAdapter) g.getAdapter()).notifyDataSetChanged();
        }, null);
    }

    private void hide(Apps.App a) {
        Set<String> hidden = Apps.hidden(this);
        boolean hide = hidden.add(a.id);
        if (!hide) hidden.remove(a.id);
        boolean saved = Store.prefs(this).edit().putStringSet("hidden", hidden).commit(); // Waits, to know whether it worked.
        say(saved ? a.name + (hide ? " hidden" : " is back") : "Could not be saved. See Storage in Settings");
    }

    private void openAbout() {
        words(openSheet("About and privacy"),
            "No account, no ads and no tracking. Your trips, places and settings stay on this display.",
            "Needle guesses unclear sentences on this display and asks first.",
            "For weather, your position to about 1 km goes to Open-Meteo.com (data licence CC BY 4.0).",
            "Work, Home and nearby places open in your maps app, which then knows where you go.",
            "Install and the voice download only start when you tap. Notification access only shows the song.",
            "Speed comes from GPS. Trust your car's own speedometer.",
            "Based on Car Home 1.3.0 by Tanmay Pandey, MIT licence. This is a changed, personal copy.",
            "Exter photo: Connect2Sam, Wikimedia Commons, CC BY 3.0. Cut out, painted white and the plate blanked.",
            "Voice: TinyASR, Apache 2.0, and Silero VAD, MIT. Letters: Inter, OFL. Signs: Framework7 Icons, MIT.",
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
            hide(a);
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
                if (a.icon != 0) icon(b, a.icon, (cw - 54) / 2, 32, 54, p.soft);
                else text(b, a.name.substring(0, a.name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT), 0, 26, cw, 66, 54, light, p.soft, Gravity.CENTER);
                text(b, a.name, 6, 103, cw - 12, 28, 21, medium, a.hidden ? p.soft : p.ink, Gravity.CENTER);
                if (a.hidden) b.setAlpha(.5f);
                return cell;
            }
        });
        put(s, g, 0, 98, w, grid.sheet[3] - 98);
    }
}
