package app.carhome.launcher;

/** A sports trim: black by night, silver by day, with one red. Amber is kept for warnings. */
final class Palette {
    final boolean light;
    final int bg, panel, line, dot, lit, ink, soft, accent, alert, warn, warnInk, over, raised, onAccent, hero;

    Palette(boolean light) {
        this.light = light;
        bg = light ? 0xFFD9DBDD : 0xFF000000;
        panel = light ? 0xFFF6F6F7 : 0xFF121315;
        line = light ? 0xFFCFD1D4 : 0xFF2C2E32;
        dot = light ? 0xFFA9ADB2 : 0xFF5A5E65;
        lit = light ? 0xFFC8102E : 0xFFE4002B;
        ink = light ? 0xFF0E0F11 : 0xFFF7F7F8;
        soft = light ? 0xFF4A4D52 : 0xFFB9BCC2;
        accent = light ? 0xFFB80F2A : 0xFFFF4D5E;
        alert = light ? 0xFFB3141D : 0xFFC0222D;
        warn = light ? 0xFF8A4A00 : 0xFFF5B14C;
        warnInk = light ? 0xFFFFFFFF : 0xFF17120A;
        raised = light ? 0xFFE2E4E6 : 0xFF24262A;
        hero = 0xFFC8102E;
        onAccent = light ? 0xFFFFFFFF : 0xFFFFFFFF;
        over = light ? 0xFF8A4A00 : 0xFFF5B14C;
    }

    int lowDots() { return light ? 0xFFB56A10 : warn; }
}
