package ru.tomilino.weatherstation;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.*;

public class MainActivity extends Activity {

    private SharedPreferences prefs;
    private TextView status;

    private final SharedPreferences.OnSharedPreferenceChangeListener
        listener = (p, key) -> showStatus();

    private int dp(int value) {
        return Math.round(
            value * getResources()
                .getDisplayMetrics().density
        );
    }

    private TextView text(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.rgb(20, 54, 80));
        t.setTextSize(size);
        t.setPadding(0, dp(8), 0, dp(8));
        return t;
    }

    private boolean canLocate() {
        return checkSelfPermission(
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean backgroundAllowed() {
        return checkSelfPermission(
            Manifest.permission.ACCESS_BACKGROUND_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;
    }

    private void showStatus() {

        if (status == null) {
            return;
        }

        String last = prefs.getString(
            "last_refresh",
            "Нет данных"
        );

        String mode = prefs.getBoolean("trip", false)
            && prefs.getBoolean("use_location", false)
            && canLocate()
            ? "Поездка"
            : "Домашний";

        float d = prefs.getFloat("distance", -1);

        String distance = d < 0
            ? "Не определено"
            : Math.round(d) + " км";

        String permission = !canLocate()
            ? "Нет разрешения"
            : backgroundAllowed()
                ? "Разрешено в фоне"
                : "Только при использовании";

        status.setText(
            "Температура: "
            + prefs.getString("home_temp", "--°C")
            + "\nВлажность: "
            + prefs.getString("home_humidity", "--%")
            + "\n\nПоследнее получение данных:\n"
            + last
            + "\n\nРежим: " + mode
            + "\nРасстояние: " + distance
            + "\nГеолокация: " + permission
        );
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        prefs = getSharedPreferences(
            WeatherWidget.PREF, 0
        );

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(
            Color.rgb(232, 246, 255)
        );

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(
            dp(23), dp(48), dp(23), dp(48)
        );

        scroll.addView(
            box,
            new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        );

        box.addView(text("Метеостанция", 29));
        box.addView(text("Томилино", 23));
        box.addView(text(
            "ThingSpeak 2145679\n"
            + "Обновление каждые 2 часа",
            16
        ));

        status = text("", 17);
        box.addView(status);

        Switch transparent = new Switch(this);
        transparent.setText("Прозрачный фон");
        transparent.setTextSize(18);
        transparent.setPadding(
            0, dp(16), 0, dp(16)
        );

        transparent.setChecked(
            prefs.getBoolean("transparent", false)
        );

        transparent.setOnCheckedChangeListener(
            (button, enabled) -> {
                prefs.edit()
                    .putBoolean("transparent", enabled)
                    .apply();

                WeatherWidget.render(this);
            }
        );

        box.addView(transparent);

        Switch trip = new Switch(this);

        trip.setText("Автоматический режим поездки");
        trip.setTextSize(17);
        trip.setPadding(0, dp(12), 0, dp(12));

        trip.setChecked(
            prefs.getBoolean("use_location", false)
        );

        box.addView(trip);

        box.addView(text(
            "При удалении более чем на 100 км "
            + "появится вторая строка погоды.\n\n"
            + "Для получения местной погоды координаты "
            + "передаются сервису Open-Meteo. "
            + "Название города определяется средствами Android. "
            + "Для автоматического определения поездки "
            + "в фоне потребуется разрешение "
            + "\"Разрешить всегда\".",
            15
        ));

        trip.setOnCheckedChangeListener(
            (button, enabled) -> {

                prefs.edit()
                    .putBoolean("use_location", enabled)
                    .apply();

                if (!enabled) {
                    prefs.edit()
                        .putBoolean("trip", false)
                        .remove("distance")
                        .apply();

                    WeatherWidget.render(this);
                    return;
                }

                if (!canLocate()) {
                    requestPermissions(
                        new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        },
                        10
                    );
                } else {
                    WeatherWidget.refresh(this);
                }
            }
        );

        Button location = new Button(this);
        location.setText("Настройки разрешений");

        location.setOnClickListener(v -> {
            Intent i = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            );

            i.setData(
                Uri.parse("package:" + getPackageName())
            );

            startActivity(i);
        });

        box.addView(location);

        Button update = new Button(this);
        update.setText("Обновить погоду");

        update.setOnClickListener(v -> {
            WeatherWidget.refresh(this);

            Toast.makeText(
                this,
                "Запрошено обновление",
                Toast.LENGTH_SHORT
            ).show();
        });

        box.addView(update);

        box.addView(text(
            "Для добавления виджета удерживайте "
            + "свободное место на рабочем столе "
            + "и выберите Метеостанция Томилино.",
            15
        ));

        box.addView(text(
            "Погодные данные и коды: Open-Meteo\n"
            + "Домашняя станция: ThingSpeak\n"
            + "Версия 4.2",
            13
        ));

        setContentView(scroll);

        showStatus();
        WeatherWidget.refresh(this);
    }

    @Override
    protected void onResume() {
        super.onResume();

        prefs.registerOnSharedPreferenceChangeListener(
            listener
        );

        showStatus();
        WeatherWidget.render(this);

        if (canLocate()
            && prefs.getBoolean("use_location", false)) {
            WeatherWidget.refresh(this);
        }
    }

    @Override
    protected void onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(
            listener
        );

        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(
        int code,
        String[] permissions,
        int[] results
    ) {
        super.onRequestPermissionsResult(
            code, permissions, results
        );

        if (code == 10) {
            showStatus();

            if (canLocate()) {
                WeatherWidget.refresh(this);
            } else {
                Toast.makeText(
                    this,
                    "Для режима поездки нужна геолокация",
                    Toast.LENGTH_LONG
                ).show();
            }
        }
    }
}