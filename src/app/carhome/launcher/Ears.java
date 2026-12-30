package app.carhome.launcher;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.res.AssetManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

/**
 * Listens after a tap and turns speech into words on this display itself: no sound is kept or sent.
 * The model needs about 100 MB, and Android 9 is slow to take freed memory back. So the listening runs in a process of its own,
 * which ends soon after use. The static methods are the home screen's side; the rest runs in that process.
 */
public final class Ears extends Service {
    interface Heard {
        /** Called on the main thread. loud is 0 to 1; words is what was heard so far. */
        void hearing(boolean ready, float loud, String words);
        /** The whole sentence, empty when nothing was said, or null when the microphone or the model failed. */
        void done(String words);
    }

    private static final int RATE = 16000, LONGEST = 9000, SILENT = 5000, KEEP = 45000;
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
        if (m.what == HEARING) heard.hearing(true, m.getData().getFloat("loud"), m.getData().getString("words")); else done(m.getData().getString("words"));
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

    static void listen(Context any, List<String> sentences, Heard to) {
        Message m = Message.obtain(null, LISTEN, ++turn, 0);
        m.getData().putStringArrayList("sentences", new ArrayList<>(sentences));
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
    private Model model;

    @Override public IBinder onBind(Intent i) {
        return new Messenger(new Handler(Looper.getMainLooper(), m -> {
            turn = m.arg1;
            int mine = m.arg1;
            Messenger to = m.replyTo;
            List<String> sentences = m.getData().getStringArrayList("sentences");
            if (m.what == LISTEN) worker.execute(() -> tell(to, DONE, mine, 0, words(mine, sentences, to)));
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

    private String words(int mine, List<String> sentences, Messenger to) {
        try {
            if (model == null) { LibVosk.setLogLevel(LogLevel.WARNINGS); model = new Model(unpack(this).getPath()); }
            return mine == turn ? hear(mine, sentences, to) : "";
        } catch (IOException | JSONException | RuntimeException | UnsatisfiedLinkError e) {
            android.util.Log.w("CarHome", "Voice", e);
            return null;
        }
    }

    @SuppressLint("MissingPermission") // Asked for before listen is called.
    private String hear(int mine, List<String> sentences, Messenger to) throws IOException, JSONException {
        int room = Math.max(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE * 8); // Four seconds: a slow chip may fall behind, and no word should be lost.
        AudioRecord mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, room);
        ByteArrayOutputStream kept = new ByteArrayOutputStream(RATE * 8);
        String heard = "";
        try (Recognizer r = new Recognizer(model, RATE, new JSONArray(sentences).toString())) {
            if (mic.getState() != AudioRecord.STATE_INITIALIZED) return null;
            mic.startRecording();
            byte[] b = new byte[RATE / 5]; // A tenth of a second.
            for (int ms = 0; mine == turn && ms < LONGEST && !(heard.isEmpty() && ms > SILENT); ms += 100) {
                int n = mic.read(b, 0, b.length);
                if (n <= 0) return null;
                kept.write(b, 0, n);
                boolean end = r.acceptWaveForm(b, n);
                heard = Orders.plain(new JSONObject(end ? r.getResult() : r.getPartialResult()).optString(end ? "text" : "partial"));
                tell(to, HEARING, mine, loud(b, n), heard);
                if (end && !heard.isEmpty()) break;
            }
            if (heard.isEmpty()) heard = Orders.plain(new JSONObject(r.getFinalResult()).optString("text"));
        } finally {
            mic.release();
        }
        if (mine != turn || !Orders.needsPlace(heard)) return heard;
        // A place can be any words, so the same few seconds are heard again without the list of sentences.
        try (Recognizer r = new Recognizer(model, RATE)) {
            byte[] all = kept.toByteArray();
            r.acceptWaveForm(all, all.length);
            String free = Orders.plain(new JSONObject(r.getFinalResult()).optString("text"));
            return Orders.read(free, new java.util.ArrayList<>()).what.equals("go") ? free : "";
        }
    }

    static float loud(byte[] b, int n) {
        double sum = 0;
        for (int i = 0; i + 1 < n; i += 2) { int s = (short) (b[i] & 0xff | b[i + 1] << 8); sum += s * s; }
        return (float) Math.min(1, Math.sqrt(sum / Math.max(1, n / 2)) / 5000);
    }

    /** The recogniser needs real files, so they are copied out of the app once. */
    private static File unpack(Context c) throws IOException {
        File to = new File(c.getFilesDir(), "voice-en-in-0.4");
        if (to.isDirectory()) return to;
        File part = new File(c.getFilesDir(), "voice-part");
        copy(c.getAssets(), "voice", part);
        if (!part.renameTo(to)) throw new IOException("Couldn't keep the voice files");
        return to;
    }

    private static void copy(AssetManager from, String path, File to) throws IOException {
        String[] in = from.list(path);
        if (in != null && in.length > 0) {
            if (!to.isDirectory() && !to.mkdirs()) throw new IOException("No room");
            for (String s : in) copy(from, path + "/" + s, new File(to, s));
            return;
        }
        byte[] b = new byte[65536];
        try (InputStream i = from.open(path); OutputStream o = new FileOutputStream(to)) { for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n); }
    }
}
