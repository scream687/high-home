package app.carhome.launcher;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;

public class LogicTest {
    static double[] h(double v) { double[] a = new double[24]; Arrays.fill(a, v); return a; }
    static final double[] DRY = {0, 0, 0, 0, 0};
    static final int[] CALM = {0, 0, 0, 0, 0};
    static Logic.Sky sky(double t, int c, double vis, double gust, double[] r, int[] k) { return Logic.sky(t, c, vis, gust, true, r, k); }

    @Test public void aqiMatchesIndianBands() {
        assertEquals(50, Logic.aqi(h(30), h(20)));
        assertEquals(100, Logic.aqi(h(60), h(20)));
        assertEquals(300, Logic.aqi(h(120), h(20)));
        assertEquals(200, Logic.aqi(h(10), h(250)));
        assertEquals(412, Logic.aqi(h(266), h(289)), 1);   // Delhi, 24 December 2026
        assertEquals(500, Logic.aqi(h(900), h(900)));
        assertEquals("severe", Logic.AQI_WORD[Logic.band(412, Logic.AQI_TOP)]);
        assertEquals("satisfactory", Logic.AQI_WORD[Logic.band(100, Logic.AQI_TOP)]);
        assertEquals("moderate", Logic.AQI_WORD[Logic.band(101, Logic.AQI_TOP)]);
    }
    @Test public void aqiNeedsEnoughHours() {
        double[] few = h(Double.NaN); for (int i = 0; i < 15; i++) few[i] = 100;
        assertEquals(0, Logic.aqi(few, h(Double.NaN)));
        few[15] = 100; assertTrue(Logic.aqi(few, h(Double.NaN)) > 0);
        assertEquals(50, Logic.aqi(h(Double.NaN), h(50)));
    }
    @Test public void calmWeatherHasNoAlert() {
        Logic.Sky s = sky(24, 0, 5000, 16, DRY, CALM);
        assertNull(s.alert); assertEquals("Clear", s.text); assertEquals("sun", s.icon);
        assertEquals("moon", Logic.sky(12, 0, 5000, 5, false, DRY, CALM).icon);
        assertNull(sky(41.9, 0, 5000, 49, DRY, CALM).alert);
        assertNull(sky(20, 45, 900, 5, DRY, CALM).alert);
        assertNull("unknown visibility is not fog", sky(20, 0, Double.NaN, 5, DRY, CALM).alert);
        assertNull("light rain already falling is no news", sky(20, 61, 5000, 5, new double[] {0.5, 0.5, 0.5, 0, 0}, CALM).alert);
    }
    @Test public void alerts() {
        Logic.Sky f = sky(9, 45, 150, 5, DRY, CALM);
        assertEquals("Dense fog", f.alert); assertEquals("See 150 m, 9°", f.text);
        assertEquals("Fog", sky(9, 45, 200, 5, DRY, CALM).alert);
        assertEquals("Fog", sky(9, 45, 499, 5, DRY, CALM).alert);
        Logic.Sky r = sky(24, 3, 5000, 5, new double[] {0, 0, 0, 0.4, 1}, CALM);
        assertEquals("Rain soon", r.alert); assertEquals("In 30 min, 24°", r.text);
        assertEquals("Heavy rain", sky(24, 65, 5000, 5, new double[] {3, 3, 3, 3, 3}, CALM).alert);
        assertEquals("Storm soon", sky(27, 3, 5000, 5, new double[] {0, 0, 1, 1, 1}, new int[] {3, 3, 95, 95, 95}).alert);
        assertEquals("Storm now", sky(27, 96, 5000, 90, DRY, CALM).alert);
        assertEquals("Strong wind", sky(45, 0, 5000, 50, DRY, CALM).alert);
        assertEquals("Very hot", sky(42, 0, 5000, 10, DRY, CALM).alert);
        assertEquals("fog comes first", "Dense fog", sky(9, 95, 100, 90, new double[] {5, 5, 5, 5, 5}, CALM).alert);
    }
    static long ist(int y, int mo, int d, int h, int mi) { return java.time.ZonedDateTime.of(y, mo, d, h, mi, 0, 0, java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(); }
    @Test public void sunriseAndSunsetInDelhi() { // 24 Dec: about 7:11 and 17:30. 21 June: about 5:24 and 19:22.
        assertFalse(Logic.isDay(ist(2026, 12, 24, 7, 3), 28.6, 77.2)); assertTrue(Logic.isDay(ist(2026, 12, 24, 7, 19), 28.6, 77.2));
        assertTrue(Logic.isDay(ist(2026, 12, 24, 17, 22), 28.6, 77.2)); assertFalse(Logic.isDay(ist(2026, 12, 24, 17, 38), 28.6, 77.2));
        assertFalse(Logic.isDay(ist(2026, 6, 21, 5, 16), 28.6, 77.2)); assertTrue(Logic.isDay(ist(2026, 6, 21, 5, 32), 28.6, 77.2));
        assertTrue(Logic.isDay(ist(2026, 6, 21, 19, 14), 28.6, 77.2)); assertFalse(Logic.isDay(ist(2026, 6, 21, 19, 30), 28.6, 77.2));
    }
    @Test public void kilometresSinceARefuel() {
        Logic.DriveLog l = new Logic.DriveLog();
        assertEquals(0, l.since(0), 0);
        for (int i = 1; i <= 1000; i++) l.add(i * 1000L, 0.05);           // 50 km
        assertEquals(50, l.since(0), 1e-6);
        assertEquals(25, l.since(500_000), 2.1);
        assertEquals(0, l.since(2_000_000), 2.1);
        Logic.DriveLog back = Logic.DriveLog.parse(l.save());
        assertEquals(l.total, back.total, 0.001); assertEquals(l.since(500_000), back.since(500_000), 0.002);
        back.forgetBefore(500_000);
        assertTrue(back.size() < l.size()); assertEquals(l.since(500_000), back.since(500_000), 0.002);
    }
    @Test public void driveLogSurvivesBadData() {
        assertEquals(0, Logic.DriveLog.parse("").total, 0);
        assertEquals(12.5, Logic.DriveLog.parse("12.5;1000:x").total, 0);
        Logic.DriveLog l = new Logic.DriveLog(); l.add(5_000_000, 3); l.add(1_000, 3);   // clock jumped back
        assertEquals(6, l.total, 0); assertEquals(6, l.since(0), 0);
    }
    @Test public void tripStartsStopsAndSurvivesAJam() {
        Logic.Trip t = new Logic.Trip(); long n = 0;
        assertFalse("one odd reading is not driving", t.update(n += 1000, 30, 0)); assertFalse(t.update(n += 1000, 0, 0));
        t.update(n += 1000, 20, 0.005); assertTrue(t.update(n += 1000, 20, 0.005)); assertEquals(Logic.Trip.DRIVE, t.mode);
        for (int i = 0; i < 600; i++) t.update(n += 1000, 36, 0.01);
        assertEquals(6, t.km, 0.02); assertEquals(10, t.minutes());
        for (int i = 0; i < 59; i++) t.update(n += 1000, 0, 0);
        assertEquals("a short stop is still driving", Logic.Trip.DRIVE, t.mode);
        t.update(n += 1000, 0, 0); t.update(n += 1000, 0, 0); assertEquals(Logic.Trip.PARKED, t.mode); assertEquals(10, t.minutes());
        for (int i = 0; i < 300; i++) t.update(n += 1000, 0, 0);
        t.update(n += 1000, 20, 0); t.update(n += 1000, 20, 0); assertEquals("five minutes in a jam: same trip", 6, t.km, 0.02);
        for (int i = 0; i < 700; i++) t.update(n += 1000, 0, 0);
        t.update(n += 1000, 20, 0); t.update(n += 1000, 20, 0); assertEquals("after a long stop: new trip", 0, t.km, 0.001);
        for (int i = 0; i < 100; i++) t.update(n += 1000, -1, 0);
        assertEquals("no signal in an underpass", Logic.Trip.DRIVE, t.mode);
    }
    @Test public void distanceIgnoresDriftAndJumps() {
        assertEquals(0.01, Logic.kmBetween(1, 9, true, 10, 5), 1e-9);
        assertEquals(0, Logic.kmBetween(1, 3, true, 0.5, 5), 0);
        assertEquals(0.6, Logic.kmBetween(60, 600, true, 10, 10), 1e-9);
        assertEquals("a jump", 0, Logic.kmBetween(10, 5000, false, 0, 10), 0);
        assertEquals(0, Logic.kmBetween(-1, 100, true, 10, 5), 0);
    }
    @Test public void meter() {
        for (int r = 0; r < 5; r++) { assertEquals(0, Logic.lit(0, r)); assertEquals(84, Logic.lit(1, r)); assertEquals(84, Logic.lit(1.4, r)); assertTrue(Logic.lit(0.01, r) >= 1); }
        assertTrue(Logic.lit(0.5, 0) > Logic.lit(0.5, 4));
    }
    @Test public void welcomeVoice() {
        long now = 1_800_000_000_000L;
        assertTrue(Logic.welcome(now, 0)); assertFalse(Logic.welcome(now, now - 9 * 60000)); assertTrue(Logic.welcome(now, now - 10 * 60000)); assertTrue(Logic.welcome(1_640_000_000_000L, now));
    }
    @Test public void words() {
        assertEquals("1:05", Logic.timer(65_000)); assertEquals("1:01:05", Logic.timer(3_665_000)); assertEquals("0:00", Logic.timer(-5));
        assertEquals("Expires in 12 days", Logic.expiry(12)); assertEquals("Expired 1 day ago", Logic.expiry(-1)); assertEquals("Expires today", Logic.expiry(0));
        assertEquals("₹1,02,940", Logic.money("₹", 102940)); assertEquals("₹2,940", Logic.money("₹", 2940.4)); assertEquals("₹0", Logic.money("₹", 0)); assertEquals("₹999", Logic.money("₹", 999)); assertEquals("₹1,23,45,678", Logic.money("₹", 12345678));
        assertEquals("yesterday", Logic.ago(86400000L * 5 + 1, 86400000L * 5 - 1)); assertEquals("6 days ago", Logic.ago(86400000L * 9, 86400000L * 3)); assertEquals("", Logic.ago(0, 86400000L * 3));
    }
    @Test public void usAirQuality() {
        assertEquals("good", Logic.US_WORD[Logic.band(50, Logic.US_TOP)]); assertEquals("moderate", Logic.US_WORD[Logic.band(51, Logic.US_TOP)]);
        assertEquals("unhealthy", Logic.US_WORD[Logic.band(151, Logic.US_TOP)]); assertEquals("hazardous", Logic.US_WORD[Logic.band(900, Logic.US_TOP)]);
        assertEquals(Logic.US_TOP.length, Logic.US_WORD.length);
    }
    @Test public void winterAlerts() {
        assertEquals("Snow", sky(-2, 73, 5000, 5, DRY, CALM).alert); assertEquals("snow", Logic.icon(73, true));
        assertEquals("Icy rain", sky(0, 66, 5000, 5, DRY, CALM).alert);
        assertEquals("Icy roads", sky(1, 61, 5000, 5, new double[] {0.5, 0, 0, 0, 0}, CALM).alert);
        assertEquals("Snow soon", sky(-1, 3, 5000, 5, new double[] {0, 0, 1, 1, 1}, CALM).alert);
    }
    @Test public void cngStaysInKg() {
        try {
            assertEquals("kg", Logic.volumeUnit(true)); assertEquals("L", Logic.volumeUnit(false)); assertEquals("km per kg", Logic.economyUnit(true)); assertEquals(26, Logic.economy(26, true), 1e-9);
            Logic.units = Logic.US;
            assertEquals(6, Logic.volume(6, true), 1e-9); assertEquals("miles per kg", Logic.economyUnit(true)); assertEquals(16.2, Logic.economy(26, true), .05);
            assertEquals("gal", Logic.volumeUnit(false)); assertEquals(35.3, Logic.economy(15, false), .05);
        } finally { Logic.units = Logic.METRIC; }
    }
    @Test public void units() {
        try {
            assertEquals(Logic.US, Logic.unitsFor("US")); assertEquals(Logic.UK, Logic.unitsFor("GB")); assertEquals(Logic.METRIC, Logic.unitsFor("IN"));
            Logic.units = Logic.US;
            assertEquals(62.1, Logic.dist(100), .05); assertEquals("70\u00b0", Logic.deg(21)); assertEquals(35.3, Logic.economy(15), .05); assertEquals(1, Logic.volume(3.785411784), 1e-9);
            assertTrue("no signal stays below zero", Logic.dist(-1) < 0);
            Logic.units = Logic.UK;
            assertEquals("21\u00b0", Logic.deg(21)); assertEquals(42.4, Logic.economy(15), .05);
        } finally { Logic.units = Logic.METRIC; }
        assertEquals("$1,234,567", Logic.money("$", 1234567)); assertEquals("\u20b912,34,567", Logic.money("\u20b9", 1234567)); assertEquals("$950", Logic.money("$", 950));
    }
    /** Any window a car display could give: panels inside the screen, none overlapping, none smaller than designed. */
    @Test public void panelsFitEveryScreen() {
        for (int w = 320; w <= 3840; w += 47) for (int h = 240; h <= 2400; h += 41) {
            Logic.Grid g = new Logic.Grid(w, h);
            int[] a = g.sheet; String at = w + "x" + h;
            assertTrue(at, g.w * g.scale <= w + 1 && g.h * g.scale <= h + 1 && a[0] + a[2] <= g.w && a[1] + a[3] <= g.h);
            assertTrue(at + " too small", g.w >= 912 && g.h >= 660 && a[2] >= 780 && a[3] >= 628);
        }
    }
    // Downloads
    private static String copy(byte[] in, int size, String sum) {
        java.util.List<Integer> done = new java.util.ArrayList<>();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try { Logic.copyExactly(new java.io.ByteArrayInputStream(in), out, size, sum, done::add); } catch (java.io.IOException e) { return "refused"; }
        assertArrayEquals(in, out.toByteArray());
        assertEquals("ends at 100%", 100, (int) done.get(done.size() - 1));
        return "copied";
    }
    @Test public void onlyTheExactFileIsInstalled() throws Exception {
        byte[] file = new byte[200_000];
        for (int i = 0; i < file.length; i++) file[i] = (byte) (i * 31);
        StringBuilder sum = new StringBuilder();
        for (byte b : java.security.MessageDigest.getInstance("SHA-256").digest(file)) sum.append(String.format("%02x", b));
        assertEquals("copied", copy(file, file.length, sum.toString()));
        assertEquals("cut short", "refused", copy(java.util.Arrays.copyOf(file, 199_999), file.length, sum.toString()));
        assertEquals("too long", "refused", copy(java.util.Arrays.copyOf(file, 200_001), file.length, sum.toString()));
        file[100_000]++;
        assertEquals("one byte changed", "refused", copy(file, file.length, sum.toString()));
        assertEquals("no sum given", "copied", copy(file, file.length, null));
        assertEquals("no sum given, cut short", "refused", copy(java.util.Arrays.copyOf(file, 199_999), file.length, null));
        // A sum that starts with zeros must keep them: SHA-256 of "39" begins with 0b.
        assertEquals("copied", copy("39".getBytes(), 2, "0b918943df0962bc7a1824c0555a389347b4febdc7cf9d1254406d80ce44e3f9"));
    }

    @Test public void findsTheNewestRelease() throws Exception {
        assertEquals("1.0.1", Logic.release("/mrtanmaypandey/car-home/releases/tag/v1.0.1"));
        for (String no : new String[] {"/mrtanmaypandey/car-home/releases", "/mrtanmaypandey/car-home/releases/tag/v1.2-beta", "/mrtanmaypandey/car-home/releases/tag/v", "/login", ""}) {
            try { Logic.release(no); fail(no); } catch (java.io.IOException expected) { }
        }
        assertTrue(Logic.newer("1.1.0", "1.0.1"));
        assertTrue("numbers, not letters", Logic.newer("1.10.0", "1.9.9"));
        assertTrue(Logic.newer("1.1.1", "1.1"));
        assertFalse("the same", Logic.newer("1.1", "1.1.0"));
        assertFalse("older", Logic.newer("1.0.1", "1.1.0"));
        assertFalse("older", Logic.newer("1.9", "2.0"));
    }

    @Test public void understandsWhatTheDriverSays() {
        java.util.List<String> apps = java.util.Arrays.asList("Music", "Radio", "Spotify", "\u0917\u093e\u0928\u093e");
        String[][] all = {{"take me home", "home"}, {"take me home please", "home"}, {"please take me to the office", "work"}, {"take me to work", "work"}, {"find a petrol pump", "fuel"}, {"open car play", "carplay"},
            {"play some music", "play"}, {"unmute", "unmute"}, {"mute", "mute"}, {"next song", "next"}, {"open spotify", "open:Spotify"}, {"open radio [unk]", "open:Radio"},
            {"navigate to home town cafe", "go:home town cafe"}, {"take me to india gate", "go:india gate"}, {"start the parking timer", "timer"}, {"stop the parking timer", "timer off"}, {"Will it rain?", "weather"}, {"I like bananas", "unknown"}, {"", "unknown"}, {null, "unknown"}};
        for (String[] one : all) assertEquals(one[0], one[1], Orders.read(one[0], apps).toString());
        assertEquals("previous", Orders.read("go back to the last track", apps).toString());
        assertEquals("cancel", Orders.read("go back", apps).toString());
        assertEquals("open:Videos", Orders.read("यूट्यूब खोलो", apps).toString());
        assertEquals("a guess can be rude", "unknown", Orders.read("चिकनी चूत ले चलो", apps).toString());
        for (String s : COMMON) assertNotEquals(s, "unknown", Orders.read(s, java.util.Arrays.asList("Maps", "YouTube", "Videos", "Phone")).what);
    }

    @Test public void understandsFreeHindiAndEnglish() {
        java.util.List<String> apps = java.util.Arrays.asList("Music", "Radio", "Videos", "Phone", "Maps", "YouTube", "Spotify", "WhatsApp", "Camera", "Gallery", "Chrome", "NewPipe", "Metrolist", "Auxio", "LocalSend", "Calculator", "DiPlay", "Settings");
        String[][] all = {
            {"यार ये गाना अच्छा नहीं है कोई दूसरा लगा दो", "next"}, {"थोड़ी आवाज़ बढ़ा दो सुनाई नहीं दे रहा", "louder"}, {"मुझे जल्दी से घर पहुंचना है", "home"},
            {"गाड़ी में पेट्रोल खत्म होने वाला है", "fuel"}, {"गाड़ी कहाँ खड़ी करूं", "parking"}, {"मुझे कनॉट प्लेस जाना है", "go:कनॉट प्लेस"},
            {"राजीव चौक ले चलो", "go:राजीव चौक"}, {"यूट्यूब खोलो", "open:YouTube"}, {"स्पॉटिफाई खोल दो", "open:Spotify"},
            {"व्हाट्सएप खोलो", "open:WhatsApp"}, {"कैमरा चालू करो", "open:Camera"}, {"पिछला गाना फिर से चलाओ", "previous"},
            {"गाने की आवाज़ बहुत तेज है थोड़ा कम कर दो", "quieter"}, {"आज कितनी गाड़ी चलाई", "trip"}, {"क्या आज बारिश होगी", "weather"},
            {"लाल किला जाने का रास्ता बताओ", "go:लाल किला"}, {"स्क्रीन बहुत चमक रही है डार्क कर दो", "dark"}, {"गाना बदलो", "next"},
            {"गाना बंद कर दो यार", "pause"}, {"म्यूजिक चालू करो", "play"}, {"रेडियो लगाओ", "open:Radio"},
            {"कार प्ले खोलो", "carplay"}, {"कार प्ले चलाओ ना", "carplay"}, {"एसी की आवाज़ ज्यादा है वॉल्यूम बढ़ाओ", "louder"},
            {"आवाज़ तेज करो", "louder"}, {"आवाज़ बहुत तेज है", "quieter"}, {"आवाज बंद करो", "mute"},
            {"गाना रोको", "pause"}, {"ऑफिस चलो", "work"}, {"ऑफिस के लिए देर हो रही है ऑफिस ले चलो", "work"},
            {"दोस्त के घर ले चलो", "go:दोस्त के घर"}, {"पास में पेट्रोल पंप कहाँ है", "fuel"}, {"सीएनजी भरवानी है", "fuel"},
            {"पार्किंग ढूंढो", "parking"}, {"पार्किंग का टाइमर चालू करो", "timer"}, {"टाइमर बंद करो", "timer off"},
            {"टाइम क्या हुआ है", "time"}, {"कितने बजे हैं", "time"}, {"हवा कैसी है आज", "air"},
            {"स्क्रीन दिख नहीं रही धूप में", "light"}, {"लाइट मोड कर दो", "light"}, {"रहने दो", "cancel"},
            {"टेक मी होम", "home"}, {"टेक मी टू द एयरपोर्ट", "go:एयरपोर्ट"}, {"नेक्स्ट सॉन्ग प्लीज", "next"},
            {"वॉल्यूम थोड़ा डाउन कर दो", "quieter"}, {"मेरी स्पीड क्या है", "speed"}, {"फोन लगाना है", "open:Phone"},
            {"i want to go to india gate", "go:india gate"}, {"can you turn the volume down a little", "quieter"}, {"this song is boring", "next"},
            {"let's go home", "home"}, {"i need to reach office fast", "work"}, {"switch to youtube", "open:YouTube"},
            {"मुझे भूख लगी है", "unknown"}, {"बच्चा रो रहा है", "unknown"}, {"खिड़की बंद करो", "unknown"},
            {"अरे यार क्या कर रहा है", "unknown"}, {"कल मीटिंग है ना", "unknown"}, {"वो घर चला गया", "unknown"},
            {"गाना मत बदलो", "unknown"}, {"चलो ठीक है", "unknown"}, {"तुम कितने बजे आओगे", "unknown"},
            {"मुझे सोने जाना है", "unknown"}, {"उसका फोन आया था", "unknown"}, {"दरवाज़ा खोलो", "unknown"},
            {"लाइट बंद कर दो", "unknown"}, {"मम्मी को बता देना", "unknown"}, {"दो किलो आलू लेना है", "unknown"},
            {"चलो खाना खाते हैं", "unknown"}, {"he went home yesterday", "unknown"}, {"i told him to go to sleep", "unknown"},
            {"भाई घर की तरफ मोड़ लो अब", "home"}, {"सीधा घर ले चलो यार", "home"}, {"दफ्तर पहुंचना है जल्दी", "work"},
            {"टंकी खाली हो रही है", "fuel"}, {"पास में कोई पेट्रोल पंप है क्या", "fuel"}, {"गाड़ी लगाने की जगह ढूंढो", "parking"},
            {"कुछ बढ़िया सा म्यूजिक लगा दो", "play"}, {"कोई अच्छा सा गाना सुना दो", "play"}, {"गाना पॉज कर दो एक मिनट", "pause"},
            {"ये वाला नहीं दूसरा गाना चला", "next"}, {"अरे ये गाना हटा कोई और लगा", "next"}, {"पहले वाला गाना वापस लगाओ", "previous"},
            {"आवाज़ थोड़ी सी और तेज कर", "louder"}, {"कुछ सुनाई नहीं दे रहा है", "louder"}, {"साउंड थोड़ा धीमा कर देना", "quieter"},
            {"एकदम चुप करा दो इसको", "mute"}, {"आंखों में लग रही है स्क्रीन की रोशनी", "dark"}, {"धूप में स्क्रीन नहीं दिख रही", "light"},
            {"मौसम का हाल बताओ", "weather"}, {"छाता ले जाना पड़ेगा क्या", "weather"}, {"टाइम बता दो ज़रा", "time"},
            {"आज हम कितने किलोमीटर चले", "trip"}, {"मैप खोल दो", "open:Maps"}, {"गैलरी दिखाओ", "open:Gallery"},
            {"क्रोम खोलना", "open:Chrome"}, {"करोल बाग मेट्रो स्टेशन तक ले चलो", "go:करोल बाग मेट्रो स्टेशन"}, {"हमें इंडिया गेट जाना है", "go:इंडिया गेट"},
            {"नेविगेट करो सरोजिनी नगर", "go:सरोजिनी नगर"}, {"मामा जी के घर चलो", "go:मामा जी के घर"}, {"एफएम चालू करो", "open:Radio"},
            {"आईफोन कनेक्ट करो", "carplay"}, {"play something else", "next"}, {"bring me home", "home"},
            {"where can we fill petrol", "fuel"}, {"i can't hear anything", "louder"}, {"it's way too loud", "quieter"},
            {"how do i get to lotus temple", "go:lotus temple"}, {"show me some videos", "open:Videos"}, {"any chance of rain tonight", "weather"},
            {"आज सब्ज़ी क्या बनानी है", "unknown"}, {"सीट बेल्ट लगा लो", "unknown"}, {"हॉर्न मत बजाओ", "unknown"},
            {"वो आदमी बहुत तेज चला रहा है", "unknown"}, {"एसी तेज कर दो", "unknown"}, {"भैया थोड़ा साइड में रोकना", "unknown"},
            {"मेरा सिर दर्द कर रहा है", "unknown"}, {"पापा ऑफिस से आ गए क्या", "unknown"}, {"कल स्कूल की छुट्टी है", "unknown"},
            {"बिल कितना आया", "unknown"}, {"बहुत ट्रैफिक है आज", "unknown"}, {"लाल बत्ती है रुको", "unknown"},
            {"she is going to have a baby", "unknown"}, {"what a lovely house", "unknown"}};
        for (String[] one : all) { Orders.Order o = Orders.read(one[0], apps); assertEquals(one[0], Meaning.plain(one[1]), Meaning.plain(o.toString())); }
    }

    // ---- Factory apps, checked against the 126 apps found on the owner's display ----
    static java.util.List<String> display() throws java.io.IOException { return java.nio.file.Files.readAllLines(java.nio.file.Paths.get("test/unit/display.txt")); }

    @Test public void factoryAppsOfferedOnTheRealDisplay() throws Exception {
        java.util.Set<String> safe = new java.util.TreeSet<>(), choice = new java.util.TreeSet<>();
        for (String pkg : display()) { Factory.App a = Factory.find(pkg); if (a != null) (a.safe ? safe : choice).add(pkg); }
        assertEquals(new java.util.TreeSet<>(Arrays.asList("com.adups.fota", "com.adups.fota.sysoper", "com.android.galaxy4", "com.android.wallpaper.holospiral",
            "com.google.android.apps.pdfviewer", "com.google.android.feedback", "com.hcn.autouserguide", "com.mediatek.mtklogger", "com.mediatek.ygps")), safe);
        assertEquals(new java.util.TreeSet<>(Arrays.asList("carhome.launcher", "com.abfota.systemUpdate", "com.android.chrome", "com.baidu.map.location", "com.termux", "org.fdroid.fdroid")), choice);
    }
    @Test public void factoryAppsTheCarNeedsAreNeverOffered() throws Exception {
        for (String pkg : new String[] {"com.hcn.autoradio", "com.hcn.swc", "com.hcn.autocan", "com.hcn.bluetoothservice", "com.hcn.mediaservice", "com.hcn.autosource", "com.hcn.autoeq",
            "com.hcn.mcuupgrade", "com.hcn.autosetting", "com.auto.hcamera", "com.autochips.bluetooth", "com.android.launcher3", "com.android.systemui", "com.android.settings",
            "com.google.android.gms", "com.google.android.webview", "com.google.android.packageinstaller", "com.mediatek.thermalmanager", "carhome.custom", "android"}) {
            assertNull(pkg, Factory.find(pkg));
            assertNotEquals(pkg, "", Factory.needed(pkg));
        }
    }
    @Test public void appsTheOwnerKeepsAreNeverOffered() {
        for (String pkg : new String[] {"com.google.android.youtube", "com.google.android.apps.maps", "com.spotify.music", "com.apple.android.music"}) {
            assertNull(pkg, Factory.find(pkg));
            assertEquals(pkg, "Apps you chose to keep", Factory.needed(pkg));
        }
    }
    @Test public void everyAppLeftOnHasAReason() throws Exception {
        assertEquals("The car's own parts: radio, sound, camera, steering buttons", Factory.needed("com.hcn.swc"));
        assertEquals("The factory home screen, to go back to if High Home ever fails", Factory.needed("com.android.launcher3"));
        assertEquals("The factory home screen's looks. They don't run by themselves", Factory.needed("com.hcn.auto.theme.md03"));
        assertEquals("Android and Google parts that other apps use", Factory.needed("com.google.android.gms"));
        assertEquals("Not known to High Home, so better left on", Factory.needed("com.example"));
    }
    @Test public void theWebEngineStaysOnWhenChromeIsOffered() {
        assertFalse(Factory.find("com.android.chrome").safe);
        assertNull(Factory.find("com.google.android.webview"));
    }
    @Test public void eachProcessorGetsItsOwnBrowserFile() {
        assertTrue(Get.browser(new String[] {"arm64-v8a", "armeabi-v7a"})[Get.FILE].endsWith("arm64-v8a-release.apk"));
        assertTrue(Get.browser(new String[] {"armeabi-v7a", "armeabi"})[Get.FILE].endsWith("armeabi-v7a-release.apk"));
        assertTrue(Get.browser(new String[] {"x86_64"})[Get.FILE].endsWith("universal-release.apk"));
        assertTrue(Get.browser(null)[Get.FILE].endsWith("universal-release.apk"));
    }
    @Test public void everythingNeedleCanPickIsAskedAbout() throws Exception {
        String tools = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("lib/arm64-v8a/libneedletools.so")), "UTF-8");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"name\": ?\"([a-z_]+)\", ?\"description").matcher(tools);
        int n = 0;
        for (; m.find(); n++) assertFalse(m.group(1), Needle.question(Needle.order(m.group(1), "Jaipur")).isEmpty());
        assertEquals(19, n);
        assertNull(Needle.order("open_app", " "));
        assertNull(Needle.order("sell_the_car", ""));
    }
    @Test public void lowStorageIsNoticedBeforeItIsFull() {
        assertTrue(Logic.storageLow(0));
        assertTrue(Logic.storageLow(499_000_000L));
        assertFalse(Logic.storageLow(500_000_000L));
        assertEquals("0.1 GB free", Logic.storage(126_000_000L));
        assertEquals("12.3 GB free", Logic.storage(12_300_000_000L));
    }
    /** The voice model writes English words in English letters, also inside a Hindi sentence, and adds full stops and commas. */
    @Test public void hindiAndEnglishLettersInOneSentence() {
        String[][] all = {{"मेरी speed क्या है.", "speed"}, {"Volume बढ़ाओ.", "louder"}, {"थोड़ा volume कम कर दो", "quieter"}, {"Petrol pump कहाँ है?", "fuel"}, {"Parking ढूंढो.", "parking"},
            {"आज weather कैसा है?", "weather"}, {"YouTube खोलो.", "open:YouTube"}, {"CarPlay चालू करो.", "carplay"}, {"अगला song लगाओ!", "next"}, {"मुझे office जाना है.", "work"}, {"FM चालू करो.", "open:Radio"},
            {"हमें India Gate जाना है.", "go:india gate"}, {"Music बंद करो.", "pause"}, {"Time क्या हुआ है?", "time"}, {"Setting खोलो", "settings"}};
        for (String[] s : all) assertEquals(s[0], s[1], Orders.read(s[0], Arrays.asList("Maps", "YouTube", "Videos", "Phone", "Radio")).toString());
    }
    private static final java.util.List<String> COMMON = java.util.Arrays.asList(
        "गाना बदलो", "अगला गाना", "नेक्स्ट सांग", "नेक्स्ट गाना लगाओ", "गाना चेंज करो", "पिछला गाना", "प्रीवियस सांग", "लास्ट सांग",
        "गाना चलाओ", "म्यूजिक चलाओ", "प्ले म्यूजिक", "प्ले सांग", "म्यूजिक बंद करो", "गाना बंद करो", "गाना रोको", "स्टॉप म्यूजिक",
        "पॉज म्यूजिक", "वॉल्यूम बढ़ाओ", "आवाज बढ़ाओ", "आवाज तेज करो", "वॉल्यूम अप", "वॉल्यूम कम करो", "आवाज कम करो", "आवाज धीमी करो",
        "वॉल्यूम डाउन", "म्यूट करो", "म्यूट कर दो", "आवाज बंद करो", "आवाज चालू करो", "घर चलो", "घर ले चलो", "टेक मी होम",
        "गो होम", "ऑफिस चलो", "ऑफिस ले चलो", "टेक मी टू ऑफिस", "पेट्रोल पंप ढूंढो", "पेट्रोल पंप कहां है", "पेट्रोल भरवाना है", "सीएनजी पंप ढूंढो",
        "पार्किंग कहां है", "पार्किंग ढूंढो", "पार्किंग टाइमर चालू करो", "टाइमर बंद करो", "रेडियो चलाओ", "रेडियो खोलो", "ओपन रेडियो", "वीडियो चलाओ",
        "ओपन वीडियो", "कार प्ले खोलो", "कार प्ले चलाओ", "ओपन कार प्ले", "मैप खोलो", "ओपन मैप्स", "यूट्यूब खोलो", "ओपन यूट्यूब",
        "सेटिंग खोलो", "ओपन सेटिंग", "स्क्रीन डार्क करो", "डार्क मोड", "नाइट मोड", "लाइट मोड", "स्क्रीन लाइट करो", "मौसम कैसा है",
        "आज मौसम कैसा है", "बारिश होगी क्या", "टाइम क्या हुआ है", "कितने बजे हैं", "टाइम बताओ", "हेल्प", "कैंसिल", "रहने दो");
}
