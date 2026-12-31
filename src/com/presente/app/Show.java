package com.presente.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PointF;
import android.media.ExifInterface;
import android.media.FaceDetector;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONArray;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Pase de fotos. Solo guarda el enlace a cada foto de la galería, no la copia. */
class Show {
    static class Slide {
        Bitmap bmp;
        String uri;
        /** Caras: {x, y, radio} como fracción del ancho y alto de la foto. */
        final List<float[]> faces = new ArrayList<float[]>();
        int effect;
    }

    private static final long EVERY = 14000;
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    Slide current, previous;
    long changed;
    private boolean loading;
    private int next;
    private String failed, lastPinned;

    Show(Context c) { context = c.getApplicationContext(); }

    static List<String> uris(Context c) {
        List<String> out = new ArrayList<String>();
        try {
            JSONArray a = new JSONArray(Store.prefs(c).getString("photos", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
        } catch (Exception e) { android.util.Log.e("Presente", "fotos", e); }
        return out;
    }

    static void saveUris(Context c, List<String> list) {
        JSONArray a = new JSONArray();
        for (String s : list) a.put(s);
        Store.prefs(c).edit().putString("photos", a.toString()).apply();
    }

    /** pinned es la foto propia de la frase actual, o null para seguir el pase. */
    void update(String pinned) {
        if (loading) return;
        // Al salir de una frase con foto propia, se vuelve enseguida al pase.
        if (lastPinned != null && pinned == null) changed = -EVERY;
        lastPinned = pinned;
        long now = SystemClock.elapsedRealtime();
        String wanted = null;
        if (pinned != null && !pinned.equals(failed)) {
            if (current != null && pinned.equals(current.uri)) return;
            wanted = pinned;
        } else {
            if (current != null && now - changed < EVERY) return;
            List<String> list = uris(context);
            if (list.isEmpty()) { current = null; previous = null; return; }
            wanted = list.get(next % list.size());
            if (current != null && list.size() == 1 && wanted.equals(current.uri)) return;
        }
        loading = true;
        final String uri = wanted;
        final int effect = next++ % 12;
        new Thread(new Runnable() {
            public void run() {
                Slide loaded = null;
                try { loaded = load(uri); }
                catch (Throwable e) { android.util.Log.e("Presente", "no pude abrir " + uri, e); }
                final Slide s = loaded;
                main.post(new Runnable() {
                    public void run() {
                        loading = false;
                        if (s == null) { failed = uri; return; }
                        s.effect = effect;
                        previous = current;
                        current = s;
                        changed = SystemClock.elapsedRealtime();
                    }
                });
            }
        }).start();
    }

    /** Carga una foto en el momento, para dibujar una imagen fija. */
    void loadNow(String pinned) {
        List<String> list = uris(context);
        String uri = pinned != null ? pinned : list.isEmpty() ? null : list.get(new java.util.Random().nextInt(list.size()));
        if (uri == null) return;
        try {
            current = load(uri);
            changed = SystemClock.elapsedRealtime() - 6000;
        } catch (Exception e) { android.util.Log.e("Presente", "no pude abrir " + uri, e); }
    }

    private InputStream open(String uri) throws Exception {
        return context.getContentResolver().openInputStream(Uri.parse(uri));
    }

    private Slide load(String uri) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream in = open(uri);
        BitmapFactory.decodeStream(in, null, o);
        in.close();
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 2200) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        in = open(uri);
        Bitmap b = BitmapFactory.decodeStream(in, null, o);
        in.close();
        if (b == null) return null;
        try {
            in = open(uri);
            ExifInterface exif = ExifInterface.class.getConstructor(InputStream.class).newInstance(in);
            int or = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            in.close();
            int deg = or == 6 ? 90 : or == 3 ? 180 : or == 8 ? 270 : 0;
            if (deg != 0) {
                Matrix m = new Matrix();
                m.postRotate(deg);
                b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            }
        } catch (Exception e) { android.util.Log.e("Presente", "giro", e); }
        Slide s = new Slide();
        s.bmp = b;
        s.uri = uri;
        findFaces(s);
        return s;
    }

    /** Detector de caras que trae Android: funciona dentro del teléfono, sin internet. */
    private void findFaces(Slide s) {
        int w = 800, h = Math.max(2, Math.round(800f * s.bmp.getHeight() / s.bmp.getWidth()));
        Bitmap small = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        new Canvas(small).drawBitmap(s.bmp, null, new android.graphics.Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG));
        FaceDetector.Face[] found = new FaceDetector.Face[10];
        int n = new FaceDetector(w, h, found.length).findFaces(small, found);
        for (int i = 0; i < n; i++) {
            if (found[i].confidence() < 0.35f) continue;
            PointF mid = new PointF();
            found[i].getMidPoint(mid);
            float eyes = found[i].eyesDistance();
            float[] face = {mid.x / w, (mid.y + eyes * 0.4f) / h, eyes * 1.5f / w};
            if (!s.faces.isEmpty() && face[2] > s.faces.get(0)[2]) s.faces.add(0, face);
            else s.faces.add(face);
        }
        small.recycle();
    }
}
