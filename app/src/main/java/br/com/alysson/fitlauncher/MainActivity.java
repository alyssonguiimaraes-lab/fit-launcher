package br.com.alysson.fitlauncher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Fit Launcher v5 — tela inicial para central multimídia Android.
 * Java puro, sem bibliotecas externas. minSdk 23 (Android 6).
 *
 * Tela "capa" desenhada em Canvas (CapaView): gosma vermelha, hatch preto
 * no centro, medidores, painéis de velocidade/consumo, atalhos e música.
 * OBD2/Bluetooth real via ELM327 (ObdManager). Sem dado real, medidor
 * mostra "--" — nada inventado. O painel flutuante das versões
 * anteriores foi removido na v5.3 a pedido do Alysson.
 *
 * v5: tela de iniciação FITLAUNCHER (SplashView) só no cold start —
 * ao abrir o processo, ex.: ligando a multimídia com este launcher como
 * padrão. Toque pula; voltar de outro app não mostra de novo.
 *
 * v5.6: painel rápido (QuickPanelView) — deslizar de cima para
 * baixo a partir da borda superior abre Wi-Fi, Bluetooth, brilho e
 * volume sobre a capa, sem permissão de sobreposição.
 *
 * v5.7: atalhos editáveis — toque longo num botão da capa abre o
 * editor (ShortcutEditorView) com os apps instalados e busca; a
 * escolha fica salva em SharedPreferences e o botão passa a mostrar
 * ícone + nome do app escolhido. Restaurar padrão no editor.
 *
 * v5.8: painel FIT LAB (FitLabView) em tela cheia — Cockpit, Viagem
 * e Saúde — que abre sozinho ao conectar no OBD2 (Bluetooth ou
 * Wi-Fi/TCP) e ao tocar na pílula conectada; modo SIMULAÇÃO
 * rotulado para testar o visual sem adaptador.
 *
 * v5.9: menu da pílula OBD2 virou painel próprio (ObdMenuView,
 * preto/vermelho). O AlertDialog antigo misturava mensagem + lista
 * e o Android escondia as opções — sobrava só FECHAR, sem conectar
 * nem entrar na SIMULAÇÃO. Agora Bluetooth (quando houver), Wi-Fi
 * e SIMULAÇÃO estão sempre acessíveis, em qualquer aparelho.
 *
 * v6.0: música de verdade na capa. MediaListenerService próprio:
 * com o "acesso a notificações" concedido, a sessão de mídia ativa
 * (Spotify, YouTube Music) entrega título, artista, capa do álbum
 * e posição, e a barra mostra a faixa real com controles pela
 * sessão. Sem a concessão, segue como antes (teclas de mídia e
 * texto de convite); toque longo na barra abre o fluxo de
 * concessão com explicação. O serviço não lê notificações.
 */
