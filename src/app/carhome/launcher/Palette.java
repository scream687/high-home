package app.carhome.launcher;

/** Frosted glass over a still, soft scene. Amber is kept for warnings. */
final class Palette {
    final boolean light;
    final int bg, panel, line, dot, ink, soft, accent, warn, warnInk, pill, glass, edge;

    Palette(boolean light) {
        this.light = light;
        bg = light ? 0xFFD5E0E7 : 0xFF07101A;
        panel = light ? 0xD9F4F8FA : 0xC20A151F;
        line = light ? 0x26203040 : 0x24FFFFFF;
        dot = light ? 0xFF7E979E : 0xFF5F8790;
        ink = light ? 0xFF0B1B21 : 0xFFFFFFFF;
        soft = light ? 0xFF33454F : 0xFFD0DEE4;
        accent = light ? 0xFF0058B8 : 0xFF6FC3FF;
        warn = light ? 0xFF8A4A00 : 0xFFF5B14C;
        pill = light ? 0x66FFFFFF : 0x33061A22;
        glass = light ? 0x8CFFFFFF : 0x5C08131D;
        edge = light ? 0x99FFFFFF : 0x2EFFFFFF;
        warnInk = light ? 0xFFFFFFFF : 0xFF17120A;
    }

}
