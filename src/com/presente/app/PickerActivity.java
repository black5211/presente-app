package com.presente.app;

import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Galería propia: se tocan varias fotos y se confirman con el botón de arriba. */
public class PickerActivity extends Activity {
    private final List<Long> ids = new ArrayList<Long>();
    private final LinkedHashSet<String> chosen = new LinkedHashSet<String>();
    private final ExecutorService worker = Executors.newFixedThreadPool(3);
    private final LruCache<Long, Bitmap> cache = new LruCache<Long, Bitmap>(80);
    private boolean single;
    private Button done;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF0B0F2B);
        single = getIntent().getBooleanExtra("single", false);
        ArrayList<String> before = state != null ? state.getStringArrayList("chosen") : null;
        if (before != null) chosen.addAll(before);
        else if (!single) chosen.addAll(Show.uris(this));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0B0F2B);
        done = new Button(this);
        done.setAllCaps(false);
        done.setTextSize(17);
        done.setTextColor(0xFF111111);
        done.setBackgroundColor(0xFFC9F31D);
        done.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finishWith(); }
        });
        root.addView(done, new LinearLayout.LayoutParams(-1, Math.round(60 * getResources().getDisplayMetrics().density)));

        try {
            Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Images.Media._ID}, null, null, MediaStore.Images.Media.DATE_ADDED + " DESC");
            while (c != null && c.moveToNext()) ids.add(c.getLong(0));
            if (c != null) c.close();
        } catch (Exception e) { android.util.Log.e("Presente", "galería", e); }
        // Fuera de la lista lo que ya no está en la galería.
        LinkedHashSet<String> present = new LinkedHashSet<String>();
        for (long id : ids) present.add(uri(id));
        chosen.retainAll(present);

        final int cell = getResources().getDisplayMetrics().widthPixels / 3;
        final GridView grid = new GridView(this);
        grid.setNumColumns(3);
        final BaseAdapter adapter = new BaseAdapter() {
            public int getCount() { return ids.size(); }
            public Object getItem(int i) { return ids.get(i); }
            public long getItemId(int i) { return ids.get(i); }
            public View getView(int i, View old, ViewGroup parent) {
                FrameLayout box = (FrameLayout) old;
                if (box == null) {
                    box = new FrameLayout(PickerActivity.this);
                    box.setLayoutParams(new AbsListView.LayoutParams(-1, cell));
                    ImageView image = new ImageView(PickerActivity.this);
                    image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    int gap = cell / 80;
                    image.setPadding(gap, gap, gap, gap);
                    box.addView(image, new FrameLayout.LayoutParams(-1, -1));
                    TextView mark = new TextView(PickerActivity.this);
                    mark.setText("✓");
                    mark.setTextSize(34);
                    mark.setTextColor(0xFFC9F31D);
                    mark.setGravity(Gravity.CENTER);
                    mark.setBackgroundColor(0x88000000);
                    box.addView(mark, new FrameLayout.LayoutParams(-1, -1));
                }
                long id = ids.get(i);
                box.getChildAt(1).setVisibility(chosen.contains(uri(id)) ? View.VISIBLE : View.GONE);
                thumbnail((ImageView) box.getChildAt(0), id);
                return box;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int i, long id) {
                String u = uri(ids.get(i));
                if (single) { chosen.clear(); chosen.add(u); finishWith(); return; }
                if (!chosen.remove(u)) {
                    if (chosen.size() >= 100) { Toast.makeText(PickerActivity.this, "Máximo 100 fotos.", Toast.LENGTH_SHORT).show(); return; }
                    chosen.add(u);
                }
                adapter.notifyDataSetChanged();
                title();
            }
        });
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        title();
    }

    private void title() {
        if (ids.isEmpty()) done.setText("No encontré fotos. Volver");
        else if (single) done.setText("Tocá una foto");
        else done.setText(chosen.isEmpty() ? "Tocá las fotos que quieras" : "Subir " + chosen.size() + (chosen.size() == 1 ? " foto" : " fotos"));
    }

    private static String uri(long id) {
        return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id).toString();
    }

    private void thumbnail(final ImageView view, final long id) {
        view.setTag(id);
        Bitmap known = cache.get(id);
        view.setImageBitmap(known);
        if (known != null) return;
        worker.execute(new Runnable() {
            public void run() {
                if (!Long.valueOf(id).equals(view.getTag())) return;
                try {
                    final Bitmap b = MediaStore.Images.Thumbnails.getThumbnail(getContentResolver(), id, MediaStore.Images.Thumbnails.MINI_KIND, null);
                    if (b == null) return;
                    cache.put(id, b);
                    view.post(new Runnable() {
                        public void run() { if (Long.valueOf(id).equals(view.getTag())) view.setImageBitmap(b); }
                    });
                } catch (Exception e) { android.util.Log.e("Presente", "miniatura", e); }
            }
        });
    }

    private void finishWith() {
        if (!ids.isEmpty() && !(single && chosen.isEmpty()))
            setResult(RESULT_OK, new Intent().putStringArrayListExtra("uris", new ArrayList<String>(chosen)));
        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArrayList("chosen", new ArrayList<String>(chosen));
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
