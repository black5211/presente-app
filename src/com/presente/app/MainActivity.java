package com.presente.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int PICK = 1;
    private LinearLayout listBox;
    private Preview preview;
    private Spinner scenes;
    private LinearLayout strip;
    private TextView count;
    private static final int PICK_ONE = 2;
    /** Frase que está esperando su foto. */
    private int pending = -1;
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Store.migrateScene(this);
        if (state != null) { pending = state.getInt("pending", -1); waiting = state.getInt("waiting"); }
        new java.io.File(getFilesDir(), "photo").delete();
        getWindow().setStatusBarColor(0xFF0B0F2B);
        LinearLayout root = column();
        root.setPadding(dp(18), dp(18), dp(18), dp(40));
        root.addView(label("Presente", 30, 0xFFFFFFFF));
        root.addView(label("Lo que querés tener en la cabeza.", 14, 0xFFA9AFD6));

        preview = new Preview(this);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(210), dp(420));
        pl.gravity = Gravity.CENTER_HORIZONTAL;
        pl.setMargins(0, dp(16), 0, dp(12));
        root.addView(preview, pl);

        root.addView(button("Activar mi fondo", 0xFFC9F31D, 0xFF111111, new View.OnClickListener() {
            public void onClick(View v) {
                LockJob.cancel(MainActivity.this);
                toast("Si te pregunta, elegí \"Pantalla de inicio y bloqueo\".");
                setWall();
            }
        }));
        root.addView(label("Se activa una vez y queda puesto, sin abrir la app.", 13, 0xFFA9AFD6));
        root.addView(button("Mi bloqueo no cambió: poner frase ahí", 0xFF2A3166, 0xFFFFFFFF, new View.OnClickListener() {
            public void onClick(View v) { setLock(); }
        }));
        root.addView(label("En el bloqueo queda una imagen fija con la frase, que cambia sola.", 13, 0xFFA9AFD6));

        root.addView(section("Animación"));
        scenes = spinner(Store.SCENES, "scene", 0);
        root.addView(scenes);
        root.addView(section("Mis fotos"));
        count = label("", 13, 0xFFA9AFD6);
        root.addView(count);
        root.addView(button("Elegir fotos de la galería", 0xFFFFB84D, 0xFF111111, new View.OnClickListener() {
            public void onClick(View v) { pick(PICK, true); }
        }));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        strip = new LinearLayout(this);
        hs.addView(strip);
        root.addView(hs);
        root.addView(section("Dónde va la frase"));
        root.addView(spinner(new String[]{"Arriba", "Al medio", "Abajo"}, "position", 1));
        root.addView(section("Cambiar de frase"));
        root.addView(spinner(Store.TIMES, "every", 0));
        root.addView(label("En el fondo: un toque tira estrellas, dos toques cambian la frase.", 13, 0xFFA9AFD6));

        root.addView(section("Mis frases y objetivos"));
        root.addView(button("+ Agregar", 0xFFFF7A9A, 0xFF111111, new View.OnClickListener() {
            public void onClick(View v) { edit(-1); }
        }));
        listBox = column();
        root.addView(listBox);

        root.addView(section("App"));
        root.addView(button("Actualizar", 0xFF4DE1FF, 0xFF111111, new View.OnClickListener() {
            public void onClick(View v) { Updater.check(MainActivity.this); }
        }));
        try {
            root.addView(label("Tenés la versión " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName, 13, 0xFFA9AFD6));
        } catch (Exception e) { android.util.Log.e("Presente", "versión", e); }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B0F2B);
        scroll.addView(root);
        setContentView(scroll);
        showPhotos();
        showList();
    }

    private void setLock() {
        toast("Poniendo la frase en el bloqueo…");
        new Thread(new Runnable() {
            public void run() {
                String message;
                try {
                    LockJob.paint(getApplicationContext(), false);
                    LockJob.schedule(getApplicationContext());
                    message = "Listo: la frase ya está en tu bloqueo.";
                } catch (Throwable e) {
                    android.util.Log.e("Presente", "bloqueo", e);
                    message = "Tu celular no me dejó cambiar el bloqueo.";
                }
                final String text = message;
                runOnUiThread(new Runnable() { public void run() { toast(text); } });
            }
        }).start();
    }

    private void setWall() {
        try {
            startActivity(new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, new ComponentName(this, LiveWall.class)));
        } catch (Exception e) {
            try { startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); }
            catch (Exception e2) { toast("Abrí Fondos de pantalla > Fondos animados y elegí Presente."); }
        }
    }

    private static final int ASK = 7;
    private int waiting;

    private void pick(int code, boolean many) {
        // Android 13 en adelante usa un permiso distinto para las fotos.
        String permission = android.os.Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES" : "android.permission.READ_EXTERNAL_STORAGE";
        waiting = code;
        if (checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{permission}, ASK);
        else openPicker(code);
    }

    private void openPicker(int code) {
        startActivityForResult(new Intent(this, PickerActivity.class).putExtra("single", code == PICK_ONE), code);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (request != ASK) return;
        if (results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) openPicker(waiting);
        else toast("Sin permiso no puedo mostrar tus fotos. Activalo en Ajustes > Apps > Presente > Permisos.");
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("pending", pending);
        out.putInt("waiting", waiting);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        List<String> picked = data.getStringArrayListExtra("uris");
        if (picked == null) return;
        if (request == PICK_ONE) {
            List<Store.Phrase> phrases = Store.load(this);
            if (picked.isEmpty() || pending < 0 || pending >= phrases.size()) return;
            phrases.get(pending).photo = picked.get(0);
            changed(phrases);
        } else if (request == PICK) Show.saveUris(this, picked);
        if (!picked.isEmpty()) {
            Store.prefs(this).edit().putInt("scene", 4).apply();
            scenes.setSelection(4);
        }
        showPhotos();
    }

    private void showPhotos() {
        strip.removeAllViews();
        final List<String> photos = Show.uris(this);
        count.setText(photos.isEmpty() ? "Todavía no elegiste ninguna."
                : photos.size() + (photos.size() == 1 ? " foto" : " fotos") + ". Tocá una para cambiar la selección.");
        for (final String uri : photos) {
            final ImageView v = new ImageView(this);
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            v.setBackgroundColor(0xFF171C42);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(72), dp(96));
            lp.setMargins(0, dp(10), dp(8), 0);
            strip.addView(v, lp);
            new Thread(new Runnable() {
                public void run() {
                    try {
                        BitmapFactory.Options o = new BitmapFactory.Options();
                        o.inSampleSize = 8;
                        java.io.InputStream in = getContentResolver().openInputStream(Uri.parse(uri));
                        final Bitmap b = BitmapFactory.decodeStream(in, null, o);
                        in.close();
                        v.post(new Runnable() { public void run() { v.setImageBitmap(b); } });
                    } catch (Exception e) { android.util.Log.e("Presente", "miniatura", e); }
                }
            }).start();
            v.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) { pick(PICK, true); }
            });
        }
    }

    private void showList() {
        listBox.removeAllViews();
        final List<Store.Phrase> list = Store.load(this);
        for (int i = 0; i < list.size(); i++) {
            final int index = i;
            final Store.Phrase p = list.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(10), dp(8), dp(10));
            row.setBackground(round(0xFF171C42));
            LinearLayout texts = column();
            texts.addView(label(Store.CATS[p.cat] + (p.photo == null ? "" : "  ·  con foto"), 11, Store.COLORS[p.cat]));
            texts.addView(label(p.text, 16, 0xFFFFFFFF));
            texts.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { edit(index); }
            });
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Switch s = new Switch(this);
            s.setChecked(p.on);
            s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                public void onCheckedChanged(CompoundButton b, boolean on) {
                    p.on = on;
                    Store.save(MainActivity.this, list);
                    PhraseWidget.refresh(MainActivity.this);
                }
            });
            row.addView(s);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(8);
            listBox.addView(row, lp);
        }
    }

    private void edit(final int index) {
        final List<Store.Phrase> list = Store.load(this);
        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText text = new EditText(this);
        text.setHint("La idea. En otra línea, lo que querés profundizar");
        text.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(220)});
        final Spinner cat = new Spinner(this);
        cat.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, Store.CATS));
        if (index >= 0) { text.setText(list.get(index).text); cat.setSelection(list.get(index).cat); }
        box.addView(text);
        box.addView(cat);
        if (index >= 0) {
            box.addView(button(list.get(index).photo == null ? "Ponerle una foto" : "Cambiar la foto", 0xFF2A3166, 0xFFFFFFFF, new View.OnClickListener() {
                public void onClick(View v) { pending = index; dialog.dismiss(); pick(PICK_ONE, false); }
            }));
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(index < 0 ? "Nueva frase" : "Editar frase").setView(box)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String t = text.getText().toString().trim();
                        if (t.length() == 0) return;
                        if (index < 0) list.add(new Store.Phrase(t, cat.getSelectedItemPosition(), true));
                        else { list.get(index).text = t; list.get(index).cat = cat.getSelectedItemPosition(); }
                        changed(list);
                    }
                });
        if (index >= 0) b.setNeutralButton("Borrar", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { list.remove(index); changed(list); }
        });
        dialog = b.show();
    }

    private void changed(List<Store.Phrase> list) {
        Store.save(this, list);
        PhraseWidget.refresh(this);
        showList();
    }

    private Spinner spinner(String[] items, final String key, int def) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        s.setSelection(Store.prefs(this).getInt(key, def));
        s.setBackground(round(0xFF171C42));
        s.setPopupBackgroundDrawable(round(0xFF2A3166));
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                if (v instanceof TextView) ((TextView) v).setTextColor(0xFFFFFFFF);
                Store.prefs(MainActivity.this).edit().putInt(key, pos).apply();
            }
            public void onNothingSelected(AdapterView<?> parent) { }
        });
        s.setMinimumHeight(dp(48));
        return s;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView label(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private TextView section(String s) {
        TextView t = label(s, 18, 0xFFFFFFFF);
        t.setPadding(0, dp(22), 0, dp(8));
        return t;
    }

    private Button button(String s, int bg, int fg, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(fg);
        b.setBackground(round(bg));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private GradientDrawable round(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(14));
        return g;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    /** Vista previa en vivo, usa el mismo dibujo que el fondo. */
    static class Preview extends View {
        final Painter painter = new Painter();
        private final Show show;
        private final long born = SystemClock.elapsedRealtime();

        Preview(Context c) {
            super(c);
            show = new Show(c);
            painter.loop = new Loop(c);
            setClipToOutline(true);
            setOutlineProvider(new android.view.ViewOutlineProvider() {
                public void getOutline(View v, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getWidth() * 0.1f);
                }
            });
        }

        @Override
        protected void onDraw(Canvas c) {
            float t = (SystemClock.elapsedRealtime() - born) / 1000f;
            List<Store.Phrase> list = Store.active(getContext());
            Store.Phrase p = list.get((int) (t / 8) % list.size());
            int scene = Store.prefs(getContext()).getInt("scene", 0);
            if (scene == 4) show.update(p.photo);
            painter.draw(c, getWidth(), getHeight(), t, t % 8, scene, p.text, p.cat,
                    Store.prefs(getContext()).getInt("position", 1), show);
            postInvalidateDelayed(33);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        PhraseWidget.refresh(this);
        // Si cambió cada cuánto rota la frase, se reprograma el bloqueo.
        if (Store.prefs(this).getBoolean("lock", false)) {
            long every = Store.MILLIS[Store.prefs(this).getInt("every", 0)];
            if ((every == 0 ? 30 * 60000L : every) != Store.prefs(this).getLong("lockEvery", 0)) LockJob.schedule(this);
        }
    }
}
