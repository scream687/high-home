package app.carhome.launcher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** The speech model. Not in the app, as it would make it six times larger: it is fetched once from its makers, after the driver asks for it. */
final class Voice {
    private static final String NAME = "vosk-model-small-en-in-0.4", FILE = "https://alphacephei.com/vosk/models/" + NAME + ".zip";
    private static final String SHA256 = "20663dcac4d5cb783a579c54d98339344a688e4ec6e1b4a4b059fd1235454cc7";
    private static final int SIZE = 37573330;
    /** 0 to 100 while it is being fetched, else -1. */
    static volatile int percent = -1;

    private Voice() {}

    static File folder(Context c) { return new File(c.getFilesDir(), "voice-en-in-0.4"); }

    static boolean ready(Context c) { return folder(c).isDirectory(); }

    /** progress is called on the main thread for each percent, and once at the end, when percent is -1 again. */
    static void get(Context any, Runnable progress) {
        if (percent >= 0) return;
        percent = 0;
        Context c = any.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            File zip = new File(c.getCacheDir(), "voice.zip");
            try {
                HttpURLConnection h = Install.open(FILE);
                try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(zip)) {
                    Logic.copyExactly(in, out, SIZE, SHA256, n -> { percent = n; main.post(progress); });
                } finally {
                    h.disconnect();
                }
                unpack(zip, new File(c.getFilesDir(), "voice-part"), folder(c)); // Only that exact file gets this far.
            } catch (IOException | RuntimeException e) {
                android.util.Log.w("CarHome", "Voice files", e);
            } finally {
                zip.delete();
                percent = -1;
                main.post(progress);
            }
        }).start();
    }

    private static void unpack(File zip, File part, File to) throws IOException {
        byte[] b = new byte[65536];
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(zip))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                File f = new File(part, e.getName());
                File folder = e.isDirectory() ? f : f.getParentFile();
                if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("No room");
                if (!e.isDirectory()) try (OutputStream o = new FileOutputStream(f)) { for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }
            }
        }
        if (!new File(part, NAME).renameTo(to)) throw new IOException("Couldn't keep the voice files");
        part.delete();
    }
}
