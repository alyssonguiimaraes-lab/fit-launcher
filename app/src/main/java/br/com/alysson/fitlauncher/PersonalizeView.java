package br.com.alysson.fitlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.TextView;

/**
 * v7.0 (modelo 2.0): personalização dentro do próprio launcher,
 * sem site nem servidor. Cor do tema, clima pelo GPS ou cidade
 * fixa, mini janela do YouTube e medidores — tudo salvo no
 * aparelho e aplicado na hora.
 */
class PersonalizeView extends FrameLayout {

    interface Listener {
        void onPersonalizeChanged();
    }

    static final String PREFS = "fit_launcher";
    static final String KEY_THEME = "tema_cor";
    static final String KEY_WEATHER_GPS = "clima_gps";
    static final String KEY_MINI_YOUTUBE = "mini_youtube";
    static final String KEY_GAUGES = "medidores";
    static final String KEY_SLIME = "gosma";
    static final String KEY_CAR = "carro_capa";
    static final String KEY_WEATHER_SHOW = "clima_mostrar";
    static final String KEY_SPEED = "velocidade_mostrar";
    static final String KEY_GREETING = "saudacao";

    static final String[] THEME_NAMES = {
            "Vermelho gosma", "Azul elétrico", "Verde neon",
            "Roxo", "Âmbar"};
    static final int[] THEME_ACCENT = {
            Color.parseColor("#C8102E"), Color.parseColor("#1565D8"),
            Color.parseColor("#00A651"), Color.parseColor("#7B1FA2"),
            Color.parseColor("#E65100")};
    static final int[] THEME_BRIGHT = {
            Color.parseColor("#FF2A44"), Color.parseColor("#42A5F5"),
            Color.parseColor("#00E676"), Color.parseColor("#CE93D8"),
            Color.parseColor("#FF9800")};

    private final SharedPreferences prefs;
    private Listener listener;
    private final LinearLayout content;

    PersonalizeView(Context context) {
        super(context);
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        setBackgroundColor(Color.argb(220, 5, 0, 2));
        setVisibility(GONE);
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(28), dp(22), dp(28), dp(22));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#140307"));
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), Color.parseColor("#C8102E"));
        content.setBackground(bg);
        content.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { }
        });
        LayoutParams lp = new LayoutParams(dp(620),
                LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        addView(content, lp);
        rebuild();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void open() {
        rebuild();
        setVisibility(VISIBLE);
    }

    void close() {
        setVisibility(GONE);
    }

    boolean isOpen() {
        return getVisibility() == VISIBLE;
    }

    private void rebuild() {
        content.removeAllViews();
        content.addView(title("Personalizar o launcher"));
        content.addView(section("Cor do tema"));
        LinearLayout themes = row();
        int current = prefs.getInt(KEY_THEME, 0);
        for (int i = 0; i < THEME_NAMES.length; i++) {
            final int index = i;
            Button button = choice(THEME_NAMES[i], i == current);
            button.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.edit().putInt(KEY_THEME, index).apply();
                    changed();
                }
            });
            themes.addView(button, weight());
        }
        content.addView(themes);

        content.addView(section("Clima"));
        LinearLayout weather = row();
        boolean gps = prefs.getBoolean(KEY_WEATHER_GPS, true);
        Button gpsButton = choice("Onde o carro está (GPS)", gps);
        gpsButton.setOnClickListener(toggle(KEY_WEATHER_GPS, true));
        weather.addView(gpsButton, weight());
        Button fixedButton = choice("São Gonçalo fixo", !gps);
        fixedButton.setOnClickListener(toggle(KEY_WEATHER_GPS, false));
        weather.addView(fixedButton, weight());
        content.addView(weather);

        content.addView(section("Na capa"));
        LinearLayout toggles = row();
        boolean mini = prefs.getBoolean(KEY_MINI_YOUTUBE, true);
        Button miniButton = choice("Mini YouTube: "
                + (mini ? "ligado" : "desligado"), mini);
        miniButton.setOnClickListener(toggle(KEY_MINI_YOUTUBE, !mini));
        toggles.addView(miniButton, weight());
        boolean gauges = prefs.getBoolean(KEY_GAUGES, true);
        Button gaugesButton = choice("Medidores: "
                + (gauges ? "ligados" : "desligados"), gauges);
        gaugesButton.setOnClickListener(toggle(KEY_GAUGES, !gauges));
        toggles.addView(gaugesButton, weight());
        content.addView(toggles);

        content.addView(section("Elementos da capa"));
        LinearLayout elements1 = row();
        elements1.addView(toggleButton("Gosma", KEY_SLIME), weight());
        elements1.addView(toggleButton("Carro", KEY_CAR), weight());
        elements1.addView(toggleButton("Clima", KEY_WEATHER_SHOW), weight());
        content.addView(elements1);
        LinearLayout elements2 = row();
        elements2.addView(toggleButton("Velocidade", KEY_SPEED), weight());
        content.addView(elements2);

        content.addView(section("Saudação na capa"));
        final EditText greetingInput = new EditText(getContext());
        greetingInput.setText(prefs.getString(KEY_GREETING, ""));
        greetingInput.setHint("Ex.: Boa viagem, Alysson");
        greetingInput.setTextColor(Color.WHITE);
        greetingInput.setHintTextColor(Color.parseColor("#8A6A72"));
        greetingInput.setSingleLine(true);
        content.addView(greetingInput, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, dp(52)));
        Button saveGreeting = choice("Salvar saudação", false);
        saveGreeting.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                prefs.edit().putString(KEY_GREETING,
                        greetingInput.getText().toString().trim()).apply();
                changed();
            }
        });
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, dp(52));
        saveLp.topMargin = dp(8);
        content.addView(saveGreeting, saveLp);

        Button close = choice("Fechar", false);
        close.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, dp(52));
        closeLp.topMargin = dp(20);
        content.addView(close, closeLp);
    }

    private Button toggleButton(String label, final String key) {
        final boolean on = prefs.getBoolean(key, true);
        Button button = choice(label + ": " + (on ? "ligado" : "desligado"), on);
        button.setOnClickListener(toggle(key, !on));
        return button;
    }

    private OnClickListener toggle(final String key, final boolean value) {
        return new OnClickListener() {
            @Override public void onClick(View v) {
                prefs.edit().putBoolean(key, value).apply();
                changed();
            }
        };
    }

    private void changed() {
        rebuild();
        if (listener != null) listener.onPersonalizeChanged();
    }

    private TextView title(String text) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextColor(Color.WHITE);
        view.setTextSize(24f);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private TextView section(String text) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextColor(Color.parseColor("#FF8FA3"));
        view.setTextSize(15f);
        view.setPadding(0, dp(18), 0, dp(8));
        return view;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, dp(52), 1f);
        lp.rightMargin = dp(6);
        return lp;
    }

    private Button choice(String text, boolean selected) {
        Button button = new Button(getContext());
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(14f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(selected ? Color.parseColor("#7A0416")
                : Color.parseColor("#241016"));
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), selected ? Color.parseColor("#FF2A44")
                : Color.parseColor("#4A1A24"));
        button.setBackground(bg);
        return button;
    }

    private int dp(float value) {
        return Math.round(value
                * getResources().getDisplayMetrics().density);
    }
}
