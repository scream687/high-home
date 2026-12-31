package app.carhome.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.text.TextUtils;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/** Follows whichever app is playing, and controls that app. */
final class Media {
    private final Context c;
    private final Runnable onChange;
    private final List<MediaController> watched = new ArrayList<>();
    private MediaSession.Token newest;
    private boolean listening;
    /** False until notification access is allowed; the buttons then work as plain media keys. */
    boolean allowed;

    Media(Context c, Runnable onChange) { this.c = c; this.onChange = onChange; }

    private final MediaSessionManager.OnActiveSessionsChangedListener changed = this::watch;

    void start() {
        MediaSessionManager m = c.getSystemService(MediaSessionManager.class);
        ComponentName me = new ComponentName(c, MediaAccess.class);
        try {
            if (!listening) m.addOnActiveSessionsChangedListener(changed, me);
            listening = allowed = true;
            watch(m.getActiveSessions(me));
        } catch (SecurityException e) {
            allowed = false;
            onChange.run();
        }
    }

    void stop() {
        if (listening) c.getSystemService(MediaSessionManager.class).removeOnActiveSessionsChangedListener(changed);
        listening = false;
        watch(null);
    }

    private void watch(List<MediaController> now) {
        for (MediaController m : watched) m.unregisterCallback(callback(m));
        watched.clear();
        callbacks.clear();
        if (now != null) {
            for (MediaController m : now) {
                if (m.getPackageName().equals("com.android.server.telecom")) continue; // Headset button, not music.
                watched.add(m);
                m.registerCallback(callback(m));
            }
        }
        onChange.run();
    }

    private final java.util.Map<MediaController, MediaController.Callback> callbacks = new java.util.HashMap<>();

    private MediaController.Callback callback(MediaController m) {
        MediaController.Callback k = callbacks.get(m);
        if (k == null) {
            k = new MediaController.Callback() {
                private boolean was = playing(m);
                @Override public void onPlaybackStateChanged(PlaybackState s) {
                    boolean is = playing(m);
                    if (is && !was) newest = m.getSessionToken();
                    was = is;
                    onChange.run();
                }
                @Override public void onMetadataChanged(MediaMetadata d) { onChange.run(); }
            };
            callbacks.put(m, k);
        }
        return k;
    }

    static boolean playing(MediaController m) {
        PlaybackState s = m == null ? null : m.getPlaybackState();
        return s != null && (s.getState() == PlaybackState.STATE_PLAYING || s.getState() == PlaybackState.STATE_BUFFERING);
    }

    /** The phone in CarPlay was the last one playing. */
    private boolean phoneLast;

    /** The newest app playing; else the one used last, even if paused; else a connected phone; else null. */
    MediaController current() {
        MediaController first = null, paused = null, phone = null;
        String last = lastApp();
        for (MediaController m : watched) {
            if (playing(m)) {
                if (m.getSessionToken().equals(newest)) return remember(m);
                if (first == null) first = m;
            } else if (m.getPackageName().equals(CarPlay.APP)) {
                if (phoneLast) phone = m; // It also has a player while it waits for a phone.
            } else if (paused == null && m.getPackageName().equals(last) && title(m) != null) {
                paused = m;
            }
        }
        return first != null ? remember(first) : phone != null && (phoneLast || paused == null) ? phone : paused;
    }

    /** The phone only until High Home closes: without it, DiPlay has nothing to play. */
    private MediaController remember(MediaController m) {
        phoneLast = m.getPackageName().equals(CarPlay.APP);
        if (!phoneLast && !m.getPackageName().equals(lastApp())) Store.prefs(c).edit().putString("player", m.getPackageName()).apply();
        return m;
    }

    String lastApp() { return Store.prefs(c).getString("player", ""); }

    static String title(MediaController m) {
        MediaMetadata d = m.getMetadata();
        if (d == null) return null;
        CharSequence t = d.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        if (TextUtils.isEmpty(t)) t = d.getText(MediaMetadata.METADATA_KEY_TITLE);
        return TextUtils.isEmpty(t) ? null : t.toString();
    }

    static boolean can(MediaController m, long action) { return m != null && m.getPlaybackState() != null && (m.getPlaybackState().getActions() & action) != 0; }

    /** Returns false if there was nothing to control, so the caller can open an app instead. */
    boolean press(int key) {
        MediaController m = allowed ? current() : null;
        if (m == null) {
            AudioManager a = c.getSystemService(AudioManager.class);
            boolean active = a.isMusicActive();
            a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
            return active;
        }
        MediaController.TransportControls t = m.getTransportControls();
        if (key == KeyEvent.KEYCODE_MEDIA_NEXT) { if (can(m, PlaybackState.ACTION_SKIP_TO_NEXT)) t.skipToNext(); }
        else if (key == KeyEvent.KEYCODE_MEDIA_PREVIOUS) { if (can(m, PlaybackState.ACTION_SKIP_TO_PREVIOUS)) t.skipToPrevious(); }
        else if (m.getPackageName().equals(CarPlay.APP)) { // It may not doesn't know whether the phone is playing. The phone does.
            m.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            m.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        } else if (playing(m)) t.pause();
        else t.play();
        return true;
    }

    private static MediaMetadata about(MediaController m) { return m == null ? null : m.getMetadata(); }

    static String artist(MediaController m) {
        MediaMetadata d = about(m);
        String s = d == null ? null : d.getString(MediaMetadata.METADATA_KEY_ARTIST);
        return TextUtils.isEmpty(s) ? null : s;
    }

    static android.graphics.Bitmap cover(MediaController m) {
        MediaMetadata d = about(m);
        if (d == null) return null;
        android.graphics.Bitmap b = d.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        return b != null ? b : d.getBitmap(MediaMetadata.METADATA_KEY_ART);
    }

    static long length(MediaController m) { MediaMetadata d = about(m); return d == null ? 0 : d.getLong(MediaMetadata.METADATA_KEY_DURATION); }

    /** Players tell the place only now and then, so the time since is added. */
    static long at(MediaController m) {
        PlaybackState s = m == null ? null : m.getPlaybackState();
        if (s == null || s.getPosition() < 0) return -1;
        return s.getPosition() + (s.getState() == PlaybackState.STATE_PLAYING ? (long) ((android.os.SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed()) : 0);
    }
}
