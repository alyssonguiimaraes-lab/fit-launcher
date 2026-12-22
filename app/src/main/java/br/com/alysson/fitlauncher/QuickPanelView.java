package br.com.alysson.fitlauncher;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Painel rápido do Fit Launcher (v5.6): Wi-Fi, Bluetooth, brilho e
 * volume, aberto deslizando de cima para baixo a partir da borda
 * superior da capa. Vive dentro do app (sem permissão de sobreposição)
 * e fecha deslizando para cima, tocando fora ou com o botão voltar.
 *
 * Estados sempre reais, lidos do sistema ao abrir e atualizados
 * enquanto o painel está aberto — nada é inventado:
 * - Wi-Fi: até o Android 9, liga/desliga direto; do Android 10 em
 *   diante o sistema não deixa app alternar, então abre o painel de
 *   Wi-Fi do próprio Android (Settings.Panel) — sem fingir que ligou.
 * - Bluetooth: alterna direto até o Android 12 (com a permissão
 *   BLUETOOTH_CONNECT no 12); do Android 13 em diante, abre as
 *   configurações de Bluetooth do sistema.
 * - Brilho: ajusta a janela do app de imediato; se o acesso especial
 *   "modificar configurações do sistema" estiver concedido, aplica
 *   também ao sistema inteiro. Sem ele, um botão leva à tela de
 *   permissão — o fluxo nunca trava.
 * - Volume: STREAM_MUSIC via AudioManager, efeito imediato.
 */
public class QuickPanelView extends FrameLayout {

    private static final int ACCENT = Color.parseColor("#C8102E");
    private static final int ACCENT_BRIGHT = Color.parseColor("#FF2A44");
    private static final int TEXT = Color.parseColor("#F2F2F2");
    private static final int MUTED = Color.parseColor("#B8A9AC");
    private static final int GREEN = Color.parseColor("#2ECC71");
    private static final int CARD = Color.parseColor("#160409");
    private static final int CARD_OFF = Color.parseColor("#101010");
    private static final int BORDER = Color.parseColor("#3A3A3A");

    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float scale;

    private LinearLayout panel;
    private boolean open = false;

    private LinearLayout wifiCard;
    private TextView wifiState;
    private TextView wifiAction;
    private LinearLayout btCard;
    private TextView btState;
    private TextView btAction;
    private SeekBar brightnessBar;
    private TextView brightnessValue;
    private TextView brightnessSystemButton;
    private SeekBar volumeBar;
    private TextView volumeValue;

    private boolean brightnessTouched = false;
    private boolean volumeTouched = false;
    private float downY = 0f;
    private float downX = 0f;
    private boolean swipeClosing = false;

    private final Runnable refreshRunnable = new Runnable() {
        @Override public void run() {
            if (!open) return;
            refreshStates();
            handler.postDelayed(this, 1000L);
        }
    };

    public QuickPanelView(Activity activity) {
        super(activity);
        this.activity = activity;
        float heightDp = getResources().getDisplayMetrics().heightPixels
                / getResources().getDisplayMetrics().density;
        // Em telas baixas (800x480 e afins) encolhe um pouco para o
        // painel inteiro caber sem corte; textos seguem grandes.
        scale = Math.max(0.72f, Math.min(1f, heightDp / 560f));
        setVisibility(GONE);
        buildPanel();
    }

    private int dp(float value) {
        return Math.round(value * scale
                * getResources().getDisplayMetrics().density);
    }

    private float sp(float value) {
        return value * Math.max(0.82f, scale);
    }

    // ---------- Construção ----------

