package br.com.alysson.fitlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Tela inicial "capa" do Fit Launcher — interface desenhada em Canvas
 * com render próprio do Honda Fit preto realista no centro.
 *
 * Fundo preto/vermelho escuro com gosma orgânica escorrendo do topo,
 * Fit preto realista grande no centro com faróis acesos e piso reflexivo,
 * medidores circulares nos cantos,
 * painéis inclinados de velocidade (esquerda) e consumo (direita),
 * atalhos inclinados e barra de música embaixo.
 *
 * Sem dado real (OBD2 desconectado), os medidores mostram "--".
 * Nada aqui inventa número.
 *
 * v5.6 — painel rápido: deslizar de cima para baixo a partir da
 * borda superior (indicador discreto no topo) abre Wi-Fi, Bluetooth,
 * brilho e volume sobre a capa. O centro segue com o carro realista.
 *
 * v5.7 — atalhos editáveis: toque longo num botão da fileira abre o
 * editor para trocar o app daquele botão (ícone + nome do app
 * escolhido, escolha salva). O botão de grade segue fixo.
 *
 * v6.0 — música de verdade: com o acesso a notificações concedido,
 * a barra mostra título, artista e capa do álbum da faixa atual
 * (sessão de mídia real). Toque longo na barra abre o fluxo de
 * concessão quando ele ainda falta.
 */
public class CapaView extends View {

    public interface Listener {
        void onShortcut(int index);   // 0..4 apps, 5 = grade de apps
        void onShortcutLongPress(int index); // 0..4: editar o atalho
        void onMusic(int action);     // 0 anterior, 1 play/pause, 2 próxima
        void onMusicLongPress();      // segurar na barra: acesso à música
        void onObdTap();
    }

    public static final String[] SHORTCUTS = {
            "Waze", "Google Maps", "Spotify", "YouTube Music", "Android Auto", "Apps"
    };

    static int ACCENT = Color.parseColor("#C8102E");
    static int ACCENT_BRIGHT = Color.parseColor("#FF2A44");
    public boolean showGauges = true;
    public boolean showSlime = true;
    public boolean showCar = true;
    public boolean showWeather = true;
    public boolean showSpeed = true;
    public String greeting = "";
    private static final int TEXT = Color.parseColor("#F2F2F2");
    private static final int MUTED = Color.parseColor("#B8A9AC");
    private static final int DARK_RED = Color.parseColor("#2A0208");

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap carBitmap;
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Listener listener;

    // Estado exibido (preenchido pela MainActivity)
    public String clockText = "--:--";
    public String dateText = "";
    public int speedKmh = -1;              // -1 = sem sinal
    public String speedSource = "";        // "GPS" ou "OBD2"
    public int rpm = -1;
    public float consumptionKml = Float.NaN;
    public float tripAverageKml = Float.NaN;
    public int coolantC = Integer.MIN_VALUE;
    public int intakeC = Integer.MIN_VALUE;
    public int loadPct = -1;
    public float voltage = Float.NaN;
    public String obdStatus = "OBD2: desconectado";
    public boolean obdConnected = false;
    public String musicTitle = "Música";
    public String musicStatus = "Toque em ▶ para controlar o app de música";
    public boolean musicPlaying = false;
    // v6.0: faixa real da sessão de mídia (null/false = sem faixa
    // visível; a barra volta ao texto de convite, sem inventar nome)
    public Bitmap musicArt = null;       // capa do álbum, se houver
    public float musicProgress = -1f;    // 0..1, -1 = sem posição
    public boolean musicHasTrack = false;
    // v6.2: aviso de notificação do iPhone (ANCS), some sozinho
    public String weatherText = "";
    public String iphoneNotice = "";
    public long iphoneNoticeUntil = 0L;

    // Atalhos editáveis (preenchidos pela MainActivity): nome e ícone
    // do app de cada botão 0..4. Ícone null = app não instalado,
    // mostra só o nome.
    public final String[] shortcutLabels = {
            "Waze", "Google Maps", "Spotify", "YouTube Music", "Android Auto"
    };
    public final Drawable[] shortcutIcons = new Drawable[5];

    // Áreas de toque recalculadas a cada desenho
    private final List<RectF> shortcutRects = new ArrayList<>();
    private final RectF[] musicRects = new RectF[]{new RectF(), new RectF(), new RectF()};
    private final RectF obdRect = new RectF();
    private final RectF musicBarRect = new RectF();

    // Gosma determinística (mesma forma a cada abertura)
    private static class Tentacle {
        float x;       // posição horizontal relativa (0..1)
        float length;  // comprimento relativo à altura
        float width;   // largura relativa à largura
        float sway;    // desvio lateral da ponta
    }
    private final List<Tentacle> tentacles = new ArrayList<>();