public class MainActivity extends Activity implements LocationListener,
        CapaView.Listener, ObdManager.Listener, ShortcutEditorView.Listener,
        FitLabView.Listener, ObdMenuView.Listener {

    private static final int REQ_LOCATION = 42;
    private static final int REQ_BLUETOOTH = 43;
    private static final int REQ_ENABLE_BT = 44;
    static final int REQ_BLUETOOTH_PANEL = 45;

    private static final int BG = Color.parseColor("#050505");
    private static final int PANEL = Color.parseColor("#0E0E0E");
    private static final int CARD = Color.parseColor("#171717");
    private static final int CARD_PRESSED = Color.parseColor("#242424");
    private static final int BORDER = Color.parseColor("#2B2B2B");
    private static final int TEXT = Color.parseColor("#F2F2F2");
    private static final int MUTED = Color.parseColor("#9A9A9A");
    private static final int ACCENT = Color.parseColor("#C8102E");

    /** Pacotes dos atalhos da capa (na ordem de CapaView.SHORTCUTS). */
    private static final String[][] SHORTCUT_PACKAGES = {
            {"com.waze"},
            {"com.google.android.apps.maps"},
            {"com.spotify.music"},
            {"com.google.android.apps.youtube.music"},
            {"com.google.android.projection.gearhead",
             "com.google.android.apps.automotive.templates.host"},
    };

    /** Splash só uma vez por processo (cold start), nunca ao voltar de app. */
    private static boolean splashShownInProcess = false;

    private FrameLayout rootLayout;
    private CapaView capaView;
    private SplashView splashView;
    private boolean locationPermissionPendingAfterSplash = false;
    private View gridOverlay;
    private QuickPanelView quickPanel;
    private ShortcutEditorView shortcutEditor;
    private FitLabView fitLab;
    private ObdMenuView obdMenu;
    private boolean resumed = false;
    /** Painel já abriu sozinho nesta conexão (não reabre se ele fechar). */
    private boolean labAutoOpenedForConnection = false;
    private boolean labOpenPendingAfterSplash = false;
    private Runnable pendingBluetoothAction;
    private final List<ResolveInfo> installedApps = new ArrayList<>();
    private float quickPanelDownX = 0f;
    private float quickPanelDownY = 0f;
    private boolean quickPanelGestureArmed = false;
    private boolean quickPanelGestureConsumed = false;
    private GridView gridView;
    private AppAdapter adapter;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LocationManager locationManager;
    private long lastLocationAt = 0L;
    private int gpsSpeedKmh = -1;
    private boolean locationPermissionGranted = false;


    private ObdManager obd;
    private AudioManager audioManager;
    private AncsManager ancs;
    private WeatherManager weather;
    private MiniYoutubeView miniYoutube;
    private PersonalizeView personalize;
    // v6.0: sessão de mídia acompanhada ao vivo (callbacks), para a
    // barra trocar de faixa/pausar sem esperar o tick de 500 ms.
    private MediaController watchedController;
    private boolean sessionsListenerRegistered = false;
    private final MediaSessionManager.OnActiveSessionsChangedListener
            sessionsChangedListener =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override
                public void onActiveSessionsChanged(List<MediaController> controllers) {
                    refreshCapa();
                }
            };
    private final MediaController.Callback mediaCallback =
            new MediaController.Callback() {
                @Override
                public void onMetadataChanged(MediaMetadata metadata) {
                    refreshCapa();
                }

                @Override
                public void onPlaybackStateChanged(PlaybackState state) {
                    refreshCapa();
                }

                @Override
                public void onSessionDestroyed() {
                    refreshCapa();
                }
            };
    private boolean discovering = false;
    private final List<BluetoothDevice> foundDevices = new ArrayList<>();

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refreshCapa();
            refreshFitLab();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        obd = ObdManager.get(this);
        obd.setListener(this);
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        setContentView(buildLayout());
        if (splashView != null) splashView.start();
        hideSystemUi();
        loadApps();
        registerSessionsListener();
        handler.post(tick);
        startLocation();
        registerDiscoveryReceiver();
        // v6.2: notificações do iPhone via ANCS na capa.
        ancs = new AncsManager(this, new AncsManager.Listener() {
            @Override
            public void onIphoneNotification(String app, String title,
                                             String message) {
                StringBuilder text = new StringBuilder(app);
                if (title != null && !title.trim().isEmpty()) {
                    text.append(": ").append(title.trim());
                }
                if (message != null && !message.trim().isEmpty()) {
                    text.append(" — ").append(message.trim());
                }
                capaView.iphoneNotice = text.toString();
                capaView.iphoneNoticeUntil =
                        System.currentTimeMillis() + 8000L;
                capaView.invalidate();
            }

            @Override
            public void onAncsState(String state) {
                // Estado fica para diagnóstico futuro; sem poluir a capa.
            }
        });
        ancs.start();
        // v6.3: clima de São Gonçalo na capa (Open-Meteo).
        weather = new WeatherManager(this, new WeatherManager.Listener() {
            @Override public void onWeather(String text) {
                capaView.weatherText = text;
                capaView.invalidate();
            }
        });
        weather.refreshIfStale();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        hideSystemUi();
        loadApps();
        registerSessionsListener();
        if (weather != null) weather.refreshIfStale();
        refreshCapa();
        if (quickPanel != null) quickPanel.refreshStates();
        refreshFitLab();
    }

    @Override
    protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (splashView != null) splashView.cancel();
        handler.removeCallbacks(tick);
        unregisterSessionsListener();
        watchController(null);
        stopDiscovery();
        try { unregisterReceiver(discoveryReceiver); } catch (Exception ignored) {}
        if (locationManager != null) {
            try { locationManager.removeUpdates(this); } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // Durante a iniciação, voltar só pula para a home — nunca fecha.
        if (splashView != null) {
            splashView.finish();
            return;
        }
        // Mini YouTube expandido: voltar encolhe para o cantinho.
        if (miniYoutube != null && miniYoutube.isExpanded()) {
            miniYoutube.shrink();
            return;
        }
        // Fecha o menu OBD2 se estiver aberto (para a busca também).
        if (obdMenu != null && obdMenu.isOpen()) {
            obdMenu.closeByUser();
            return;
        }
        // Fecha o painel FIT LAB se estiver aberto (volta para a capa).
        if (fitLab != null && fitLab.isOpen()) {
            fitLab.close();
            hideSystemUi();
            refreshCapa();
            return;
        }
        // Fecha o editor de atalho se estiver aberto.
        if (shortcutEditor != null && shortcutEditor.isOpen()) {
            shortcutEditor.close();
            return;
        }
        // Fecha o painel rápido se estiver aberto.
        if (quickPanel != null && quickPanel.isOpen()) {
            quickPanel.close();
            return;
        }
        // Fecha a grade de apps se estiver aberta; o launcher nunca fecha.
        if (gridOverlay != null && gridOverlay.getVisibility() == View.VISIBLE) {
            gridOverlay.setVisibility(View.GONE);
        }
    }


    /**
     * Gesto do painel rápido: deslizar de cima para baixo começando na
     * borda superior da capa. Só arma fora da iniciação, da grade e do
     * próprio painel, e longe da pílula OBD2 (canto direito), para não
     * roubar toque de nenhum controle da capa.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        boolean labOpen = fitLab != null && fitLab.isOpen();
        boolean panelOpen = quickPanel != null && quickPanel.isOpen();
        boolean editorOpen = shortcutEditor != null && shortcutEditor.isOpen();
        boolean obdMenuOpen = obdMenu != null && obdMenu.isOpen();
        boolean gridOpen = gridOverlay != null
                && gridOverlay.getVisibility() == View.VISIBLE;
        if (splashView == null && !panelOpen && !gridOpen && !editorOpen
                && !labOpen && !obdMenuOpen) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    quickPanelGestureArmed = event.getY() <= dp(30)
                            && event.getX() < getWindow().getDecorView().getWidth() * 0.78f;
                    quickPanelGestureConsumed = false;
                    quickPanelDownX = event.getX();
                    quickPanelDownY = event.getY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (quickPanelGestureArmed && !quickPanelGestureConsumed) {
                        float dy = event.getY() - quickPanelDownY;
                        float dx = Math.abs(event.getX() - quickPanelDownX);
                        if (dy > dp(52) && dy > dx * 1.4f) {
                            quickPanelGestureConsumed = true;
                            quickPanel.open();
                            return true;
                        }
                    }
                    if (quickPanelGestureConsumed) return true;
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    boolean consumed = quickPanelGestureConsumed;
                    quickPanelGestureArmed = false;
                    quickPanelGestureConsumed = false;
                    if (consumed) return true;
                    break;
                default:
                    break;
            }
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    private void hideSystemUi() {
        int flags = View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ---------- Layout ----------

    void openPersonalize() {
        if (personalize != null) personalize.open();
    }

    /** Aplica tema, clima, mini YouTube e medidores salvos. */
    private void applyPersonalization() {
        android.content.SharedPreferences prefs = getSharedPreferences(
                PersonalizeView.PREFS, MODE_PRIVATE);
        int theme = prefs.getInt(PersonalizeView.KEY_THEME, 0);
        if (theme < 0 || theme >= PersonalizeView.THEME_ACCENT.length) {
            theme = 0;
        }
        CapaView.ACCENT = PersonalizeView.THEME_ACCENT[theme];
        CapaView.ACCENT_BRIGHT = PersonalizeView.THEME_BRIGHT[theme];
        if (capaView != null) {
            capaView.showGauges = prefs.getBoolean(
                    PersonalizeView.KEY_GAUGES, true);
            capaView.showSlime = prefs.getBoolean(
                    PersonalizeView.KEY_SLIME, true);
            capaView.showCar = prefs.getBoolean(
                    PersonalizeView.KEY_CAR, true);
            capaView.showWeather = prefs.getBoolean(
                    PersonalizeView.KEY_WEATHER_SHOW, true);
            capaView.showSpeed = prefs.getBoolean(
                    PersonalizeView.KEY_SPEED, true);
            capaView.greeting = prefs.getString(
                    PersonalizeView.KEY_GREETING, "");
            capaView.invalidate();
        }
        if (miniYoutube != null) {
            miniYoutube.setVisibility(prefs.getBoolean(
                    PersonalizeView.KEY_MINI_YOUTUBE, true)
                    ? View.VISIBLE : View.GONE);
        }
        if (weather != null) {
            weather.useGps = prefs.getBoolean(
                    PersonalizeView.KEY_WEATHER_GPS, true);
            weather.refreshIfStale(true);
        }
    }

    private View buildLayout() {
        FrameLayout root = new FrameLayout(this);
        rootLayout = root;
        root.setBackgroundColor(BG);

        capaView = new CapaView(this);
        capaView.setListener(this);
        root.addView(capaView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Mini janela do YouTube (v6.4) no canto inferior direito,
        // depois dos botões de mídia: botão pequeno, cresce para
        // pesquisar e encolhe com o vídeo rodando.
        miniYoutube = new MiniYoutubeView(this);
        root.addView(miniYoutube, new FrameLayout.LayoutParams(
                dp(170), dp(64)));
        android.util.DisplayMetrics metrics =
                getResources().getDisplayMetrics();
        miniYoutube.setSizes(
                (int) (metrics.widthPixels * 0.195f),
                (int) (metrics.heightPixels * 0.155f),
                (int) (metrics.widthPixels * 0.62f),
                (int) (metrics.heightPixels * 0.72f));

        gridOverlay = buildGridOverlay();
        gridOverlay.setVisibility(View.GONE);
        root.addView(gridOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Painel rápido (Wi-Fi, Bluetooth, brilho e volume): nasce
        // escondido sobre a capa e abre deslizando de cima para baixo.
        quickPanel = new QuickPanelView(this);
        root.addView(quickPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Editor de atalhos (toque longo num botão da capa): nasce
        // escondido sobre a capa, com os apps instalados e busca.
        shortcutEditor = new ShortcutEditorView(this);
        shortcutEditor.setListener(this);
        root.addView(shortcutEditor, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Painel FIT LAB (v5.8): nasce escondido sobre a capa.
        fitLab = new FitLabView(this);
        fitLab.setListener(this);
        root.addView(fitLab, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Menu OBD2 (v5.9): painel próprio preto/vermelho sobre a
        // capa, no lugar do AlertDialog cinza que escondia as opções.
        obdMenu = new ObdMenuView(this);
        obdMenu.setListener(this);
        root.addView(obdMenu, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Personalização interna (v7.0, modelo 2.0)
        personalize = new PersonalizeView(this);
        personalize.setListener(new PersonalizeView.Listener() {
            @Override public void onPersonalizeChanged() {
                applyPersonalization();
            }
        });
        root.addView(personalize, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        applyPersonalization();

        // Tela de iniciação separada e opaca (preto sólido, ícone +
        // nome), só no cold start. A capa, GPS e OBD2 inicializam por
        // baixo dela, sem atraso — mas nada da capa aparece atrás.
        if (!splashShownInProcess) {
            splashShownInProcess = true;
            splashView = new SplashView(this);
            splashView.setListener(new SplashView.Listener() {
                @Override public void onSplashFinished() {
                    dismissSplash();
                }
            });
            root.addView(splashView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return root;
    }

    private void dismissSplash() {
        if (splashView != null) {
            if (rootLayout != null) rootLayout.removeView(splashView);
            splashView = null;
        }
        hideSystemUi();
        refreshCapa();
        if (labOpenPendingAfterSplash) {
            labOpenPendingAfterSplash = false;
            openFitLabReal();
        }
        // Permissão de localização só é pedida depois da iniciação,
        // nunca por cima dela.
        if (locationPermissionPendingAfterSplash) {
            locationPermissionPendingAfterSplash = false;
            requestLocationPermission();
        }
    }

    private void requestLocationPermission() {
        requestPermissions(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
    }

    private View buildGridOverlay() {
        LinearLayout overlay = new LinearLayout(this);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setBackgroundColor(Color.argb(245, 5, 2, 3));
        overlay.setPadding(dp(24), dp(18), dp(24), dp(14));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("APLICATIVOS");
        title.setTextColor(TEXT);
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.2f);
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView close = new TextView(this);
        close.setText("Fechar ✕");
        close.setTextColor(TEXT);
        close.setTextSize(15);
        close.setTypeface(Typeface.DEFAULT_BOLD);
        close.setPadding(dp(16), dp(10), dp(16), dp(10));
        close.setBackground(cardBackground(CARD, ACCENT));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                gridOverlay.setVisibility(View.GONE);
            }
        });
        header.addView(close);
        overlay.addView(header);

        gridView = new GridView(this);
        gridView.setNumColumns(GridView.AUTO_FIT);
        gridView.setColumnWidth(dp(124));
        gridView.setHorizontalSpacing(dp(12));
        gridView.setVerticalSpacing(dp(12));
        gridView.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        gridView.setPadding(0, dp(16), 0, dp(4));
        gridView.setClipToPadding(false);
        gridView.setSelector(new ColorDrawable(Color.TRANSPARENT));
        adapter = new AppAdapter(new ArrayList<ResolveInfo>());
        gridView.setAdapter(adapter);
        gridView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                gridOverlay.setVisibility(View.GONE);
                openApp(adapter.getItem(position));
            }
        });
        overlay.addView(gridView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return overlay;
    }

    // ---------- Atualização da capa ----------

    private void refreshCapa() {
        if (capaView == null) return;
        Date now = new Date();
        capaView.clockText = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now);
        String date = new SimpleDateFormat("EEEE, d 'de' MMMM",
                new Locale("pt", "BR")).format(now);
        if (!date.isEmpty()) {
            date = Character.toUpperCase(date.charAt(0)) + date.substring(1);
        }
        capaView.dateText = date;

        boolean gpsFresh = lastLocationAt > 0
                && System.currentTimeMillis() - lastLocationAt <= 12000;
        if (obd.isConnected() && obd.speedKmh >= 0) {
            capaView.speedKmh = obd.speedKmh;
            capaView.speedSource = "OBD2";
        } else if (gpsFresh && gpsSpeedKmh >= 0) {
            capaView.speedKmh = gpsSpeedKmh;
            capaView.speedSource = "GPS";
        } else {
            capaView.speedKmh = -1;
            capaView.speedSource = "";
        }

        capaView.rpm = obd.isConnected() ? obd.rpm : -1;
        capaView.coolantC = obd.isConnected() ? obd.coolantC : Integer.MIN_VALUE;
        capaView.intakeC = obd.isConnected() ? obd.intakeC : Integer.MIN_VALUE;
        capaView.loadPct = obd.isConnected() ? obd.loadPct : -1;
        capaView.voltage = obd.isConnected() ? obd.voltage : Float.NaN;
        capaView.consumptionKml = obd.instantKmPerLiter();
        capaView.tripAverageKml = obd.tripAverageKmPerLiter();
        capaView.obdConnected = obd.isConnected();
        switch (obd.getState()) {
            case CONNECTED:
                capaView.obdStatus = "OBD2: conectado";
                break;
            case CONNECTING:
                capaView.obdStatus = "OBD2: conectando...";
                break;
            default:
                capaView.obdStatus = "OBD2: desconectado";
                break;
        }
        refreshMusicState();
        capaView.invalidate();
    }

    // ---------- Música de verdade (v6.0: sessão via listener) ----------

    private ComponentName mediaListenerComponent() {
        return new ComponentName(this, MediaListenerService.class);
    }

    /** O Alysson já concedeu o "acesso a notificações" ao app? */
    private boolean notificationAccessGranted() {
        try {
            String enabled = Settings.Secure.getString(getContentResolver(),
                    "enabled_notification_listeners");
            if (enabled == null) return false;
            String flat = mediaListenerComponent().flattenToString();
            String flatShort = mediaListenerComponent().flattenToShortString();
            for (String part : enabled.split(":")) {
                if (part.equals(flat) || part.equals(flatShort)) return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private void registerSessionsListener() {
        if (sessionsListenerRegistered || !notificationAccessGranted()) return;
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            if (manager == null) return;
            manager.addOnActiveSessionsChangedListener(
                    sessionsChangedListener, mediaListenerComponent(), handler);
            sessionsListenerRegistered = true;
        } catch (Exception ignored) {
            // Sem acesso, a barra segue pelo caminho antigo.
        }
    }

    private void unregisterSessionsListener() {
        if (!sessionsListenerRegistered) return;
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            if (manager != null) {
                manager.removeOnActiveSessionsChangedListener(sessionsChangedListener);
            }
        } catch (Exception ignored) {}
        sessionsListenerRegistered = false;
    }

    /** Acompanha uma sessão só, sem vazar callback da anterior. */
    private void watchController(MediaController controller) {
        if (watchedController == controller) return;
        if (watchedController != null) {
            try { watchedController.unregisterCallback(mediaCallback); }
            catch (Exception ignored) {}
        }
        watchedController = controller;
        if (watchedController != null) {
            try { watchedController.registerCallback(mediaCallback, handler); }
            catch (Exception ignored) {}
        }
    }

    private void refreshMusicState() {
        MediaController controller = activeMediaController();
        watchController(controller);
        if (controller != null) {
            // v6.1: lembra o player para o ▶ abrir ele depois.
            MusicController.rememberPlayer(this, controller.getPackageName());
        }
        if (controller != null) {
            PlaybackState state = controller.getPlaybackState();
            int stateCode = state != null ? state.getState()
                    : PlaybackState.STATE_NONE;
            MediaMetadata metadata = controller.getMetadata();
            String title = metadata != null
                    ? metadata.getString(MediaMetadata.METADATA_KEY_TITLE) : null;
            if (title == null && metadata != null) {
                title = metadata.getString(
                        MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            }
            if (title != null && !title.trim().isEmpty()) {
                String artist = metadata.getString(
                        MediaMetadata.METADATA_KEY_ARTIST);
                if (artist == null || artist.trim().isEmpty()) {
                    artist = metadata.getString(
                            MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
                }
                String album = metadata.getString(
                        MediaMetadata.METADATA_KEY_ALBUM);
                capaView.musicHasTrack = true;
                capaView.musicPlaying = stateCode == PlaybackState.STATE_PLAYING
                        || stateCode == PlaybackState.STATE_BUFFERING;
                capaView.musicTitle = title.trim();
                StringBuilder status = new StringBuilder();
                if (artist != null && !artist.trim().isEmpty()) {
                    status.append(artist.trim());
                }
                if (album != null && !album.trim().isEmpty()
                        && !album.trim().equalsIgnoreCase(title.trim())) {
                    if (status.length() > 0) status.append(" · ");
                    status.append(album.trim());
                }
                if (status.length() == 0) {
                    status.append(capaView.musicPlaying
                            ? "Tocando agora" : "Pausado");
                } else if (!capaView.musicPlaying
                        && stateCode == PlaybackState.STATE_PAUSED) {
                    status.append(" · pausado");
                }
                capaView.musicStatus = status.toString();
                capaView.musicArt = albumArt(metadata);
                capaView.musicProgress = trackProgress(state, metadata);
                return;
            }
        }
        // Nada tocando (ou sem acesso à sessão): texto de convite,
        // sem inventar faixa. Sem o acesso concedido, a segunda
        // linha ensina o caminho para o nome da música aparecer.
        capaView.musicHasTrack = false;
        capaView.musicPlaying = false;
        capaView.musicArt = null;
        capaView.musicProgress = -1f;
        capaView.musicTitle = "Música";
        capaView.musicStatus = notificationAccessGranted()
                ? "Toque em ▶ para controlar o app de música"
                : "Segure aqui para mostrar o nome da música";
    }

    /** Capa do álbum da sessão, reduzida para não pesar na capa. */
    private Bitmap albumArt(MediaMetadata metadata) {
        if (metadata == null) return null;
        Bitmap art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (art == null) art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art == null) {
            art = metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        }
        if (art == null || art.isRecycled()) return null;
        int max = 256;
        if (art.getWidth() <= max && art.getHeight() <= max) return art;
        float scale = Math.min((float) max / art.getWidth(),
                (float) max / art.getHeight());
        try {
            return Bitmap.createScaledBitmap(art,
                    Math.max(1, Math.round(art.getWidth() * scale)),
                    Math.max(1, Math.round(art.getHeight() * scale)), true);
        } catch (Exception e) {
            return art;
        }
    }

    /** Posição/duração da faixa (0..1), ou -1 se a sessão não informa. */
    private float trackProgress(PlaybackState state, MediaMetadata metadata) {
        if (state == null || metadata == null) return -1f;
        long duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION);
        if (duration <= 0) return -1f;
        long position = state.getPosition();
        if (position < 0) return -1f;
        if (state.getState() == PlaybackState.STATE_PLAYING) {
            long elapsed = android.os.SystemClock.elapsedRealtime()
                    - state.getLastPositionUpdateTime();
            if (elapsed > 0) {
                position += (long) (elapsed * state.getPlaybackSpeed());
            }
        }
        float progress = (float) position / (float) duration;
        return Math.max(0f, Math.min(1f, progress));
    }

    /**
     * Sessão de mídia ativa. Com o acesso a notificações concedido,
     * o Android entrega as sessões ao componente do nosso listener;
     * sem ele, getActiveSessions lança SecurityException e a barra
     * segue só com teclas de mídia, como nas versões anteriores.
     */
    private MediaController activeMediaController() {
        if (!notificationAccessGranted()) return null;
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            if (manager == null) return null;
            List<MediaController> sessions =
                    manager.getActiveSessions(mediaListenerComponent());
            if (sessions == null || sessions.isEmpty()) return null;
            MediaController paused = null;
            for (MediaController controller : sessions) {
                PlaybackState state = controller.getPlaybackState();
                int code = state != null ? state.getState()
                        : PlaybackState.STATE_NONE;
                if (code == PlaybackState.STATE_PLAYING
                        || code == PlaybackState.STATE_BUFFERING) {
                    return controller;
                }
                if (paused == null && code == PlaybackState.STATE_PAUSED) {
                    paused = controller;
                }
            }
            return paused != null ? paused : sessions.get(0);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Toque longo na barra de música: fluxo de concessão do acesso
     * a notificações, com explicação curta. Já concedido, só avisa
     * e oferece abrir a tela do sistema para revisar.
     */
    @Override
    public void onMusicLongPress() {
        boolean granted = notificationAccessGranted();
        new AlertDialog.Builder(this)
                .setTitle(granted
                        ? "Nome da música ativado"
                        : "Mostrar o nome da música")
                .setMessage(granted
                        ? "O acesso já está concedido: a capa mostra "
                                + "título, artista e capa da faixa do "
                                + "Spotify ou do YouTube Music."
                        : "Para a capa mostrar o nome da música que está "
                                + "tocando (título, artista e capa do "
                                + "álbum), o Android pede o acesso a "
                                + "notificações do Fit Launcher.\n\n"
                                + "Na tela seguinte, toque em "
                                + "\"Fit Launcher — nome da música\" e "
                                + "ative. O app não lê suas notificações; "
                                + "o acesso só destrava a leitura da "
                                + "sessão de mídia. Sem ele, os botões "
                                + "continuam funcionando, só sem o nome "
                                + "da faixa.")
                .setPositiveButton(granted ? "Abrir configurações" : "Ativar agora",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                openNotificationAccessSettings();
                            }
                        })
                .setNegativeButton("Agora não", null)
                .show();
    }

    private void openNotificationAccessSettings() {
        try {
            startActivity(new Intent(
                    Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
                Toast.makeText(this,
                        "Abra Configurações > Apps > Acesso especial > "
                                + "Acesso a notificações e ative o "
                                + "Fit Launcher.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    public void onMusic(int action) {
        // v6.4.5: com vídeo tocando na mini janela, o play/pause da
        // capa pausa e retoma o vídeo.
        if (action == 1 && miniYoutube != null
                && miniYoutube.isPlayingVideo()) {
            miniYoutube.togglePlayPause();
            return;
        }
        int keyCode = action == 0 ? KeyEvent.KEYCODE_MEDIA_PREVIOUS
                : action == 2 ? KeyEvent.KEYCODE_MEDIA_NEXT
                : KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        MediaController controller = activeMediaController();
        boolean sent = false;
        if (controller != null) {
            try {
                if (action == 0) controller.getTransportControls().skipToPrevious();
                else if (action == 2) controller.getTransportControls().skipToNext();
                else if (capaView.musicPlaying) controller.getTransportControls().pause();
                else controller.getTransportControls().play();
                sent = true;
            } catch (Exception ignored) {}
        }
        if (!sent && action == 1 && controller == null) {
            // v6.1: sem sessão ativa, tecla de mídia não acorda
            // ninguém — abre o player lembrado, manda play e volta
            // sozinho para a capa.
            sent = MusicController.startPreferredPlayer(this, handler);
            if (sent) {
                Toast.makeText(this,
                        "Abrindo o app de música e voltando pra capa...",
                        Toast.LENGTH_SHORT).show();
            }
        }
        if (!sent && audioManager != null) {
            try {
                long now = android.os.SystemClock.uptimeMillis();
                audioManager.dispatchMediaKeyEvent(new KeyEvent(now, now,
                        KeyEvent.ACTION_DOWN, keyCode, 0));
                audioManager.dispatchMediaKeyEvent(new KeyEvent(now, now,
                        KeyEvent.ACTION_UP, keyCode, 0));
                sent = true;
            } catch (Exception ignored) {}
        }
        if (!sent) {
            Toast.makeText(this,
                    "Nenhum app de música respondeu. Abra o Spotify ou o "
                            + "YouTube Music primeiro.",
                    Toast.LENGTH_LONG).show();
        }
        handler.postDelayed(new Runnable() {
            @Override public void run() { refreshCapa(); }
        }, 600);
    }

    // ---------- Atalhos (editáveis desde a v5.7) ----------

    private static final String PREFS = "fit_launcher";
    private static final String PREF_PKG = "shortcut_pkg_";
    private static final String PREF_ACTIVITY = "shortcut_activity_";
    private static final String PREF_LABEL = "shortcut_label_";

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    @Override
    public void onShortcut(int index) {
        if (index >= SHORTCUT_PACKAGES.length) {
            loadApps();
            gridOverlay.setVisibility(View.VISIBLE);
            return;
        }
        openShortcutApp(index);
    }

    @Override
    public void onShortcutLongPress(int index) {
        if (index < 0 || index >= SHORTCUT_PACKAGES.length) return;
        loadApps();
        String current = capaView != null ? capaView.shortcutLabels[index]
                : CapaView.SHORTCUTS[index];
        shortcutEditor.open(index, current, installedApps);
    }

    @Override
    public void onAppChosen(int slot, ResolveInfo app) {
        String label = app.loadLabel(getPackageManager()).toString();
        prefs().edit()
                .putString(PREF_PKG + slot, app.activityInfo.packageName)
                .putString(PREF_ACTIVITY + slot, app.activityInfo.name)
                .putString(PREF_LABEL + slot, label)
                .apply();
        refreshShortcutState();
        Toast.makeText(this,
                "Atalho " + (slot + 1) + " agora abre " + label + ".",
                Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onRestoreDefaults() {
        new AlertDialog.Builder(this)
                .setTitle("Restaurar atalhos padrão?")
                .setMessage("Os cinco botões da capa voltam para Waze, "
                        + "Google Maps, Spotify, YouTube Music e Android "
                        + "Auto. As trocas que você fez serão apagadas.")
                .setPositiveButton("Restaurar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        SharedPreferences.Editor editor = prefs().edit();
                        for (int i = 0; i < SHORTCUT_PACKAGES.length; i++) {
                            editor.remove(PREF_PKG + i)
                                    .remove(PREF_ACTIVITY + i)
                                    .remove(PREF_LABEL + i);
                        }
                        editor.apply();
                        refreshShortcutState();
                        if (shortcutEditor != null) shortcutEditor.close();
                        Toast.makeText(MainActivity.this,
                                "Atalhos padrão restaurados.",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    @Override
    public void onEditorClosed() {
        hideSystemUi();
        refreshCapa();
    }

    /**
     * Recarrega nome e ícone de cada botão da capa a partir da escolha
     * salva (ou do padrão). App desinstalado depois da escolha mantém
     * o nome salvo, sem ícone — o toque avisa para trocar.
     */
    private void refreshShortcutState() {
        if (capaView == null) return;
        PackageManager pm = getPackageManager();
        for (int i = 0; i < SHORTCUT_PACKAGES.length; i++) {
            String customPkg = prefs().getString(PREF_PKG + i, null);
            String customActivity = prefs().getString(PREF_ACTIVITY + i, null);
            String customLabel = prefs().getString(PREF_LABEL + i, null);
            String label = null;
            Drawable icon = null;
            if (customPkg != null) {
                label = customLabel;
                try {
                    android.content.ComponentName component =
                            new android.content.ComponentName(customPkg,
                                    customActivity != null ? customActivity : "");
                    android.content.pm.ActivityInfo info =
                            pm.getActivityInfo(component, 0);
                    label = info.loadLabel(pm).toString();
                    icon = info.loadIcon(pm);
                } catch (Exception e) {
                    try {
                        android.content.pm.ApplicationInfo appInfo =
                                pm.getApplicationInfo(customPkg, 0);
                        label = pm.getApplicationLabel(appInfo).toString();
                        icon = pm.getApplicationIcon(appInfo);
                    } catch (Exception ignored) {}
                }
                if (label == null || label.trim().isEmpty()) {
                    label = CapaView.SHORTCUTS[i];
                }
            } else {
                label = CapaView.SHORTCUTS[i];
                for (String pkg : SHORTCUT_PACKAGES[i]) {
                    try {
                        android.content.pm.ApplicationInfo appInfo =
                                pm.getApplicationInfo(pkg, 0);
                        if (pm.getLaunchIntentForPackage(pkg) != null) {
                            icon = pm.getApplicationIcon(appInfo);
                            break;
                        }
                    } catch (Exception ignored) {}
                }
            }
            capaView.shortcutLabels[i] = label;
            capaView.shortcutIcons[i] = icon;
        }
        capaView.invalidate();
    }

    private void openShortcutApp(int index) {
        String customPkg = prefs().getString(PREF_PKG + index, null);
        String customActivity = prefs().getString(PREF_ACTIVITY + index, null);
        if (customPkg != null) {
            // App escolhido pelo usuário: abre a atividade salva e,
            // se ela sumiu, tenta a tela inicial do pacote.
            if (customActivity != null) {
                try {
                    Intent launch = new Intent(Intent.ACTION_MAIN);
                    launch.addCategory(Intent.CATEGORY_LAUNCHER);
                    launch.setClassName(customPkg, customActivity);
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                    startActivity(launch);
                    return;
                } catch (Exception ignored) {}
            }
            Intent launch = getPackageManager().getLaunchIntentForPackage(customPkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                try {
                    startActivity(launch);
                    return;
                } catch (Exception ignored) {}
            }
            String label = capaView != null ? capaView.shortcutLabels[index]
                    : CapaView.SHORTCUTS[index];
            Toast.makeText(this,
                    label + " não encontrado — toque longo para trocar o app "
                            + "deste botão.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        for (String pkg : SHORTCUT_PACKAGES[index]) {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                try {
                    startActivity(launch);
                    return;
                } catch (Exception ignored) {}
            }
        }
        Toast.makeText(this,
                CapaView.SHORTCUTS[index] + " não encontrado — toque longo "
                        + "para trocar o app deste botão.",
                Toast.LENGTH_LONG).show();
    }

    // ---------- Apps instalados (grade) ----------

    private void loadApps() {
        Intent intent = new Intent(Intent.ACTION_MAIN, null);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = getPackageManager().queryIntentActivities(intent, 0);
        List<ResolveInfo> filtered = new ArrayList<>();
        for (ResolveInfo info : apps) {
            if (!info.activityInfo.packageName.equals(getPackageName())) {
                filtered.add(info);
            }
        }
        Collections.sort(filtered, new Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo a, ResolveInfo b) {
                String la = a.loadLabel(getPackageManager()).toString();
                String lb = b.loadLabel(getPackageManager()).toString();
                return la.compareToIgnoreCase(lb);
            }
        });
        installedApps.clear();
        installedApps.addAll(filtered);
        if (adapter != null) adapter.setApps(filtered);
        // Ícones/nomes dos atalhos acompanham o que está instalado.
        refreshShortcutState();
    }

    private void openApp(ResolveInfo info) {
        try {
            Intent launch = new Intent(Intent.ACTION_MAIN);
            launch.addCategory(Intent.CATEGORY_LAUNCHER);
            launch.setClassName(info.activityInfo.packageName, info.activityInfo.name);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(launch);
        } catch (Exception e) {
            Toast.makeText(this, "Não consegui abrir este aplicativo.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private GradientDrawable cardBackground(int fill, int stroke) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(18));
        bg.setStroke(Math.max(1, dp(1)), stroke);
        return bg;
    }

    private class AppAdapter extends BaseAdapter {
        private List<ResolveInfo> apps;

        AppAdapter(List<ResolveInfo> apps) { this.apps = apps; }

        void setApps(List<ResolveInfo> apps) {
            this.apps = apps;
            notifyDataSetChanged();
        }

        @Override public int getCount() { return apps.size(); }
        @Override public ResolveInfo getItem(int position) { return apps.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout cell;
            ImageView icon;
            TextView label;
            if (convertView instanceof LinearLayout) {
                cell = (LinearLayout) convertView;
                icon = (ImageView) cell.getChildAt(0);
                label = (TextView) cell.getChildAt(1);
            } else {
                cell = new LinearLayout(MainActivity.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(10), dp(16), dp(10), dp(14));
                cell.setMinimumHeight(dp(116));

                StateListDrawable states = new StateListDrawable();
                states.addState(new int[]{android.R.attr.state_pressed},
                        cardBackground(CARD_PRESSED, ACCENT));
                states.addState(new int[]{}, cardBackground(CARD, BORDER));
                cell.setBackground(states);

                icon = new ImageView(MainActivity.this);
                cell.addView(icon, new LinearLayout.LayoutParams(dp(54), dp(54)));

                label = new TextView(MainActivity.this);
                label.setTextColor(TEXT);
                label.setTextSize(14);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(2);
                label.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(10);
                cell.addView(label, lp);
            }
            ResolveInfo info = apps.get(position);
            icon.setImageDrawable(info.loadIcon(getPackageManager()));
            label.setText(info.loadLabel(getPackageManager()));
            return cell;
        }
    }

    // ---------- OBD2 / Bluetooth ----------

    @Override
    public void onObdTap() {
        // Conectado: toque na pílula abre o painel FIT LAB (v5.8).
        if (obd.isConnected()) {
            openFitLabReal();
            return;
        }
        showObdMenu();
    }

    /**
     * Garante Bluetooth presente, permissão e ligado antes de uma ação
     * Bluetooth. Sem Bluetooth, o painel oferece Wi-Fi e SIMULAÇÃO —
     * nunca um beco sem saída só com "Entendi".
     */
    private void ensureBluetoothReady(final Runnable action) {
        if (!ObdManager.hasBluetooth()) {
            List<ObdMenuView.Option> options = new ArrayList<>();
            options.add(new ObdMenuView.Option(
                    "Bluetooth indisponível neste aparelho",
                    "Sem Bluetooth aqui — use Wi-Fi ou SIMULAÇÃO abaixo.",
                    false, null));
            options.add(new ObdMenuView.Option(
                    "Conectar adaptador Wi-Fi (TCP)",
                    "Adaptador ELM327 Wi-Fi, sem precisar de Bluetooth.",
                    true, new Runnable() {
                        @Override public void run() { showWifiConnectDialog(); }
                    }));
            options.add(new ObdMenuView.Option(
                    "Ver painel em SIMULAÇÃO (sem adaptador)",
                    "FIT LAB com dados de exemplo, rotulados.",
                    true, new Runnable() {
                        @Override public void run() { openFitLabSimulation(); }
                    }));
            obdMenu.show("OBD2 / BLUETOOTH",
                    "Esta central não tem Bluetooth (ou ele está "
                            + "desativado no sistema), então adaptador "
                            + "Bluetooth não funciona aqui. O resto do "
                            + "launcher segue normal: velocidade pelo GPS "
                            + "e medidores em \"--\".",
                    options, "Fechar");
            return;
        }
        pendingBluetoothAction = action;
        if (!ensureBluetoothPermissions()) return;
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter != null && !adapter.isEnabled()) {
            List<ObdMenuView.Option> options = new ArrayList<>();
            options.add(new ObdMenuView.Option(
                    "Ligar Bluetooth",
                    "Para procurar e conectar o adaptador OBD2.",
                    true, new Runnable() {
                        @Override public void run() {
                            try {
                                startActivityForResult(new Intent(
                                        BluetoothAdapter.ACTION_REQUEST_ENABLE),
                                        REQ_ENABLE_BT);
                            } catch (Exception e) {
                                pendingBluetoothAction = null;
                                Toast.makeText(MainActivity.this,
                                        "Ligue o Bluetooth nas Configurações "
                                                + "da central e volte aqui.",
                                        Toast.LENGTH_LONG).show();
                            }
                        }
                    }));
            options.add(new ObdMenuView.Option(
                    "Ver painel em SIMULAÇÃO (sem adaptador)",
                    "FIT LAB com dados de exemplo, rotulados.",
                    true, new Runnable() {
                        @Override public void run() {
                            pendingBluetoothAction = null;
                            openFitLabSimulation();
                        }
                    }));
            obdMenu.show("BLUETOOTH DESLIGADO",
                    "O Bluetooth da central está desligado. Quer ligar "
                            + "agora para procurar o adaptador OBD2?",
                    options, "Agora não");
            return;
        }
        pendingBluetoothAction = null;
        action.run();
    }

    /** Pede as permissões de Bluetooth da versão do Android. true = já tem. */
    private boolean ensureBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            List<String> needed = new ArrayList<>();
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)
                    != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_SCAN);
            }
            if (!needed.isEmpty()) {
                requestPermissions(needed.toArray(new String[0]), REQ_BLUETOOTH);
                return false;
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            // Até o Android 11, procurar dispositivos exige localização.
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
                Toast.makeText(this,
                        "Para procurar o adaptador, o Android pede a permissão "
                                + "de localização. Aceite e toque em OBD2 de novo.",
                        Toast.LENGTH_LONG).show();
                return false;
            }
        }
        return true;
    }

    private void showObdMenu() {
        final List<ObdMenuView.Option> options = new ArrayList<>();
        String status;
        if (obd.isConnected()) {
            status = "Conectado em " + obd.getDeviceName()
                    + ". Os medidores da capa estão lendo o carro.";
            options.add(new ObdMenuView.Option(
                    "Abrir painel FIT LAB",
                    "Cockpit, viagem e saúde do carro ao vivo.",
                    true, new Runnable() {
                        @Override public void run() { openFitLabReal(); }
                    }));
            options.add(new ObdMenuView.Option(
                    "Diagnóstico: ler códigos de falha",
                    "Códigos da luz de injeção guardados na ECU.",
                    true, new Runnable() {
                        @Override public void run() { readDtc(); }
                    }));
            options.add(new ObdMenuView.Option(
                    "Desconectar",
                    "Volta para velocidade por GPS e medidores em \"--\".",
                    true, new Runnable() {
                        @Override public void run() { obd.disconnect(); }
                    }));
        } else if (obd.getState() == ObdManager.State.CONNECTING) {
            status = "Conectando em " + obd.getDeviceName() + "...";
            options.add(new ObdMenuView.Option(
                    "Cancelar conexão", null, true, new Runnable() {
                        @Override public void run() { obd.disconnect(); }
                    }));
            options.add(new ObdMenuView.Option(
                    "Ver painel em SIMULAÇÃO (sem adaptador)",
                    "FIT LAB com dados de exemplo, rotulados.",
                    true, new Runnable() {
                        @Override public void run() { openFitLabSimulation(); }
                    }));
        } else {
            status = "Desconectado. Encaixe o adaptador ELM327 na porta "
                    + "OBD2 do carro, ligue a chave e conecte aqui. Sem "
                    + "adaptador, veja o painel em SIMULAÇÃO.";
            if (ObdManager.hasBluetooth()) {
                final String savedMac = obd.savedMac();
                if (savedMac != null && !savedMac.isEmpty()) {
                    final String savedName = obd.savedName();
                    options.add(new ObdMenuView.Option(
                            "Reconectar Bluetooth: "
                                    + (savedName.isEmpty() ? savedMac : savedName),
                            "Último adaptador usado neste aparelho.",
                            true, new Runnable() {
                                @Override public void run() {
                                    ensureBluetoothReady(new Runnable() {
                                        @Override public void run() {
                                            connectToMac(savedMac);
                                        }
                                    });
                                }
                            }));
                }
                options.add(new ObdMenuView.Option(
                        "Conectar via Bluetooth: dispositivos pareados",
                        "Adaptadores já pareados com a central.",
                        true, new Runnable() {
                            @Override public void run() {
                                ensureBluetoothReady(new Runnable() {
                                    @Override public void run() {
                                        showPairedDevices();
                                    }
                                });
                            }
                        }));
                options.add(new ObdMenuView.Option(
                        "Conectar via Bluetooth: procurar próximo",
                        "Busca adaptadores ELM327 por perto.",
                        true, new Runnable() {
                            @Override public void run() {
                                ensureBluetoothReady(new Runnable() {
                                    @Override public void run() {
                                        startDiscovery();
                                    }
                                });
                            }
                        }));
            } else {
                options.add(new ObdMenuView.Option(
                        "Bluetooth indisponível neste aparelho",
                        "Sem Bluetooth aqui — use Wi-Fi ou SIMULAÇÃO abaixo.",
                        false, null));
            }
            options.add(new ObdMenuView.Option(
                    "Conectar via Wi-Fi (TCP)",
                    "Adaptador ELM327 Wi-Fi, sem precisar de Bluetooth.",
                    true, new Runnable() {
                        @Override public void run() { showWifiConnectDialog(); }
                    }));
            options.add(new ObdMenuView.Option(
                    "Ver painel em SIMULAÇÃO (sem adaptador)",
                    "FIT LAB com dados de exemplo, rotulados.",
                    true, new Runnable() {
                        @Override public void run() { openFitLabSimulation(); }
                    }));
        }
        obdMenu.show("OBD2", status, options, "Fechar");
    }

    @Override
    public void onObdMenuClosed() {
        // Fechar o painel para a busca de adaptadores, se houver, e
        // cancela qualquer ação Bluetooth que estava esperando.
        pendingBluetoothAction = null;
        stopDiscovery();
        hideSystemUi();
        refreshCapa();
    }

    private void connectToMac(String mac) {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) return;
        try {
            BluetoothDevice device = adapter.getRemoteDevice(mac);
            obd.connect(device);
            Toast.makeText(this, "Conectando no adaptador...", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Adaptador salvo inválido. Procure de novo.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void showPairedDevices() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) return;
        final List<BluetoothDevice> devices = new ArrayList<>();
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) devices.addAll(bonded);
        } catch (SecurityException e) {
            Toast.makeText(this, "Sem permissão de Bluetooth.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        List<ObdMenuView.Option> options = new ArrayList<>();
        if (devices.isEmpty()) {
            options.add(new ObdMenuView.Option(
                    "Procurar adaptador próximo agora",
                    "Busca adaptadores ELM327 por perto.",
                    true, new Runnable() {
                        @Override public void run() {
                            ensureBluetoothReady(new Runnable() {
                                @Override public void run() {
                                    startDiscovery();
                                }
                            });
                        }
                    }));
            options.add(new ObdMenuView.Option(
                    "Ver painel em SIMULAÇÃO (sem adaptador)",
                    "FIT LAB com dados de exemplo, rotulados.",
                    true, new Runnable() {
                        @Override public void run() { openFitLabSimulation(); }
                    }));
            obdMenu.show("NENHUM DISPOSITIVO PAREADO",
                    "Nenhum adaptador está pareado com a central. Procure "
                            + "aqui, ou pareie primeiro em Configurações > "
                            + "Bluetooth da central (o PIN dos ELM327 "
                            + "costuma ser 1234 ou 0000).",
                    options, "Fechar");
            return;
        }
        for (final BluetoothDevice device : devices) {
            String name = null;
            try { name = device.getName(); } catch (SecurityException ignored) {}
            if (name == null || name.trim().isEmpty()) name = "Sem nome";
            options.add(new ObdMenuView.Option(
                    name, device.getAddress(), true, new Runnable() {
                        @Override public void run() {
                            obd.connect(device);
                            Toast.makeText(MainActivity.this,
                                    "Conectando no adaptador...",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }));
        }
        obdMenu.show("DISPOSITIVOS PAREADOS",
                "Toque no adaptador para conectar.", options, "Fechar");
    }

    // ---------- Busca de dispositivos próximos ----------

    private final BroadcastReceiver discoveryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                BluetoothDevice device =
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (device != null) {
                    boolean known = false;
                    for (BluetoothDevice existing : foundDevices) {
                        if (existing.getAddress().equals(device.getAddress())) {
                            known = true;
                            break;
                        }
                    }
                    if (!known) {
                        foundDevices.add(device);
                        refreshDiscoveryOptions();
                    }
                }
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                discovering = false;
                if (obdMenu != null && obdMenu.isOpen()
                        && foundDevices.isEmpty()) {
                    obdMenu.setStatus("Nenhum dispositivo encontrado. "
                            + "Confira se o adaptador está encaixado, com a "
                            + "chave ligada, e tente de novo — ou veja o "
                            + "painel em SIMULAÇÃO.");
                    List<ObdMenuView.Option> options = new ArrayList<>();
                    options.add(new ObdMenuView.Option(
                            "Procurar de novo", null, true, new Runnable() {
                                @Override public void run() {
                                    ensureBluetoothReady(new Runnable() {
                                        @Override public void run() {
                                            startDiscovery();
                                        }
                                    });
                                }
                            }));
                    options.add(new ObdMenuView.Option(
                            "Ver painel em SIMULAÇÃO (sem adaptador)",
                            "FIT LAB com dados de exemplo, rotulados.",
                            true, new Runnable() {
                                @Override public void run() {
                                    openFitLabSimulation();
                                }
                            }));
                    obdMenu.setOptions(options);
                }
            }
        }
    };

    /** Atualiza a lista de adaptadores achados no painel de busca. */
    private void refreshDiscoveryOptions() {
        if (obdMenu == null || !obdMenu.isOpen()) return;
        List<ObdMenuView.Option> options = new ArrayList<>();
        for (final BluetoothDevice device : foundDevices) {
            String name = null;
            try { name = device.getName(); } catch (SecurityException ignored) {}
            if (name == null || name.trim().isEmpty()) name = "Sem nome";
            options.add(new ObdMenuView.Option(
                    name, device.getAddress(), true, new Runnable() {
                        @Override public void run() {
                            stopDiscovery();
                            obd.connect(device);
                            Toast.makeText(MainActivity.this,
                                    "Conectando no adaptador...",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }));
        }
        obdMenu.setOptions(options);
    }

    private void registerDiscoveryReceiver() {
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(BluetoothDevice.ACTION_FOUND);
            filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            registerReceiver(discoveryReceiver, filter);
        } catch (Exception ignored) {}
    }

    private void startDiscovery() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) return;
        foundDevices.clear();
        obdMenu.show("PROCURANDO ADAPTADOR...",
                "Adaptadores ELM327 costumam aparecer como \"OBDII\", "
                        + "\"OBD2\" ou \"ELM327\". Toque no seu para "
                        + "conectar (se pedir PIN: 1234 ou 0000).",
                new ArrayList<ObdMenuView.Option>(), "Parar busca");
        try {
            if (adapter.isDiscovering()) adapter.cancelDiscovery();
            discovering = adapter.startDiscovery();
            if (!discovering) {
                obdMenu.setStatus("A central não deixou procurar agora. "
                        + "Tente parear o adaptador em Configurações > "
                        + "Bluetooth — ou veja o painel em SIMULAÇÃO.");
                List<ObdMenuView.Option> options = new ArrayList<>();
                options.add(new ObdMenuView.Option(
                        "Ver painel em SIMULAÇÃO (sem adaptador)",
                        "FIT LAB com dados de exemplo, rotulados.",
                        true, new Runnable() {
                            @Override public void run() {
                                openFitLabSimulation();
                            }
                        }));
                obdMenu.setOptions(options);
            }
        } catch (SecurityException e) {
            Toast.makeText(this, "Sem permissão para procurar dispositivos.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void stopDiscovery() {
        if (!discovering) return;
        discovering = false;
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter != null) adapter.cancelDiscovery();
        } catch (Exception ignored) {}
    }

    // ---------- Painel FIT LAB (v5.8) ----------

    private void openFitLabReal() {
        if (fitLab == null) return;
        fitLab.openReal();
        fitLab.setTab(FitLabView.TAB_COCKPIT);
        refreshFitLab();
        hideSystemUi();
    }

    private void openFitLabSimulation() {
        if (fitLab == null) return;
        fitLab.openSimulation();
        hideSystemUi();
        Toast.makeText(this,
                "SIMULAÇÃO: dados de exemplo, não é leitura do carro.",
                Toast.LENGTH_LONG).show();
    }

    private void refreshFitLab() {
        if (fitLab != null && fitLab.isOpen() && !fitLab.isSimulation()) {
            fitLab.updateFromObd(obd);
        }
    }

    @Override
    public void onClose() {
        if (fitLab != null) fitLab.close();
        hideSystemUi();
        refreshCapa();
    }

    @Override
    public void onDisconnect() {
        boolean wasSimulation = fitLab != null && fitLab.isSimulation();
        if (fitLab != null) fitLab.close();
        if (!wasSimulation) obd.disconnect();
        hideSystemUi();
        refreshCapa();
    }

    @Override
    public void onReadDtc() {
        if (fitLab != null && fitLab.isSimulation()) {
            // Na simulação o código de exemplo já está na tela.
            fitLab.setDtcCodes(java.util.Collections.singletonList("P0300"));
            return;
        }
        if (!obd.isConnected()) {
            if (fitLab != null) {
                fitLab.setDtcError("OBD2 não está conectado. Volte para a capa, "
                        + "toque na pílula OBD2 e conecte o adaptador.");
            }
            return;
        }
        if (fitLab != null) fitLab.setDtcLoading();
        obd.readDtcCodes(new ObdManager.DtcCallback() {
            @Override
            public void onResult(List<String> codes, String error) {
                if (fitLab == null) return;
                if (error != null) fitLab.setDtcError(error);
                else fitLab.setDtcCodes(codes);
            }
        });
    }

    @Override
    public void onClearDtc() {
        confirmClearDtc();
    }

    @Override
    public void onHealthOpened() {
        // Ao abrir a aba Saúde conectado, lê os códigos (modo 03).
        onReadDtc();
    }

    @Override
    public void onNewTrip() {
        if (fitLab != null && fitLab.isSimulation()) {
            fitLab.resetSimulationTrip();
            Toast.makeText(this, "Nova viagem (simulação) iniciada.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        obd.startNewTrip();
        refreshFitLab();
        refreshCapa();
        Toast.makeText(this,
                "Nova viagem iniciada. A anterior ficou no resumo.",
                Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onEditFuelPrice() {
        final EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        float current = obd.fuelPricePerLiter();
        if (current > 0) {
            input.setText(String.format(new Locale("pt", "BR"), "%.2f", current));
        }
        input.setHint("Ex.: 6,19");
        input.setSelectAllOnFocus(true);
        int pad = dp(20);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(pad, dp(8), pad, 0);
        wrap.addView(input);
        new AlertDialog.Builder(this)
                .setTitle("Preço do litro")
                .setMessage("Informe o preço que você pagou no litro. Ele fica "
                        + "salvo e serve só para estimar o custo da viagem — "
                        + "o app não sabe o preço atual do posto.")
                .setView(wrap)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String raw = input.getText().toString().trim()
                                .replace(',', '.');
                        try {
                            float price = Float.parseFloat(raw);
                            if (price <= 0 || price > 50) throw new NumberFormatException();
                            obd.setFuelPricePerLiter(price);
                            refreshFitLab();
                            Toast.makeText(MainActivity.this,
                                    "Preço do litro salvo.",
                                    Toast.LENGTH_SHORT).show();
                        } catch (NumberFormatException e) {
                            Toast.makeText(MainActivity.this,
                                    "Preço inválido. Use algo como 6,19.",
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ---------- Adaptador Wi-Fi (TCP) ----------

    private void showWifiConnectDialog() {
        final String host = obd.savedWifiHost();
        final int port = obd.savedWifiPort();
        List<ObdMenuView.Option> options = new ArrayList<>();
        options.add(new ObdMenuView.Option(
                "Conectar em " + host + ":" + port,
                "Endereço salvo do adaptador Wi-Fi.",
                true, new Runnable() {
                    @Override public void run() {
                        obd.connectWifi(host, port);
                        Toast.makeText(MainActivity.this,
                                "Conectando no adaptador Wi-Fi...",
                                Toast.LENGTH_SHORT).show();
                    }
                }));
        options.add(new ObdMenuView.Option(
                "Editar endereço",
                "Padrão comum: " + ObdManager.DEFAULT_WIFI_HOST + ":"
                        + ObdManager.DEFAULT_WIFI_PORT + ".",
                true, new Runnable() {
                    @Override public void run() {
                        showWifiAddressDialog(host, port);
                    }
                }));
        options.add(new ObdMenuView.Option(
                "Ver painel em SIMULAÇÃO (sem adaptador)",
                "FIT LAB com dados de exemplo, rotulados.",
                true, new Runnable() {
                    @Override public void run() { openFitLabSimulation(); }
                }));
        obdMenu.show("ADAPTADOR OBD2 WI-FI",
                "Para adaptador ELM327 Wi-Fi, a central precisa estar "
                        + "conectada na rede Wi-Fi do próprio adaptador "
                        + "(ex.: WiFi_OBDII, nas Configurações > Wi-Fi). "
                        + "Enquanto estiver nela, a central fica SEM a "
                        + "internet do roteador do iPhone — adaptador "
                        + "Bluetooth não tem esse problema.",
                options, "Cancelar");
    }

    private void showWifiAddressDialog(String host, int port) {
        final EditText input = new EditText(this);
        input.setText(host + ":" + port);
        input.setHint(ObdManager.DEFAULT_WIFI_HOST + ":"
                + ObdManager.DEFAULT_WIFI_PORT);
        input.setSelectAllOnFocus(true);
        int pad = dp(20);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(pad, dp(8), pad, 0);
        wrap.addView(input);
        new AlertDialog.Builder(this)
                .setTitle("Endereço do adaptador Wi-Fi")
                .setMessage("Formato: endereço:porta. O mais comum é "
                        + ObdManager.DEFAULT_WIFI_HOST + ":"
                        + ObdManager.DEFAULT_WIFI_PORT
                        + "; alguns usam 192.168.0.1:35000 ou "
                        + "192.168.1.10:35000 — confira o manual do adaptador.")
                .setView(wrap)
                .setPositiveButton("Conectar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String raw = input.getText().toString().trim();
                        int colon = raw.lastIndexOf(':');
                        try {
                            if (colon <= 0) throw new NumberFormatException();
                            String newHost = raw.substring(0, colon).trim();
                            int newPort = Integer.parseInt(
                                    raw.substring(colon + 1).trim());
                            if (newHost.isEmpty() || newPort <= 0 || newPort > 65535) {
                                throw new NumberFormatException();
                            }
                            obd.connectWifi(newHost, newPort);
                            Toast.makeText(MainActivity.this,
                                    "Conectando no adaptador Wi-Fi...",
                                    Toast.LENGTH_SHORT).show();
                        } catch (NumberFormatException e) {
                            Toast.makeText(MainActivity.this,
                                    "Endereço inválido. Use endereço:porta, "
                                            + "ex.: " + ObdManager.DEFAULT_WIFI_HOST
                                            + ":" + ObdManager.DEFAULT_WIFI_PORT,
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ---------- Diagnóstico ----------

    private void readDtc() {
        Toast.makeText(this, "Lendo códigos de falha...", Toast.LENGTH_SHORT).show();
        obd.readDtcCodes(new ObdManager.DtcCallback() {
            @Override
            public void onResult(List<String> codes, String error) {
                if (error != null) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Diagnóstico OBD2")
                            .setMessage(error)
                            .setPositiveButton("Entendi", null)
                            .show();
                    return;
                }
                String message;
                if (codes == null || codes.isEmpty()) {
                    message = "Nenhum código de falha armazenado na ECU. "
                            + "Isso não garante que está tudo perfeito — "
                            + "falha intermitente pode não ter registrado.";
                } else {
                    StringBuilder sb = new StringBuilder();
                    sb.append("Códigos armazenados na ECU:\n\n");
                    for (String code : codes) {
                        sb.append("• ").append(code).append('\n');
                    }
                    sb.append("\nAnote os códigos antes de apagar qualquer "
                            + "coisa — eles são a pista do defeito.");
                    message = sb.toString();
                }
                AlertDialog.Builder builder = new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Diagnóstico OBD2")
                        .setMessage(message)
                        .setPositiveButton("Fechar", null);
                if (codes != null && !codes.isEmpty()) {
                    builder.setNegativeButton("Apagar códigos...",
                            new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    confirmClearDtc();
                                }
                            });
                }
                builder.show();
            }
        });
    }

    private void confirmClearDtc() {
        final boolean simulation = fitLab != null && fitLab.isOpen()
                && fitLab.isSimulation();
        new AlertDialog.Builder(this)
                .setTitle("Apagar códigos de falha?")
                .setMessage(simulation
                        ? "Isto apaga só o código de EXEMPLO da simulação. "
                                + "Nenhum carro está conectado."
                        : "Isso apaga a memória de falhas da ECU do carro "
                        + "(modo 04 do OBD2). A luz de injeção pode apagar, "
                        + "mas o defeito NÃO é consertado — e o mecânico perde "
                        + "o registro do que aconteceu.\n\n"
                        + "Só apague se você já anotou os códigos e sabe o que "
                        + "está fazendo. Tem certeza?")
                .setPositiveButton("Sim, apagar da ECU",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                if (simulation) {
                                    fitLab.clearSimulationCodes();
                                    Toast.makeText(MainActivity.this,
                                            "Código de exemplo apagado "
                                                    + "(simulação).",
                                            Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                obd.clearDtcCodes(new ObdManager.SimpleCallback() {
                                    @Override
                                    public void onResult(boolean ok, String message) {
                                        if (ok && fitLab != null && fitLab.isOpen()
                                                && !fitLab.isSimulation()) {
                                            fitLab.setDtcCodes(
                                                    new ArrayList<String>());
                                        }
                                        new AlertDialog.Builder(MainActivity.this)
                                                .setTitle("Diagnóstico OBD2")
                                                .setMessage(message)
                                                .setPositiveButton("Entendi", null)
                                                .show();
                                    }
                                });
                            }
                        })
                .setNegativeButton("Não apagar", null)
                .show();
    }

    // ---------- Retornos do ObdManager ----------

    @Override
    public void onStateChanged(ObdManager.State state, String deviceName,
                               String message) {
        refreshCapa();
        refreshFitLab();
        if (state == ObdManager.State.CONNECTED) {
            // Abre o FIT LAB sozinho, uma vez por conexão, com o
            // launcher em primeiro plano. Se ele fechar o painel e
            // continuar conectado, não reabre sozinho.
            if (!labAutoOpenedForConnection && resumed
                    && (fitLab == null || !fitLab.isOpen()
                            || fitLab.isSimulation())) {
                labAutoOpenedForConnection = true;
                if (splashView != null) {
                    labOpenPendingAfterSplash = true;
                } else {
                    openFitLabReal();
                }
            } else if (!labAutoOpenedForConnection) {
                labAutoOpenedForConnection = true;
            }
        } else if (state == ObdManager.State.DISCONNECTED) {
            labAutoOpenedForConnection = false;
            labOpenPendingAfterSplash = false;
        }
        if (message != null && !message.isEmpty()
                && state != ObdManager.State.CONNECTING) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onDataChanged() {
        refreshCapa();
        refreshFitLab();
    }

    // ---------- GPS ----------

    private void startLocation() {
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                        != PackageManager.PERMISSION_GRANTED) {
            if (splashView != null) {
                // Não interrompe a tela de iniciação com pedido de permissão.
                locationPermissionPendingAfterSplash = true;
            } else {
                requestLocationPermission();
            }
            return;
        }
        locationPermissionGranted = true;
        requestLocationUpdates();
    }

    private void requestLocationUpdates() {
        if (locationManager == null) return;
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER, 1000L, 0f, this);
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER, 2000L, 0f, this);
            }
        } catch (SecurityException | IllegalArgumentException ignored) {}
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                locationPermissionGranted = true;
                requestLocationUpdates();
                if (pendingBluetoothAction != null) {
                    Runnable action = pendingBluetoothAction;
                    pendingBluetoothAction = null;
                    ensureBluetoothReady(action);
                }
            } else {
                pendingBluetoothAction = null;
            }
        } else if (requestCode == REQ_BLUETOOTH_PANEL) {
            if (quickPanel != null) quickPanel.refreshStates();
        } else if (requestCode == REQ_BLUETOOTH) {
            boolean granted = grantResults.length > 0;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) granted = false;
            }
            if (granted) {
                if (pendingBluetoothAction != null) {
                    Runnable action = pendingBluetoothAction;
                    pendingBluetoothAction = null;
                    ensureBluetoothReady(action);
                } else {
                    showObdMenu();
                }
            } else {
                pendingBluetoothAction = null;
                Toast.makeText(this,
                        "Sem a permissão de Bluetooth, o OBD2 não conecta. "
                                + "O resto do launcher segue normal.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ENABLE_BT && resultCode == RESULT_OK) {
            if (pendingBluetoothAction != null) {
                Runnable action = pendingBluetoothAction;
                pendingBluetoothAction = null;
                ensureBluetoothReady(action);
            } else {
                showObdMenu();
            }
        } else if (requestCode == REQ_ENABLE_BT) {
            pendingBluetoothAction = null;
        }
    }

    @Override
    public void onLocationChanged(Location location) {
        if (location != null) {
            lastLocationAt = System.currentTimeMillis();
            if (weather != null) {
                weather.updateLocation(location.getLatitude(),
                        location.getLongitude());
            }
            if (location.hasSpeed()) {
                gpsSpeedKmh = Math.max(0, Math.round(location.getSpeed() * 3.6f));
            }
            refreshCapa();
        }
    }

    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
    @Override public void onProviderEnabled(String provider) {
        requestLocationUpdates();
    }
    @Override public void onProviderDisabled(String provider) {}
}
