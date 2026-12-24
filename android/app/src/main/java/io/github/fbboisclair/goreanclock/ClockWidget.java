package io.github.fbboisclair.goreanclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.RemoteViews;
import java.time.Instant;
import java.util.Locale;

/**
 * The home-screen widget: Ahn, Ehn and date, with universal time beside local time when it is wide.
 * An alarm that never wakes the phone redraws it at each new Ehn (108 seconds). Ihn would need a
 * redraw every 1.35 seconds, which Android does not allow.
 */
public class ClockWidget extends AppWidgetProvider {
    static final String TICK = "io.github.fbboisclair.goreanclock.TICK";
    private static final int WIDE_DP = 260;
    private static final long EHN_NANOS = 108_000_000_000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        if (TICK.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action) || Intent.ACTION_LOCALE_CHANGED.equals(action)) {
            updateAll(context);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        updateAll(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        updateAll(context);
    }

    @Override
    public void onDisabled(Context context) {
        context.getSystemService(AlarmManager.class).cancel(tick(context));
    }

    /** Redraws every widget and sets the alarm for the next change. Does nothing without widgets. */
    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return; // a device without widgets
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, ClockWidget.class));
        if (ids.length == 0) return;

        Clock clock = Clock.get(context);
        Context local = Clock.localized(context);
        Instant now = clock.now();
        for (int id : ids) {
            int width = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, WIDE_DP);
            manager.updateAppWidget(id, draw(local, clock, now, width >= WIDE_DP));
        }

        long wait = Math.min(untilNextEhn(clock.localFrame(), now), untilNextEhn(Gorean.UNIVERSAL, now));
        long at = System.currentTimeMillis() + wait;
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExact(AlarmManager.RTC, at, tick(context));
        } else {
            alarms.set(AlarmManager.RTC, at, tick(context));
        }
    }

    /** Milliseconds until just after the Ehn changes. The margin covers the drift of sun time meanwhile. */
    static long untilNextEhn(Gorean.Frame frame, Instant now) {
        return (EHN_NANOS - frame.wall(now).toLocalTime().toNanoOfDay() % EHN_NANOS) / 1_000_000 + 100;
    }

    private static PendingIntent tick(Context context) {
        return PendingIntent.getBroadcast(context, 0, new Intent(context, ClockWidget.class).setAction(TICK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static RemoteViews draw(Context context, Clock clock, Instant now, boolean wide) {
        RemoteViews root = new RemoteViews(context.getPackageName(), R.layout.widget);
        root.removeAllViews(R.id.widget);
        root.addView(R.id.widget, panel(context, clock, now, R.string.local, clock.localFrame()));
        if (wide) root.addView(R.id.widget, panel(context, clock, now, R.string.universal, Gorean.UNIVERSAL));
        root.setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE));
        return root;
    }

    private static RemoteViews panel(Context context, Clock clock, Instant now, int title, Gorean.Frame frame) {
        Gorean g = new Gorean(now, frame, clock.yearOffset());
        boolean french = context.getResources().getBoolean(R.bool.french);
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_panel);
        v.setTextViewText(R.id.title, context.getString(title));
        v.setTextViewText(R.id.ahn, Integer.toString(g.ahn));
        v.setTextViewText(R.id.ehn, String.format(Locale.ROOT, "%02d", g.ehn));
        v.setTextViewText(R.id.day, g.dateText(french));
        return v;
    }
}