    public CapaView(Context context) {
        super(context);
        carBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.fit_capa);
        textPaint.setTextAlign(Paint.Align.CENTER);
        Random random = new Random(2006); // semente fixa: gosma estável
        // Mais densa e longa nos cantos, esparsa no centro (relógio livre)
        for (int i = 0; i < 26; i++) {
            Tentacle t = new Tentacle();
            float side = random.nextFloat();
            if (side < 0.42f) {
                t.x = random.nextFloat() * 0.30f;            // canto esquerdo
            } else if (side < 0.84f) {
                t.x = 0.70f + random.nextFloat() * 0.30f;    // canto direito
            } else {
                t.x = 0.34f + random.nextFloat() * 0.32f;    // centro, curta
            }
            float edgeFactor = Math.abs(t.x - 0.5f) * 2f;   // 0 centro, 1 borda
            t.length = 0.06f + random.nextFloat() * 0.10f + edgeFactor * 0.22f;
            t.width = 0.006f + random.nextFloat() * 0.016f + edgeFactor * 0.008f;
            t.sway = (random.nextFloat() - 0.5f) * 0.05f;
            tentacles.add(t);
        }
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float u = Math.min(w, h) / 100f; // unidade base responsiva

        drawBackground(canvas, w, h);
        if (showCar) drawCarImage(canvas, w, h, u);
        if (showSlime) drawSlime(canvas, w, h);
        drawQuickPanelHandle(canvas, w, h, u);
        drawTopBar(canvas, w, h, u);
        if (showGauges) drawGauges(canvas, w, h, u);
        if (showSpeed) drawSpeedPanel(canvas, w, h, u);
        drawConsumptionPanel(canvas, w, h, u);
        drawShortcuts(canvas, w, h, u);
        drawMusicBar(canvas, w, h, u);
        drawIphoneNotice(canvas, w, h, u);

    }

    // ---------- Fundo e gosma ----------

    private void drawBackground(Canvas canvas, float w, float h) {
        paint.setShader(new LinearGradient(0, 0, 0, h,
                Color.parseColor("#0A0103"), Color.parseColor("#1C0207"),
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        // Brilho vermelho difuso atrás do carro
        paint.setShader(new RadialGradient(w * 0.5f, h * 0.58f, w * 0.42f,
                Color.argb(90, 200, 16, 46), Color.TRANSPARENT,
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private void drawSlime(Canvas canvas, float w, float h) {
        for (Tentacle t : tentacles) {
            float cx = t.x * w;
            float len = t.length * h;
            // Nas faixas dos medidores (cantos), a gosma para acima deles:
            // nada de gota sobre MOTOR/BATERIA/ADMISSÃO/CARGA nem nos rótulos.
            if (t.x < 0.205f || t.x > 0.795f) {
                len = Math.min(len, h * 0.085f);
            }
            float halfW = Math.max(dp(3), t.width * w);
            float tipX = cx + t.sway * w;
            Path path = new Path();
            path.moveTo(cx - halfW, -dp(4));
            path.cubicTo(cx - halfW, len * 0.45f,
                    tipX - halfW * 0.55f, len * 0.72f,
                    tipX, len);
            path.cubicTo(tipX + halfW * 0.55f, len * 0.72f,
                    cx + halfW, len * 0.45f,
                    cx + halfW, -dp(4));
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(cx - halfW, 0, cx + halfW, 0,
                    new int[]{Color.parseColor("#120106"),
                            Color.parseColor("#4D0210"),
                            Color.parseColor("#120106")},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawPath(path, paint);
            paint.setShader(null);
            // Gota na ponta (fora das faixas dos medidores)
            if (t.x >= 0.205f && t.x <= 0.795f) {
                paint.setColor(Color.parseColor("#5E0313"));
                canvas.drawCircle(tipX, len + halfW * 0.35f,
                        halfW * 0.52f, paint);
            }
            // Filete de brilho
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(1)));
            paint.setColor(Color.argb(140, 255, 70, 90));
            Path shine = new Path();
            shine.moveTo(cx - halfW * 0.35f, dp(2));
            shine.cubicTo(cx - halfW * 0.35f, len * 0.4f,
                    tipX - halfW * 0.25f, len * 0.7f,
                    tipX - halfW * 0.1f, len * 0.92f);
            canvas.drawPath(shine, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    // ---------- Carro realista (render próprio embutido) ----------

    /**
     * Honda Fit preto realista, três-quartos de frente, como na referência
     * do Alysson: imagem grande no centro, bordas fundidas ao fundo com
     * máscara em gradiente (laterais, topo e base), piso reflexivo da
     * própria imagem conversando com o vermelho escuro da capa.
     * Velocidade e consumo ficam por cima das bordas, sem esconder o carro.
     */
    private void drawCarImage(Canvas canvas, float w, float h, float u) {
        // Brilho vermelho difuso atrás/abaixo do carro
        float glowCy = h * 0.66f;
        paint.setShader(new RadialGradient(w * 0.5f, glowCy, w * 0.40f,
                Color.argb(110, 200, 16, 46), Color.TRANSPARENT,
                Shader.TileMode.CLAMP));
        canvas.save();
        canvas.scale(1f, 0.30f, w * 0.5f, glowCy);
        canvas.drawCircle(w * 0.5f, glowCy, w * 0.40f, paint);
        canvas.restore();
        paint.setShader(null);
        if (carBitmap == null) return;

        // Recorte da imagem focado no carro (descarta preto vazio das bordas)
        int bw = carBitmap.getWidth();
        int bh = carBitmap.getHeight();
        Rect src = new Rect((int) (bw * 0.055f), (int) (bh * 0.10f),
                (int) (bw * 0.945f), (int) (bh * 0.94f));
        float aspect = src.width() / (float) src.height();
        float destW = w * 0.71f;
        float destH = destW / aspect;
        float maxH = h * 0.60f;
        if (destH > maxH) {
            destH = maxH;
            destW = destH * aspect;
        }
        float left = (w - destW) / 2f;
        float bottom = h * 0.76f;
        RectF dest = new RectF(left, bottom - destH, left + destW, bottom);

        int layer = canvas.saveLayer(dest, null);
        canvas.drawBitmap(carBitmap, src, dest, bitmapPaint);
        // Máscara horizontal: some nas laterais
        Paint mask = new Paint();
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        mask.setShader(new LinearGradient(dest.left, 0, dest.right, 0,
                new int[]{Color.TRANSPARENT, Color.BLACK, Color.BLACK,
                        Color.TRANSPARENT},
                new float[]{0f, 0.13f, 0.87f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(dest, mask);
        // Máscara vertical: some no topo e dissolve o piso na base
        mask.setShader(new LinearGradient(0, dest.top, 0, dest.bottom,
                new int[]{Color.TRANSPARENT, Color.BLACK, Color.BLACK,
                        Color.TRANSPARENT},
                new float[]{0f, 0.20f, 0.80f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(dest, mask);
        canvas.restoreToCount(layer);
    }

    /**
     * Indicador discreto do painel rápido: linhazinha e seta no topo
     * central, acima do relógio. Deslizar de cima para baixo a partir
     * da borda superior abre Wi-Fi, Bluetooth, brilho e volume.
     */
    private void drawQuickPanelHandle(Canvas canvas, float w, float h, float u) {
        float cx = w * 0.5f;
        float lineW = u * 13f;
        float lineY = u * 1.15f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(dp(2), u * 0.55f));
        paint.setColor(Color.argb(165, 255, 42, 68));
        canvas.drawLine(cx - lineW / 2f, lineY, cx + lineW / 2f, lineY, paint);
        // Seta pequena apontando para baixo
        float ay = lineY + u * 0.85f;
        float aw = u * 1.7f;
        paint.setStrokeWidth(Math.max(dp(1.5f), u * 0.42f));
        paint.setColor(Color.argb(190, 242, 242, 242));
        canvas.drawLine(cx - aw, ay, cx, ay + aw * 0.72f, paint);
        canvas.drawLine(cx, ay + aw * 0.72f, cx + aw, ay, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    // ---------- Topo: relógio e OBD2 ----------

    private void drawTopBar(Canvas canvas, float w, float h, float u) {
        // Relógio e data no centro
        textPaint.setColor(TEXT);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(u * 9.5f);
        canvas.drawText(clockText, w * 0.5f, h * 0.115f, textPaint);
        textPaint.setColor(MUTED);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(u * 3.4f);
        canvas.drawText(dateText, w * 0.5f, h * 0.155f, textPaint);
        if (greeting != null && !greeting.isEmpty()) {
            textPaint.setColor(ACCENT_BRIGHT);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(u * 3.2f);
            canvas.drawText(greeting, w * 0.5f, h * 0.195f, textPaint);
        }

        // Clima no canto superior esquerdo, antes do relógio:
        // temperatura grande e, embaixo, cidade + condição.
        if (showWeather && weatherText != null && !weatherText.isEmpty()) {
            String temp = weatherText;
            String detail = "";
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("^(.*?)\\s+(-?[0-9]+°C)\\s*(.*)$")
                    .matcher(weatherText);
            if (m.matches()) {
                temp = m.group(2);
                detail = (m.group(1) + "  " + m.group(3)).trim();
            }
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(TEXT);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(u * 7.5f);
            canvas.drawText(temp, u * 4f, h * 0.105f, textPaint);
            if (!detail.isEmpty()) {
                textPaint.setColor(MUTED);
                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(u * 3.4f);
                canvas.drawText(fitText(detail, w * 0.30f),
                        u * 4f, h * 0.155f, textPaint);
            }
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        // Pílula OBD2 (canto superior direito, tocável). A largura nasce do
        // texto medido e a borda direita respeita uma margem segura, para
        // "OBD2: desconectado" nunca encostar ou cortar na tela.
        float edge = u * 3.5f;
        float pillH = u * 7.5f;
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(u * 3f);
        float maxPillW = Math.min(w * 0.34f, u * 52f);
        float textMaxW = maxPillW - u * 11.5f;
        while (textPaint.measureText(obdStatus) > textMaxW
                && textPaint.getTextSize() > u * 2.1f) {
            textPaint.setTextSize(textPaint.getTextSize() - u * 0.1f);
        }
        String pillText = fitText(obdStatus, textMaxW);
        float pillW = u * 11.5f + textPaint.measureText(pillText);
        obdRect.set(w - edge - pillW, u * 2.5f, w - edge, u * 2.5f + pillH);
        drawPill(canvas, obdRect, obdConnected);
        paint.setColor(obdConnected ? Color.parseColor("#2ECC71") : ACCENT_BRIGHT);
        canvas.drawCircle(obdRect.left + u * 4f, obdRect.centerY(), u * 1.4f, paint);
        textPaint.setColor(TEXT);
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(pillText, obdRect.left + u * 7.5f,
                obdRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f,
                textPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    private void drawPill(Canvas canvas, RectF rect, boolean highlight) {
        paint.setColor(Color.argb(190, 16, 3, 6));
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, dp(1)));
        paint.setColor(highlight ? Color.parseColor("#2ECC71") : ACCENT);
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    // ---------- Medidores circulares ----------

    private void drawGauges(Canvas canvas, float w, float h, float u) {
        float r = u * 6.2f;
        float y = h * 0.245f;
        drawGauge(canvas, u * 10f, y, r,
                coolantC == Integer.MIN_VALUE ? "--" : String.valueOf(coolantC),
                "MOTOR °C", coolantC == Integer.MIN_VALUE ? -1
                        : clamp01((coolantC - 40) / 80f));
        drawGauge(canvas, u * 24f, y, r,
                Float.isNaN(voltage) ? "--"
                        : String.format(Locale.US, "%.1f", voltage),
                "BATERIA V", Float.isNaN(voltage) ? -1
                        : clamp01((voltage - 11f) / 4f));
        drawGauge(canvas, w - u * 24f, y, r,
                intakeC == Integer.MIN_VALUE ? "--" : String.valueOf(intakeC),
                "ADMISSÃO °C", intakeC == Integer.MIN_VALUE ? -1
                        : clamp01(intakeC / 60f));
        drawGauge(canvas, w - u * 10f, y, r,
                loadPct < 0 ? "--" : String.valueOf(loadPct),
                "CARGA %", loadPct < 0 ? -1 : clamp01(loadPct / 100f));
    }

    /** Corta o texto com "…" para caber na largura dada (fonte atual). */
    private String fitText(String text, float maxWidth) {
        if (text == null) return "";
        if (textPaint.measureText(text) <= maxWidth) return text;
        String result = text;
        while (result.length() > 1
                && textPaint.measureText(result + "…") > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "…";
    }

    private float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private void drawGauge(Canvas canvas, float cx, float cy, float r,
                           String value, String label, float fraction) {
        paint.setColor(Color.argb(175, 12, 2, 5));
        canvas.drawCircle(cx, cy, r, paint);
        RectF arc = new RectF(cx - r, cy - r, cx + r, cy + r);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(dp(2), r * 0.14f));
        paint.setColor(Color.parseColor("#331016"));
        canvas.drawArc(arc, 135f, 270f, false, paint);
        if (fraction >= 0) {
            paint.setColor(ACCENT_BRIGHT);
            canvas.drawArc(arc, 135f, 270f * fraction, false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        textPaint.setColor(TEXT);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(r * 0.52f);
        canvas.drawText(value, cx, cy + r * 0.18f, textPaint);
        textPaint.setColor(MUTED);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(r * 0.24f);
        canvas.drawText(label, cx, cy + r * 1.45f, textPaint);
    }

    // ---------- Painéis inclinados ----------

    private Path slantedPanel(float left, float top, float right, float bottom,
                              float slant) {
        Path path = new Path();
        path.moveTo(left + slant, top);
        path.lineTo(right, top);
        path.lineTo(right - slant, bottom);
        path.lineTo(left, bottom);
        path.close();
        return path;
    }

    private void drawSpeedPanel(Canvas canvas, float w, float h, float u) {
        float left = u * 3.5f;
        float top = h * 0.36f;
        float right = w * 0.235f;
        float bottom = h * 0.665f;
        float slant = u * 4f;
        Path panel = slantedPanel(left, top, right, bottom, slant);
        paint.setShader(new LinearGradient(left, 0, right, 0,
                Color.argb(215, 20, 2, 6), Color.argb(40, 20, 2, 6),
                Shader.TileMode.CLAMP));
        canvas.drawPath(panel, paint);
        paint.setShader(null);
        // Borda externa vermelha com brilho
        paint.setColor(ACCENT_BRIGHT);
        canvas.drawRect(left, top, left + Math.max(dp(2), u * 0.7f), bottom, paint);

        float tx = left + u * 5f;
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(MUTED);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(u * 3f);
        canvas.drawText("VELOCIDADE", tx, top + u * 6f, textPaint);

        float baseline = top + u * 22f;
        float skewShift = 0.12f * baseline;
        String speed = speedKmh < 0 ? "--" : String.valueOf(speedKmh);
        // Número + unidade medidos e reduzidos juntos quando necessário,
        // para "180 KM/H" caber no painel sem encostar nas bordas.
        float valueSize = u * 17f;
        float unitSize = u * 4.2f;
        textPaint.setTextSize(valueSize);
        float speedWidth = textPaint.measureText(speed);
        textPaint.setTextSize(unitSize);
        float unitWidth = textPaint.measureText("KM/H");
        float visualLeft = tx + u * 4f - skewShift;
        float available = right - u * 4f - visualLeft;
        float needed = speedWidth + u * 1.5f + unitWidth;
        if (needed > available && needed > 0f) {
            float scale = available / needed;
            valueSize *= scale;
            unitSize *= scale;
            speedWidth *= scale;
            unitWidth *= scale;
        }
        canvas.save();
        canvas.skew(-0.12f, 0f);
        textPaint.setColor(TEXT);
        textPaint.setTextSize(valueSize);
        canvas.drawText(speed, tx + u * 4f, baseline, textPaint);
        textPaint.setColor(ACCENT_BRIGHT);
        textPaint.setTextSize(unitSize);
        canvas.drawText("KM/H", tx + u * 5.5f + speedWidth, baseline, textPaint);
        canvas.restore();

        // Barra de RPM em segmentos
        float barLeft = tx;
        float barTop = bottom - u * 9.5f;
        float barW = right - left - u * 11f;
        int segments = 18;
        float segW = barW / segments;
        float rpmFraction = rpm < 0 ? 0f : clamp01(rpm / 6500f);
        for (int i = 0; i < segments; i++) {
            boolean lit = rpm >= 0 && (i + 1) / (float) segments <= rpmFraction;
            paint.setColor(lit ? (i > segments - 4
                    ? ACCENT_BRIGHT : ACCENT) : Color.parseColor("#331016"));
            float x = barLeft + i * segW;
            Path seg = slantedPanel(x, barTop, x + segW * 0.72f,
                    barTop + u * 2.6f, u * 0.8f);
            canvas.drawPath(seg, paint);
        }
        textPaint.setColor(MUTED);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(u * 3f);
        String rpmText = rpm < 0 ? "RPM --" : rpm + " RPM";
        if (!speedSource.isEmpty()) rpmText += "  ·  " + speedSource;
        canvas.drawText(rpmText, tx, bottom - u * 2.5f, textPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    private void drawConsumptionPanel(Canvas canvas, float w, float h, float u) {
        float right = w - u * 3.5f;
        float top = h * 0.36f;
        float left = w * 0.765f;
        float bottom = h * 0.665f;
        float slant = u * 4f;
        Path panel = slantedPanel(left, top, right, bottom, slant);
        paint.setShader(new LinearGradient(right, 0, left, 0,
                Color.argb(215, 20, 2, 6), Color.argb(40, 20, 2, 6),
                Shader.TileMode.CLAMP));
        canvas.drawPath(panel, paint);
        paint.setShader(null);
        paint.setColor(ACCENT_BRIGHT);
        canvas.drawRect(right - Math.max(dp(2), u * 0.7f), top, right, bottom, paint);

        float tx = right - u * 5f;
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setColor(MUTED);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(u * 3f);
        canvas.drawText("CONSUMO EST.", tx, top + u * 6f, textPaint);

        boolean noConsumption = Float.isNaN(consumptionKml);
        String value = noConsumption ? "--"
                : String.format(Locale.US, "%.1f", consumptionKml).replace('.', ',');
        float baseline = top + u * 22f;
        float skewShift = 0.12f * baseline;
        // A borda visual direita é tx (margem interna do painel). Medimos a
        // unidade e compensamos o skew, para "KM/L" terminar exatamente
        // nessa margem — nunca na borda da tela.
        float valueSize = noConsumption ? u * 11f : u * 17f;
        float unitSize = u * 4.2f;
        textPaint.setTextSize(unitSize);
        float unitWidth = textPaint.measureText("KM/L");
        float valueWidth;
        if (noConsumption) {
            valueWidth = u * 9.8f; // dois tracinhos + respiro
        } else {
            textPaint.setTextSize(valueSize);
            valueWidth = textPaint.measureText(value);
        }
        float available = tx - (left + u * 4f);
        float needed = valueWidth + u * 1.5f + unitWidth;
        if (needed > available && needed > 0f) {
            float scale = available / needed;
            valueSize *= scale;
            unitSize *= scale;
            valueWidth *= scale;
            unitWidth *= scale;
        }
        float unitVisualLeft = tx - unitWidth;
        float valueVisualRight = unitVisualLeft - u * 1.5f;

        canvas.save();
        canvas.skew(-0.12f, 0f);
        textPaint.setColor(TEXT);
        textPaint.setTextSize(valueSize);
        if (noConsumption) {
            // Sem dado, dois tracinhos desenhados (limpos em qualquer fonte).
            paint.setColor(TEXT);
            float dashW = valueWidth * 0.43f;
            float dashH = Math.max(dp(2), u * 0.75f);
            float dashY = top + u * 18.2f;
            float dashRight = valueVisualRight + skewShift;
            canvas.drawRoundRect(new RectF(dashRight - dashW * 2f - u * 1.4f,
                            dashY, dashRight - dashW - u * 1.4f, dashY + dashH),
                    dashH / 2f, dashH / 2f, paint);
            canvas.drawRoundRect(new RectF(dashRight - dashW, dashY,
                            dashRight, dashY + dashH),
                    dashH / 2f, dashH / 2f, paint);
        } else {
            textPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(value, valueVisualRight + skewShift, baseline, textPaint);
        }
        textPaint.setColor(ACCENT_BRIGHT);
        textPaint.setTextSize(unitSize);
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("KM/L", unitVisualLeft + skewShift, baseline, textPaint);
        canvas.restore();

        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setColor(MUTED);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(u * 3f);
        String average = Float.isNaN(tripAverageKml)
                ? "Média da viagem --"
                : "Média da viagem " + String.format(Locale.US, "%.1f",
                        tripAverageKml).replace('.', ',') + " km/l";
        canvas.drawText(average, tx, bottom - u * 6f, textPaint);
        textPaint.setTextSize(u * 2.6f);
        canvas.drawText(obdConnected ? "estimativa via OBD2" : "conecte o OBD2",
                tx, bottom - u * 2.5f, textPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    // ---------- Atalhos e música ----------

    private void drawShortcuts(Canvas canvas, float w, float h, float u) {
        shortcutRects.clear();
        float top = h * 0.715f;
        float bottom = h * 0.815f;
        float margin = u * 4f;
        float gap = u * 1.6f;
        float totalW = w - margin * 2f;
        float eachW = (totalW - gap * (SHORTCUTS.length - 1)) / SHORTCUTS.length;
        float slant = u * 3.2f;
        for (int i = 0; i < SHORTCUTS.length; i++) {
            float left = margin + i * (eachW + gap);
            float right = left + eachW;
            boolean grid = i == SHORTCUTS.length - 1;
            Path button = slantedPanel(left, top, right, bottom, slant);
            paint.setShader(new LinearGradient(0, top, 0, bottom,
                    grid ? ACCENT_BRIGHT : Color.parseColor("#7A0416"),
                    grid ? ACCENT : Color.parseColor("#2A0208"),
                    Shader.TileMode.CLAMP));
            canvas.drawPath(button, paint);
            paint.setShader(null);
            // Brilho superior
            paint.setColor(Color.argb(70, 255, 255, 255));
            Path gloss = slantedPanel(left + slant * 0.4f, top,
                    right - slant * 0.4f, top + (bottom - top) * 0.42f, slant * 0.6f);
            canvas.drawPath(gloss, paint);

            if (grid) {
                drawGridIcon(canvas, (left + right) / 2f, (top + bottom) / 2f, u * 2.6f);
            } else {
                // Ícone + nome do app do atalho, centralizados como um
                // conjunto. Nome longo encolhe a fonte e, se ainda não
                // couber, trunca com "…" — sem corte feio na borda.
                Drawable icon = shortcutIcons[i];
                float iconSize = icon != null ? u * 6.4f : 0f;
                float iconGap = icon != null ? u * 1.8f : 0f;
                float maxLabelW = eachW - u * 6f - iconSize - iconGap;
                textPaint.setColor(TEXT);
                textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                textPaint.setTextSize(u * 3.4f);
                String label = shortcutLabels[i].toUpperCase(Locale.US);
                while (textPaint.measureText(label) > maxLabelW
                        && textPaint.getTextSize() > u * 2f) {
                    textPaint.setTextSize(textPaint.getTextSize() - u * 0.2f);
                }
                label = fitText(label, maxLabelW);
                float labelW = textPaint.measureText(label);
                float groupW = iconSize + iconGap + labelW;
                float groupLeft = (left + right) / 2f - groupW / 2f;
                float centerY = (top + bottom) / 2f;
                if (icon != null) {
                    int iconLeft = Math.round(groupLeft);
                    int iconTop = Math.round(centerY - iconSize / 2f);
                    icon.setBounds(iconLeft, iconTop,
                            iconLeft + Math.round(iconSize),
                            iconTop + Math.round(iconSize));
                    icon.draw(canvas);
                }
                textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(label, groupLeft + iconSize + iconGap,
                        centerY - (textPaint.descent() + textPaint.ascent()) / 2f,
                        textPaint);
                textPaint.setTextAlign(Paint.Align.CENTER);
            }
            shortcutRects.add(new RectF(left, top, right, bottom));
        }
    }

    private void drawGridIcon(Canvas canvas, float cx, float cy, float cell) {
        paint.setColor(TEXT);
        float gap = cell * 0.45f;
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 2; col++) {
                float x = cx - cell - gap / 2f + col * (cell + gap);
                float y = cy - cell - gap / 2f + row * (cell + gap);
                canvas.drawRoundRect(new RectF(x, y, x + cell, y + cell),
                        cell * 0.25f, cell * 0.25f, paint);
            }
        }
    }

    /** Aviso do iPhone (ANCS) no topo, por alguns segundos. */
    private void drawIphoneNotice(Canvas canvas, float w, float h, float u) {
        if (iphoneNotice == null || iphoneNotice.isEmpty()) return;
        if (System.currentTimeMillis() > iphoneNoticeUntil) return;
        float boxW = w * 0.62f;
        float boxH = u * 11f;
        float left = (w - boxW) / 2f;
        float top = h * 0.16f;
        RectF box = new RectF(left, top, left + boxW, top + boxH);
        paint.setColor(Color.argb(235, 10, 10, 10));
        canvas.drawRoundRect(box, u * 3f, u * 3f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(u * 0.5f);
        paint.setColor(Color.parseColor("#C8102E"));
        canvas.drawRoundRect(box, u * 3f, u * 3f, paint);
        paint.setStyle(Paint.Style.FILL);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(u * 4.6f);
        textPaint.setFakeBoldText(true);
        canvas.drawText(fitText(iphoneNotice, boxW - u * 6f),
                w / 2f, top + boxH * 0.62f, textPaint);
        textPaint.setFakeBoldText(false);
    }

    private void drawMusicBar(Canvas canvas, float w, float h, float u) {
        float cy = h * 0.905f;
        float r = u * 5.2f;
        float playCx = w * 0.665f;
        float prevCx = playCx - u * 15f;
        float nextCx = playCx + u * 15f;

        // Área de texto à esquerda dos controles, sem passar por
        // baixo dos botões: capa do álbum (se houver) + título e
        // artista truncados com "…" quando não couberem.
        float textLeft = w * 0.04f;
        float textRight = prevCx - r - u * 3f;
        float artSize = 0f;
        if (musicHasTrack && musicArt != null && !musicArt.isRecycled()) {
            artSize = u * 11f;
            float artLeft = textLeft;
            float artTop = cy - artSize / 2f;
            RectF artRect = new RectF(artLeft, artTop,
                    artLeft + artSize, artTop + artSize);
            // Recorte quadrado central da capa, cantos arredondados
            int save = canvas.save();
            Path clip = new Path();
            clip.addRoundRect(artRect, u * 1.6f, u * 1.6f, Path.Direction.CW);
            canvas.clipPath(clip);
            int bw = musicArt.getWidth();
            int bh = musicArt.getHeight();
            int side = Math.min(bw, bh);
            Rect src = new Rect((bw - side) / 2, (bh - side) / 2,
                    (bw + side) / 2, (bh + side) / 2);
            canvas.drawBitmap(musicArt, src, artRect, bitmapPaint);
            canvas.restoreToCount(save);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(1)));
            paint.setColor(ACCENT);
            canvas.drawRoundRect(artRect, u * 1.6f, u * 1.6f, paint);
            paint.setStyle(Paint.Style.FILL);
            textLeft = artLeft + artSize + u * 2.4f;
        }
        float textW = Math.max(u * 20f, textRight - textLeft);
        float textCx = textLeft + textW / 2f;
        textPaint.setColor(TEXT);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(u * 3.8f);
        canvas.drawText(fitText(musicTitle, textW), textCx, cy - u * 0.6f, textPaint);
        textPaint.setColor(MUTED);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(u * 2.9f);
        canvas.drawText(fitText(musicStatus, textW), textCx, cy + u * 4f, textPaint);

        // Progresso da faixa, quando a sessão informa posição/duração
        if (musicHasTrack && musicProgress >= 0f) {
            float barLeft = textLeft + u * 2f;
            float barRight = textRight - u * 2f;
            float barY = cy + u * 6.4f;
            paint.setColor(Color.argb(70, 255, 255, 255));
            canvas.drawRoundRect(new RectF(barLeft, barY, barRight, barY + u * 0.7f),
                    u * 0.35f, u * 0.35f, paint);
            paint.setColor(ACCENT_BRIGHT);
            float fillRight = barLeft + (barRight - barLeft)
                    * Math.max(0f, Math.min(1f, musicProgress));
            canvas.drawRoundRect(new RectF(barLeft, barY, fillRight, barY + u * 0.7f),
                    u * 0.35f, u * 0.35f, paint);
        }

        drawMusicButton(canvas, prevCx, cy, r * 0.78f, 0);
        drawMusicButton(canvas, playCx, cy, r, 1);
        drawMusicButton(canvas, nextCx, cy, r * 0.78f, 2);
        musicRects[0].set(prevCx - r, cy - r, prevCx + r, cy + r);
        musicRects[1].set(playCx - r, cy - r, playCx + r, cy + r);
        musicRects[2].set(nextCx - r, cy - r, nextCx + r, cy + r);
        // Barra inteira (texto + controles) aceita toque longo para
        // o fluxo de acesso ao nome da música.
        musicBarRect.set(w * 0.02f, h * 0.835f, nextCx + r + u * 2f, h * 0.975f);
    }

    private void drawMusicButton(Canvas canvas, float cx, float cy, float r, int kind) {
        paint.setColor(kind == 1 ? ACCENT : Color.argb(190, 20, 3, 6));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, dp(1)));
        paint.setColor(ACCENT);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(TEXT);
        float s = r * 0.42f;
        if (kind == 1 && musicPlaying) {
            canvas.drawRect(cx - s * 0.75f, cy - s, cx - s * 0.15f, cy + s, paint);
            canvas.drawRect(cx + s * 0.15f, cy - s, cx + s * 0.75f, cy + s, paint);
        } else if (kind == 1) {
            Path play = new Path();
            play.moveTo(cx - s * 0.55f, cy - s);
            play.lineTo(cx + s * 0.95f, cy);
            play.lineTo(cx - s * 0.55f, cy + s);
            play.close();
            canvas.drawPath(play, paint);
        } else {
            int dir = kind == 0 ? -1 : 1;
            Path tri = new Path();
            tri.moveTo(cx - dir * s * 0.2f, cy - s);
            tri.lineTo(cx + dir * s * 0.95f, cy);
            tri.lineTo(cx - dir * s * 0.2f, cy + s);
            tri.close();
            canvas.drawPath(tri, paint);
            canvas.drawRect(cx - dir * s * 0.95f - s * 0.14f, cy - s,
                    cx - dir * s * 0.95f + s * 0.14f, cy + s, paint);
        }
    }

    // ---------- Toque (normal e longo nos atalhos) ----------

    private final Handler touchHandler = new Handler(Looper.getMainLooper());
    private int pressedShortcut = -1;
    private float downX = 0f;
    private float downY = 0f;
    private boolean longPressFired = false;

    private boolean pressedMusicBar = false;

    private final Runnable longPressRunnable = new Runnable() {
        @Override public void run() {
            if (listener == null) return;
            if (pressedShortcut >= 0 && pressedShortcut < 5) {
                longPressFired = true;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                listener.onShortcutLongPress(pressedShortcut);
            } else if (pressedMusicBar) {
                longPressFired = true;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                listener.onMusicLongPress();
            }
        }
    };

    private int shortcutAt(float x, float y) {
        for (int i = 0; i < shortcutRects.size(); i++) {
            if (shortcutRects.get(i).contains(x, y)) return i;
        }
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (listener == null) return true;
        float x = event.getX();
        float y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                downY = y;
                longPressFired = false;
                pressedShortcut = shortcutAt(x, y);
                // Toque longo nos botões editáveis (0..4; a grade é
                // fixa) e na barra de música (acesso ao nome da faixa).
                pressedMusicBar = pressedShortcut < 0 && musicBarRect.contains(x, y);
                if ((pressedShortcut >= 0 && pressedShortcut < 5) || pressedMusicBar) {
                    touchHandler.postDelayed(longPressRunnable, 550L);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                // Arrastou para longe: não é mais toque longo.
                if ((pressedShortcut >= 0 || pressedMusicBar)
                        && Math.hypot(x - downX, y - downY) > dp(24)) {
                    touchHandler.removeCallbacks(longPressRunnable);
                    pressedShortcut = -1;
                    pressedMusicBar = false;
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                touchHandler.removeCallbacks(longPressRunnable);
                pressedShortcut = -1;
                pressedMusicBar = false;
                return true;
            case MotionEvent.ACTION_UP:
                touchHandler.removeCallbacks(longPressRunnable);
                pressedShortcut = -1;
                pressedMusicBar = false;
                if (longPressFired) {
                    // O editor já abriu; o soltar não abre o app junto.
                    longPressFired = false;
                    return true;
                }
                if (obdRect.contains(x, y)) {
                    listener.onObdTap();
                    return true;
                }
                for (int i = 0; i < musicRects.length; i++) {
                    if (musicRects[i].contains(x, y)) {
                        listener.onMusic(i);
                        return true;
                    }
                }
                int shortcut = shortcutAt(x, y);
                if (shortcut >= 0) {
                    listener.onShortcut(shortcut);
                }
                return true;
            default:
                return true;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        touchHandler.removeCallbacks(longPressRunnable);
        super.onDetachedFromWindow();
    }

}
