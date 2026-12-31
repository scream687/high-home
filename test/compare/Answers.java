package app.carhome.launcher;

import java.nio.file.*;
import java.util.*;

/** Answers each question the way the Java version does. rust/examples/answers.rs does the same in Rust; compare.sh looks for any difference. */
public class Answers {
    static final List<String> APPS = Arrays.asList("Music", "Radio", "Videos", "Phone", "Maps", "YouTube", "Spotify", "WhatsApp", "Camera", "Gallery", "Chrome", "NewPipe", "Metrolist", "Auxio", "LocalSend", "Calculator", "DiPlay", "Settings", "Café Ñandú", "क्रिकेट", "日本");
    static final List<String> FEW = Arrays.asList("Maps", "Videos", "Phone");
    static double d(String s) { return Double.parseDouble(s); }
    static double[] ds(String s) { return Arrays.stream(s.split(",")).mapToDouble(Double::parseDouble).toArray(); }
    /** 12 significant figures: the last bit of a sum may differ between the two languages. */
    static String n(double v) { return v == 0 ? "0" : new java.math.BigDecimal(v).round(new java.math.MathContext(12)).stripTrailingZeros().toPlainString(); }
    static String sky(Logic.Sky s) { return s.alert + "/" + s.text + "/" + s.icon; }

    static String answer(String[] q) throws Exception {
        switch (q[0]) {
            case "say": return Orders.read(q[1], APPS) + "|" + Orders.read(q[1], FEW);
            case "app": return Meaning.plain(q[1]) + "|" + Meaning.bones(Meaning.latin(Meaning.plain(q[1])));
            case "char": { StringBuilder b = new StringBuilder(); for (int c = Integer.parseInt(q[1]), end = c + 256; c < end; c++) if (Character.isDefined(c) && !(c >= 0xD800 && c < 0xE000)) b.append(c).append('=').append(Meaning.plain("a" + new String(Character.toChars(c)) + "b")).append(' '); return b.toString(); }
            case "num": { double v = d(q[1]); return Math.round(v) + "|" + String.format(Locale.ROOT, "%.0f|%.1f|%.2f|%.3f|%.6f", v, v, v, v, v) + "|" + Logic.money("₹", v) + Logic.money("$", v) + "|" + Logic.deg(v) + "|" + n(Logic.dist(v)) + Logic.distUnit() + Logic.speedUnit() + "|" + n(Logic.volume(v, false)) + Logic.volumeUnit(false) + Logic.volumeUnit(true) + "|" + n(Logic.economy(v, false)) + n(Logic.economy(v, true)) + Logic.economyUnit(false) + Logic.economyUnit(true) + "|" + Logic.lit(v / 100, 0) + "," + Logic.lit(v / 100, 3); }
            case "time": { long a = Long.parseLong(q[1]), b = Long.parseLong(q[2]); return Logic.ago(a, b) + "|" + Logic.expiry(b / 86400000 - a / 86400000) + "|" + Logic.timer(a - b) + "|" + Logic.welcome(a, b) + "|" + Logic.isDay(a, d(q[3]), d(q[4])) + "|" + Logic.hour((int) Math.floorMod(a, 24L)); }
            case "sky": return sky(Logic.sky(d(q[1]), Integer.parseInt(q[2]), d(q[3]), d(q[4]), q[5].equals("1"), ds(q[6]), Arrays.stream(q[7].split(",")).mapToInt(Integer::parseInt).toArray()));
            case "aqi": return Logic.aqi(ds(q[1]), ds(q[2])) + "";
            case "grid": { Logic.Grid g = new Logic.Grid(Integer.parseInt(q[1]), Integer.parseInt(q[2])); return g.w + "," + g.h + "," + Arrays.toString(g.sheet) + "," + Math.round(g.scale * 1e4); }
            case "drive": { Logic.DriveLog l = new Logic.DriveLog(); Logic.Trip t = new Logic.Trip(); long now = 0; StringBuilder b = new StringBuilder(); double[] v = ds(q[1]); for (double kmh : v) for (int i = 0; i < 25; i++) { now += 1000; double km = Logic.kmBetween(1, 50, kmh >= 0, kmh / 3.6, 10); l.add(now, km); if (t.update(now, kmh, km)) b.append(t.mode).append('@').append(now).append(' '); } b.append(t.minutes()).append('|').append(l.save()).append('|').append(Math.round(l.since(now / 2) * 1e6)); l.forgetBefore(now / 3); return b.append('|').append(l.size()).append('|').append(Logic.DriveLog.parse(l.save()).save().equals(l.save())).toString(); }
            case "weather": { Store.text = new String(Files.readAllBytes(Paths.get(q[1])), "UTF-8"); Weather w = Weather.saved(null); if (w == null) return "null"; StringBuilder b = new StringBuilder(w.aqi + "|" + w.india + "|" + w.temp + "|" + w.at + "|" + sky(w.sky)); for (String[] h : w.hours) b.append('|').append(String.join(",", h)); return b.toString(); }
        }
        throw new IllegalArgumentException(q[0]);
    }

    public static void main(String[] a) throws Exception {
        StringBuilder out = new StringBuilder();
        for (String line : Files.readAllLines(Paths.get(a[0]))) {
            String[] q = line.split("\t", -1);
            for (int u = 0; u < (q[0].equals("num") || q[0].equals("sky") || q[0].equals("weather") ? 3 : 1); u++) { Logic.units = u; Logic.h24 = u == 1; out.append(answer(q)).append('\n'); }
        }
        Files.write(Paths.get(a[1]), out.toString().getBytes("UTF-8"));
    }
}
