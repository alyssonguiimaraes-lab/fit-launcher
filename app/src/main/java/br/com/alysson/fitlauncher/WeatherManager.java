package br.com.alysson.fitlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Address;
import android.location.Geocoder;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Clima na capa via Open-Meteo (grátis, sem chave), usando a
 * internet da central (roteador do iPhone). Desde a v6.5 acompanha
 * o GPS do carro: cidade e temperatura de onde ele está, com São
 * Gonçalo como ponto de partida sem sinal. Atualiza a cada 30
 * minutos ou ao andar mais de 5 km, e guarda a última leitura.
 */
class WeatherManager {

    interface Listener {
        void onWeather(String text);
    }

    private static final String PREFS = "fit_launcher";
    private static final String KEY_TEXT = "clima_texto";
    private static final String KEY_AT = "clima_em";
    private static final long REFRESH_MS = 30L * 60L * 1000L;
    // Ponto de partida sem GPS: Santa Isabel, São Gonçalo/RJ
    private double latitude = -22.8268;
    private double longitude = -43.0634;
    private String city = "São Gonçalo";
    private double fetchedLat = 0;
    private double fetchedLon = 0;

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean fetching = false;

    WeatherManager(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    /** Posição do GPS: clima passa a ser de onde o carro está. */
    boolean useGps = true;

    void updateLocation(double lat, double lon) {
        if (!useGps) return;
        latitude = lat;
        longitude = lon;
        double movedKm = distanceKm(lat, lon, fetchedLat, fetchedLon);
        if (movedKm > 5) refreshIfStale(true);
    }

    private double distanceKm(double lat1, double lon1,
                              double lat2, double lon2) {
        if (lat2 == 0 && lon2 == 0) return 999;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    void refreshIfStale() { refreshIfStale(false); }

    /** Mostra o cache e busca de novo se estiver velho. */
    void refreshIfStale(boolean force) {
        SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String cached = prefs.getString(KEY_TEXT, "");
        if (cached != null && !cached.isEmpty()) {
            listener.onWeather(cached);
        }
        long at = prefs.getLong(KEY_AT, 0L);
        if (fetching || (!force && System.currentTimeMillis() - at < REFRESH_MS)) return;
        fetching = true;
        new Thread(new Runnable() {
            @Override public void run() {
                String text = fetch();
                fetching = false;
                if (text == null) return;
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_TEXT, text)
                        .putLong(KEY_AT, System.currentTimeMillis())
                        .apply();
                handler.post(new Runnable() {
                    @Override public void run() { listener.onWeather(text); }
                });
            }
        }).start();
    }

    private String fetch() {
        HttpURLConnection conn = null;
        try {
            String url = "https://api.open-meteo.com/v1/forecast?latitude="
                    + latitude + "&longitude=" + longitude
                    + "&current=temperature_2m,weather_code"
                    + "&timezone=America%2FSao_Paulo";
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            BufferedReader reader = new BufferedReader(new InputStreamReader(
                    conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            reader.close();
            Matcher temp = Pattern.compile(
                    "\"temperature_2m\"\\s*:\\s*(-?[0-9.]+)").matcher(body);
            Matcher code = Pattern.compile(
                    "\"weather_code\"\\s*:\\s*([0-9]+)").matcher(body);
            if (!temp.find()) return null;
            double t = Double.parseDouble(temp.group(1));
            int c = code.find() ? Integer.parseInt(code.group(1)) : -1;
            fetchedLat = latitude;
            fetchedLon = longitude;
            return String.format(Locale.forLanguageTag("pt-BR"),
                    "%s  %.0f°C  %s", cityName(), t, describe(c));
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Nome da cidade pela posição; sem resposta, mantém o último. */
    private String cityName() {
        try {
            java.util.List<Address> found = new Geocoder(context,
                    Locale.forLanguageTag("pt-BR"))
                    .getFromLocation(latitude, longitude, 1);
            if (found != null && !found.isEmpty()) {
                String name = found.get(0).getLocality();
                if (name == null) name = found.get(0).getSubAdminArea();
                if (name != null && !name.isEmpty()) city = name;
            }
        } catch (Exception ignored) {}
        return city;
    }

    private String describe(int code) {
        if (code == 0) return "céu limpo";
        if (code <= 2) return "parcialmente nublado";
        if (code == 3) return "nublado";
        if (code == 45 || code == 48) return "neblina";
        if (code >= 51 && code <= 57) return "garoa";
        if (code >= 61 && code <= 67) return "chuva";
        if (code >= 80 && code <= 82) return "pancadas de chuva";
        if (code >= 95) return "trovoada";
        return "";
    }
}
