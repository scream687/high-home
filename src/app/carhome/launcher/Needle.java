package app.carhome.launcher;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Guesses the command behind a sentence the rules don't know, with a small model on the display itself. It runs as a
 * program of its own for one sentence, so its memory is free again at once. Nothing said is sent, saved or logged.
 */
final class Needle {
    /** At .5 it was wrong twice as often and right hardly more. Even so many guesses are wrong, so the driver is always asked. */
    private static final double SURE = .95;
    private static final int SECONDS = 15;
    private static final String[][] TOOLS = { // Its name for a command, High Home's, and the question.
        {"go_home", "home", "Go home"}, {"go_to_work", "work", "Go to work"}, {"navigate", "go", "Go to "}, {"find_fuel", "fuel", "Find fuel"},
        {"find_parking", "parking", "Find parking"}, {"play_music", "play", "Play music"}, {"pause_music", "pause", "Pause the music"},
        {"next_song", "next", "Next song"}, {"previous_song", "previous", "Previous song"}, {"volume_up", "louder", "Louder"},
        {"volume_down", "quieter", "Quieter"}, {"mute", "mute", "Mute"}, {"open_app", "open", "Open "}, {"dark_screen", "dark", "Dark screen"},
        {"light_screen", "light", "Light screen"}, {"start_parking_timer", "timer", "Start the parking timer"}, {"weather", "weather", "Weather"},
        {"time", "time", "The time"}, {"distance_driven", "trip", "Distance driven"},
    };
    private static final Map<String, String[]> BY_TOOL = new HashMap<>(), BY_ORDER = new HashMap<>();
    static { for (String[] t : TOOLS) { BY_TOOL.put(t[0], t); BY_ORDER.put(t[1], t); } }

    private Needle() {}

    private static File file(Context c, String name) { return new File(c.getApplicationInfo().nativeLibraryDir, name); }

    /** Not on a 32-bit display, which its engine isn't made for. */
    static boolean here(Context c) { return file(c, "libneedle.so").canExecute(); }

    /** Null when it has no idea. Call off the main thread. */
    static Orders.Order guess(Context c, String words) {
        File out = new File(c.getCacheDir(), "needle");
        Process p = null;
        try {
            p = new ProcessBuilder(file(c, "libneedle.so").getPath(), "--model", file(c, "libneedlemodel.so").getPath(), "--tools", file(c, "libneedletools.so").getPath(),
                "--tool-index", new File(c.getFilesDir(), "needle-index").getPath(), "--max", "64", "--prompt", Meaning.latin(" " + Meaning.plain(words) + " ").trim())
                .directory(c.getCacheDir()).redirectError(new File("/dev/null")).redirectOutput(out).start();
            if (!p.waitFor(SECONDS, TimeUnit.SECONDS) || p.exitValue() != 0) return null;
            String s = new String(Files.readAllBytes(out.toPath()), "UTF-8");
            JSONObject said = new JSONObject(s.substring(Math.max(0, s.indexOf('{'))));
            JSONArray calls = said.optJSONArray("function_calls");
            if (calls == null || calls.length() == 0 || said.optDouble("confidence", 0) < SURE) return null;
            JSONObject with = calls.getJSONObject(0).optJSONObject("arguments");
            return order(calls.getJSONObject(0).getString("name"), with == null ? "" : with.optString("place", with.optString("name")));
        } catch (IOException | JSONException e) {
            return null; // The driver then hears that it wasn't understood.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            if (p != null) p.destroyForcibly();
            out.delete(); // It can hold what was said.
        }
    }

    static Orders.Order order(String tool, String with) {
        String[] t = BY_TOOL.get(tool);
        if (t == null) return null;
        boolean needs = t[2].endsWith(" ");
        return needs && with.trim().isEmpty() ? null : new Orders.Order(t[1], needs ? with.trim() : "");
    }

    static String question(Orders.Order o) { return BY_ORDER.get(o.what)[2] + o.with; }
}
