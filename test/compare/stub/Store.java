package app.carhome.launcher;
final class Store { static String text; static class P { String getString(String k, String d) { return text; } P edit() { return this; } P putString(String a, String b) { return this; } void apply() {} } static P prefs(Object c) { return new P(); } static long now() { return 0; } }
