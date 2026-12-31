package app.carhome.launcher;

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
    private static final String[] OPEN = {"open", "launch", "start"};

    private Orders() { }

    static String plain(String s) { return Meaning.plain(s); }

    /** Not the only sentences that work: a second guess for short ones that free listening got wrong. It counts only when one of them was heard exactly. */
    static final List<String> COMMON = java.util.Arrays.asList(
        "गाना बदलो", "अगला गाना", "नेक्स्ट सांग", "नेक्स्ट गाना लगाओ", "गाना चेंज करो", "पिछला गाना", "प्रीवियस सांग", "लास्ट सांग",
        "गाना चलाओ", "म्यूजिक चलाओ", "प्ले म्यूजिक", "प्ले सांग", "म्यूजिक बंद करो", "गाना बंद करो", "गाना रोको", "स्टॉप म्यूजिक",
        "पॉज म्यूजिक", "वॉल्यूम बढ़ाओ", "आवाज बढ़ाओ", "आवाज तेज करो", "वॉल्यूम अप", "वॉल्यूम कम करो", "आवाज कम करो", "आवाज धीमी करो",
        "वॉल्यूम डाउन", "म्यूट करो", "म्यूट कर दो", "आवाज बंद करो", "आवाज चालू करो", "घर चलो", "घर ले चलो", "टेक मी होम",
        "गो होम", "ऑफिस चलो", "ऑफिस ले चलो", "टेक मी टू ऑफिस", "पेट्रोल पंप ढूंढो", "पेट्रोल पंप कहां है", "पेट्रोल भरवाना है", "सीएनजी पंप ढूंढो",
        "पार्किंग कहां है", "पार्किंग ढूंढो", "पार्किंग टाइमर चालू करो", "टाइमर बंद करो", "रेडियो चलाओ", "रेडियो खोलो", "ओपन रेडियो", "वीडियो चलाओ",
        "ओपन वीडियो", "कार प्ले खोलो", "कार प्ले चलाओ", "ओपन कार प्ले", "मैप खोलो", "ओपन मैप्स", "यूट्यूब खोलो", "ओपन यूट्यूब",
        "सेटिंग खोलो", "ओपन सेटिंग", "स्क्रीन डार्क करो", "डार्क मोड", "नाइट मोड", "लाइट मोड", "स्क्रीन लाइट करो", "मौसम कैसा है",
        "आज मौसम कैसा है", "बारिश होगी क्या", "टाइम क्या हुआ है", "कितने बजे हैं", "टाइम बताओ", "हेल्प", "कैंसिल", "रहने दो");

    static Order read(String heard, Iterable<String> apps) {
        if (Meaning.refused(heard)) return new Order("unknown", "");
        String h = " " + plain(heard) + " ";
        for (String app : apps) for (String o : OPEN) if (!plain(app).isEmpty() && h.contains(" " + o + " " + plain(app) + " ")) return new Order("open", app);
        for (String known : new String[] {"home", "work"}) for (String s : SAY.get(known)) if (h.endsWith(" " + s + " ")) return new Order(known, "");
        for (Map.Entry<String, String[]> e : SAY.entrySet()) if (!e.getKey().equals("home") && !e.getKey().equals("work")) for (String s : e.getValue()) if (h.contains(" " + s + " ") && (s.contains(" ") || h.length() < s.length() + 8)) return new Order(e.getKey(), ""); // One word alone means little in a long sentence.
        return Meaning.read(heard, apps);
    }
}
