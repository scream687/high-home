package app.carhome.launcher;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a freely spoken sentence means, in Hindi, English or both. It looks for a few telling words in any order, so no sentence has to be
 * said in one exact way. The Hindi model writes English words in Hindi letters, so those are here too.
 * The words are written as {@link #plain} leaves them: without the dot under a letter.
 */
final class Meaning {
    private static final String
        MUSIC = "गाना|गाने|गानों|गीत|म्यूजिक|संगीत|सांग|सॉन्ग|सोंग|ट्रैक|songs?|music|track|tunes?",
        SOUND = "आवाज|आवास|वॉल्यूम|वाल्यूम|साउंड|ध्वनि|स्पीकर|volume|sound|speakers?",
        SCREEN = "स्क्रीन|डिस्प्ले|screen|display",
        DO = "कर|करो|करें|करे|करना|करिए|कीजिए|दो|दे|दीजिए|दें",
        STOP = "बंद|रोक|रोको|रोकें|रोकिए|रुको|स्टॉप|पॉज|stop|pause|off|enough|no more",
        START = "चलाओ|चला|चलाना|चलाएं|चलाए|चलाइए|बजाओ|बजा|बजाएं|बजाना|लगाओ|लगा|लगाएं|लगाना|सुनाओ|सुनना|सुनाएं|शुरू|चालू|प्ले|play|start|resume|put on|hear|listen",
        OPEN = "खोलो|खोल|खोलें|खोलना|खोलिए|ओपन|चालू|चलाओ|चला|चलाएं|लगाओ|लगा|दिखाओ|दिखा|शुरू|स्टार्ट|प्ले|सुनाओ|open|launch|start|show|switch to|turn on|play",
        HOME_IS = "घर|होम|home|my house", WORK_IS = "ऑफिस|दफ्तर|काम पर|office|work|workplace",
        LEAVE = "मोड लो|मोडो|bring|चलो|चलना|चलें|चलते|चलिए|जाना|जाओ|जाऊं|ले चल|ले जा|पहुंचना|पहुंचा|पहुंचाओ|रास्ता|नेविगेट|डायरेक्शन|navigate|directions|drive|take|go|head|get|way|reach|route|late";

    /** The first row whose every part is found wins. "!" means the part must be missing. */
    private static final String[][] ROWS = {
        {"unknown", "मत|नहीं करना|don t|dont|do not|didn t|did not|ईमेल|मेल|मैसेज|याद दिला|याद दिलाना|याद दिलाओ|अलार्म|कैलेंडर|मीटिंग|e?mails?|message|remind|reminder|alarm|calendar|meeting"},
        {"unmute", "अनम्यूट|unmute"}, {"unmute", "आवाज|साउंड|sound", "चालू|ऑन|on|वापस|खोलो", "!mute|म्यूट"},
        {"timer off", "टाइमर|timer", STOP}, {"timer", "टाइमर|timer", "!बजे|मिनट|घंटे|minutes?|hours?"},
        {"louder", SOUND + "|" + MUSIC, "बढा|बढाओ|बढाएं|बढाना|बढाइए|बढ़ाकर|बढाकर|ऊंचा|ऊंची|अप|up|increase|raise|louder|more|higher"}, {"louder", "louder|speak up|crank"},
        {"louder", "सुनाई|सुन|hear", "नहीं|cannot|can t|barely|hardly|not"}, {"louder", SOUND + "|" + MUSIC, "कम है|धीमी है|धीमा है|too low|very low|is low|too quiet|too soft|is quiet|so quiet|not loud"},
        {"quieter", SOUND + "|" + MUSIC, "कम|धीमी|धीमा|धीमे|धीरे|घटाओ|घटा|घटाएं|नीचे|डाउन|down|lower|reduce|decrease|less|softer|quieter"}, {"quieter", "quieter|softer|too loud|so loud|very loud"},
        {"louder", SOUND + "|" + MUSIC, "(?:तेज|ज्यादा|फुल|लाउड) (?:" + DO + ")"}, {"quieter", SOUND + "|" + MUSIC, "तेज|ज्यादा|लाउड|loud"},
        {"mute", "म्यूट|mute|चुप|खामोश|शांत रहो|शांति|silence|be quiet|shut up|hush"}, {"mute", SOUND, STOP + "|no"},
        {"previous", MUSIC, "पिछला|पिछले|पिछली|पहले वाला|पीछे|प्रीवियस|लास्ट|फिर से|दोबारा|दोहराओ|previous|last|back|again|repeat|before"}, {"previous", "previous|प्रीवियस|पिछला वाला"},
        {"next", MUSIC, "अगला|अगले|अगली|नेक्स्ट|बदलो|बदल|बदलें|बदलना|चेंज|दूसरा|दूसरे|कोई और|और कोई|स्किप|आगे|next|skip|change|another|different|else", "!" + SOUND}, {"next", "something else|कुछ और|next one|skip|स्किप|अगला वाला"},
        {"next", MUSIC, "अच्छा नहीं|पसंद नहीं|बेकार|बोरिंग|बकवास|boring|bad|hate|do not like"},
        {"pause", MUSIC, STOP + "|हटाओ"}, {"pause", "पॉज|pause"},
        {"dark", "डार्क मोड|डार्क मूड|नाइट मूड|नाइट मोड|dark mode|night mode|नाइट मॉड"}, {"light", "लाइट मोड|लाइट मूड|डे मूड|डे मोड|light mode|day mode|डे मॉड"},
        {"light", SCREEN, "दिख नहीं|नहीं दिख|दिखाई नहीं|लाइट|ब्राइट|उजाला|बढाओ|बढा|too dark|too dim|bright|brighter|light|cannot see|can t see|cannot read|can t read|glare", "!बहुत ब्राइट|ज्यादा ब्राइट|too bright|very bright|so bright"},
        {"dark", SCREEN, "आंख|आंखों|डार्क|काली|काला|अंधेरा|कम|चमक|तेज|ब्राइट|dark|dim|bright|darker"},
        {"fuel", "टंकी", "खाली|फुल|भर|भरवानी"}, {"fuel", "पेट्रोल|डीजल|सीएनजी|सी एन जी|ईंधन|फ्यूल|petrol|diesel|cng|fuel|gas station|refuel|fill up|tank", "!क्राइम"},
        {"parking", "पार्किंग|पार्क करना|पार्क करनी|पार्क करूं|parking|park the car|i park|to park"}, {"parking", "गाडी|कार", "खडी|पार्क|लगाने|लगाऊं", "कहां|जगह|करनी|करना"},
        {"air", "प्रदूषण|पॉल्यूशन|एक्यूआई|ए क्यू आई|pollution|air quality"}, {"air", "हवा", "कैसी|साफ|खराब|क्वालिटी"},
        {"weather", "मौसम|वेदर|तापमान|टेंपरेचर|टेम्परेचर|weather|temperature|umbrella|छाता"}, {"weather", "बारिश|rain|raining|fog|कोहरा", "क्या|होगी|होगा|है|will|is|any|does|do"}, {"weather", "गर्मी|ठंड|ठंडी|सर्दी|hot|cold", "कितनी|कितना|how|outside|बाहर"},
        {"time", "टाइम|समय|time", "क्या|बताओ|बता|बताइए|हुआ|what|tell|now|check", "!इस समय|साथ|में|लगेगा|लगेंगे|कब|zone"}, {"time", "(?<=^ )कितने बजे|अभी कितने बजे|कितना बजा|कितने बज|कितने बज गए|how late is it"},
        {"speed", "स्पीड|रफ्तार|speed", "क्या|कितनी|बताओ"}, {"speed", "how fast|my speed|what speed"},
        {"trip", "कितनी|कितना|कितने|how far|how many|how much", "गाडी चलाई|चलाई|चली|चले|किलोमीटर|दूरी|driven|drive|covered|gone|kilometres|kilometers|km", "!से|लगेगा|दूर है|to"}, {"trip", "distance today|distance driven|distance covered"},
        {"carplay", "कारप्ले|कार प्ले|कार प्लेयर|carplay|car play"}, {"carplay", "आईफोन|iphone|i phone|मेरा फोन|my phone", "जोडो|कनेक्ट|connect"},
        {"apps", "सारे ऐप|सारे ऐप्स|सभी ऐप|ऐप्स|ऑल ऐप्स|all apps|my apps"}, {"settings", "सेटिंग|सेटिंग्स|settings?"},
        {"open:Radio", "रेडियो|एफएम|एफ एम|radio|fm"}, {"open:Videos", "वीडियो|videos?", OPEN + "|देखना|देखनी|देखो|watch"},
        {"open:Maps", "मैप|मैप्स|नक्शा|maps?", OPEN}, {"open:Phone", "फोन|कॉल|phone|call", "करना|करनी|लगाना|लगाओ|मिलाओ|make a|make|" + OPEN},
        {"help", "क्या कर सकते|क्या क्या कर|क्या बोल|हेल्प|मदद|help|what can you do|what can i say"},
        {"play", MUSIC, START + "|" + DO + "|some"}, {"open:Music", MUSIC, OPEN},
        {"cancel", "रहने दो|रहने दे|छोडो|छोड दो|कैंसिल|रद्द|कुछ नहीं|जाने दो|never mind|cancel|go back|close this"},
    };
    private static final Object[][] MEANT = new Object[ROWS.length][];
    static { for (int i = 0; i < ROWS.length; i++) { MEANT[i] = new Object[ROWS[i].length]; for (int k = 1; k < ROWS[i].length; k++) MEANT[i][k] = words(ROWS[i][k].replaceFirst("^!", "")); } }

    private static final Pattern HOME = words(HOME_IS), WORK = words(WORK_IS), GONE = words(LEAVE), OTHERS = words("(?:के|उसके|उनके|तेरे|तुम्हारे|आपके) घर|homework|home work"),
        LETS = words("टेक मी|गो|ड्राइव|let s go|lets go");
    /** Before the place and after it. What is left between is the place. */
    private static final Pattern BEFORE = Pattern.compile("^ (?:(?:अरे|यार|भाई|प्लीज|कृपया|अब|अभी|चलो|मुझे|मुझको|हमें|हमको|हम|मैं|गाडी|जल्दी|जल्दी से|जरा|आज|please|now|can you|i want to|i need to|i have to|let s|lets|we should|just) )+"),
        AFTER = Pattern.compile(" (?:(?:की तरफ|की ओर|तक|के लिए|पर|में|को|का|की|के|जाने का|जाने के लिए) )*(?:ले चलो|ले चल|ले जाओ|ले चलिए|चलना है|चलो|चलें|चलते हैं|चलिए|जाना है|जाना|जाऊं|पहुंचना है|पहुंचा दो|पहुंचाओ|(?:जाने का |का )?रास्ता(?: बताओ| दिखाओ| बता दो| दिखा दो| क्या है)?|नेविगेट(?: करो| कर दो)?|डायरेक्शन(?: दिखाओ| दो| बताओ)?)(?: यार| भाई| प्लीज| मुझे| है)* $"),
        TOWARD = Pattern.compile(" (?:navigate to|take me to|drive to|drive me to|directions to|route to|go to|get to|get me to|way to|head to|नेविगेट टू|नेविगेट तो|नेविगेट करो|नेविगेट करोड|टेक मी टू|टेक मी तो|गो टू|ड्राइव टू) (?:the |द )?(.+?)(?: please| now| प्लीज)? $");
    /** "Chalo" and "jaana hai" are said about much more than places. */
    private static final Pattern NOT_A_PLACE = words("सो|सोने|भूल|जल्दी|धीरे|सब|तुम|आप|वो|वह|आगे|पीछे|ऊपर|नीचे|बाहर|अंदर|यहां|वहां|कहां|साथ|क्या|कब|क्यों|कैसे|नहीं|अच्छा|ठीक|हो|आ|मर|उठ|बैठ|कल|परसों|बाद|मिल|it|that|this|him|her|them|sleep|स्लीप|चूत|चूतिया|लंड|गांड|चोद|nigger|fuck|fucking|dick|bed|[^ ]+ने");

    private Meaning() { }

    private static Pattern words(String any) { return Pattern.compile("(?<= )(?:" + any + ")(?= )"); }

    /** Words only, in one spelling: no capitals, no signs, no dot under a letter, and one nasal mark. */
    static String plain(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD).toLowerCase(Locale.ROOT).replace("[unk]", " ").replace("\u093c", "").replace('\u0901', '\u0902')
            .replaceAll("[^\\p{L}\\p{M}\\p{Nd} ]", " ").replaceAll("\\s+", " ").trim();
    }

    static Orders.Order read(String heard, Iterable<String> apps) {
        String h = " " + plain(heard) + " ";
        if (refused(h)) return none();
        if (GONE.matcher(h).find() || LETS.matcher(h).find()) {
            boolean others = OTHERS.matcher(h).find();
            Matcher to = TOWARD.matcher(h);
            String place = to.find() ? to.group(1).trim() : between(h);
            boolean longer = place.split(" ").length > 2 && !words("(?:" + HOME_IS + "|" + WORK_IS + ")(?= $)").matcher(" " + place + " ").find(); // "Home Town Cafe" is not home.
            if (!others && !longer && HOME.matcher(h).find()) return new Orders.Order("home", "");
            if (!others && !longer && WORK.matcher(h).find()) return new Orders.Order("work", "");
            Orders.Order o = row(h);
            if (o.what.equals("fuel") || o.what.equals("parking")) return o;
            if (!place.isEmpty() && !NOT_A_PLACE.matcher(" " + place + " ").find()) return new Orders.Order("go", place);
            if (!o.what.equals("unknown")) return o;
        }
        Orders.Order o = row(h);
        return o.what.equals("unknown") || o.what.equals("play") ? app(h, apps, o) : o;
    }

    /** Said not to, or about something this display can't do: then no other guess should be tried either. */
    static boolean refused(String heard) { return ((Pattern) MEANT[0][1]).matcher(" " + plain(heard) + " ").find(); }

    private static Orders.Order none() { return new Orders.Order("unknown", ""); }

    private static Orders.Order row(String h) {
        next: for (int i = 1; i < ROWS.length; i++) {
            for (int k = 1; k < ROWS[i].length; k++) if (((Pattern) MEANT[i][k]).matcher(h).find() == ROWS[i][k].startsWith("!")) continue next;
            String[] w = ROWS[i][0].split(":");
            return new Orders.Order(w[0], w.length > 1 ? w[1] : "");
        }
        return none();
    }

    private static String between(String h) {
        Matcher end = AFTER.matcher(h);
        if (!end.find()) return "";
        return BEFORE.matcher(h.substring(0, end.start()) + " ").replaceFirst(" ").trim();
    }

    // ---- App names: written in English letters on the display, heard in Hindi ones ----
    private static final Pattern VERB = words(OPEN), YOUTUBE = words("यूट्यूब|यू ट्यूब|youtube|you tube");

    private static Orders.Order app(String h, Iterable<String> apps, Orders.Order or) {
        if (!VERB.matcher(h).find()) return or;
        String[] said = latin(h).trim().split(" ");
        java.util.Set<String> runs = new java.util.HashSet<>(); // "You tube" may come as two words.
        for (int i = 0; i < said.length; i++) { StringBuilder b = new StringBuilder(); for (int k = i; k < Math.min(said.length, i + 4); k++) runs.add(bones(b.append(said[k]).toString())); }
        String best = null;
        int most = 1; // One letter fits by chance.
        for (String a : apps) {
            String b = bones(latin(plain(a)).replace(" ", ""));
            if (b.length() > most && runs.contains(b)) { best = a; most = b.length(); }
        }
        if (best == null && YOUTUBE.matcher(h).find()) return new Orders.Order("open", "Videos"); // Without its own app, whatever plays videos here.
        return best == null ? or : new Orders.Order("open", best);
    }

    private static final String FROM = "अआइईउऊऋएऐओऔऑकखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसहािीुूृेैोौॉंः";
    private static final String[] TO = ("a aa i ee u oo ri e ai o au o k kh g gh n ch chh j jh n t th d dh n t th d dh n p ph b bh m y r l v sh sh s h aa i ee u oo ri e ai o au o n h").split(" ");

    /** Hindi letters as people type them: गाना becomes gaanaa. English letters stay. */
    static String latin(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i), then = i + 1 < s.length() ? s.charAt(i + 1) : ' ';
            int at = FROM.indexOf(c);
            if (at >= 0) b.append(TO[at]); else if (c != '\u094d') b.append(c);
            boolean consonant = c >= '\u0915' && c <= '\u0939', bare = then >= '\u0904' && then <= '\u0939' || then == '\u0902';
            if (consonant && bare) b.append('a');
        }
        return b.toString();
    }

    /** The consonants, with those that sound alike made one: YouTube and यूट्यूब both give ytb. */
    static String bones(String latin) {
        return latin.replace("ph", "f").replaceAll("ch(?=[rl])", "k").replace("ck", "k").replace("tion", "shn").replaceAll("(?<=[a-z])y|(?<=[aeiou])[yw]", "").replaceAll("c(?=[eiy])", "s").replaceAll("c(?!h)", "k").replace("q", "k").replace("x", "ks").replace("w", "v").replace("z", "j").replaceAll("(?<=[^ ])[aeiouh]", "").replaceAll("([a-z])\\1+", "$1").trim();
    }
}
