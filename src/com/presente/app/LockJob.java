package com.presente.app;

import android.app.WallpaperManager;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.view.WindowManager;

/** Para celulares que no animan el bloqueo: pone ahí una imagen con la frase y la va cambiando sola. */
public class LockJob extends JobService {
    private static final int ID = 1;

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            public void run() {
                try { paint(LockJob.this, true); }
                catch (Throwable e) { android.util.Log.e("Presente", "bloqueo", e); }
                jobFinished(params, false);
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) { return true; }

    /** Dibuja la frase actual (o la siguiente) sobre el fondo elegido y la pone en el bloqueo. */
    static void paint(Context c, boolean advance) throws Exception {
        DisplayMetrics m = new DisplayMetrics();
        ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
        int w = Math.min(m.widthPixels, m.heightPixels), h = Math.max(m.widthPixels, m.heightPixels);
        Store.Phrase phrase = Store.current(c, advance, false);
        int scene = Store.prefs(c).getInt("scene", 0);
        Painter painter = new Painter();
        painter.loop = new Loop(c);
        Show show = new Show(c);
        if (scene == 4) show.loadNow(phrase.photo);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        // Abajo por defecto: arriba suele estar el reloj.
        int position = Math.max(1, Store.prefs(c).getInt("position", 1));
        painter.draw(new Canvas(b), w, h, 3f, 100f, scene, phrase.text, phrase.cat, position, show);
        // setBitmap con destino "solo bloqueo" (FLAG_LOCK = 2), disponible desde Android 7.
        WallpaperManager.class.getMethod("setBitmap", Bitmap.class, Rect.class, boolean.class, int.class)
                .invoke(WallpaperManager.getInstance(c), b, null, true, 2);
        b.recycle();
    }

    static void schedule(Context c) {
        long every = Store.MILLIS[Store.prefs(c).getInt("every", 0)];
        if (every == 0) every = 30 * 60000L;
        JobScheduler s = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        s.schedule(new JobInfo.Builder(ID, new ComponentName(c, LockJob.class))
                .setPeriodic(every).setPersisted(true).build());
        Store.prefs(c).edit().putBoolean("lock", true).putLong("lockEvery", every).apply();
    }

    static void cancel(Context c) {
        ((JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE)).cancel(ID);
        Store.prefs(c).edit().putBoolean("lock", false).apply();
    }
}
