package app.carhome.launcher;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Listens after a tap and turns speech into words on this display itself: no sound is kept or sent.
 * The model needs about 80 MB, and Android 9 is slow to take freed memory back. So the listening runs in a process of its own,
 * which ends soon after use. The static methods are the home screen's side; the rest runs in that process.
 */
public final class Ears extends Service {
    interface Heard {
        /** Called on the main thread. loud is 0 to 1. What was heard so far isn't shown: a half-heard guess can read as something rude. */
        void hearing(float loud);
        /** The whole sentence, empty when nothing was said, or null when the microphone or the model failed. */
        void done(String words);
    }

    private static final int RATE = 16000, LONGEST = 9000, SILENT = 5000, KEEP = 20000, STEP = 512; // A step is 32 ms.
    private static final int LISTEN = 1, STOP = 2, HEARING = 3, DONE = 4;
    private static final Handler main = new Handler(Looper.getMainLooper());
    /** Counts the taps, so an answer to an earlier one is left alone. */
    private static volatile int turn;
    static volatile boolean on;

    // ---- The home screen's side ----
    private static Context app;
    private static Messenger service;
    private static Message waiting;
    private static Heard heard;
    private static final Runnable leave = Ears::leave;
    private static final Messenger answers = new Messenger(new Handler(Looper.getMainLooper(), m -> {
        if (m.arg1 != turn || !on) return true;
        if (m.what == HEARING) heard.hearing(m.getData().getFloat("loud")); else done(m.getData().getString("words"));
        return true;
    }));
    private static final ServiceConnection link = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            service = new Messenger(b);
            if (waiting != null) send(waiting);
            waiting = null;
        }
        /** It ended by itself: Android needed the memory, or it failed. */
        @Override public void onServiceDisconnected(ComponentName n) { leave(); if (on) done(null); }
    };

    /** apps are the names that can be opened. */
    static void listen(Context any, List<String> apps, Heard to) {
        Message m = Message.obtain(null, LISTEN, ++turn, 0);
        m.getData().putStringArrayList("apps", new ArrayList<>(apps));
        m.replyTo = answers;
        on = true;
        heard = to;
        main.removeCallbacks(leave);
        if (service != null) { send(m); return; }
        waiting = m;
        if (app != null) return; // Already on its way.
        app = any.getApplicationContext();
        if (!app.bindService(new Intent(app, Ears.class), link, BIND_AUTO_CREATE)) { leave(); done(null); }
    }

    static void stop() {
        if (service != null) send(Message.obtain(null, STOP, ++turn, 0));
        turn++;
        waiting = null;
        rest();
    }

    private static void done(String words) { rest(); heard.done(words); }

    private static void rest() {
        on = false;
        main.removeCallbacks(leave);
        main.postDelayed(leave, KEEP);
    }

    private static void leave() {
        if (app != null) app.unbindService(link);
        app = null;
        service = null;
    }

    private static void send(Message m) {
        try { service.send(m); } catch (RemoteException e) { android.util.Log.w("CarHome", "Voice", e); } // onServiceDisconnected follows.
    }

    // ---- The listening process ----
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** The engine in voice/, as a number that only it understands. 0 until the first tap. */
    private long ears;

    @Override public IBinder onBind(Intent i) {
        return new Messenger(new Handler(Looper.getMainLooper(), m -> {
            turn = m.arg1;
            int mine = m.arg1;
            Messenger to = m.replyTo;
            List<String> apps = m.getData().getStringArrayList("apps");
            if (m.what == LISTEN) worker.execute(() -> tell(to, DONE, mine, 0, words(mine, apps, to)));
            return true;
        })).getBinder();
    }

    /** Ending the process is what gives all of its memory back. */
    @Override public void onDestroy() { android.os.Process.killProcess(android.os.Process.myPid()); }

    private static void tell(Messenger to, int what, int mine, float loud, String words) {
        Message m = Message.obtain(null, what, mine, 0);
        m.getData().putFloat("loud", loud);
        m.getData().putString("words", words);
        try { to.send(m); } catch (RemoteException e) { turn++; } // The home screen is gone, so stop listening.
    }

    private String words(int mine, List<String> apps, Messenger to) {
        try {
            if (ears == 0) {
                System.loadLibrary("ears");
                ears = open(Voice.file(this, Voice.SPEECH).getPath(), Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() - 1))); // One core is left for the screen and the music.
            }
            load(ears, Voice.file(this, Voice.HINDI).getPath());
            return mine == turn ? hear(mine, apps, to) : "";
        } catch (IOException | RuntimeException | UnsatisfiedLinkError e) {
            android.util.Log.w("CarHome", "Voice", e);
            return null;
        }
    }

    @SuppressLint("MissingPermission") // Asked for before listen is called.
    private String hear(int mine, List<String> apps, Messenger to) throws IOException {
        int room = Math.max(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE * 8); // Four seconds: a slow chip may fall behind, and no word should be lost.
        AudioRecord mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, room);
        short[] all = new short[RATE / 1000 * LONGEST], b = new short[STEP];
        int kept = 0, now = 0;
        try {
            if (mic.getState() != AudioRecord.STATE_INITIALIZED) return null;
            mic.startRecording();
            start(ears);
            boolean talked = false;
            while (mine == turn && now != DONE_TALKING && kept + STEP <= all.length && (talked || kept < RATE / 1000 * SILENT)) {
                for (int n = 0, got; n < STEP; n += got) if ((got = mic.read(b, n, STEP - n)) <= 0) return null;
                System.arraycopy(b, 0, all, kept, STEP);
                kept += STEP;
                now = step(ears, b);
                talked |= now != 0;
                tell(to, HEARING, mine, loud(b), "");
            }
            if (mine != turn || !talked) return "";
        } finally {
            mic.release();
        }
        String names = String.join(", ", apps) + ", CarPlay, navigate, volume, petrol, CNG, parking";
        String heard = words(ears, all, kept, "hi", names);
        if (mine != turn || Meaning.refused(heard) || known(heard, apps)) return heard;
        // Not understood, so the same few seconds are heard again as English.
        android.app.ActivityManager.MemoryInfo memory = new android.app.ActivityManager.MemoryInfo();
        getSystemService(android.app.ActivityManager.class).getMemoryInfo(memory);
        if (memory.lowMemory) return heard; // Never at the cost of CarPlay or the music.
        load(ears, Voice.file(this, Voice.ENGLISH).getPath());
        String english = words(ears, all, kept, "en", names);
        return heard.isEmpty() || Meaning.refused(english) || known(english, apps) ? english : heard;
    }

    private static boolean known(String s, List<String> apps) { return !Orders.read(s, apps).what.equals("unknown"); }

    // ---- The engine: voice/src/lib.rs ----
    private static final int DONE_TALKING = 2;
    private static native long open(String speech, int threads) throws IOException;
    /** Takes the place of the model before it. */
    private static native void load(long ears, String model) throws IOException;
    private static native void start(long ears);
    /** 0 before any speech, 1 while the driver talks, 2 when the sentence is over. */
    private static native int step(long ears, short[] sound);
    private static native String words(long ears, short[] sound, int length, String language, String names) throws IOException;

    static float loud(short[] b) {
        double sum = 0;
        for (short s : b) sum += s * s;
        return (float) Math.min(1, Math.sqrt(sum / b.length) / 5000);
    }
}
