package app.carhome.launcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the driver can say, and what each sentence means. Plain rules, so the same words always do the same thing. */
final class Orders {
    /** What to do, and for "open" and "go" with what. */
    static final class Order {
        final String what, with;
        Order(String what, String with) { this.what = what; this.with = with; }
        @Override public String toString() { return with.isEmpty() ? what : what + ":" + with; }
    }

    /** The first match wins, so longer sentences come before the words inside them. */
    private static final Map<String, String[]> SAY = new LinkedHashMap<>();
    static {
        SAY.put("previous", new String[] {"go back to the last track", "go back to the last song", "previous song", "last song", "previous track", "last track", "previous"});
        SAY.put("cancel", new String[] {"never mind", "cancel", "go back", "close this"});
        SAY.put("help", new String[] {"what can you do", "what can i say", "help"});
        SAY.put("carplay", new String[] {"open car play", "start car play", "connect my phone", "connect my i phone", "car play"});
        SAY.put("timer off", new String[] {"stop the parking timer", "stop parking timer"});
        SAY.put("timer", new String[] {"start the parking timer", "start parking timer", "parking timer"});
        SAY.put("parking", new String[] {"find parking", "find me parking", "nearest parking", "where can i park"});
        SAY.put("fuel", new String[] {"find a petrol pump", "nearest petrol pump", "petrol pump", "petrol station", "find fuel", "fuel station", "i need petrol", "i need fuel"});
        SAY.put("home", new String[] {"take me home", "drive home", "navigate home", "go home", "navigate to home"});
        SAY.put("work", new String[] {"take me to work", "navigate to work", "go to work", "take me to the office", "take me to office", "go to office"});
        SAY.put("unmute", new String[] {"sound on", "unmute", "turn the sound on"});
        SAY.put("mute", new String[] {"mute", "be quiet", "sound off", "turn the sound off"});
        SAY.put("louder", new String[] {"volume up", "louder", "turn it up", "increase the volume", "increase volume"});
        SAY.put("quieter", new String[] {"volume down", "quieter", "softer", "turn it down", "reduce the volume", "reduce volume", "decrease volume"});
        SAY.put("next", new String[] {"next song", "skip this song", "next track", "change the song", "skip", "next"});
        SAY.put("pause", new String[] {"pause the music", "stop the music", "pause music", "stop music", "pause"});
        SAY.put("play", new String[] {"play some music", "play music", "play the music", "resume music", "resume", "play"});
        SAY.put("air", new String[] {"how is the air quality", "what is the air quality", "how is the air", "air quality", "pollution"});
        SAY.put("weather", new String[] {"how is the weather", "what is the weather", "will it rain", "how hot is it", "weather", "temperature"});
        SAY.put("time", new String[] {"what time is it", "what is the time", "tell me the time"});
        SAY.put("speed", new String[] {"how fast am i going", "what is my speed", "my speed"});
        SAY.put("trip", new String[] {"how far have i driven", "how far did i drive", "distance today"});
        SAY.put("dark", new String[] {"dark mode", "night mode", "make it dark"});
        SAY.put("light", new String[] {"light mode", "day mode", "make it bright"});
        SAY.put("apps", new String[] {"show all apps", "all apps", "show my apps"});
        SAY.put("settings", new String[] {"open settings", "settings"});
    }
    private static final String[] GO = {"navigate to", "take me to", "drive to", "directions to", "go to"}, OPEN = {"open", "launch", "start"};

    private Orders() { }

    /** Lower case words only, as the recogniser writes them. */
    static String plain(String s) { return s == null ? "" : s.toLowerCase(java.util.Locale.ROOT).replace("[unk]", " ").replaceAll("[^\\p{L}\\p{Nd} ]", " ").replaceAll("\\s+", " ").trim(); }

    /** Every sentence to listen for. Few choices make a small recogniser far more exact. */
    static List<String> sentences(Iterable<String> apps) {
        List<String> all = new ArrayList<>();
        for (String[] s : SAY.values()) for (String one : s) all.add(one);
        for (String g : GO) all.add(g);
        for (String app : apps) if (plain(app).matches("[a-z ]+")) for (String o : OPEN) all.add(o + " " + plain(app));
        all.add("[unk]");
        return all;
    }

    /** A place name follows, which can be any words at all: only then is the sentence heard again without the list. */
    static boolean needsPlace(String heard) {
        Order o = read(heard, new ArrayList<>());
        if (!o.what.equals("go") && !o.what.equals("unknown")) return false;
        String h = " " + plain(heard) + " ";
        for (String g : GO) if (h.contains(" " + g + " ")) return true;
        return false;
    }

    static Order read(String heard, Iterable<String> apps) {
        String h = " " + plain(heard) + " ";
        for (String app : apps) for (String o : OPEN) if (!plain(app).isEmpty() && h.contains(" " + o + " " + plain(app) + " ")) return new Order("open", app);
        for (String known : new String[] {"home", "work"}) for (String s : SAY.get(known)) if (h.endsWith(" " + s + " ")) return new Order(known, "");
        for (String g : GO) {
            int at = h.indexOf(" " + g + " ");
            if (at < 0) continue;
            String to = h.substring(at + g.length() + 2).trim();
            if (!to.isEmpty()) return new Order("go", to);
        }
        for (Map.Entry<String, String[]> e : SAY.entrySet()) for (String s : e.getValue()) if (h.contains(" " + s + " ")) return new Order(e.getKey(), "");
        return new Order("unknown", "");
    }
}
