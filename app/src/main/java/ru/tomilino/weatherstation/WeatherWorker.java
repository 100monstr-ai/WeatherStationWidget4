package ru.tomilino.weatherstation;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.CancellationSignal;
import android.os.SystemClock;
import android.util.Log;

import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONObject;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class WeatherWorker extends Worker {

    private static final double HOME_LAT = 55.656;
    private static final double HOME_LON = 37.947;

    private final Context context;

    public WeatherWorker(
        Context context,
        WorkerParameters parameters
    ) {
        super(context, parameters);
        this.context = context;
    }

    private JSONObject readJson(String address)
        throws Exception {

        HttpURLConnection connection =
            (HttpURLConnection)new URL(address)
                .openConnection();

        connection.setConnectTimeout(12000);
        connection.setReadTimeout(12000);
        connection.setUseCaches(false);

        try {
            int response = connection.getResponseCode();

            if (response != 200) {
                throw new IOException("HTTP " + response);
            }

            try (
                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        connection.getInputStream(),
                        StandardCharsets.UTF_8
                    )
                )
            ) {
                StringBuilder data = new StringBuilder();
                String line;

                while ((line = reader.readLine()) != null) {
                    data.append(line);
                }

                return new JSONObject(data.toString());
            }
        } finally {
            connection.disconnect();
        }
    }

    private String temperature(double value) {
        long rounded = Math.round(value);

        return (rounded > 0 ? "+" : "")
            + rounded + "°C";
    }

    private String humidity(double value) {
        return Math.round(value) + "%";
    }

    private JSONObject meteo(
        double latitude,
        double longitude
    ) throws Exception {

        String address = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast"
            + "?latitude=%.4f&longitude=%.4f"
            + "&current=temperature_2m,"
            + "relative_humidity_2m,weather_code,is_day"
            + "&timezone=auto",
            latitude,
            longitude
        );

        return readJson(address).getJSONObject("current");
    }

    private boolean locationGranted() {
        return context.checkSelfPermission(
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressWarnings("MissingPermission")
    private Location location() {

        if (!locationGranted()) {
            return null;
        }

        LocationManager manager =
            context.getSystemService(LocationManager.class);

        if (manager == null || !manager.isLocationEnabled()) {
            return null;
        }

        Location best = null;

        for (String provider : manager.getProviders(true)) {
            try {
                Location current =
                    manager.getLastKnownLocation(provider);

                if (current != null &&
                    (best == null ||
                    current.getElapsedRealtimeNanos()
                    > best.getElapsedRealtimeNanos())) {

                    best = current;
                }
            } catch (Exception ignored) {
            }
        }

        if (best != null) {
            long age = SystemClock.elapsedRealtimeNanos()
                - best.getElapsedRealtimeNanos();

            if (age >= 0 &&
                age < TimeUnit.MINUTES.toNanos(20)) {
                return best;
            }
        }

        String[] providers = {
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER
        };

        for (String provider : providers) {

            CancellationSignal signal =
                new CancellationSignal();

            try {
                if (!manager.isProviderEnabled(provider)) {
                    continue;
                }

                CompletableFuture<Location> future =
                    new CompletableFuture<>();

                manager.getCurrentLocation(
                    provider,
                    signal,
                    context.getMainExecutor(),
                    future::complete
                );

                Location current =
                    future.get(12, TimeUnit.SECONDS);

                if (current != null) {
                    return current;
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            } catch (Exception ignored) {
            } finally {
                signal.cancel();
            }
        }

        if (best != null) {
            long age = SystemClock.elapsedRealtimeNanos()
                - best.getElapsedRealtimeNanos();

            if (age >= 0 &&
                age < TimeUnit.HOURS.toNanos(2)) {
                return best;
            }
        }

        return null;
    }

    @SuppressWarnings("deprecation")
    private String city(Location location) {

        try {
            if (Geocoder.isPresent()) {

                Geocoder geocoder = new Geocoder(
                    context,
                    new Locale("ru", "RU")
                );

                List<Address> addresses =
                    geocoder.getFromLocation(
                        location.getLatitude(),
                        location.getLongitude(),
                        1
                    );

                if (addresses != null &&
                    !addresses.isEmpty()) {

                    Address a = addresses.get(0);

                    if (a.getLocality() != null) {
                        return a.getLocality();
                    }

                    if (a.getSubAdminArea() != null) {
                        return a.getSubAdminArea();
                    }

                    if (a.getAdminArea() != null) {
                        return a.getAdminArea();
                    }
                }
            }
        } catch (Exception e) {
            Log.w("WeatherStation", "Geocoder", e);
        }

        return "Местная погода";
    }

    @Override
    public Result doWork() {

        SharedPreferences p =
            context.getSharedPreferences(
                WeatherWidget.PREF, 0
            );

        boolean stationOk = false;

        try {
            JSONObject station = readJson(
                "https://api.thingspeak.com/"
                + "channels/2145679/feeds/last.json"
            );

            double t = station.getDouble("field1");
            double h = station.getDouble("field2");

            if (!Double.isFinite(t) ||
                !Double.isFinite(h) || h < 0 || h > 100) {
                throw new IOException("Invalid station data");
            }

            p.edit()
                .putString("home_temp", temperature(t))
                .putString("home_humidity", humidity(h))
                .putString(
                    "station_time",
                    station.optString("created_at", "")
                )
                .putString(
                    "last_refresh",
                    new SimpleDateFormat(
                        "dd.MM.yyyy HH:mm",
                        Locale.getDefault()
                    ).format(new Date())
                )
                .apply();

            stationOk = true;

        } catch (Exception e) {
            Log.w("WeatherStation", "ThingSpeak", e);
        }

        WeatherWidget.render(context);

        if (isStopped()) {
            return Result.success();
        }

        try {
            JSONObject current =
                meteo(HOME_LAT, HOME_LON);

            p.edit()
                .putInt(
                    "home_code",
                    current.getInt("weather_code")
                )
                .putBoolean(
                    "home_day",
                    current.getInt("is_day") == 1
                )
                .apply();

        } catch (Exception e) {
            Log.w("WeatherStation", "Home icon", e);
        }

        if (p.getBoolean("use_location", false)
            && locationGranted()) {

            Location current = location();

            if (current != null && !isStopped()) {

                float[] distance = new float[1];

                Location.distanceBetween(
                    HOME_LAT,
                    HOME_LON,
                    current.getLatitude(),
                    current.getLongitude(),
                    distance
                );

                boolean trip = distance[0] > 100000;

                p.edit()
                    .putFloat(
                        "distance",
                        distance[0] / 1000f
                    )
                    .putBoolean("trip", trip)
                    .putLong(
                        "location_time",
                        System.currentTimeMillis()
                    )
                    .apply();

                if (trip) {
                    try {
                        JSONObject local = meteo(
                            current.getLatitude(),
                            current.getLongitude()
                        );

                        String place = city(current);

                        p.edit()
                            .putString("trip_city", place)
                            .putString(
                                "trip_temp",
                                temperature(
                                    local.getDouble(
                                        "temperature_2m"
                                    )
                                )
                            )
                            .putString(
                                "trip_humidity",
                                humidity(
                                    local.getDouble(
                                        "relative_humidity_2m"
                                    )
                                )
                            )
                            .putInt(
                                "trip_code",
                                local.getInt("weather_code")
                            )
                            .putBoolean(
                                "trip_day",
                                local.getInt("is_day") == 1
                            )
                            .apply();

                    } catch (Exception e) {
                        Log.w(
                            "WeatherStation",
                            "Trip weather",
                            e
                        );

                        p.edit()
                            .putString(
                                "trip_city",
                                "Местная погода"
                            )
                            .putString("trip_temp", "--°C")
                            .putString("trip_humidity", "--%")
                            .putInt("trip_code", -1)
                            .apply();
                    }
                }
            } else {
                long age = System.currentTimeMillis()
                    - p.getLong("location_time", 0);

                if (age > TimeUnit.HOURS.toMillis(6)) {
                    p.edit().putBoolean("trip", false).apply();
                }
            }

        } else {
            p.edit().putBoolean("trip", false).apply();
        }

        WeatherWidget.render(context);

        if (!stationOk && getRunAttemptCount() < 3) {
            return Result.retry();
        }

        return Result.success();
    }
}