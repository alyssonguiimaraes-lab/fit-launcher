package br.com.alysson.fitlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/**
 * Tela de iniciação separada do Fit Launcher.
 *
 * Fundo preto sólido e opaco: nada da capa aparece atrás durante a
 * iniciação. O ícone do app (FIT com tentáculos) fica centralizado na
 * parte superior e o nome FITLAUNCHER embaixo dele, com "INICIANDO" e
 * uma barra de carregamento discreta. Sem gosma nem outros elementos
 * competindo, como pedido pelo Alysson depois do teste no LDPlayer.
 *
 * Aparece só na abertura do processo (cold start, ex.: ao ligar a
 * multimídia com o Fit Launcher como tela inicial padrão), dura cerca
 * de 2 segundos e sai para a tela principal. Toque na tela pula direto
 * para a home. Não pede permissão nenhuma e não segura GPS/OBD2: a
 * MainActivity inicializa tudo por baixo dela.
 */
public class SplashView extends View {

    public interface Listener {
        void onSplashFinished();
    }

    private static final long DURATION_MS = 2100L;
    private static final long CONTENT_FADE_MS = 180L;

    private static final int ACCENT = Color.parseColor("#C8102E");
    private static final int ACCENT_BRIGHT = Color.parseColor("#FF2A44");
    private static final int TEXT = Color.parseColor("#F2F2F2");
    private static final int MUTED = Color.parseColor("#B9B9B9");

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(
            Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Bitmap icon;

    private Listener listener;
    private long startAt = 0L;
    private boolean finished = false;

    private final Runnable finishRunnable = new Runnable() {
        @Override public void run() {
            finish();
        }
    };

    public SplashView(Context context) {
        super(context);
        // Fundo preto opaco desde o primeiro frame: a capa nunca vaza.
        setBackgroundColor(Color.BLACK);
        setAlpha(1f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        icon = BitmapFactory.decodeResource(getResources(),
                R.drawable.fit_icon_splash);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Começa a animação e agenda a saída automática. */
    public void start() {
        if (startAt != 0L) return;
        startAt = SystemClock.uptimeMillis();
        handler.postDelayed(finishRunnable, DURATION_MS);
        postInvalidateOnAnimation();
    }

    /** Encerra a splash agora (toque, voltar ou fim do tempo). */
    public void finish() {
        if (finished) return;
        finished = true;
        handler.removeCallbacks(finishRunnable);
        if (listener != null) listener.onSplashFinished();
    }

    /** Cancela timers sem avisar o listener (activity destruída). */
    public void cancel() {
        finished = true;
        handler.removeCallbacks(finishRunnable);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(finishRunnable);
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            finish();
            return true;
        }
        return true; // consome tudo: nada vaza para a capa durante a splash
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    /** Suavização simples (ease-out cúbico). */
    private static float easeOut(float v) {
        float t = clamp01(v);
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (startAt == 0L) startAt = SystemClock.uptimeMillis();
        long elapsed = SystemClock.uptimeMillis() - startAt;
        float progress = clamp01(elapsed / (float) DURATION_MS);

        // Preto sólido e opaco em todos os frames. A saída apaga só o
        // conteúdo sobre o preto — a view nunca fica translúcida, então
        // a capa não aparece por trás durante a iniciação.
        canvas.drawColor(Color.BLACK);

        float appear = easeOut(elapsed / 650f);
        long remaining = DURATION_MS - elapsed;
        float contentAlpha = appear;
        if (remaining < CONTENT_FADE_MS) {
            contentAlpha = Math.min(contentAlpha,
                    clamp01(remaining / (float) CONTENT_FADE_MS));
        }

        drawIcon(canvas, w, h, appear, contentAlpha);
        drawTitle(canvas, w, h, elapsed, contentAlpha);
        drawLoading(canvas, w, h, progress, elapsed, contentAlpha);

        if (!finished && elapsed < DURATION_MS) {
            postInvalidateOnAnimation();
        }
    }

    /** Ícone do app centralizado na parte superior, tamanho generoso. */
    private void drawIcon(Canvas canvas, float w, float h,
                          float appear, float contentAlpha) {
        if (icon == null || contentAlpha <= 0f) return;
        float size = Math.min(h * 0.42f, w * 0.34f);
        float scale = 0.94f + 0.06f * appear;
        float drawn = size * scale;
        float left = w * 0.5f - drawn / 2f;
        float top = h * 0.12f + (size - drawn) / 2f;
        bitmapPaint.setAlpha((int) (255 * contentAlpha));
        canvas.drawBitmap(icon, null,
                new RectF(left, top, left + drawn, top + drawn), bitmapPaint);
        bitmapPaint.setAlpha(255);
    }

    /** Nome FITLAUNCHER embaixo do ícone. */
    private void drawTitle(Canvas canvas, float w, float h,
                           long elapsed, float contentAlpha) {
        if (contentAlpha <= 0f) return;
        float iconSize = Math.min(h * 0.42f, w * 0.34f);
        float iconBottom = h * 0.12f + iconSize;

        String fit = "FIT";
        String launcher = "LAUNCHER";
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setLetterSpacing(0.04f);
        float textSize = h * 0.115f;
        textPaint.setTextSize(textSize);
        float total = textPaint.measureText(fit) + textPaint.measureText(launcher);
        float maxWidth = w * 0.72f;
        if (total > maxWidth) {
            textSize = textSize * maxWidth / total;
            textPaint.setTextSize(textSize);
            total = textPaint.measureText(fit) + textPaint.measureText(launcher);
        }
        float fitWidth = textPaint.measureText(fit);
        float baseline = iconBottom + h * 0.155f;
        float startX = w * 0.5f - total / 2f;
        int alpha = (int) (255 * contentAlpha);

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(ACCENT_BRIGHT);
        textPaint.setAlpha(alpha);
        canvas.drawText(fit, startX, baseline, textPaint);
        textPaint.setColor(TEXT);
        textPaint.setAlpha(alpha);
        canvas.drawText(launcher, startX + fitWidth, baseline, textPaint);
        textPaint.setAlpha(255);

        // Subtítulo discreto sob o nome
        float subAppear = easeOut((elapsed - 350) / 450f);
        float subAlpha = Math.min(subAppear, contentAlpha);
        if (subAlpha > 0f) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setLetterSpacing(0.30f);
            textPaint.setTextSize(Math.max(dp(12), h * 0.032f));
            textPaint.setColor(MUTED);
            textPaint.setAlpha((int) (255 * subAlpha));
            canvas.drawText("INICIANDO", w * 0.5f,
                    baseline + h * 0.062f, textPaint);
            textPaint.setAlpha(255);
            textPaint.setLetterSpacing(0f);
        }
    }

    private void drawLoading(Canvas canvas, float w, float h,
                             float progress, long elapsed, float contentAlpha) {
        if (contentAlpha <= 0f) return;
        float barW = Math.min(w * 0.26f, dp(300));
        float barH = Math.max(dp(3), h * 0.007f);
        float left = w * 0.5f - barW / 2f;
        float top = h * 0.855f;
        int alpha = (int) (255 * contentAlpha);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb((int) (70 * contentAlpha), 255, 255, 255));
        canvas.drawRoundRect(new RectF(left, top, left + barW, top + barH),
                barH / 2f, barH / 2f, paint);

        float fill = barW * easeOut(progress);
        if (fill > 0) {
            paint.setShader(new LinearGradient(left, 0, left + barW, 0,
                    ACCENT, ACCENT_BRIGHT, Shader.TileMode.CLAMP));
            paint.setAlpha(alpha);
            canvas.drawRoundRect(new RectF(left, top, left + fill, top + barH),
                    barH / 2f, barH / 2f, paint);
            paint.setShader(null);
            paint.setAlpha(255);
        }

        // Dica discreta depois de ~0,9 s
        float hintAppear = easeOut((elapsed - 900) / 500f);
        float hintAlpha = Math.min(hintAppear, contentAlpha);
        if (hintAlpha > 0f) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setLetterSpacing(0.08f);
            textPaint.setTextSize(Math.max(dp(11), h * 0.026f));
            textPaint.setColor(MUTED);
            textPaint.setAlpha((int) (170 * hintAlpha));
            canvas.drawText("toque para entrar", w * 0.5f,
                    top + barH + dp(24), textPaint);
            textPaint.setAlpha(255);
            textPaint.setLetterSpacing(0f);
        }
    }
}
