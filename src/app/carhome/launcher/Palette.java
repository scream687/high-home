package app.carhome.launcher;

/** Deep teal by night, pale ice by day. Amber is kept for warnings. */
final class Palette {
    final boolean light;
    final int bg, panel, line, dot, ink, soft, accent, warn, warnInk, pill;

    Palette(boolean light) {
        this.light = light;
        bg = light ? 0xFFB0CBD2 : 0xFF06121B;
        panel = light ? 0xFFF1F6F7 : 0xFF0D2029;
        line = light ? 0xFFC6D3D7 : 0xFF24404A;
        dot = light ? 0xFF7E979E : 0xFF5F8790;
        ink = light ? 0xFF0B1B21 : 0xFFFFFFFF;
        soft = light ? 0xFF28434C : 0xFFD3E8EB;
        accent = light ? 0xFF006472 : 0xFF74DDE4;
        warn = light ? 0xFF8A4A00 : 0xFFF5B14C;
        pill = light ? 0x66FFFFFF : 0x33061A22;
        warnInk = light ? 0xFFFFFFFF : 0xFF17120A;
    }

}
