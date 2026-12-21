package br.com.alysson.fitlauncher;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Painel de opções do OBD2 (v5.9): substitui o AlertDialog cinza
 * padrão do Android no menu da pílula OBD2. O diálogo antigo
 * misturava mensagem + lista de opções, e o Android esconde a lista
 * nesse caso — sobrava só o botão FECHAR, sem como conectar nem
 * entrar na SIMULAÇÃO (bug visto no LDPlayer).
 *
 * Visual preto/vermelho combinando com o painel rápido e com o
 * editor de atalhos: título, texto de estado e botões grandes de
 * ação, sempre visíveis e tocáveis. Vive dentro do app, sem
 * permissão de sobreposição.
 */
public class ObdMenuView extends FrameLayout {

    public interface Listener {
        /** Painel fechado pelo usuário (✕, toque fora, voltar, Fechar). */
        void onObdMenuClosed();
    }

    /** Uma ação do painel: rótulo grande + detalhe opcional embaixo. */
    public static class Option {
        public final String label;
        public final String detail;
        public final boolean enabled;
        public final Runnable action;

        public Option(String label, Runnable action) {
            this(label, null, true, action);
        }

        public Option(String label, String detail, boolean enabled,
                      Runnable action) {
            this.label = label;
            this.detail = detail;
            this.enabled = enabled;
            this.action = action;
        }
    }

    private static final int ACCENT = Color.parseColor("#C8102E");
    private static final int ACCENT_BRIGHT = Color.parseColor("#FF2A44");
    private static final int TEXT = Color.parseColor("#F2F2F2");
    private static final int MUTED = Color.parseColor("#B8A9AC");
    private static final int CARD = Color.parseColor("#160409");
    private static final int CARD_PRESSED = Color.parseColor("#2A0A12");
    private static final int CARD_OFF = Color.parseColor("#101010");
    private static final int BORDER = Color.parseColor("#3A3A3A");

    private final Activity activity;
    private final float scale;
    private Listener listener;
    private boolean open = false;

    private LinearLayout panel;
    private TextView titleView;
    private TextView statusView;
    private LinearLayout optionsBox;
    private TextView closeButton;

    public ObdMenuView(Activity activity) {
        super(activity);
        this.activity = activity;
        float heightDp = getResources().getDisplayMetrics().heightPixels
                / getResources().getDisplayMetrics().density;
        scale = Math.max(0.72f, Math.min(1f, heightDp / 560f));
        setVisibility(GONE);
        buildPanel();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public boolean isOpen() {
        return open;
    }

    private int dp(float value) {
        return Math.round(value * scale
                * getResources().getDisplayMetrics().density);
    }

    private float sp(float value) {
        return value * Math.max(0.82f, scale);
    }

    // ---------- Construção ----------

    private GradientDrawable panelBackground() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#0B0205"));
        bg.setCornerRadius(dp(18));
        bg.setStroke(Math.max(1, dp(1.2f)), ACCENT);
        return bg;
    }

