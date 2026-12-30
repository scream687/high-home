package app.carhome.launcher;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Frosted glass: a piece of the still scene behind, blurred once for the whole screen, with a tint on top. Nothing is blurred while drawing. */
final class Glass extends View {
    private static final int W = 96, H = 60;
    private final Bitmap frost;
    private final int tint;
    private final RectF all;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

    /** x, y: where this piece sits on the screen; w, h: the screen. All in real pixels. */
    Glass(Context c, Bitmap frost, int tint, float x, float y, float w, float h) {
        super(c);
        this.frost = frost;
        this.tint = tint;
        all = new RectF(-x, -y, w - x, h - y);
    }

    @Override protected void onDraw(Canvas c) {
        c.drawBitmap(frost, null, all, paint);
        c.drawColor(tint);
    }

    /** The scene and the car, small and blurred. The car's place is in parts of the screen. */
    static Bitmap frost(Resources r, int scene, int car, float x, float y, float w, float h) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 4;
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(BitmapFactory.decodeResource(r, scene, o), null, new RectF(0, 0, W, H), p);
        if (car != 0) c.drawBitmap(BitmapFactory.decodeResource(r, car, o), null, new RectF(x * W, y * H, (x + w) * W, (y + h) * H), p);
        int[] a = new int[W * H];
        b.getPixels(a, 0, W, 0, 0, W, H);
        for (int i = 0; i < 3; i++) a = blur(blur(a, W, H, 1), W, H, W);
        b.setPixels(a, 0, W, 0, 0, W, H);
        return b;
    }

    /** One pass of a box blur along the rows (step 1) or the columns (step W). */
    static int[] blur(int[] a, int w, int h, int step) {
        int[] to = new int[a.length];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int r = 0, g = 0, b = 0;
            for (int k = -3; k <= 3; k++) {
                int c = step == 1 ? a[y * w + Math.max(0, Math.min(w - 1, x + k))] : a[Math.max(0, Math.min(h - 1, y + k)) * w + x];
                r += c >> 16 & 255; g += c >> 8 & 255; b += c & 255;
            }
            to[y * w + x] = 0xFF000000 | r / 7 << 16 | g / 7 << 8 | b / 7;
        }
        return to;
    }
}
