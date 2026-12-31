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

/** The speech models, Hindi and English. Not in the app, as they would make it far larger: they are fetched once from their makers, after the driver asks. */
final class Voice {
    static final int HINDI = 0, ENGLISH = 1;
    private static final String[] NAME = {"vosk-model-small-hi-0.22", "vosk-model-small-en-in-0.4"}, FOLDER = {"voice-hi-0.22", "voice-en-in-0.4"},
        SHA256 = {"7c50a10866889f0ac21d912c20537a055a597ed09fc1d3e5bcd798f9f0017e48", "20663dcac4d5cb783a579c54d98339344a688e4ec6e1b4a4b059fd1235454cc7"};
    private static final int[] SIZE = {44458845, 37573330};
    /** 0 to 100 while they are being fetched, else -1. */
    static volatile int percent = -1;

    private Voice() {}

    static File folder(Context c, int which) { return new File(c.getFilesDir(), FOLDER[which]); }

    static boolean ready(Context c) { return left(c) == 0; }

    /** Bytes still to fetch. */
    static int left(Context c) {
        int n = 0;
        for (int i = 0; i < NAME.length; i++) if (!folder(c, i).isDirectory()) n += SIZE[i];
        return n;
    }

    /** progress is called on the main thread for each percent, and once at the end, when percent is -1 again. */
    static void get(Context any, Runnable progress) {
        if (percent >= 0) return;
        percent = 0;
        Context c = any.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            File zip = new File(c.getCacheDir(), "voice.zip");
            try {
                long all = left(c), had = 0;
                for (int i = 0; i < NAME.length; i++) {
                    if (folder(c, i).isDirectory()) continue;
                    long before = had, size = SIZE[i];
                    HttpURLConnection h = Install.open("https://alphacephei.com/vosk/models/" + NAME[i] + ".zip");
                    try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(zip)) {
                        Logic.copyExactly(in, out, SIZE[i], SHA256[i], n -> { percent = (int) ((before * 100 + size * n) / all); main.post(progress); });
                    } finally {
                        h.disconnect();
                    }
                    unpack(zip, new File(c.getFilesDir(), "voice-part"), NAME[i], folder(c, i)); // Only that exact file gets this far.
                    had += size;
                }
            } catch (IOException | RuntimeException e) {
                android.util.Log.w("CarHome", "Voice files", e);
            } finally {
                zip.delete();
                percent = -1;
                main.post(progress);
            }
        }).start();
    }

    private static void unpack(File zip, File part, String name, File to) throws IOException {
        byte[] b = new byte[65536];
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(zip))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                File f = new File(part, e.getName());
                File folder = e.isDirectory() ? f : f.getParentFile();
                if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("No room");
                if (!e.isDirectory()) try (OutputStream o = new FileOutputStream(f)) { for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }
            }
        }
        if (!new File(part, name).renameTo(to)) throw new IOException("Couldn't keep the voice files");
        part.delete();
    }
}
