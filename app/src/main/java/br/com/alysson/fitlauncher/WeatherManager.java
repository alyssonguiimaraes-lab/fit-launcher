package br.com.alysson.fitlauncher;

import android.content.Context;
import android.content.SharedPreferences;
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
 * v6.3: clima na capa via Open-Meteo (grátis, sem chave), usando a
 * internet da central (roteador do iPhone). São Gonçalo como ponto
 * fixo; atualiza a cada 30 minutos e guarda a última leitura para
 * mostrar mesmo sem internet no momento.
 */
class WeatherManager {

    interface Listener {
        void onWeather(String text);
    }

    private static final String PREFS = "fit_launcher";
    private static final String KEY_TEXT = "clima_texto";
    private static final String KEY_AT = "clima_em";
    private static final long REFRESH_MS = 30L * 60L * 1000L;
    // Santa Isabel, São Gonçalo/RJ
    private static final String URL_OPEN_METEO =
            "https://api.open-meteo.com/v1/forecast?latitude=-22.8268"
                    + "&longitude=-43.0634&current=temperature_2m,weather_code"
                    + "&timezone=America%2FSao_Paulo";

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean fetching = false;

    WeatherManager(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    /** Mostra o cache e busca de novo se estiver velho. */
    void refreshIfStale() {
        SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String cached = prefs.getString(KEY_TEXT, "");
        if (cached != null && !cached.isEmpty()) {
            listener.onWeather(cached);
        }
        long at = prefs.getLong(KEY_AT, 0L);
        if (fetching || System.currentTimeMillis() - at < REFRESH_MS) return;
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
            conn = (HttpURLConnection) new URL(URL_OPEN_METEO).openConnection();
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
            return String.format(Locale.forLanguageTag("pt-BR"),
                    "São Gonçalo  %.0f°C  %s", t, describe(c));
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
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
