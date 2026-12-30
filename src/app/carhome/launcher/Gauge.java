package app.carhome.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.PathInterpolator;

/** A sports car's dial with the car inside: speed, or fuel with Fuel log. When driving, the car slides up and the speed takes its place. */
final class Gauge extends View {
    private static final float CX = 220, CY = 262, START = 158, SWEEP = 224;
    private final Palette p;
    private final CarArt car;
    private final float scale;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path hole = new Path();
    private final Typeface figures, words;
    /** The dial changes rarely, so it is drawn once and kept. */
    private Bitmap dots;
    private double share = -1;
    /** The highest speed on the scale. */
    private int top;
    private boolean low, driving, letters;
    private String speed = "", unit = "";
    private boolean over;
    /** 0 shows the car, 1 shows the speed. */
    private float shown;
    private ValueAnimator slide;

    Gauge(Context c, Palette p, Typeface figures, Typeface words, CarArt car, float scale) {
        super(c);
        this.p = p;
        this.figures = figures;
        this.words = words;
        this.car = car;
        this.scale = scale;
        hole.addCircle(CX, CY, 149, Path.Direction.CW);
    }

    /** letters: show E and F. Without Fuel log the band follows the speed instead, on a scale up to top. */
    void level(double share, boolean low, boolean letters, int top) {
        if (top == this.top && share == this.share && low == this.low && letters == this.letters && dots != null) return;
        this.letters = letters;
        this.top = top;
        this.share = share;
        this.low = low;
        if (dots == null) dots = Bitmap.createBitmap(Math.max(1, Math.round(440 * scale)), Math.max(1, Math.round(370 * scale)), Bitmap.Config.ARGB_8888); else dots.eraseColor(0);
        Canvas c = new Canvas(dots);
        c.scale(scale, scale);
        Paint k = new Paint(Paint.ANTI_ALIAS_FLAG);
        k.setStyle(Paint.Style.STROKE);
        // A solid band for the value, with a scale inside it.
        k.setStrokeWidth(12);
        RectF box = new RectF(CX - 192, CY - 192, CX + 192, CY + 192);
        Path all = new Path();
        all.addArc(box, START, SWEEP);
        k.setColor(p.light ? 0xFFB4B8BD : p.raised);
        c.drawPath(all, k);
        if (share > 0) {
            Path on = new Path();
            on.addArc(box, START, (float) (SWEEP * Math.min(1, share)));
            k.setColor(low ? p.lowDots() : p.lit);
            c.drawPath(on, k);
        }
        int steps = letters ? 8 : top / 20;
        Paint n = new Paint(Paint.ANTI_ALIAS_FLAG);
        n.setTypeface(figures);
        n.setTextSize(22);
        n.setTextAlign(Paint.Align.CENTER);
        n.setColor(p.soft);
        for (int t = 0; t <= steps * 4; t++) {
            boolean big = t % 4 == 0;
            double a = Math.toRadians(START + SWEEP * t / (steps * 4f));
            float x = (float) Math.cos(a), y = (float) Math.sin(a), in = big ? 166 : 174;
            k.setStrokeWidth(big ? 4 : 2);
            boolean red = !letters && t >= (steps - 2) * 4; // The last 40 on the scale.
            k.setColor(red ? p.lit : big ? p.ink : p.dot);
            Path tick = new Path();
            tick.moveTo(CX + x * 181, CY + y * 181);
            tick.lineTo(CX + x * in, CY + y * in);
            c.drawPath(tick, k);
            n.setColor(red ? p.accent : p.soft);
            if (big && !letters) c.drawText(String.valueOf(t * 5), CX + x * 146, CY + y * 146 + 7, n);
        }
        invalidate();
        if (!letters) return;
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTypeface(figures);
        t.setTextSize(22);
        t.setTextAlign(Paint.Align.CENTER);
        t.setColor(low ? p.warn : p.soft);
        c.drawText("E", 58, 358, t);
        t.setColor(p.soft);
        c.drawText("F", 382, 358, t);
    }

    void speed(String speed, String unit, boolean over) {
        if (speed.equals(this.speed) && unit.equals(this.unit) && over == this.over) return;
        this.speed = speed;
        this.unit = unit;
        this.over = over;
        if (shown > 0) invalidate();
    }

    void driving(boolean on, boolean animate) {
        if (on == driving && (slide != null || shown == (on ? 1 : 0))) return;
        driving = on;
        if (slide != null) slide.cancel();
        if (!animate) { shown = on ? 1 : 0; invalidate(); return; }
        slide = ValueAnimator.ofFloat(shown, on ? 1 : 0);
        slide.setDuration(750);
        slide.setInterpolator(new PathInterpolator(.3f, .6f, .25f, 1));
        slide.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
        slide.start();
    }

    @Override protected void onDraw(Canvas c) {
        if (dots != null) c.drawBitmap(dots, 0, 0, null);
        c.save();
        c.scale(scale, scale);
        c.clipPath(hole);
        if (shown < 1) {
            car.draw(c, 102, 160 - 110 * shown, Math.round(255 * Math.max(0, 1 - shown * 1.4f)));
        }
        if (shown > 0) {
            int alpha = Math.round(255 * Math.max(0, shown * 1.4f - .4f));
            float y = 110 * (1 - shown);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(over ? p.over : p.ink);
            paint.setAlpha(alpha);
            paint.setTypeface(figures);
            paint.setTextSize(112);
            c.drawText(speed, CX, 256 + y, paint);
            paint.setTypeface(words);
            paint.setTextSize(24);
            c.drawText(unit, CX, 300 + y, paint);
        }
        paint.setAlpha(255);
        c.restore();
    }
}
