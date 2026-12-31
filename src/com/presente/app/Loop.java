package com.presente.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import java.io.InputStream;

/** Paisajes en bucle: cuadros guardados dentro de la app, 20 por segundo. */
class Loop {
    static final String[] FOLDERS = {"noche", "tarde", "aurora", "medusas", "islas", "dia", "amanecer", "globos",
            "", "neonplaya", "neonsol", "neonbosque"}; // el vacío es el lugar de "Automático"
    private static final int FRAMES = 120, FPS = 20;
    private final Context context;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Bitmap[] buffers = new Bitmap[2];
    private final RectF where = new RectF();
    private Bitmap shown;
    private String loaded = "";
    private int turn;

    Loop(Context c) { context = c.getApplicationContext(); }

    void draw(Canvas c, int w, int h, float t, int scene) {
        String name = FOLDERS[scene % FOLDERS.length] + "/" + String.format(java.util.Locale.US, "%03d", (int) (t * FPS) % FRAMES) + ".jpg";
        if (!name.equals(loaded)) {
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inMutable = true;
                turn = 1 - turn;
                o.inBitmap = buffers[turn];
                InputStream in = context.getAssets().open(name);
                shown = buffers[turn] = BitmapFactory.decodeStream(in, null, o);
                in.close();
                loaded = name;
            } catch (Exception e) { android.util.Log.e("Presente", "cuadro " + name, e); }
        }
        if (shown == null) return;
        float k = Math.max(w / (float) shown.getWidth(), h / (float) shown.getHeight());
        float dw = shown.getWidth() * k, dh = shown.getHeight() * k;
        where.set((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2);
        c.drawBitmap(shown, null, where, paint);
    }
}
