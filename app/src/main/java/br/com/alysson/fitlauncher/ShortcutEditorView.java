package br.com.alysson.fitlauncher;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Editor de atalho (v5.7): toque longo num botão da capa abre esta
 * lista com os apps instalados que podem ser abertos (ícone + nome,
 * ordem alfabética, com busca por nome). Tocar num app troca o
 * atalho daquele botão; a escolha é salva pela MainActivity.
 *
 * Visual preto/vermelho combinando com a capa e com o painel rápido.
 * Vive dentro do app, sem permissão de sobreposição.
 */
public class ShortcutEditorView extends FrameLayout {

    public interface Listener {
        void onAppChosen(int slot, ResolveInfo app);
        void onRestoreDefaults();
        void onEditorClosed();
    }

    private static final int ACCENT = Color.parseColor("#C8102E");
    private static final int ACCENT_BRIGHT = Color.parseColor("#FF2A44");
    private static final int TEXT = Color.parseColor("#F2F2F2");
    private static final int MUTED = Color.parseColor("#B8A9AC");
    private static final int CARD = Color.parseColor("#160409");
    private static final int CARD_OFF = Color.parseColor("#101010");
    private static final int BORDER = Color.parseColor("#3A3A3A");

    private final Activity activity;
    private final float scale;
    private Listener listener;
    private boolean open = false;
    private int slot = -1;

    private TextView subtitle;
    private EditText search;
    private TextView emptyText;
    private final EditorAdapter adapter = new EditorAdapter();
    private final List<ResolveInfo> allApps = new ArrayList<>();

    public ShortcutEditorView(Activity activity) {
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

    private int dp(float value) {
        return Math.round(value * scale
                * getResources().getDisplayMetrics().density);
    }

    private float sp(float value) {
        return value * Math.max(0.82f, scale);
    }

    // ---------- Construção ----------

    private void buildPanel() {
        setBackgroundColor(Color.argb(170, 0, 0, 0));
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });

        LinearLayout panel = new LinearLayout(activity);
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
                Math.round(Math.min(980f, widthDp - 28f)
                        * getResources().getDisplayMetrics().density),
                Math.round(Math.min(560f, heightDp - 28f)
                        * getResources().getDisplayMetrics().density));
        lp.gravity = Gravity.CENTER;
        addView(panel, lp);

        // Título + fechar
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(activity);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(activity);
        title.setText("TROCAR ATALHO");
        title.setTextColor(TEXT);
        title.setTextSize(sp(19));
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.18f);
        titles.addView(title);
        subtitle = new TextView(activity);
        subtitle.setTextColor(MUTED);
        subtitle.setTextSize(sp(14));
        titles.addView(subtitle);
        header.addView(titles, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(activity);
        close.setText("✕");
        close.setTextColor(TEXT);
        close.setTextSize(sp(20));
        close.setTypeface(Typeface.DEFAULT_BOLD);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(16), dp(6), dp(16), dp(6));
        close.setBackground(cardBackground(CARD_OFF, ACCENT));
        close.setContentDescription("Fechar editor de atalho");
        close.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });
        header.addView(close);
        panel.addView(header);

        // Busca por nome
        search = new EditText(activity);
        search.setHint("Buscar app pelo nome...");
        search.setHintTextColor(MUTED);
        search.setTextColor(TEXT);
        search.setTextSize(sp(16));
        search.setSingleLine(true);
        search.setBackground(cardBackground(CARD_OFF, BORDER));
        search.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.topMargin = dp(14);
        panel.addView(search, searchLp);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                applyFilter(s == null ? "" : s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        // Grade de apps instalados
        GridView grid = new GridView(activity);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(124));
        grid.setHorizontalSpacing(dp(12));
        grid.setVerticalSpacing(dp(12));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setPadding(0, dp(14), 0, dp(4));
        grid.setClipToPadding(false);
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view,
                                    int position, long id) {
                ResolveInfo chosen = adapter.getItem(position);
                int chosenSlot = slot;
                close();
                if (listener != null && chosenSlot >= 0) {
                    listener.onAppChosen(chosenSlot, chosen);
                }
            }
        });
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        panel.addView(grid, gridLp);

        emptyText = new TextView(activity);
        emptyText.setText("Nenhum app encontrado com esse nome.");
        emptyText.setTextColor(MUTED);
        emptyText.setTextSize(sp(15));
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setVisibility(GONE);
        panel.addView(emptyText);

        // Rodapé: restaurar padrão + cancelar
        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(12);
        panel.addView(footer, footerLp);

        TextView restore = buildFooterButton("Restaurar atalhos padrão");
        restore.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                if (listener != null) listener.onRestoreDefaults();
            }
        });
        LinearLayout.LayoutParams restoreLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        restoreLp.rightMargin = dp(7);
        footer.addView(restore, restoreLp);

        TextView cancel = buildFooterButton("Cancelar");
        cancel.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cancelLp.leftMargin = dp(7);
        footer.addView(cancel, cancelLp);
    }

    private TextView buildFooterButton(String label) {
        TextView button = new TextView(activity);
        button.setText(label);
        button.setTextColor(TEXT);
        button.setTextSize(sp(15));
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setPadding(dp(14), dp(13), dp(14), dp(13));
        button.setBackground(cardBackground(CARD_OFF, ACCENT));
        button.setClickable(true);
        return button;
    }

    private GradientDrawable panelBackground() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(245, 10, 2, 5));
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

    public void open(int slot, String currentLabel, List<ResolveInfo> apps) {
        this.slot = slot;
        allApps.clear();
        if (apps != null) allApps.addAll(apps);
        subtitle.setText("Botão " + (slot + 1) + " da capa · hoje: "
                + currentLabel + " — toque num app para trocar");
        search.setText("");
        applyFilter("");
        open = true;
        setVisibility(VISIBLE);
        bringToFront();
    }

    public void close() {
        if (!open) return;
        open = false;
        hideKeyboard();
        setVisibility(GONE);
        if (listener != null) listener.onEditorClosed();
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager)
                    activity.getSystemService(Activity.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(getWindowToken(), 0);
            }
            search.clearFocus();
        } catch (Exception ignored) {}
    }

    // ---------- Busca ----------

    private void applyFilter(String query) {
        String needle = normalize(query.trim());
        List<ResolveInfo> filtered = new ArrayList<>();
        PackageManager pm = activity.getPackageManager();
        for (ResolveInfo info : allApps) {
            if (needle.isEmpty()
                    || normalize(info.loadLabel(pm).toString()).contains(needle)) {
                filtered.add(info);
            }
        }
        adapter.setApps(filtered);
        emptyText.setVisibility(filtered.isEmpty() ? VISIBLE : GONE);
    }

    /** Minúsculas sem acento, para a busca achar "Musica" e "Música". */
    private static String normalize(String text) {
        String lower = text.toLowerCase(Locale.US);
        String decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{Mn}+", "");
    }

    // ---------- Lista de apps ----------

    private class EditorAdapter extends BaseAdapter {
        private List<ResolveInfo> apps = new ArrayList<>();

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
                cell = new LinearLayout(activity);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(10), dp(16), dp(10), dp(14));
                cell.setMinimumHeight(dp(116));

                StateListDrawable states = new StateListDrawable();
                states.addState(new int[]{android.R.attr.state_pressed},
                        cardBackground(Color.parseColor("#2A0208"), ACCENT_BRIGHT));
                states.addState(new int[]{}, cardBackground(CARD, BORDER));
                cell.setBackground(states);

                icon = new ImageView(activity);
                cell.addView(icon, new LinearLayout.LayoutParams(dp(54), dp(54)));

                label = new TextView(activity);
                label.setTextColor(TEXT);
                label.setTextSize(sp(14));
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
            icon.setImageDrawable(info.loadIcon(activity.getPackageManager()));
            label.setText(info.loadLabel(activity.getPackageManager()));
            return cell;
        }
    }
}
