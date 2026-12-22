package br.com.alysson.fitlauncher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v6.4: mini janela do YouTube no canto inferior direito da capa,
 * depois dos botões de mídia. Tocar no botão abre a janela grande
 * com a busca do YouTube (site móvel, sem conta); ao tocar num
 * vídeo, ele passa a rodar no player incorporado e a janela
 * encolhe para o cantinho, com a capa viva em volta.
 *
 * Limites honestos: saiu da capa, o vídeo para (regra do YouTube);
 * sem conta, playlists nem histórico; alguns vídeos bloqueiam a
 * incorporação e não tocam fora do YouTube.
 */
class MiniYoutubeView extends FrameLayout {

    private final WebView webView;
    private final LinearLayout bar;
    private final LinearLayout miniBar;
    private final TextView openButton;
    private boolean expanded = false;
    private boolean playing = false;
    private int smallW, smallH, bigW, bigH;

    MiniYoutubeView(Context context) {
        super(context);
        setBackgroundColor(Color.TRANSPARENT);

        openButton = new TextView(context);
        openButton.setText("▶  YouTube");
        openButton.setTextColor(Color.WHITE);
        openButton.setTextSize(15f);
        openButton.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(220, 20, 3, 6));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(2), Color.parseColor("#C8102E"));
        openButton.setBackground(bg);
        openButton.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { expand(); }
        });
        addView(openButton, new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        webView = buildWebView(context);
        webView.setVisibility(GONE);
        // O WebView nasce no tamanho grande e nunca muda de tamanho:
        // encolher é só escala visual (transform), porque redimensionar
        // o player incorporado faz o YouTube pausar o áudio.
        LayoutParams webLp = new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        webLp.gravity = Gravity.BOTTOM | Gravity.END;
        addView(webView, webLp);
        setClipChildren(true);
        setClipToPadding(true);

        bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Color.argb(235, 10, 10, 10));
        bar.setVisibility(GONE);
        TextView title = new TextView(context);
        title.setText("  YouTube");
        title.setTextColor(Color.WHITE);
        title.setTextSize(15f);
        bar.addView(title, new LinearLayout.LayoutParams(
                0, LayoutParams.MATCH_PARENT, 1f));
        bar.addView(barButton("⛶", new OnClickListener() {
            @Override public void onClick(View v) {
                if (expanded) shrink(); else expand();
            }
        }));
        bar.addView(barButton("✕", new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        }));
        addView(bar, new LayoutParams(
                LayoutParams.MATCH_PARENT, dp(40)));

        // Botões da janela minimizada: expandir e fechar, sempre
        // visíveis sobre o vídeo no cantinho.
        miniBar = new LinearLayout(context);
        miniBar.setOrientation(LinearLayout.HORIZONTAL);
        miniBar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        miniBar.setVisibility(GONE);
        miniBar.addView(barButton("⛶", new OnClickListener() {
            @Override public void onClick(View v) { expand(); }
        }));
        miniBar.addView(barButton("✕", new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        }));
        LayoutParams miniLp = new LayoutParams(dp(112), dp(40));
        miniLp.gravity = Gravity.TOP | Gravity.END;
        addView(miniBar, miniLp);
    }

    void setSizes(int smallW, int smallH, int bigW, int bigH) {
        this.smallW = smallW;
        this.smallH = smallH;
        this.bigW = bigW;
        this.bigH = bigH;
        LayoutParams webLp = (LayoutParams) webView.getLayoutParams();
        webLp.width = bigW;
        webLp.height = bigH - dp(40);
        webView.setLayoutParams(webLp);
        applySize();
    }

    private Button barButton(String text, OnClickListener listener) {
        Button button = new Button(getContext());
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setOnClickListener(listener);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                dp(56), LayoutParams.MATCH_PARENT));
        return button;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private WebView buildWebView(Context context) {
        WebView view = new WebView(context);
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        view.setWebChromeClient(new WebChromeClient());
        view.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v,
                                                    WebResourceRequest request) {
                return handleUrl(request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return handleUrl(url);
            }

            @Override
            public void doUpdateVisitedHistory(WebView v, String url,
                                               boolean isReload) {
                // A busca do YouTube navega sem recarregar a página;
                // sem isto, o launcher não sabe que há vídeo tocando
                // e o play da capa abre o Spotify por cima.
                if (url != null && (url.contains("/embed/")
                        || url.contains("watch?v="))) {
                    playing = true;
                }
            }
        });
        return view;
    }

    /** Vídeo escolhido na busca vira player incorporado no cantinho. */
    private boolean handleUrl(String url) {
        if (url == null) return false;
        Matcher matcher = Pattern.compile(
                "(?:watch\\?v=|youtu\\.be/|shorts/)([A-Za-z0-9_-]{6,})")
                .matcher(url);
        if (matcher.find() && !url.contains("/embed/")) {
            playing = true;
            webView.loadUrl("https://www.youtube.com/embed/"
                    + matcher.group(1) + "?autoplay=1&playsinline=1");
            shrink();
            return true;
        }
        return false;
    }

    void expand() {
        expanded = true;
        openButton.setVisibility(GONE);
        webView.setVisibility(VISIBLE);
        bar.setVisibility(VISIBLE);
        String current = webView.getUrl();
        if (!playing && (current == null || current.isEmpty()
                || "about:blank".equals(current))) {
            webView.loadUrl("https://m.youtube.com");
        }
        applySize();
    }

    void shrink() {
        expanded = false;
        applySize();
    }

    void close() {
        playing = false;
        expanded = false;
        webView.stopLoading();
        webView.loadUrl("about:blank");
        webView.clearHistory();
        webView.setVisibility(GONE);
        bar.setVisibility(GONE);
        miniBar.setVisibility(GONE);
        openButton.setVisibility(VISIBLE);
        applySize();
    }

    boolean isExpanded() {
        return expanded;
    }

    boolean isPlayingVideo() {
        return playing && webView.getVisibility() == VISIBLE;
    }

    /** Play/pause do vídeo pelo botão de mídia da capa. */
    void togglePlayPause() {
        if (!playing) return;
        webView.evaluateJavascript(
                "(function(){var v=document.querySelector('video');"
                        + "if(!v)return 'sem-video';"
                        + "if(v.paused){v.play();return 'tocando';}"
                        + "v.pause();return 'pausado';})()",
                null);
    }

    private void applySize() {
        LayoutParams lp = (LayoutParams) getLayoutParams();
        if (lp == null) return;
        lp.width = expanded ? bigW : smallW;
        lp.height = expanded ? bigH : smallH;
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.rightMargin = dp(10);
        lp.bottomMargin = dp(10);
        setLayoutParams(lp);
        // Encolher sem redimensionar o player: escala a partir do
        // canto inferior direito, o áudio segue tocando.
        if (bigW > 0) {
            webView.setPivotX(bigW);
            webView.setPivotY(bigH - dp(40));
            webView.setScaleX(expanded ? 1f : (float) smallW / bigW);
            webView.setScaleY(expanded ? 1f
                    : (float) smallH / Math.max(1, bigH - dp(40)));
        }
        bar.setVisibility(expanded ? VISIBLE : GONE);
        miniBar.setVisibility(!expanded
                && webView.getVisibility() == VISIBLE ? VISIBLE : GONE);
    }

    private int dp(float value) {
        return Math.round(value
                * getResources().getDisplayMetrics().density);
    }
}