    private GradientDrawable cardBackground(int fill, int stroke) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(12));
        bg.setStroke(Math.max(1, dp(1f)), stroke);
        return bg;
    }

    private void buildPanel() {
        setBackgroundColor(Color.argb(170, 0, 0, 0));
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { closeByUser(); }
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
        float heightDp = getResources().getDisplayMetrics().heightPixels
                / getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                Math.round(Math.min(860f, widthDp - 28f)
                        * getResources().getDisplayMetrics().density),
                Math.round(Math.min(600f, heightDp - 28f)
                        * getResources().getDisplayMetrics().density));
        lp.gravity = Gravity.CENTER;
        addView(panel, lp);

        // Título + fechar
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        titleView = new TextView(activity);
        titleView.setTextColor(TEXT);
        titleView.setTextSize(sp(19));
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setLetterSpacing(0.18f);
        header.addView(titleView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(activity);
        close.setText("✕");
        close.setTextColor(TEXT);
        close.setTextSize(sp(17));
        close.setTypeface(Typeface.DEFAULT_BOLD);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(14), dp(8), dp(14), dp(8));
        close.setBackground(cardBackground(CARD, ACCENT));
        close.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { closeByUser(); }
        });
        header.addView(close);
        panel.addView(header);

        // Texto de estado
        statusView = new TextView(activity);
        statusView.setTextColor(MUTED);
        statusView.setTextSize(sp(15));
        statusView.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(8);
        panel.addView(statusView, statusLp);

        // Opções roláveis (botões grandes, um por linha)
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        optionsBox = new LinearLayout(activity);
        optionsBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(optionsBox, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = dp(12);
        panel.addView(scroll, scrollLp);

        // Fechar
        closeButton = new TextView(activity);
        closeButton.setTextColor(TEXT);
        closeButton.setTextSize(sp(16));
        closeButton.setTypeface(Typeface.DEFAULT_BOLD);
        closeButton.setGravity(Gravity.CENTER);
        closeButton.setPadding(dp(16), dp(13), dp(16), dp(13));
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},
                cardBackground(CARD_PRESSED, ACCENT_BRIGHT));
        states.addState(new int[]{}, cardBackground(CARD_OFF, BORDER));
        closeButton.setBackground(states);
        closeButton.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { closeByUser(); }
        });
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.topMargin = dp(12);
        panel.addView(closeButton, closeLp);
    }

    // ---------- Uso ----------

    /** Abre o painel com título, estado e ações. */
    public void show(String title, String status, List<Option> options,
                     String closeLabel) {
        titleView.setText(title);
        statusView.setText(status);
        statusView.setVisibility(
                status == null || status.isEmpty() ? GONE : VISIBLE);
        closeButton.setText(closeLabel);
        setOptions(options);
        // Altura acompanha o conteúdo (título + estado + opções +
        // fechar), sem passar da tela: sem Bluetooth são 3 opções e
        // o painel não fica com um buraco embaixo.
        float heightDp = getResources().getDisplayMetrics().heightPixels
                / getResources().getDisplayMetrics().density;
        int statusLines = status == null || status.isEmpty() ? 0
                : Math.max(1, (status.length() + 54) / 55);
        float wantedDp = 118f + statusLines * 24f
                + (options == null ? 0 : options.size()) * 92f;
        float panelDp = Math.min(Math.min(600f, heightDp - 28f), wantedDp);
        ViewGroup.LayoutParams lp = panel.getLayoutParams();
        lp.height = Math.round(panelDp
                * getResources().getDisplayMetrics().density);
        panel.setLayoutParams(lp);
        open = true;
        setVisibility(VISIBLE);
        bringToFront();
    }

    /** Troca as ações sem fechar (ex.: busca de adaptadores). */
    public void setOptions(List<Option> options) {
        optionsBox.removeAllViews();
        if (options == null) options = new ArrayList<>();
        for (final Option option : options) {
            LinearLayout button = new LinearLayout(activity);
            button.setOrientation(LinearLayout.VERTICAL);
            button.setPadding(dp(18), dp(13), dp(18), dp(13));
            if (option.enabled) {
                StateListDrawable states = new StateListDrawable();
                states.addState(new int[]{android.R.attr.state_pressed},
                        cardBackground(CARD_PRESSED, ACCENT_BRIGHT));
                states.addState(new int[]{}, cardBackground(CARD, ACCENT));
                button.setBackground(states);
                button.setOnClickListener(new OnClickListener() {
                    @Override public void onClick(View v) {
                        // Fecha sem avisar "fechado pelo usuário":
                        // a ação pode abrir outro painel em seguida.
                        hide();
                        if (option.action != null) option.action.run();
                    }
                });
            } else {
                button.setBackground(cardBackground(CARD_OFF, BORDER));
            }
            TextView label = new TextView(activity);
            label.setText(option.label);
            label.setTextColor(option.enabled ? TEXT : MUTED);
            label.setTextSize(sp(17));
            label.setTypeface(Typeface.DEFAULT_BOLD);
            button.addView(label);
            if (option.detail != null && !option.detail.isEmpty()) {
                TextView detail = new TextView(activity);
                detail.setText(option.detail);
                detail.setTextColor(option.enabled ? ACCENT_BRIGHT : MUTED);
                detail.setTextSize(sp(13.5f));
                LinearLayout.LayoutParams detailLp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                detailLp.topMargin = dp(2);
                button.addView(detail, detailLp);
            }
            LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            buttonLp.topMargin = dp(10);
            optionsBox.addView(button, buttonLp);
        }
    }

    /** Atualiza o texto de estado sem fechar (ex.: busca terminou). */
    public void setStatus(String status) {
        statusView.setText(status);
        statusView.setVisibility(
                status == null || status.isEmpty() ? GONE : VISIBLE);
    }

    private void hide() {
        open = false;
        setVisibility(GONE);
    }

    /** Fecha por ação do usuário e avisa quem escuta. */
    public void closeByUser() {
        if (!open) return;
        hide();
        if (listener != null) listener.onObdMenuClosed();
    }

    /** Fecha sem avisar (ex.: ao trocar de tela por código). */
    public void close() {
        hide();
    }
}
