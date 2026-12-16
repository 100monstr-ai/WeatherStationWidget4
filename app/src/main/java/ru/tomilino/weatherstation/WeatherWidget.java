package ru.tomilino.weatherstation;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import androidx.work.*;

import java.util.concurrent.TimeUnit;

public class WeatherWidget extends AppWidgetProvider {

    static final String PREF = "weather";
    static final String MANUAL =
        "ru.tomilino.weatherstation.REFRESH";

    @Override
    public void onEnabled(Context context) {
        schedule(context);
        refresh(context);
    }

    @Override
    public void onUpdate(Context context,
                         AppWidgetManager manager,
                         int[] ids) {
        render(context);
        schedule(context);
        refresh(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(
        Context context,
        AppWidgetManager manager,
        int id,
        Bundle options
    ) {
        render(context);
    }

    @Override
    public void onDisabled(Context context) {
        WorkManager.getInstance(context)
            .cancelUniqueWork("weather_periodic");

        WorkManager.getInstance(context)
            .cancelUniqueWork("weather_manual");
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);

        if (MANUAL.equals(intent.getAction())) {
            refresh(context);
        }
    }

    static Constraints network() {
        return new Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build();
    }

    static void schedule(Context context) {
        PeriodicWorkRequest request =
            new PeriodicWorkRequest.Builder(
                WeatherWorker.class,
                2,
                TimeUnit.HOURS
            )
            .setConstraints(network())
            .build();

        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(
                "weather_periodic",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            );
    }

    static void refresh(Context context) {
        OneTimeWorkRequest request =
            new OneTimeWorkRequest.Builder(
                WeatherWorker.class
            )
            .setConstraints(network())
            .build();

        WorkManager.getInstance(context)
            .enqueueUniqueWork(
                "weather_manual",
                ExistingWorkPolicy.KEEP,
                request
            );
    }

    static void render(Context context) {

        SharedPreferences p =
            context.getSharedPreferences(PREF, 0);

        AppWidgetManager manager =
            AppWidgetManager.getInstance(context);

        int[] ids = manager.getAppWidgetIds(
            new ComponentName(context, WeatherWidget.class)
        );

        boolean transparent =
            p.getBoolean("transparent", false);

        boolean trip =
            p.getBoolean("trip", false)
            && p.getBoolean("use_location", false)
            && context.checkSelfPermission(
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED;

        for (int id : ids) {

            RemoteViews v = new RemoteViews(
                context.getPackageName(),
                R.layout.weather_widget
            );

            v.setViewVisibility(
                R.id.background,
                transparent ? View.GONE : View.VISIBLE
            );

            int textColor = transparent
                ? Color.WHITE
                : Color.rgb(16, 55, 85);

            int[] texts = {
                R.id.home_city,
                R.id.home_temp,
                R.id.home_humidity,
                R.id.clock,
                R.id.date,
                R.id.trip_city,
                R.id.trip_temp,
                R.id.trip_humidity
            };

            for (int item : texts) {
                v.setTextColor(item, textColor);
            }

            int line = transparent
                ? 0x88FFFFFF
                : 0x6691B8D0;

            v.setInt(
                R.id.divider,
                "setBackgroundColor",
                line
            );

            v.setInt(
                R.id.home_separator,
                "setBackgroundColor",
                line
            );

            v.setInt(
                R.id.trip_separator,
                "setBackgroundColor",
                line
            );

            v.setTextViewText(
                R.id.home_temp,
                p.getString("home_temp", "--°C")
            );

            v.setTextViewText(
                R.id.home_humidity,
                p.getString("home_humidity", "--%")
            );

            v.setImageViewBitmap(
                R.id.home_icon,
                WeatherIcons.make(
                    p.getInt("home_code", -1),
                    p.getBoolean("home_day", true)
                )
            );

            v.setViewVisibility(
                R.id.trip_row,
                trip ? View.VISIBLE : View.GONE
            );

            v.setViewVisibility(
                R.id.divider,
                trip ? View.VISIBLE : View.GONE
            );

            if (trip) {
                v.setTextViewText(
                    R.id.trip_city,
                    p.getString("trip_city", "Местная погода")
                );

                v.setTextViewText(
                    R.id.trip_temp,
                    p.getString("trip_temp", "--°C")
                );

                v.setTextViewText(
                    R.id.trip_humidity,
                    p.getString("trip_humidity", "--%")
                );

                v.setImageViewBitmap(
                    R.id.trip_icon,
                    WeatherIcons.make(
                        p.getInt("trip_code", -1),
                        p.getBoolean("trip_day", true)
                    )
                );
            }

            Intent intent =
                new Intent(context, WeatherWidget.class);

            intent.setAction(MANUAL);

            PendingIntent pending =
                PendingIntent.getBroadcast(
                    context,
                    id,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT
                    | PendingIntent.FLAG_IMMUTABLE
                );

            v.setOnClickPendingIntent(R.id.root, pending);

            manager.updateAppWidget(id, v);
        }
    }
}