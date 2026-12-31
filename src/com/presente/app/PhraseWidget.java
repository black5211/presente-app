package com.presente.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import java.util.List;

/** Widget que va pasando las frases activas con animación. */
public class PhraseWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        List<Store.Phrase> list = Store.active(c);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.removeAllViews(R.id.flipper);
        int start = Store.prefs(c).getInt("index", 0);
        for (int i = 0; i < Math.min(list.size(), 25); i++) {
            Store.Phrase p = list.get((start + 1 + i) % list.size());
            RemoteViews item = new RemoteViews(c.getPackageName(), R.layout.widget_item);
            item.setTextViewText(R.id.cat, Store.CATS[p.cat]);
            item.setTextColor(R.id.cat, Store.COLORS[p.cat]);
            item.setTextViewText(R.id.text, p.text);
            v.addView(R.id.flipper, item);
        }
        // 0x04000000 = FLAG_IMMUTABLE
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), 0x04000000);
        v.setOnClickPendingIntent(R.id.root, open);
        m.updateAppWidget(ids, v);
    }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, PhraseWidget.class));
        if (ids.length > 0) new PhraseWidget().onUpdate(c, m, ids);
    }
}
