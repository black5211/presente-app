package com.presente.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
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

    static void check(final Activity a) {
        if (busy) return;
        busy = true;
        say(a, "Buscando actualización…");
        new Thread(new Runnable() {
            public void run() {
                try {
                    int mine = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode;
                    ByteArrayOutputStream text = new ByteArrayOutputStream();
                    copy(open("version.json"), text);
                    JSONObject v = new JSONObject(text.toString("UTF-8"));
                    if (v.getInt("versionCode") <= mine) say(a, "Ya tenés la última versión.");
                    else {
                        say(a, "Descargando…");
                        install(a, open("Presente.apk"));
                    }
                } catch (Exception e) {
                    android.util.Log.e("Presente", "actualizar", e);
                    say(a, "No pude actualizar. Revisá la conexión y probá de nuevo.");
                } finally {
                    busy = false;
                }
            }
        }).start();
    }

    private static InputStream open(String name) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + name + "?t=" + System.currentTimeMillis()).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        if (c.getResponseCode() != 200) throw new java.io.IOException("HTTP " + c.getResponseCode());
        return c.getInputStream();
    }

    private static void copy(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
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
            copy(apk, out);
            session.fsync(out);
            out.close();
            // 0x02000000 = FLAG_MUTABLE: el sistema completa el resultado.
            PendingIntent result = PendingIntent.getBroadcast(c, id, new Intent(c, Updater.class), 0x02000000);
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
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        // -1 = STATUS_PENDING_USER_ACTION: falta que el usuario confirme.
        if (status == -1) {
            Intent confirm = (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status != PackageInstaller.STATUS_SUCCESS && status != PackageInstaller.STATUS_FAILURE_ABORTED) {
            Toast.makeText(c, "No se pudo instalar: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), Toast.LENGTH_LONG).show();
        }
    }

    private static void say(final Activity a, final String s) {
        a.runOnUiThread(new Runnable() {
            public void run() { Toast.makeText(a, s, Toast.LENGTH_LONG).show(); }
        });
    }
}
