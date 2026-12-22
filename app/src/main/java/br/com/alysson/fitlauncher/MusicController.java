package br.com.alysson.fitlauncher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.view.KeyEvent;
import android.media.AudioManager;
import android.os.SystemClock;

/**
 * v6.1: memória do app de música preferido.
 *
 * Ideia trazida de uma versão feita por um amigo do Alysson a partir
 * do código público (assinada com outra chave, por isso refeita aqui
 * na nossa): quando uma sessão de mídia aparece, o pacote do player
 * é lembrado; apertar ▶ na capa sem nada tocando abre esse player,
 * manda play e volta sozinho para a capa, com a música tocando em
 * segundo plano. Sem player lembrado, tenta Spotify, Spotify Lite e
 * YouTube Music, nessa ordem.
 */
class MusicController {

    private static final String PREFS = "fit_launcher";
    private static final String PREF_PLAYER = "music_last_player";
    private static final String[] KNOWN_PLAYERS = {
            "com.spotify.music",
            "com.spotify.lite",
            "com.google.android.apps.youtube.music",
    };
    /** Tempo para o player abrir e começar antes de voltar à capa. */
    private static final long RETURN_DELAY_MS = 3500L;

    /** Lembra o player da sessão ativa para o próximo ▶ sem sessão. */
    static void rememberPlayer(Context context, String packageName) {
        if (packageName == null || packageName.isEmpty()) return;
        SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!packageName.equals(prefs.getString(PREF_PLAYER, null))) {
            prefs.edit().putString(PREF_PLAYER, packageName).apply();
        }
    }

    /** Player lembrado se ainda instalado; senão, o primeiro conhecido. */
    private static String preferredPlayer(Context context) {
        SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String remembered = prefs.getString(PREF_PLAYER, null);
        if (remembered != null && isInstalled(context, remembered)) {
            return remembered;
        }
        for (String pkg : KNOWN_PLAYERS) {
            if (isInstalled(context, pkg)) return pkg;
        }
        return null;
    }

    private static boolean isInstalled(Context context, String pkg) {
        try {
            context.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Abre o player preferido, manda play e volta para a capa.
     * Retorna false se nenhum player conhecido estiver instalado.
     */
    static boolean startPreferredPlayer(final Activity activity,
                                        Handler handler) {
        String pkg = preferredPlayer(activity);
        if (pkg == null) return false;
        Intent launch = activity.getPackageManager()
                .getLaunchIntentForPackage(pkg);
        if (launch == null) return false;
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            activity.startActivity(launch);
        } catch (Exception e) {
            return false;
        }
        // Play depois que o player subir; voltar à capa em seguida,
        // com a música seguindo em segundo plano (Spotify/YT Music).
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                sendPlayKey(activity);
            }
        }, 1800L);
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                bringCapaToFront(activity);
            }
        }, RETURN_DELAY_MS);
        return true;
    }

    private static void sendPlayKey(Context context) {
        try {
            AudioManager audio = (AudioManager)
                    context.getSystemService(Context.AUDIO_SERVICE);
            if (audio == null) return;
            long now = SystemClock.uptimeMillis();
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now,
                    KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0));
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now,
                    KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY, 0));
        } catch (Exception ignored) {}
    }

    private static void bringCapaToFront(Activity activity) {
        try {
            Intent home = new Intent(activity, MainActivity.class);
            home.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            activity.startActivity(home);
        } catch (Exception ignored) {}
    }
}
