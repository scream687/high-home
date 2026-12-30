package app.carhome.launcher;

/** Black cards with hairline edges and one red. Amber is kept for warnings. */
final class Palette {
    final boolean light;
    final int bg, panel, panel2, line, dot, ink, soft, accent, warn, pill, edge;

    Palette(boolean light) {
        this.light = light;
        bg = light ? 0xFFDFE0E3 : 0xFF050506;
        panel = light ? 0xFFF7F7F8 : 0xFF18191C;
        panel2 = light ? 0xFFECEDEF : 0xFF0D0E10;
        line = light ? 0x26000000 : 0x24FFFFFF;
        dot = light ? 0xFF85868C : 0xFF66676B;
        ink = light ? 0xFF141416 : 0xFFF4F4F5;
        soft = light ? 0xFF505158 : 0xFFA6A7AB;
        accent = light ? 0xFFB3121F : 0xFFFF5660;
        warn = light ? 0xFF8A4A00 : 0xFFF5B14C;
        pill = light ? 0x14000000 : 0x12FFFFFF;
        edge = light ? 0x1F000000 : 0x1FFFFFFF;
    }
}
