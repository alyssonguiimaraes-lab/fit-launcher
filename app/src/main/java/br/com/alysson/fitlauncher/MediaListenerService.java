package br.com.alysson.fitlauncher;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Leitor de mídia do Fit Launcher (v6.0).
 *
 * A existência deste serviço — depois que o Alysson concede o
 * "acesso a notificações" nas Configurações da central — é o que
 * autoriza o Android a entregar as sessões de mídia ativas para a
 * MainActivity (MediaSessionManager.getActiveSessions com o
 * componente deste serviço). É assim que a barra de música da capa
 * passa a mostrar título, artista e capa do álbum do Spotify /
 * YouTube Music, em vez do texto genérico.
 *
 * O serviço em si não lê nem guarda notificação nenhuma: ele só
 * destrava a leitura das sessões de mídia. Sem a concessão, o app
 * funciona como antes (botões por teclas de mídia, sem nome da
 * faixa). Nenhum dado sai do aparelho.
 */
public class MediaListenerService extends NotificationListenerService {

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        // Nada a fazer: o Fit Launcher não lê notificações.
        // Quem usa a concessão é a MainActivity, para enxergar a
        // sessão de mídia ativa e mostrar a faixa na capa.
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        // Idem: sem leitura de notificações.
    }
}
