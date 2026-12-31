package com.presente.app;

import android.app.WallpaperColors;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;

public class LiveWall extends WallpaperService {
    @Override
    public Engine onCreateEngine() { return new Wall(); }

    private class Wall extends Engine implements SensorEventListener {
        private final SensorManager sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        private float baseX, baseY;
        private boolean based;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Painter painter = new Painter();
        private final long born = SystemClock.elapsedRealtime();
        private boolean visible;
        private long entered, lastTap, checked;
        private final Show show = new Show(LiveWall.this);
        private Store.Phrase phrase;
        private int scene, position;
        private final Runnable frame = new Runnable() {
            public void run() { paint(); }
        };

        /** Android pregunta los colores del fondo: se le indica que es oscuro, para que use letras claras. */
        public WallpaperColors onComputeColors() {
            Bitmap dark = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
            dark.eraseColor(0xFF0C1F33);
            return WallpaperColors.fromBitmap(dark);
        }

        @Override
        public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            setTouchEventsEnabled(true);
            painter.loop = new Loop(LiveWall.this);
        }

        private void refresh(boolean force, boolean looked) {
            Store.Phrase next = Store.current(LiveWall.this, force, looked);
            if (phrase == null || looked || !next.text.equals(phrase.text)) entered = SystemClock.elapsedRealtime();
            phrase = next;
            scene = Store.prefs(LiveWall.this).getInt("scene", 0);
            position = Store.prefs(LiveWall.this).getInt("position", 1);
            checked = SystemClock.elapsedRealtime();
        }

        @Override
        public void onVisibilityChanged(boolean v) {
            visible = v;
            handler.removeCallbacks(frame);
            sensors.unregisterListener(this);
            if (v) {
                refresh(false, true);
                Sensor tilt = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                if (tilt != null && scene == 4) sensors.registerListener(this, tilt, SensorManager.SENSOR_DELAY_GAME);
                based = false;
                paint();
            }
        }

        @Override
        public void onSensorChanged(SensorEvent e) {
            // La referencia sigue de a poco a la mano: solo cuentan los movimientos.
            if (!based) { baseX = e.values[0]; baseY = e.values[1]; based = true; }
            baseX += (e.values[0] - baseX) * 0.02f;
            baseY += (e.values[1] - baseY) * 0.02f;
            painter.tiltX += (Math.max(-1, Math.min(1, (e.values[0] - baseX) / 3f)) - painter.tiltX) * 0.12f;
            painter.tiltY += (Math.max(-1, Math.min(1, (e.values[1] - baseY) / 3f)) - painter.tiltY) * 0.12f;
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) { }

        @Override
        public void onOffsetsChanged(float x, float y, float xStep, float yStep, int xPx, int yPx) {
            painter.page = xStep > 0 && xStep < 1 ? x - 0.5f : 0;
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            handler.removeCallbacks(frame);
            if (visible) paint();
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            visible = false;
            sensors.unregisterListener(this);
            handler.removeCallbacks(frame);
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onDestroy() {
            sensors.unregisterListener(this);
            handler.removeCallbacks(frame);
            super.onDestroy();
        }

        @Override
        public void onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) painter.burst(e.getX(), e.getY(), (SystemClock.elapsedRealtime() - born) / 1000f);
            if (e.getActionMasked() != MotionEvent.ACTION_UP || e.getEventTime() - e.getDownTime() > 200) return;
            if (e.getEventTime() - lastTap < 350) { refresh(true, false); lastTap = 0; }
            else lastTap = e.getEventTime();
        }

        private void paint() {
            handler.removeCallbacks(frame);
            if (!visible) return;
            long now = SystemClock.elapsedRealtime();
            if (phrase == null || now - checked > 30000) refresh(false, false);
            SurfaceHolder holder = getSurfaceHolder();
            Canvas c = null;
            if (scene == 4) show.update(phrase.photo);
            Surface surface = holder.getSurface();
            try {
                // Canvas por GPU (Android 8+), para que la animación vaya fluida y gaste menos.
                c = (Canvas) Surface.class.getMethod("lockHardwareCanvas").invoke(surface);
                painter.draw(c, c.getWidth(), c.getHeight(), (now - born) / 1000f, (now - entered) / 1000f, scene, phrase.text, phrase.cat, position, show);
            } catch (Exception e) {
                android.util.Log.e("Presente", "dibujo", e);
            } finally {
                if (c != null) surface.unlockCanvasAndPost(c);
            }
            handler.postDelayed(frame, 33);
        }
    }
}