    private void buildPanel() {
        setBackgroundColor(Color.argb(150, 0, 0, 0));
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });

        panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(22), dp(16), dp(22), dp(14));
        panel.setBackground(panelBackground());
        panel.setClickable(true);
        panel.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { /* consome o toque */ }
        });
        float widthDp = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
        int panelWidth = Math.round(Math.min(880f, widthDp - 28f)
                * getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(14);
        addView(panel, lp);

        // Título + fechar
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(activity);
        title.setText("PAINEL RÁPIDO");
        title.setTextColor(TEXT);
        title.setTextSize(sp(19));
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.18f);
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(activity);
        close.setText("✕");
        close.setTextColor(TEXT);
        close.setTextSize(sp(20));
        close.setTypeface(Typeface.DEFAULT_BOLD);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(16), dp(6), dp(16), dp(6));
        close.setBackground(cardBackground(CARD_OFF, ACCENT));
        close.setContentDescription("Fechar painel rápido");
        close.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });
        header.addView(close);
        panel.addView(header);

        // Wi-Fi e Bluetooth lado a lado
        LinearLayout toggles = new LinearLayout(activity);
        toggles.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams togglesLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        togglesLp.topMargin = dp(14);
        panel.addView(toggles, togglesLp);

        wifiCard = buildToggleCard("Wi-Fi");
        wifiState = (TextView) wifiCard.getChildAt(1);
        wifiAction = (TextView) wifiCard.getChildAt(2);
        wifiCard.setContentDescription("Wi-Fi");
        wifiCard.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { onWifiTap(); }
        });
        LinearLayout.LayoutParams wifiLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wifiLp.rightMargin = dp(7);
        toggles.addView(wifiCard, wifiLp);

        btCard = buildToggleCard("Bluetooth");
        btState = (TextView) btCard.getChildAt(1);
        btAction = (TextView) btCard.getChildAt(2);
        btCard.setContentDescription("Bluetooth");
        btCard.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { onBluetoothTap(); }
        });
        LinearLayout.LayoutParams btLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btLp.leftMargin = dp(7);
        toggles.addView(btCard, btLp);

        // Brilho
        LinearLayout brightnessRow = buildSliderRow("Brilho");
        brightnessBar = (SeekBar) brightnessRow.getChildAt(1);
        brightnessValue = (TextView) brightnessRow.getChildAt(2);
        brightnessBar.setMax(95); // 5%..100%
        brightnessBar.setContentDescription("Brilho da tela");
        brightnessBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress,
                                                    boolean fromUser) {
                int percent = progress + 5;
                brightnessValue.setText(percent + "%");
                if (fromUser) applyBrightness(percent);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {
                brightnessTouched = true;
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                brightnessTouched = false;
            }
        });
        panel.addView(brightnessRow);

        // Volume de mídia
        LinearLayout volumeRow = buildSliderRow("Volume");
        volumeBar = (SeekBar) volumeRow.getChildAt(1);
        volumeValue = (TextView) volumeRow.getChildAt(2);
        volumeBar.setContentDescription("Volume de mídia");
        volumeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress,
                                                    boolean fromUser) {
                int max = Math.max(1, bar.getMax());
                volumeValue.setText(Math.round(progress * 100f / max) + "%");
                if (fromUser) applyVolume(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {
                volumeTouched = true;
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                volumeTouched = false;
            }
        });
        panel.addView(volumeRow);

        // Configurações do Android + brilho do sistema
        LinearLayout bottom = new LinearLayout(activity);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bottomLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomLp.topMargin = dp(12);
        panel.addView(bottom, bottomLp);

        TextView settings = buildBottomButton("Configurações do Android");
        settings.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                openSettings(new Intent(Settings.ACTION_SETTINGS),
                        "Abra as Configurações da central pelo launcher original.");
            }
        });
        LinearLayout.LayoutParams settingsLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        settingsLp.rightMargin = dp(7);
        bottom.addView(settings, settingsLp);

        brightnessSystemButton = buildBottomButton("Aplicar brilho ao sistema");
        brightnessSystemButton.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { requestWriteSettings(); }
        });
        LinearLayout.LayoutParams brightLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        brightLp.leftMargin = dp(7);
        bottom.addView(brightnessSystemButton, brightLp);

        TextView personalizeButton =
                buildBottomButton("Personalizar o launcher");
        personalizeButton.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                close();
                if (activity instanceof MainActivity) {
                    ((MainActivity) activity).openPersonalize();
                }
            }
        });
        LinearLayout.LayoutParams personalizeLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        personalizeLp.topMargin = dp(12);
        panel.addView(personalizeButton, personalizeLp);

        // Dica discreta dos atalhos editáveis (v5.7)
        TextView shortcutHint = new TextView(activity);
        shortcutHint.setText("Dica: toque longo num atalho da capa para "
                + "trocar o app do botão.");
        shortcutHint.setTextColor(MUTED);
        shortcutHint.setTextSize(sp(13));
        shortcutHint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(12);
        panel.addView(shortcutHint, hintLp);

        // Alça inferior (dica de deslizar para cima para fechar)
        TextView handle = new TextView(activity);
        handle.setText("—  deslize para cima para fechar  —");
        handle.setTextColor(MUTED);
        handle.setTextSize(sp(12));
        handle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        handleLp.topMargin = dp(10);
        panel.addView(handle, handleLp);
    }

    private LinearLayout buildToggleCard(String label) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(14), dp(18), dp(14));
        card.setBackground(cardBackground(CARD_OFF, BORDER));
        card.setClickable(true);

        TextView name = new TextView(activity);
        name.setText(label);
        name.setTextColor(TEXT);
        name.setTextSize(sp(19));
        name.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(name);

        TextView state = new TextView(activity);
        state.setTextColor(MUTED);
        state.setTextSize(sp(15));
        state.setSingleLine(true);
        state.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams stateLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        stateLp.topMargin = dp(4);
        card.addView(state, stateLp);

        TextView action = new TextView(activity);
        action.setTextColor(ACCENT_BRIGHT);
        action.setTextSize(sp(14));
        action.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams actionLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        actionLp.topMargin = dp(8);
        card.addView(action, actionLp);
        return card;
    }

    private LinearLayout buildSliderRow(String label) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(10);
        row.setLayoutParams(rowLp);

        TextView name = new TextView(activity);
        name.setText(label);
        name.setTextColor(TEXT);
        name.setTextSize(sp(17));
        name.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(name, new LinearLayout.LayoutParams(
                dp(104), ViewGroup.LayoutParams.WRAP_CONTENT));

        SeekBar bar = new SeekBar(activity);
        bar.setMinimumHeight(dp(44));
        bar.setPadding(dp(14), dp(10), dp(14), dp(10));
        try {
            bar.setProgressTintList(ColorStateList.valueOf(ACCENT_BRIGHT));
            bar.setProgressBackgroundTintList(
                    ColorStateList.valueOf(Color.parseColor("#3A1218")));
            if (Build.VERSION.SDK_INT >= 24) {
                bar.setThumbTintList(ColorStateList.valueOf(TEXT));
            }
        } catch (Exception ignored) {}
        row.addView(bar, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView value = new TextView(activity);
        value.setTextColor(TEXT);
        value.setTextSize(sp(16));
        value.setTypeface(Typeface.DEFAULT_BOLD);
        value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        row.addView(value, new LinearLayout.LayoutParams(
                dp(66), ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private TextView buildBottomButton(String label) {
        TextView button = new TextView(activity);
        button.setText(label);
        button.setTextColor(TEXT);
        button.setTextSize(sp(15));
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setEllipsize(android.text.TextUtils.TruncateAt.END);
        button.setPadding(dp(14), dp(13), dp(14), dp(13));
        button.setBackground(cardBackground(CARD_OFF, ACCENT));
        button.setClickable(true);
        return button;
    }

    private GradientDrawable panelBackground() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(242, 10, 2, 5));
        bg.setCornerRadius(dp(26));
        bg.setStroke(Math.max(1, dp(1)), ACCENT);
        return bg;
    }

    private GradientDrawable cardBackground(int fill, int stroke) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(18));
        bg.setStroke(Math.max(1, dp(1)), stroke);
        return bg;
    }

    // ---------- Abrir / fechar ----------

    public boolean isOpen() {
        return open;
    }

    public void open() {
        if (open) return;
        open = true;
        refreshStates();
        setVisibility(VISIBLE);
        panel.post(new Runnable() {
            @Override public void run() {
                panel.setTranslationY(-panel.getHeight() - dp(30));
                panel.animate().translationY(0f).setDuration(220L).start();
            }
        });
        handler.removeCallbacks(refreshRunnable);
        handler.postDelayed(refreshRunnable, 1000L);
    }

    public void close() {
        if (!open) return;
        open = false;
        handler.removeCallbacks(refreshRunnable);
        panel.animate().translationY(-panel.getHeight() - dp(30))
                .setDuration(180L)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        if (!open) setVisibility(GONE);
                    }
                }).start();
    }

    /** Deslizar para cima em qualquer ponto do painel fecha. */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                swipeClosing = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dy = event.getY() - downY;
                float dx = Math.abs(event.getX() - downX);
                if (!swipeClosing && dy < -dp(64) && -dy > dx * 1.4f) {
                    swipeClosing = true;
                    close();
                    return true;
                }
                if (swipeClosing) return true;
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (swipeClosing) {
                    swipeClosing = false;
                    return true;
                }
                break;
            default:
                break;
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(refreshRunnable);
        super.onDetachedFromWindow();
    }

    // ---------- Estados reais ----------

    public void refreshStates() {
        refreshWifi();
        refreshBluetooth();
        if (!brightnessTouched) refreshBrightness();
        if (!volumeTouched) refreshVolume();
        refreshBrightnessSystemButton();
    }

    private WifiManager wifiManager() {
        try {
            return (WifiManager) activity.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
        } catch (Exception e) {
            return null;
        }
    }

    private void refreshWifi() {
        WifiManager wifi = wifiManager();
        if (wifi == null) {
            wifiState.setText("Indisponível nesta central");
            wifiState.setTextColor(MUTED);
            wifiAction.setText("");
            wifiCard.setBackground(cardBackground(CARD_OFF, BORDER));
            return;
        }
        boolean enabled;
        try {
            enabled = wifi.isWifiEnabled();
        } catch (Exception e) {
            enabled = false;
        }
        if (!enabled) {
            wifiState.setText("Desligado");
            wifiState.setTextColor(MUTED);
            wifiCard.setBackground(cardBackground(CARD_OFF, BORDER));
        } else {
            String ssid = currentSsid(wifi);
            wifiState.setText(ssid != null ? "Conectado · " + ssid : "Ligado");
            wifiState.setTextColor(GREEN);
            wifiCard.setBackground(cardBackground(CARD, ACCENT));
        }
        wifiAction.setText(Build.VERSION.SDK_INT >= 29
                ? "Abrir painel Wi-Fi do sistema"
                : enabled ? "Toque para desligar" : "Toque para ligar");
    }

    /** Nome da rede atual, só quando o sistema realmente informa. */
    private String currentSsid(WifiManager wifi) {
        try {
            WifiInfo info = wifi.getConnectionInfo();
            if (info == null) return null;
            String ssid = info.getSSID();
            if (ssid == null) return null;
            ssid = ssid.trim();
            if (ssid.startsWith("\"") && ssid.endsWith("\"") && ssid.length() > 2) {
                ssid = ssid.substring(1, ssid.length() - 1);
            }
            if (ssid.isEmpty() || "<unknown ssid>".equals(ssid)) return null;
            return ssid;
        } catch (Exception e) {
            return null;
        }
    }

    private BluetoothAdapter bluetoothAdapter() {
        try {
            return BluetoothAdapter.getDefaultAdapter();
        } catch (Exception e) {
            return null;
        }
    }

    private boolean bluetoothConnectGranted() {
        return Build.VERSION.SDK_INT < 31
                || activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private void refreshBluetooth() {
        BluetoothAdapter adapter = bluetoothAdapter();
        if (adapter == null) {
            btState.setText("Sem Bluetooth nesta central");
            btState.setTextColor(MUTED);
            btAction.setText("");
            btCard.setBackground(cardBackground(CARD_OFF, BORDER));
            return;
        }
        int state;
        try {
            state = adapter.getState();
        } catch (SecurityException e) {
            state = BluetoothAdapter.STATE_OFF;
        }
        boolean on = state == BluetoothAdapter.STATE_ON;
        String text;
        switch (state) {
            case BluetoothAdapter.STATE_ON:
                text = "Ligado";
                break;
            case BluetoothAdapter.STATE_TURNING_ON:
                text = "Ligando...";
                break;
            case BluetoothAdapter.STATE_TURNING_OFF:
                text = "Desligando...";
                break;
            default:
                text = "Desligado";
                break;
        }
        btState.setText(text);
        btState.setTextColor(on ? GREEN : MUTED);
        btCard.setBackground(cardBackground(on ? CARD : CARD_OFF,
                on ? ACCENT : BORDER));
        if (Build.VERSION.SDK_INT >= 33) {
            btAction.setText("Abrir configurações de Bluetooth");
        } else if (!bluetoothConnectGranted()) {
            btAction.setText("Toque para permitir o Bluetooth");
        } else {
            btAction.setText(on ? "Toque para desligar" : "Toque para ligar");
        }
    }

    private void refreshBrightness() {
        int percent = currentBrightnessPercent();
        brightnessBar.setProgress(Math.max(0, Math.min(95, percent - 5)));
        brightnessValue.setText(percent + "%");
    }

    private int currentBrightnessPercent() {
        try {
            float window = activity.getWindow().getAttributes().screenBrightness;
            if (window >= 0f) {
                return Math.max(5, Math.min(100, Math.round(window * 100f)));
            }
        } catch (Exception ignored) {}
        try {
            int system = Settings.System.getInt(activity.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, 128);
            return Math.max(5, Math.min(100, Math.round(system * 100f / 255f)));
        } catch (Exception e) {
            return 50;
        }
    }

    private void refreshVolume() {
        AudioManager audio = audioManager();
        if (audio == null) return;
        try {
            int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            int current = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            volumeBar.setMax(max);
            volumeBar.setProgress(Math.max(0, Math.min(max, current)));
            volumeValue.setText(Math.round(current * 100f / max) + "%");
        } catch (Exception ignored) {}
    }

    private AudioManager audioManager() {
        try {
            return (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean canWriteSettings() {
        try {
            return Build.VERSION.SDK_INT < 23
                    || Settings.System.canWrite(activity);
        } catch (Exception e) {
            return false;
        }
    }

    private void refreshBrightnessSystemButton() {
        if (canWriteSettings()) {
            brightnessSystemButton.setText("Brilho aplicado ao sistema ✓");
            brightnessSystemButton.setTextColor(GREEN);
        } else {
            brightnessSystemButton.setText("Aplicar brilho ao sistema");
            brightnessSystemButton.setTextColor(TEXT);
        }
    }

    // ---------- Ações ----------

    private void onWifiTap() {
        WifiManager wifi = wifiManager();
        if (wifi == null) {
            Toast.makeText(activity, "Wi-Fi indisponível nesta central.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 29) {
            // Android 10+: app não alterna Wi-Fi direto; quem alterna é
            // o painel do sistema, com o toque do próprio usuário.
            try {
                activity.startActivity(new Intent(Settings.Panel.ACTION_WIFI));
                return;
            } catch (Exception ignored) {}
            openSettings(new Intent(Settings.ACTION_WIFI_SETTINGS),
                    "Abra Configurações > Wi-Fi na central para ligar ou desligar.");
            return;
        }
        try {
            boolean target = !wifi.isWifiEnabled();
            boolean ok = wifi.setWifiEnabled(target);
            Toast.makeText(activity,
                    ok ? (target ? "Ligando o Wi-Fi..." : "Desligando o Wi-Fi...")
                            : "A central não deixou alternar o Wi-Fi daqui.",
                    Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(activity,
                    "Não consegui alternar o Wi-Fi. Use Configurações > Wi-Fi.",
                    Toast.LENGTH_LONG).show();
        }
        refreshSoon();
    }

    private void onBluetoothTap() {
        BluetoothAdapter adapter = bluetoothAdapter();
        if (adapter == null) {
            Toast.makeText(activity, "Esta central não tem Bluetooth.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            // Android 13+: enable()/disable() foram removidos para apps.
            openSettings(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
                    "Abra Configurações > Bluetooth na central para ligar ou desligar.");
            return;
        }
        if (!bluetoothConnectGranted()) {
            activity.requestPermissions(
                    new String[]{Manifest.permission.BLUETOOTH_CONNECT},
                    MainActivity.REQ_BLUETOOTH_PANEL);
            Toast.makeText(activity,
                    "Aceite a permissão e toque em Bluetooth de novo.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        try {
            boolean ok = adapter.isEnabled() ? adapter.disable() : adapter.enable();
            Toast.makeText(activity,
                    ok ? (adapter.isEnabled() ? "Desligando o Bluetooth..."
                                    : "Ligando o Bluetooth...")
                            : "A central não deixou alternar o Bluetooth daqui.",
                    Toast.LENGTH_SHORT).show();
        } catch (SecurityException e) {
            Toast.makeText(activity,
                    "Sem permissão para alternar o Bluetooth. Use as "
                            + "Configurações da central.",
                    Toast.LENGTH_LONG).show();
        }
        refreshSoon();
    }

    private void applyBrightness(int percent) {
        float value = Math.max(0.05f, Math.min(1f, percent / 100f));
        try {
            WindowManager.LayoutParams attrs = activity.getWindow().getAttributes();
            attrs.screenBrightness = value;
            activity.getWindow().setAttributes(attrs);
        } catch (Exception ignored) {}
        if (canWriteSettings()) {
            try {
                Settings.System.putInt(activity.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                Settings.System.putInt(activity.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS,
                        Math.max(13, Math.min(255, Math.round(value * 255f))));
            } catch (Exception ignored) {}
        }
    }

    private void applyVolume(int progress) {
        AudioManager audio = audioManager();
        if (audio == null) return;
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0);
        } catch (Exception ignored) {}
    }

    private void requestWriteSettings() {
        if (canWriteSettings()) {
            // Já concedido: aplica o valor atual do controle ao sistema.
            applyBrightness(brightnessBar.getProgress() + 5);
            Toast.makeText(activity, "Brilho aplicado ao sistema.",
                    Toast.LENGTH_SHORT).show();
            refreshBrightnessSystemButton();
            return;
        }
        Toast.makeText(activity,
                "Ative \"Permitir modificar configurações do sistema\" para "
                        + "o Fit Launcher e volte — o brilho passa a valer "
                        + "para a central inteira.",
                Toast.LENGTH_LONG).show();
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(intent);
        } catch (Exception e) {
            openSettings(new Intent(Settings.ACTION_SETTINGS),
                    "Abra Configurações > Apps > Fit Launcher > Acesso "
                            + "especial e permita modificar configurações.");
        }
    }

    private void openSettings(Intent intent, String fallback) {
        try {
            activity.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(activity, fallback, Toast.LENGTH_LONG).show();
        }
    }

    private void refreshSoon() {
        handler.postDelayed(new Runnable() {
            @Override public void run() { refreshStates(); }
        }, 700L);
        handler.postDelayed(new Runnable() {
            @Override public void run() { refreshStates(); }
        }, 1800L);
    }
}
