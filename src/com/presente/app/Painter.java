package com.presente.app;

import android.graphics.Path;
import android.os.SystemClock;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Rect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Dibuja un cuadro de la animación. t = segundos totales, since = segundos desde que entró la frase. */
class Painter {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] dots = new float[90][4];

    Painter() {
        Random r = new Random(7);
        for (float[] d : dots) for (int k = 0; k < 4; k++) d[k] = r.nextFloat();
    }

    private final List<float[]> bursts = new ArrayList<float[]>();
    private final Path path = new Path();
    Loop loop;

    /** Estallido de estrellas donde se toca la pantalla. */
    void burst(float x, float y, float t) {
        if (bursts.size() > 5) bursts.remove(0);
        bursts.add(new float[]{x, y, t});
    }

    void draw(Canvas c, int w, int h, float t, float since, int scene, String text, int cat, int position, Show show) {
        float where = position == 0 ? 0.30f : position == 1 ? 0.52f : 0.70f;
        if (scene == Store.AUTO) scene = Store.byHour();
        if (scene == 4 && show != null && show.current != null) {
            float faceY = drawShow(c, w, h, t, show);
            if (show.current.effect % 3 == 1) where = 0.76f;
            else if (faceY >= 0) where = faceY < h * 0.5f ? 0.71f : 0.24f;
            p.setShader(new LinearGradient(0, h * (where - 0.2f), 0, h * where, 0x00000000, 0x80000000, Shader.TileMode.CLAMP));
            c.drawRect(0, h * (where - 0.2f), w, h * where, p);
            p.setShader(new LinearGradient(0, h * where, 0, h * (where + 0.2f), 0x80000000, 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, h * where, w, h * (where + 0.2f), p);
            p.setShader(null);
        }
        else if (scene >= 5 && loop != null) {
            loop.draw(c, w, h, t, scene - 5);
            // Sombra suave detrás de la frase para que se lea sobre cualquier paisaje.
            p.setShader(new LinearGradient(0, h * (where - 0.22f), 0, h * where, 0x00000000, 0x70000000, Shader.TileMode.CLAMP));
            c.drawRect(0, h * (where - 0.22f), w, h * where, p);
            p.setShader(new LinearGradient(0, h * where, 0, h * (where + 0.22f), 0x70000000, 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, h * where, w, h * (where + 0.22f), p);
            p.setShader(null);
        }
        else if (scene == 1) drawSnow(c, w, h, t);
        else if (scene == 2) drawNight(c, w, h, t);
        else if (scene == 3) drawCourt(c, w, h, t);
        else drawAurora(c, w, h, t);
        // Franja oscura arriba: la hora del celular se lee mejor sobre cualquier fondo.
        p.setShader(new LinearGradient(0, 0, 0, h * 0.32f, 0x99000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h * 0.32f, p);
        p.setShader(null);
        drawPhrase(c, w, h, t, since, text, cat, where);
        drawBursts(c, w, t);
    }

    /** Inclinación del celular y página del inicio, de -1 a 1: mueven la foto. */
    float tiltX, tiltY, page;
    private static final int COLS = 14, ROWS = 24;
    private final float[] mesh = new float[(COLS + 1) * (ROWS + 1) * 2];

    /** Devuelve la altura en pantalla de la cara principal, o -1 si no hay. */
    private float drawShow(Canvas c, int w, int h, float t, Show show) {
        float age = (SystemClock.elapsedRealtime() - show.changed) / 1000f;
        if (age >= 1.2f) return drawSlide(c, w, h, t, age, show.current);
        if (show.previous != null) drawSlide(c, w, h, t, age + 14f, show.previous);
        else drawAurora(c, w, h, t);
        float k = ease(age / 1.2f);
        int kind = show.current.effect % 4;
        c.save();
        path.reset();
        if (kind == 0) {
            path.addCircle(w / 2f, h * 0.4f, Math.max(1, (float) Math.hypot(w, h) * k), Path.Direction.CW);
            c.clipPath(path);
        } else if (kind == 1) {
            c.translate(w * (1 - k), 0);
            c.clipRect(0, 0, w, h);
        } else if (kind == 2) {
            for (int i = 0; i < 10; i++) {
                float y = h * i / 10f, open = h / 10f * k + 1;
                path.moveTo(0, y);
                path.lineTo(w, y);
                path.lineTo(w, y + open);
                path.lineTo(0, y + open);
                path.close();
            }
            c.clipPath(path);
        } else {
            float edge = (w + h) * k + 1;
            path.moveTo(0, 0);
            path.lineTo(edge, 0);
            path.lineTo(0, edge);
            path.close();
            c.clipPath(path);
        }
        float faceY = drawSlide(c, w, h, t, age, show.current);
        c.restore();
        return faceY;
    }

    /** La cámara recorre la foto: plano general, cada persona y vuelta. Devuelve {x, y, zoom}. */
    private float[] camera(Show.Slide s, float age) {
        List<float[]> keys = new ArrayList<float[]>();
        if (s.faces.isEmpty()) {
            float a = s.effect % 2 == 0 ? 0.15f : 0.85f;
            keys.add(new float[]{a, 0.35f, 1.12f});
            keys.add(new float[]{0.5f, 0.5f, 1.32f});
            keys.add(new float[]{1 - a, 0.65f, 1.14f});
        } else {
            float[] first = s.faces.get(0);
            keys.add(new float[]{0.5f, 0.5f, 1.10f});
            for (int i = 0; i < Math.min(s.faces.size(), 4); i++) {
                float[] f = s.faces.get(i);
                keys.add(new float[]{f[0], f[1], 1.45f});
            }
            keys.add(new float[]{first[0], first[1], 1.15f});
        }
        // Ida y vuelta, para que con una sola foto la cámara no se quede quieta.
        float phase = (age / 14f) % 2f;
        float pos = Math.min(phase > 1 ? 2 - phase : phase, 0.999f) * (keys.size() - 1);
        int i = (int) pos;
        float k = pos - i;
        k = k * k * (3 - 2 * k);
        float[] from = keys.get(i), to = keys.get(i + 1), out = new float[3];
        for (int j = 0; j < 3; j++) out[j] = from[j] + (to[j] - from[j]) * k;
        return out;
    }

    private float drawSlide(Canvas c, int w, int h, float t, float age, Show.Slide s) {
        if (s.effect % 3 == 1 && loop != null) return drawCard(c, w, h, t, age, s);
        float bw = s.bmp.getWidth(), bh = s.bmp.getHeight();
        float[] cam = camera(s, age);
        float k = Math.max(w / bw, h / bh) * cam[2];
        float dw = bw * k, dh = bh * k;
        float left = clamp(w / 2f - cam[0] * dw + (tiltX * 0.05f - page * 0.08f) * w, w - dw, 0);
        float top = clamp(h * 0.45f - cam[1] * dh + tiltY * 0.03f * h, h - dh, 0);

        c.save();
        c.rotate(1.3f * (float) Math.sin(t * 0.35f), w / 2f, h / 2f);
        // La foto se dibuja sobre una malla que ondula: todo el entorno respira. Cerca de las caras casi no.
        int n = 0;
        for (int row = 0; row <= ROWS; row++) {
            for (int col = 0; col <= COLS; col++) {
                float u = col / (float) COLS, v = row / (float) ROWS;
                float amp = w * 0.011f;
                for (int i = 0; i < s.faces.size(); i++) {
                    float[] f = s.faces.get(i);
                    float d = (float) Math.hypot((u - f[0]) * dw, (v - f[1]) * dh) / (f[2] * dw * 2.2f);
                    amp *= clamp(d - 0.4f, 0.08f, 1f);
                }
                if (col == 0 || col == COLS || row == 0 || row == ROWS) amp = 0;
                mesh[n++] = left + u * dw + amp * (float) Math.sin(v * 17 + t * 1.6f);
                mesh[n++] = top + v * dh + amp * (float) Math.cos(u * 13 + t * 1.3f);
            }
        }
        p.setColor(0xFF000000);
        p.setFilterBitmap(true);
        // Uno de cada tres pases lleva un revelado distinto: cine cálido o blanco y negro.
        if (s.effect % 3 == 2) {
            ColorMatrix look = new ColorMatrix();
            if (s.effect % 2 == 0) look.setSaturation(0);
            else look.set(new float[]{1.15f, 0, 0, 0, 6, 0, 1.03f, 0, 0, 0, 0, 0, 0.85f, 0, 4, 0, 0, 0, 1, 0});
            p.setColorFilter(new ColorMatrixColorFilter(look));
        }
        c.drawBitmapMesh(s.bmp, COLS, ROWS, mesh, 0, null, 0, p);
        p.setColorFilter(null);

        // Barrido de luz que cruza la escena.
        float sweep = ((t % 5f) / 2.2f) * (w + h) - w * 0.4f;
        p.setShader(new LinearGradient(sweep - w * 0.3f, 0, sweep, w * 0.3f, new int[]{0x00FFFFFF, 0x38FFF1D0, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        effectLights(c, w, h, t);

        float faceY = -1;
        if (!s.faces.isEmpty()) {
            float[] main = s.faces.get(0);
            float x = left + main[0] * dw, y = top + main[1] * dh, r = main[2] * dw;
            faceY = y;
            int e = s.effect % 4;
            if (e == 3) effectRays(c, w, h, t, age, x, y, r);
            else if (e == 2) effectHearts(c, w, h, t, x, y, r);
            else if (e == 1 && s.faces.size() == 1) effectSpotlight(c, w, h, t, age, x, y, r);
            else effectConstellation(c, w, t, age, x, y, r);
            for (int i = 1; i < s.faces.size(); i++) {
                float[] f = s.faces.get(i);
                effectConstellation(c, w, t + i, age, left + f[0] * dw, top + f[1] * dh, f[2] * dw);
            }
        }
        c.restore();
        return faceY;
    }

    /** La foto como una instantánea que flota sobre el paisaje de la hora. */
    private float drawCard(Canvas c, int w, int h, float t, float age, Show.Slide s) {
        loop.draw(c, w, h, t, Store.byHour() - 5);
        float in = ease(age / 1.4f);
        float cw = w * 0.76f, inner = cw * 0.9f, ih = inner * 1.15f, border = (cw - inner) / 2;
        float cx = w / 2f, cy = h * 0.42f + (float) Math.sin(t * 0.9f) * h * 0.008f + (1 - in) * h * 0.5f;
        float left = cx - cw / 2, top = cy - (ih + border * 4) / 2;
        int bw = s.bmp.getWidth(), bh = s.bmp.getHeight();
        float[] f = s.faces.isEmpty() ? null : s.faces.get(0);
        // Recorte 1:1,15 centrado en la cara, con un acercamiento lento.
        float zoom = 1.02f + 0.1f * ease(age / 12f);
        float sw = Math.min(bw, bh / 1.15f) / zoom, sh = sw * 1.15f;
        float sx = clamp((f == null ? 0.5f : f[0]) * bw - sw / 2, 0, bw - sw);
        float sy = clamp((f == null ? 0.5f : f[1]) * bh - sh * 0.45f, 0, bh - sh);
        c.save();
        c.rotate(3f * (float) Math.sin(t * 0.5f) + (1 - in) * 25, cx, cy);
        p.setColor(0x55000000);
        c.drawRect(left + border, top + border * 1.5f, left + cw + border, top + ih + border * 4.5f, p);
        p.setColor(0xFFFDFBF5);
        c.drawRect(left, top, left + cw, top + ih + border * 4, p);
        p.setColor(0xFF000000);
        p.setFilterBitmap(true);
        c.drawBitmap(s.bmp, new Rect((int) sx, (int) sy, (int) (sx + sw), (int) (sy + sh)),
                new RectF(left + border, top + border, left + border + inner, top + border + ih), p);
        p.setColor(0xAAFFE9A8);
        c.drawRect(cx - cw * 0.14f, top - border * 0.8f, cx + cw * 0.14f, top + border * 1.1f, p);
        for (int i = 0; i < 3; i++) heart(c, cx + (i - 1) * border * 3, top + ih + border * 2.5f, border * (0.55f + 0.1f * (float) Math.sin(t * 3 + i)), 0xFFFF5C8A);
        c.restore();
        for (int i = 0; i < 14; i++) {
            float a = t * 0.3f + i * 0.45f;
            star(c, cx + cw * 0.62f * (float) Math.cos(a), cy + ih * 0.66f * (float) Math.sin(a),
                    w * 0.022f * (float) Math.abs(Math.sin(t * 2 + i)) * in, 0xFFFFE08A);
        }
        return cy;
    }

    /** Anillo de estrellas girando alrededor de la cara. */
    private void effectConstellation(Canvas c, int w, float t, float age, float x, float y, float r) {
        float in = ease((age - 0.8f) / 1.2f);
        if (in <= 0) return;
        for (int i = 0; i < 16; i++) {
            float a = t * 0.5f + i * (float) Math.PI / 8;
            float rr = r * (1.25f + 0.18f * dots[i][0]) * (2 - in);
            float size = w * (0.012f + 0.022f * dots[i][1]) * (0.6f + 0.4f * (float) Math.sin(t * 3 + i)) * in;
            star(c, x + rr * (float) Math.cos(a), y + rr * 1.15f * (float) Math.sin(a), size, i % 3 == 0 ? 0xFFFFFFFF : 0xFFFFD75E);
        }
    }

    /** Se apaga todo menos la persona. */
    private void effectSpotlight(Canvas c, int w, int h, float t, float age, float x, float y, float r) {
        float in = ease((age - 0.8f) / 2f);
        float open = r * (2.2f + 0.15f * (float) Math.sin(t * 1.5f));
        float far = Math.max(open * 2.2f, 1);
        p.setShader(new RadialGradient(x, y, far, new int[]{0, 0, (int) (200 * in) << 24}, new float[]{0, open / far, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        for (int i = 0; i < 30; i++) {
            float blink = (float) Math.abs(Math.sin(t * (1 + dots[i][2]) + i));
            float dx = (dots[i][0] - 0.5f) * r * 5, dy = (dots[i][1] - 0.5f) * r * 6;
            if (Math.hypot(dx, dy) > r * 1.2f) star(c, x + dx, y + dy, w * 0.018f * blink * in, 0xFFFFF2C4);
        }
    }

    private void effectHearts(Canvas c, int w, int h, float t, float x, float y, float r) {
        glow(c, x, y, r * 2.4f, 0x40FF6F9C);
        for (int i = 0; i < 18; i++) {
            float k = (dots[i][1] + t * (0.09f + 0.07f * dots[i][2])) % 1f;
            float side = i % 2 == 0 ? -1 : 1;
            float hx = x + side * (r * (1.1f + 0.9f * dots[i][0])) + w * 0.03f * (float) Math.sin(t * 2 + i);
            float hy = y + r * 2.5f - k * r * 5;
            heart(c, hx, hy, w * (0.018f + 0.022f * dots[i][3]), ((int) (230 * Math.sin(k * Math.PI)) << 24) | 0xFF5C8A);
        }
    }

    private void effectRays(Canvas c, int w, int h, float t, float age, float x, float y, float r) {
        float in = ease((age - 0.8f) / 1.5f);
        float far = (float) Math.hypot(w, h);
        p.setColor(((int) (38 * in) << 24) | 0xFFF2B0);
        for (int i = 0; i < 12; i++) {
            float a = t * 0.12f + i * (float) Math.PI / 6;
            path.reset();
            path.moveTo(x + r * 1.3f * (float) Math.cos(a + 0.1f), y + r * 1.3f * (float) Math.sin(a + 0.1f));
            path.lineTo(x + far * (float) Math.cos(a), y + far * (float) Math.sin(a));
            path.lineTo(x + far * (float) Math.cos(a + 0.2f), y + far * (float) Math.sin(a + 0.2f));
            path.close();
            c.drawPath(path, p);
        }
        for (int i = 0; i < 40; i++) {
            float k = (dots[i][1] + t * (0.08f + 0.1f * dots[i][2])) % 1f;
            float cx = dots[i][0] * w + w * 0.04f * (float) Math.sin(t * 2 + i), cy = k * h;
            if (Math.hypot(cx - x, cy - y) < r * 1.4f) continue;
            c.save();
            c.rotate(t * 90 * (dots[i][3] - 0.5f) * 4 + i * 30, cx, cy);
            p.setColor(Store.COLORS[i % 5]);
            p.setAlpha((int) (230 * in));
            c.drawRect(cx - w * 0.009f, cy - w * 0.005f, cx + w * 0.009f, cy + w * 0.005f, p);
            c.restore();
        }
    }

    /** Para fotos sin caras: luces que suben y destellos. */
    private void effectLights(Canvas c, int w, int h, float t) {
        for (int i = 0; i < 14; i++) {
            float[] d = dots[i];
            float y = (1 - (d[1] + t * (0.02f + d[2] * 0.04f)) % 1f) * h;
            glow(c, d[0] * w, y, w * (0.012f + d[3] * 0.03f), 0x99FFE9B0);
        }
        for (int i = 40; i < 52; i++) {
            float blink = (float) Math.max(0, Math.sin(t * (1 + dots[i][2]) + i));
            star(c, dots[i][0] * w, dots[i][1] * h, w * 0.03f * blink, 0xFFFFFFFF);
        }
    }

    private void drawBursts(Canvas c, int w, float t) {
        for (int b = bursts.size() - 1; b >= 0; b--) {
            float[] e = bursts.get(b);
            float k = (t - e[2]) / 1.1f;
            if (k >= 1) { bursts.remove(b); continue; }
            for (int i = 0; i < 22; i++) {
                float a = i * 0.2856f + dots[i][0];
                float d = w * (0.08f + 0.22f * dots[i][1]) * ease(k);
                star(c, e[0] + d * (float) Math.cos(a), e[1] + d * (float) Math.sin(a) + w * 0.12f * k * k,
                        w * 0.028f * (1 - k), Store.COLORS[i % 5]);
            }
        }
    }

    private void star(Canvas c, float x, float y, float r, int color) {
        if (r <= 0.5f) return;
        path.reset();
        path.moveTo(x, y - r);
        path.quadTo(x, y, x + r, y);
        path.quadTo(x, y, x, y + r);
        path.quadTo(x, y, x - r, y);
        path.quadTo(x, y, x, y - r);
        path.close();
        p.setColor(color);
        c.drawPath(path, p);
    }

    private void heart(Canvas c, float x, float y, float r, int color) {
        path.reset();
        path.moveTo(x, y + r);
        path.cubicTo(x - r * 2, y - r * 0.3f, x - r * 0.8f, y - r * 1.6f, x, y - r * 0.5f);
        path.cubicTo(x + r * 0.8f, y - r * 1.6f, x + r * 2, y - r * 0.3f, x, y + r);
        path.close();
        p.setColor(color);
        c.drawPath(path, p);
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    private void gradient(Canvas c, int w, int h, int top, int bottom) {
        p.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    private void glow(Canvas c, float x, float y, float r, int color) {
        p.setShader(new RadialGradient(x, y, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
        p.setShader(null);
    }

    private void drawAurora(Canvas c, int w, int h, float t) {
        gradient(c, w, h, 0xFF0B0F2B, 0xFF1A0B2E);
        int[] col = {0xCC2EE6C9, 0xB37B5CFF, 0xA6FF5C9D, 0x992D8CFF};
        for (int i = 0; i < 4; i++) {
            float x = w * (0.5f + 0.45f * (float) Math.sin(t * (0.17f + i * 0.05f) + i * 2.1f));
            float y = h * (0.45f + 0.35f * (float) Math.cos(t * (0.13f + i * 0.04f) + i * 1.3f));
            glow(c, x, y, w * (0.75f + 0.1f * (float) Math.sin(t * 0.4f + i)), col[i]);
        }
    }

    private void drawSnow(Canvas c, int w, int h, float t) {
        gradient(c, w, h, 0xFF0F2038, 0xFF4A6B8C);
        for (float[] d : dots) {
            float y = ((d[1] + t * (0.03f + d[2] * 0.07f)) % 1f) * h;
            float x = d[0] * w + w * 0.03f * (float) Math.sin(t * (0.5f + d[3]) + d[1] * 9f);
            p.setColor(((int) (90 + d[2] * 150) << 24) | 0xFFFFFF);
            c.drawCircle(x, y, w * (0.003f + d[2] * 0.008f), p);
        }
    }

    private void drawNight(Canvas c, int w, int h, float t) {
        gradient(c, w, h, 0xFF02030A, 0xFF17224A);
        for (float[] d : dots) {
            int a = (int) (60 + 195 * Math.abs(Math.sin(t * (0.3f + d[3]) + d[2] * 6f)));
            p.setColor((a << 24) | 0xFFF6DC);
            c.drawCircle(d[0] * w, d[1] * h, w * (0.002f + d[2] * 0.004f), p);
        }
        float k = (t % 7f) / 1.2f;
        if (k < 1f) {
            float x = w * (0.05f + 0.9f * k), y = h * (0.1f + 0.2f * k);
            for (int i = 0; i < 14; i++) {
                p.setColor(((int) ((1 - i / 14f) * (1 - k) * 255) << 24) | 0xFFFFFF);
                c.drawCircle(x - i * w * 0.012f, y - i * h * 0.0027f, w * 0.006f * (1 - i / 16f), p);
            }
        }
    }

    private void drawCourt(Canvas c, int w, int h, float t) {
        gradient(c, w, h, 0xFF06294A, 0xFF0B5FA5);
        p.setColor(0x55FFFFFF);
        p.setStrokeWidth(w * 0.006f);
        float l = w * 0.08f, r = w * 0.92f, top = h * 0.08f, bot = h * 0.92f;
        c.drawLine(l, top, r, top, p);
        c.drawLine(l, bot, r, bot, p);
        c.drawLine(l, top, l, bot, p);
        c.drawLine(r, top, r, bot, p);
        c.drawLine(l, h * 0.26f, r, h * 0.26f, p);
        c.drawLine(l, h * 0.74f, r, h * 0.74f, p);
        c.drawLine(w * 0.5f, h * 0.26f, w * 0.5f, h * 0.74f, p);
        p.setColor(0x88FFFFFF);
        c.drawLine(0, h * 0.5f, w, h * 0.5f, p);
        for (int i = 14; i >= 0; i--) {
            float s = t - i * 0.025f;
            float x = w * (0.12f + 0.76f * wave(s / 2.3f));
            float y = h * (0.12f + 0.76f * wave(s / 3.1f));
            p.setColor(((i == 0 ? 255 : 120 - i * 8) << 24) | 0xD9F53A);
            c.drawCircle(x, y, w * 0.028f * (1 - i / 22f), p);
        }
    }

    private static float wave(float x) {
        float f = Math.abs(x % 2f);
        return f > 1 ? 2 - f : f;
    }

    private void drawPhrase(Canvas c, int w, int h, float t, float since, String text, int cat, float where) {
        // La primera línea es la idea; lo que va después de un salto es la profundización, más chica.
        String[] parts = text.split("\n", 2);
        String deep = parts.length > 1 ? parts[1].trim() : "";
        text = parts[0];
        float size = w * (text.length() > 70 ? 0.068f : 0.080f);
        p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        p.setTextSize(size);
        p.setTextAlign(Paint.Align.LEFT);
        float max = w * 0.8f, space = p.measureText(" ");

        List<List<String>> lines = new ArrayList<List<String>>();
        List<String> line = new ArrayList<String>();
        float used = 0;
        for (String word : text.trim().split("\\s+")) {
            float ww = p.measureText(word);
            if (!line.isEmpty() && used + space + ww > max) { lines.add(line); line = new ArrayList<String>(); used = 0; }
            used += (line.isEmpty() ? 0 : space) + ww;
            line.add(word);
        }
        lines.add(line);

        float small = size * 0.58f;
        List<String> more = new ArrayList<String>();
        p.setTextSize(small);
        String row = "";
        for (String word : deep.split("\\s+")) {
            String test = row.length() == 0 ? word : row + " " + word;
            if (row.length() > 0 && p.measureText(test) > max) { more.add(row); row = word; }
            else row = test;
        }
        if (row.length() > 0) more.add(row);
        p.setTextSize(size);
        float lh = size * 1.22f, block = lh * lines.size() + small * 1.4f * more.size();
        float center = h * where;
        float y = center - block / 2 + size + (float) Math.sin(t * 0.9f) * h * 0.004f;
        int color = Store.COLORS[cat];

        float in = ease(since / 0.6f);
        p.setColor(color);
        p.setAlpha((int) (255 * in));
        float bar = w * 0.14f * in;
        c.drawRect(w / 2f - bar / 2, y - size - lh * 0.45f, w / 2f + bar / 2, y - size - lh * 0.45f + w * 0.01f, p);
        p.setTextSize(size * 0.42f);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(Store.CATS[cat], w / 2f, y - size - lh * 0.75f, p);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTextSize(size);

        int n = 0;
        for (List<String> l : lines) {
            float total = -space;
            for (String word : l) total += p.measureText(word) + space;
            float x = (w - total) / 2;
            for (String word : l) {
                float k = ease((since - 0.25f - n * 0.13f) / 0.55f);
                if (k > 0) {
                    float wy = y + (1 - k) * size * 0.9f;
                    p.setColor(0xFF000000);
                    p.setAlpha((int) (110 * k));
                    c.drawText(word, x + size * 0.04f, wy + size * 0.06f, p);
                    p.setColor(k < 0.98f ? color : 0xFFFFFFFF);
                    p.setAlpha((int) (255 * k));
                    c.drawText(word, x, wy, p);
                }
                x += p.measureText(word) + space;
                n++;
            }
            y += lh;
        }
        float later = ease((since - 0.25f - n * 0.13f - 0.7f) / 1.1f);
        if (later > 0) {
            p.setTextSize(small);
            p.setTextAlign(Paint.Align.CENTER);
            float my = y - lh + small * 2.1f;
            for (String m : more) {
                p.setColor(0xFF000000);
                p.setAlpha((int) (130 * later));
                c.drawText(m, w / 2f + small * 0.05f, my + small * 0.08f, p);
                p.setColor(0xFFE8ECFF);
                p.setAlpha((int) (235 * later));
                c.drawText(m, w / 2f, my, p);
                my += small * 1.4f;
            }
            p.setTextAlign(Paint.Align.LEFT);
        }
        p.setAlpha(255);
    }

    private static float ease(float k) {
        if (k <= 0) return 0;
        if (k >= 1) return 1;
        float i = 1 - k;
        return 1 - i * i * i;
    }
}
