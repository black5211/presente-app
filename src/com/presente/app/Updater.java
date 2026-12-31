package com.presente.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Busca la versión nueva en GitHub y se la pasa al instalador de Android. */
public class Updater extends BroadcastReceiver {
    private static final String BASE = "https://raw.githubusercontent.com/black5211/presente-app/main/";
    private static boolean busy;
    private static Activity screen;
    private static AlertDialog dialog;
    private static ProgressBar bar;
    private static TextView status;
    private static long total;

    /** Abre la ventana que muestra cada paso y arranca la actualización. */
    static void check(final Activity a) {
        if (dialog != null && dialog.isShowing()) return;
        // Para poder avisar cuando termine de instalarse (Android 13 en adelante pide permiso).
        if (android.os.Build.VERSION.SDK_INT >= 33
                && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
            a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 8);
        screen = a;
        int pad = Math.round(24 * a.getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        status = new TextView(a);
        status.setTextSize(16);
        status.setTextColor(0xFFFFFFFF);
        box.addView(status);
        bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        box.addView(bar);
        dialog = new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Actualización").setView(box).setCancelable(false).setNegativeButton("Cerrar", null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        dialog.show();
        if (busy) { show("Ya se está descargando. Esperá un momento.", -1); return; }
        busy = true;
        show("Paso 1 de 3: buscando versión nueva…", -1);
        new Thread(new Runnable() {
            public void run() {
                try {
                    int mine = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode;
                    ByteArrayOutputStream text = new ByteArrayOutputStream();
                    copy(open("version.json"), text, false);
                    JSONObject v = new JSONObject(text.toString("UTF-8"));
                    if (v.getInt("versionCode") <= mine) show("Ya tenés la última versión. No hay nada que descargar.", 100);
                    else {
                        show("Paso 2 de 3: descargando…", 0);
                        install(a.getApplicationContext(), open("Presente.apk"));
                    }
                } catch (Exception e) {
                    android.util.Log.e("Presente", "actualizar", e);
                    show("No pude actualizar. Revisá la conexión, cerrá y probá de nuevo.", 0);
                } finally {
                    busy = false;
                }
            }
        }).start();
    }

    /** percent -1 = barra en movimiento, sin porcentaje. */
    private static void show(final String text, final int percent) {
        final Activity a = screen;
        if (a == null) return;
        a.runOnUiThread(new Runnable() {
            public void run() {
                status.setText(text);
                bar.setIndeterminate(percent < 0);
                if (percent >= 0) bar.setProgress(percent);
            }
        });
    }

    private static InputStream open(String name) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + name + "?t=" + System.currentTimeMillis()).openConnection();
        c.setRequestProperty("Accept-Encoding", "identity");
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        if (c.getResponseCode() != 200) throw new java.io.IOException("HTTP " + c.getResponseCode());
        total = c.getContentLength();
        return c.getInputStream();
    }

    private static void copy(InputStream in, OutputStream out, boolean report) throws Exception {
        byte[] buf = new byte[65536];
        int n, last = -1;
        long done = 0;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            done += n;
            int percent = total > 0 ? (int) (done * 100 / total) : -1;
            if (report && percent != last) {
                last = percent;
                show("Paso 2 de 3: descargando " + done / 1048576 + " de " + total / 1048576 + " MB (" + percent + "%)", percent);
            }
        }
        in.close();
        if (total > 0 && done < total) throw new java.io.IOException("descarga incompleta");
    }

    /** Android solo acepta la instalación si la firma coincide con la de la app instalada. */
    private static void install(Context c, InputStream apk) throws Exception {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        int id = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(id);
        try {
            OutputStream out = session.openWrite("app", 0, -1);
            copy(apk, out, true);
            session.fsync(out);
            out.close();
            // 0x02000000 = FLAG_MUTABLE: el sistema completa el resultado.
            PendingIntent result = PendingIntent.getBroadcast(c, id, new Intent(c, Updater.class), 0x02000000);
            show("Paso 3 de 3: instalando. Android te va a pedir que confirmes: tocá Actualizar. La app se va a cerrar sola.", -1);
            session.commit(result.getIntentSender());
        } catch (Exception e) {
            session.abandon();
            throw e;
        } finally {
            session.close();
        }
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) { installed(c); return; }
        int result = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        // -1 = STATUS_PENDING_USER_ACTION: falta que el usuario confirme.
        if (result == -1) {
            Intent confirm = (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (result == PackageInstaller.STATUS_FAILURE_ABORTED) {
            show("Se canceló la instalación. Cerrá y tocá Actualizar de nuevo.", 0);
        } else if (result != PackageInstaller.STATUS_SUCCESS) {
            String why = "No se pudo instalar: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            show(why, 0);
            Toast.makeText(c, why, Toast.LENGTH_LONG).show();
        }
    }

    /** Ya está la versión nueva: avisa e intenta volver a abrir la app. */
    private static void installed(Context c) {
        String version = "";
        try { version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (Exception e) { android.util.Log.e("Presente", "versión", e); }
        Toast.makeText(c, "Presente se actualizó a la versión " + version, Toast.LENGTH_LONG).show();
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            // Los canales son de Android 8; se crean por reflexión porque se compila contra una versión anterior.
            Class<?> channel = Class.forName("android.app.NotificationChannel");
            Object updates = channel.getConstructor(String.class, CharSequence.class, int.class).newInstance("update", "Actualizaciones", 4);
            NotificationManager.class.getMethod("createNotificationChannel", channel).invoke(m, updates);
            m.notify(2, Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(c, "update")
                    .setSmallIcon(c.getApplicationInfo().icon)
                    .setContentTitle("Presente se actualizó (versión " + version + ")")
                    .setContentText("Tocá para abrirla.")
                    .setContentIntent(PendingIntent.getActivity(c, 0, open, 0x04000000))
                    .setAutoCancel(true).build());
            // Android puede no dejar abrirla sola; para eso está el aviso.
            c.startActivity(open);
        } catch (Exception e) { android.util.Log.e("Presente", "reabrir", e); }
    }
}
