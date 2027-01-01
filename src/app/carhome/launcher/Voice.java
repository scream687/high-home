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
import java.util.zip.GZIPInputStream;

/** The speech models, Hindi and English, and a small one that hears whether anyone talks. Not in the app, as they would make it far larger: they are fetched once from their makers, after the driver asks. */
final class Voice {
    static final int SPEECH = 0, HINDI = 1, ENGLISH = 2;
    /** Fixed to one version, the one the engine in voice/ belongs to. */
    private static final String FROM = "https://raw.githubusercontent.com/dkaraush/tinyasr/82df8aaa266baacd80f54f80459028dd24e55b31/models/";
    private static final String[] NAME = {"silero_vad.onnx", "hi-mr-ur.tzf", "en-ru-uk.tzf"},
        SHA256 = {"4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13", "5f537351717b1770462a9d5b5c073e02a8f861b7610afcf517f7b7127cff3840", "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53"},
        OLD = {"voice-hi-0.22", "voice-en-in-0.4", "voice-part"};
    private static final int[] SIZE = {1936861, 31845599, 33400935};
    /** 0 to 100 while they are being fetched, else -1. */
    static volatile int percent = -1;

    private Voice() {}

    static File file(Context c, int which) { return new File(c.getFilesDir(), "tinyasr-10-" + NAME[which]); }

    static boolean ready(Context c) { return left(c) == 0; }

    /** Bytes still to fetch. */
    static int left(Context c) {
        int n = 0;
        for (int i = 0; i < NAME.length; i++) if (!file(c, i).isFile()) n += SIZE[i];
        return n;
    }

    /** progress is called on the main thread for each percent, and once at the end, when percent is -1 again. */
    static void get(Context any, Runnable progress) {
        if (percent >= 0) return;
        percent = 0;
        Context c = any.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            File zip = new File(c.getCacheDir(), "voice.gz"), part = new File(c.getFilesDir(), "voice.part");
            try {
                for (String old : OLD) remove(new File(c.getFilesDir(), old)); // The models of 4.6 and before, about 130 MB: nothing reads them now.
                long all = left(c), had = 0;
                for (int i = 0; i < NAME.length; i++) {
                    if (file(c, i).isFile()) continue;
                    long before = had, size = SIZE[i];
                    HttpURLConnection h = Install.open(FROM + NAME[i] + ".gz");
                    try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(zip)) {
                        Logic.copyExactly(in, out, SIZE[i], SHA256[i], n -> { percent = (int) ((before * 100 + size * n) / all); main.post(progress); });
                    } finally {
                        h.disconnect();
                    }
                    unpack(zip, part, file(c, i)); // Only that exact file gets this far.
                    had += size;
                }
            } catch (IOException | RuntimeException e) {
                android.util.Log.w("CarHome", "Voice files", e);
            } finally {
                zip.delete();
                part.delete();
                percent = -1;
                main.post(progress);
            }
        }).start();
    }

    private static void unpack(File zip, File part, File to) throws IOException {
        byte[] b = new byte[65536];
        try (InputStream in = new GZIPInputStream(new FileInputStream(zip)); OutputStream o = new FileOutputStream(part)) { for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }
        if (!part.renameTo(to)) throw new IOException("Couldn't keep the voice files");
    }

    private static void remove(File f) {
        File[] in = f.listFiles();
        if (in != null) for (File each : in) remove(each);
        f.delete();
    }
}
