package br.com.alysson.fitlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * FIT LAB (v5.8): painel OBD2 em tela cheia dentro do launcher,
 * desenho próprio em Canvas, tema vermelho esportivo (v6.6.0, a pedido do Alysson).
 * Três telas: Cockpit (ao vivo), Viagem (consumo/custo estimados)
 * e Saúde (parâmetros + códigos de falha explicados em pt-BR).
 *
 * Dados reais vêm do ObdManager (Bluetooth ou Wi-Fi/TCP). Sem dado,
 * mostra "--" — nunca inventa número como real. O modo SIMULAÇÃO é
 * separado, rotulado em faixa laranja permanente, só para testar o
 * visual sem adaptador (ex.: LDPlayer).
 */
public class FitLabView extends View {

    public interface Listener {
        void onClose();
        void onDisconnect();
        void onReadDtc();
        void onClearDtc();
        void onNewTrip();
        void onEditFuelPrice();
        void onHealthOpened();
    }

    public static final int TAB_COCKPIT = 0;
    public static final int TAB_TRIP = 1;
    public static final int TAB_HEALTH = 2;

    private static final int BG_TOP = Color.parseColor("#22060B");
    private static final int BG_BOTTOM = Color.parseColor("#050203");
    private static final int PANEL = Color.parseColor("#12070A");
    private static final int PANEL_2 = Color.parseColor("#2B0D13");
    private static final int BORDER = Color.parseColor("#5E121B");
    private static final int ACCENT = Color.parseColor("#FF2A2A");
    private static final int ACCENT_DARK = Color.parseColor("#B3001B");
    private static final int TEXT = Color.parseColor("#FFFFFF");
    private static final int MUTED = Color.parseColor("#C4A6AB");
    private static final int ORANGE = Color.parseColor("#F59E0B");
    private static final int RED = Color.parseColor("#FF4040");
    private static final int GREEN = Color.parseColor("#2ECC71");

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());

    private Listener listener;
    private boolean open = false;
    private boolean simulation = false;
    private int tab = TAB_COCKPIT;
    private boolean healthNotified = false;

    // Instantâneo de dados exibido (real ou simulação)
    private boolean connected = false;
    private String deviceName = "";
    private int rpm = -1;
    private int speedKmh = -1;
    private int coolantC = Integer.MIN_VALUE;
    private int intakeC = Integer.MIN_VALUE;
    private int loadPct = -1;
    private int throttlePct = -1;
    private int mapKpa = -1;
    private float timingDeg = Float.NaN;
    private float voltage = Float.NaN;
    private float instantKml = Float.NaN;
    private double tripKm = 0;
    private double tripLiters = 0;
    private long tripMs = 0;
    private int tripMaxSpeed = 0;
    private float tripAvgSpeed = Float.NaN;
    private float tripAvgKml = Float.NaN;
    private float fuelPrice = 0f;
    private boolean hasPrevious = false;
    private float prevKm = 0f;
    private float prevLiters = 0f;
    private long prevMs = 0L;
    private int prevMax = 0;
    private float prevKml = Float.NaN;
    private String historySummary = "";

    // Códigos de falha: 0 não lido, 1 lendo, 2 lido, 3 erro
    private int dtcState = 0;
    private final List<String> dtcCodes = new ArrayList<>();
    private String dtcError = "";
    private int dtcPage = 0;

    // Simulação
    private long simStartedAt = 0;
    private long simLastTickAt = 0;
    private double simKm = 0;
    private double simLiters = 0;
    private int simMaxSpeed = 0;
    private final Runnable simTick = new Runnable() {
        @Override public void run() {
            if (!open || !simulation) return;
            stepSimulation();
            invalidate();
            handler.postDelayed(this, 200);
        }
    };

    private static class Hit {
        final RectF rect = new RectF();
        final String action;
        Hit(String action) { this.action = action; }
    }
    private final List<Hit> hits = new ArrayList<>();

    public FitLabView(Context context) {
        super(context);
        setVisibility(GONE);
        setClickable(true);
    }

    public void setListener(Listener listener) { this.listener = listener; }
    public boolean isOpen() { return open; }
    public boolean isSimulation() { return simulation; }

    public void openReal() {
        simulation = false;
        handler.removeCallbacks(simTick);
        // Nova abertura: a aba Saúde relê os códigos ao ser aberta.
        healthNotified = false;
        dtcState = 0;
        dtcCodes.clear();
        dtcPage = 0;
        open = true;
        setVisibility(VISIBLE);
        invalidate();
    }

    public void openSimulation() {
        simulation = true;
        open = true;
        tab = TAB_COCKPIT;
        healthNotified = false;
        simStartedAt = System.currentTimeMillis();
        simLastTickAt = simStartedAt;
        simKm = 0;
        simLiters = 0;
        simMaxSpeed = 0;
        connected = false;
        deviceName = "SIMULAÇÃO";
        fuelPrice = 6.00f;
        hasPrevious = true;
        prevKm = 18.4f;
        prevLiters = 1.62f;
        prevMs = 32L * 60L * 1000L;
        prevMax = 82;
        prevKml = prevKm / prevLiters;
        dtcCodes.clear();
        dtcCodes.add("P0300");
        dtcState = 2;
        dtcPage = 0;
        stepSimulation();
        setVisibility(VISIBLE);
        handler.removeCallbacks(simTick);
        handler.postDelayed(simTick, 200);
        invalidate();
    }

    public void close() {
        open = false;
        simulation = false;
        handler.removeCallbacks(simTick);
        setVisibility(GONE);
    }

    public void setTab(int newTab) {
        tab = newTab;
        if (tab == TAB_HEALTH && !simulation && !healthNotified) {
            healthNotified = true;
            if (listener != null) listener.onHealthOpened();
        }
        invalidate();
    }

    /** Copia os dados reais do ObdManager para exibição. */
    public void updateFromObd(ObdManager obd) {
        if (simulation) return;
        connected = obd.isConnected();
        deviceName = obd.getDeviceName();
        rpm = connected ? obd.rpm : -1;
        speedKmh = connected ? obd.speedKmh : -1;
        coolantC = connected ? obd.coolantC : Integer.MIN_VALUE;
        intakeC = connected ? obd.intakeC : Integer.MIN_VALUE;
        loadPct = connected ? obd.loadPct : -1;
        throttlePct = connected ? obd.throttlePct : -1;
        mapKpa = connected ? obd.mapKpa : -1;
        timingDeg = connected ? obd.timingDeg : Float.NaN;
        voltage = connected ? obd.voltage : Float.NaN;
        instantKml = obd.instantKmPerLiter();
        tripKm = obd.tripKm();
        tripLiters = obd.tripLiters();
        tripMs = obd.tripElapsedMs();
        tripMaxSpeed = obd.tripMaxSpeedKmh();
        tripAvgSpeed = obd.tripAverageSpeedKmh();
        tripAvgKml = obd.tripAverageKmPerLiter();
        fuelPrice = obd.fuelPricePerLiter();
        hasPrevious = obd.hasPreviousTrip();
        prevKm = obd.previousTripKm();
        prevLiters = obd.previousTripLiters();
        prevMs = obd.previousTripMs();
        prevMax = obd.previousTripMaxSpeedKmh();
        prevKml = obd.previousTripKmPerLiter();
        historySummary = obd.tripHistorySummary();
        if (open) invalidate();
    }

    public void setDtcLoading() {
        dtcState = 1;
        invalidate();
    }

    public void setDtcCodes(List<String> codes) {
        dtcCodes.clear();
        if (codes != null) dtcCodes.addAll(codes);
        dtcState = 2;
        dtcPage = 0;
        invalidate();
    }

    public void setDtcError(String error) {
        dtcState = 3;
        dtcError = error != null ? error : "";
        invalidate();
    }

    /** Só simulação: limpa o código de exemplo (após confirmação). */
    public void clearSimulationCodes() {
        if (!simulation) return;
        dtcCodes.clear();
        dtcState = 2;
        invalidate();
    }

    public void resetSimulationTrip() {
        if (!simulation) return;
        if (simKm >= 0.05) {
            hasPrevious = true;
            prevKm = (float) simKm;
            prevLiters = (float) simLiters;
            prevMs = System.currentTimeMillis() - simStartedAt;
            prevMax = simMaxSpeed;
            prevKml = simLiters > 0.01 ? (float) (simKm / simLiters) : Float.NaN;
        }
        simStartedAt = System.currentTimeMillis();
        simLastTickAt = simStartedAt;
        simKm = 0;
        simLiters = 0;
        simMaxSpeed = 0;
        invalidate();
    }

    private void stepSimulation() {
        long now = System.currentTimeMillis();
        double t = (now - simStartedAt) / 1000.0;
        double wave = 0.5 + 0.5 * Math.sin(t * 0.22);
        double wave2 = 0.5 + 0.5 * Math.sin(t * 0.09 + 1.3);
        speedKmh = (int) Math.round(18 + wave * 62);
        rpm = (int) Math.round(950 + wave * 2600 + wave2 * 500);
        coolantC = 88 + (int) Math.round(wave2 * 6);
        intakeC = 34 + (int) Math.round(wave * 8);
        loadPct = (int) Math.round(22 + wave * 48);
        throttlePct = (int) Math.round(10 + wave * 42);
        mapKpa = (int) Math.round(38 + wave * 48);
        timingDeg = (float) (10 + wave2 * 16);
        voltage = 13.9f + (float) (wave2 * 0.4);
        instantKml = (float) (8.5 + wave2 * 7.5);
        double dtH = Math.max(0, now - simLastTickAt) / 3600000.0;
        simLastTickAt = now;
        simKm += speedKmh * dtH;
        if (instantKml > 0) simLiters += (speedKmh / instantKml) * dtH;
        if (speedKmh > simMaxSpeed) simMaxSpeed = speedKmh;
        tripKm = simKm;
        tripLiters = simLiters;
        tripMs = now - simStartedAt;
        tripMaxSpeed = simMaxSpeed;
        tripAvgSpeed = tripMs > 5000 && simKm > 0
                ? (float) (simKm / (tripMs / 3600000.0)) : Float.NaN;
        tripAvgKml = simKm >= 0.05 && simLiters > 0.005
                ? (float) (simKm / simLiters) : Float.NaN;
    }

    // ---------- Desenho ----------

    private float scale() {
        return Math.max(0.45f, Math.min(getWidth() / 1280f, getHeight() / 720f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        hits.clear();
        float s = scale();

        paint.setShader(new LinearGradient(0, 0, w, h, BG_TOP, BG_BOTTOM,
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        drawGridDots(canvas, w, h, s);

        float railW = Math.max(88f * s, w * 0.105f);
        float topH = Math.max(54f * s, h * 0.105f);
        drawRail(canvas, railW, h, s);
        drawTopBar(canvas, railW, w, topH, s);

        float contentX = railW + 14f * s;
        float contentW = w - contentX - 14f * s;
        float contentY = topH + 10f * s;
        if (simulation) {
            float bannerH = 28f * s;
            roundRect(canvas, contentX, contentY, contentX + contentW,
                    contentY + bannerH, 8f * s,
                    Color.argb(36, 245, 158, 11), ORANGE);
            text(canvas, "SIMULAÇÃO — dados de exemplo, não é leitura do carro",
                    contentX + contentW / 2f, contentY + bannerH / 2f,
                    16f * s, Color.parseColor("#FFB84D"), true,
                    Paint.Align.CENTER, contentW - 20f * s);
            contentY += bannerH + 8f * s;
        }
        float contentH = h - contentY - 12f * s;

        if (tab == TAB_COCKPIT) {
            drawCockpit(canvas, contentX, contentY, contentW, contentH, s);
        } else if (tab == TAB_TRIP) {
            drawTrip(canvas, contentX, contentY, contentW, contentH, s);
        } else {
            drawHealth(canvas, contentX, contentY, contentW, contentH, s);
        }
    }

    private void drawGridDots(Canvas canvas, int w, int h, float s) {
        paint.setColor(Color.argb(14, 255, 42, 42));
        float step = 46f * s;
        for (float x = step; x < w; x += step) {
            for (float y = step; y < h; y += step) {
                canvas.drawCircle(x, y, 1.4f * s, paint);
            }
        }
    }

    private void drawRail(Canvas canvas, float railW, int h, float s) {
        paint.setColor(Color.argb(220, 10, 4, 6));
        canvas.drawRect(0, 0, railW, h, paint);
        paint.setColor(BORDER);
        canvas.drawRect(railW - 1.5f * s, 0, railW, h, paint);

        String[] labels = {"COCKPIT", "VIAGEM", "SAÚDE"};
        String[] actions = {"tab0", "tab1", "tab2"};
        float btnH = h * 0.19f;
        float y = h * 0.16f;
        for (int i = 0; i < 3; i++) {
            RectF r = new RectF(8f * s, y, railW - 8f * s, y + btnH);
            boolean active = tab == i;
            roundRect(canvas, r.left, r.top, r.right, r.bottom, 14f * s,
                    active ? Color.parseColor("#8F0F1D") : Color.TRANSPARENT,
                    active ? ACCENT : Color.argb(100, 122, 22, 32));
            drawTabGlyph(canvas, i, r.centerX(), r.top + btnH * 0.34f, s,
                    active ? Color.WHITE : MUTED);
            text(canvas, labels[i], r.centerX(), r.top + btnH * 0.78f,
                    15f * s, active ? TEXT : MUTED, true, Paint.Align.CENTER,
                    r.width() - 8f * s);
            addHit(actions[i], r);
            y += btnH + 12f * s;
        }
        // Estado no rodapé da barra lateral
        float cy = h - 34f * s;
        paint.setColor(simulation ? ORANGE : connected ? GREEN : RED);
        canvas.drawCircle(railW / 2f, cy - 16f * s, 6f * s, paint);
        text(canvas, simulation ? "SIMULAÇÃO" : connected ? "CONECTADO" : "SEM OBD2",
                railW / 2f, cy + 10f * s, 12.5f * s, MUTED, true,
                Paint.Align.CENTER, railW - 10f * s);
    }

    private void drawTabGlyph(Canvas canvas, int index, float cx, float cy,
                              float s, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f * s);
        paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if (index == 0) {
            RectF arc = new RectF(cx - 20f * s, cy - 20f * s, cx + 20f * s, cy + 20f * s);
            canvas.drawArc(arc, 135, 270, false, paint);
            canvas.drawLine(cx, cy, cx + 13f * s, cy - 11f * s, paint);
        } else if (index == 1) {
            Path p = new Path();
            p.moveTo(cx - 20f * s, cy + 14f * s);
            p.lineTo(cx - 6f * s, cy - 8f * s);
            p.lineTo(cx + 5f * s, cy + 4f * s);
            p.lineTo(cx + 20f * s, cy - 16f * s);
            canvas.drawPath(p, paint);
        } else {
            Path p = new Path();
            p.moveTo(cx - 22f * s, cy);
            p.lineTo(cx - 10f * s, cy);
            p.lineTo(cx - 4f * s, cy - 15f * s);
            p.lineTo(cx + 4f * s, cy + 15f * s);
            p.lineTo(cx + 9f * s, cy);
            p.lineTo(cx + 22f * s, cy);
            canvas.drawPath(p, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawTopBar(Canvas canvas, float railW, int w, float topH, float s) {
        // Faixa vermelha esportiva do cabeçalho, com corte angular.
        Path band = new Path();
        band.moveTo(railW, 0);
        band.lineTo(w * 0.58f, 0);
        band.lineTo(w * 0.545f, topH);
        band.lineTo(railW, topH);
        band.close();
        paint.setShader(new LinearGradient(railW, 0, w * 0.58f, 0,
                Color.parseColor("#A30D1E"), Color.parseColor("#2A050A"),
                Shader.TileMode.CLAMP));
        canvas.drawPath(band, paint);
        paint.setShader(null);
        paint.setColor(ACCENT);
        canvas.drawRect(railW, topH - 2f * s, w * 0.545f, topH, paint);
        float x = railW + 18f * s;
        text(canvas, "FIT", x, topH * 0.52f, 30f * s, TEXT, true,
                Paint.Align.LEFT, 200f * s);
        float fitW = measure("FIT", 30f * s, true);
        text(canvas, " LAB", x + fitW, topH * 0.52f, 30f * s, TEXT, true,
                Paint.Align.LEFT, 200f * s);
        text(canvas, "painel OBD2 do Fit", x, topH * 0.84f, 14f * s, MUTED,
                false, Paint.Align.LEFT, 300f * s);

        float btnH = topH * 0.62f;
        float btnY = (topH - btnH) / 2f;
        float right = w - 14f * s;

        // Voltar para a capa
        float backW = 132f * s;
        RectF back = new RectF(right - backW, btnY, right, btnY + btnH);
        roundRect(canvas, back.left, back.top, back.right, back.bottom,
                12f * s, PANEL, BORDER);
        text(canvas, "‹  CAPA", back.centerX(), back.centerY(), 17f * s,
                TEXT, true, Paint.Align.CENTER, backW - 12f * s);
        addHit("close", back);
        right = back.left - 10f * s;

        // Desconectar / sair da simulação
        if (simulation || connected) {
            String label = simulation ? "SAIR DA SIMULAÇÃO" : "DESCONECTAR";
            float discW = (simulation ? 196f : 168f) * s;
            RectF disc = new RectF(right - discW, btnY, right, btnY + btnH);
            roundRect(canvas, disc.left, disc.top, disc.right, disc.bottom,
                    12f * s, Color.argb(40, 240, 82, 79), RED);
            text(canvas, label, disc.centerX(), disc.centerY(), 15f * s,
                    Color.parseColor("#FFB4B0"), true, Paint.Align.CENTER,
                    discW - 12f * s);
            addHit("disconnect", disc);
            right = disc.left - 12f * s;
        }

        // Pílula de conexão
        String status = simulation ? "SIMULAÇÃO"
                : connected ? "OBD2 CONECTADO" : "OBD2 DESCONECTADO";
        if (connected && deviceName != null && !deviceName.isEmpty()) {
            status = "OBD2 • " + deviceName;
        }
        float pillW = Math.min(330f * s, Math.max(190f * s, right - x - 260f * s));
        RectF pill = new RectF(right - pillW, btnY, right, btnY + btnH);
        int pillColor = simulation ? ORANGE : connected ? GREEN : RED;
        roundRect(canvas, pill.left, pill.top, pill.right, pill.bottom,
                btnH / 2f, Color.argb(34, Color.red(pillColor),
                        Color.green(pillColor), Color.blue(pillColor)), pillColor);
        paint.setColor(pillColor);
        canvas.drawCircle(pill.left + 18f * s, pill.centerY(), 6f * s, paint);
        text(canvas, status, pill.left + 32f * s, pill.centerY(), 15f * s,
                TEXT, true, Paint.Align.LEFT, pillW - 42f * s);
    }

    // ---------- Cockpit ----------

    private void drawCockpit(Canvas canvas, float x, float y, float w, float h,
                             float s) {
        float gaugeW = w * 0.565f;
        float cx = x + gaugeW * 0.50f;
        float cy = y + h * 0.50f;
        float r = Math.min(gaugeW * 0.445f, h * 0.445f);

        // Fundo do mostrador
        paint.setColor(Color.argb(180, 18, 5, 8));
        canvas.drawCircle(cx, cy, r * 1.04f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f * s);
        paint.setColor(BORDER);
        canvas.drawCircle(cx, cy, r * 1.04f, paint);
        paint.setStyle(Paint.Style.FILL);

        float start = 135f;
        float sweep = 270f;
        RectF arc = new RectF(cx - r, cy - r, cx + r, cy + r);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(r * 0.055f);
        paint.setColor(Color.parseColor("#2A0A10"));
        canvas.drawArc(arc, start, sweep, false, paint);
        float frac = rpm >= 0 ? Math.min(1f, rpm / 7000f) : 0f;
        if (frac > 0.005f) {
            paint.setShader(new LinearGradient(cx - r, cy + r, cx + r, cy - r,
                    ACCENT_DARK, ACCENT, Shader.TileMode.CLAMP));
            canvas.drawArc(arc, start, sweep * frac, false, paint);
            paint.setShader(null);
            if (rpm >= 5500) {
                paint.setColor(RED);
                float redStart = start + sweep * (5500f / 7000f);
                canvas.drawArc(arc, redStart,
                        Math.min(sweep * frac, sweep) - sweep * (5500f / 7000f),
                        false, paint);
            }
        }
        paint.setStyle(Paint.Style.FILL);

        // Marcações 0..7 (x1000 rpm)
        for (int i = 0; i <= 7; i++) {
            double ang = Math.toRadians(start + sweep * i / 7f);
            float tx = cx + (float) Math.cos(ang) * r * 0.84f;
            float ty = cy + (float) Math.sin(ang) * r * 0.84f;
            text(canvas, String.valueOf(i), tx, ty, 20f * s,
                    i >= 6 ? RED : MUTED, true, Paint.Align.CENTER, 40f * s);
        }
        text(canvas, "x1000 rpm", cx, cy - r * 0.52f, 15f * s, MUTED, false,
                Paint.Align.CENTER, r);

        // Agulha vermelha do conta-giros
        double needleAng = Math.toRadians(start + sweep * frac);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(5f * s);
        paint.setColor(ACCENT);
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(needleAng) * r * 0.68f,
                cy + (float) Math.sin(needleAng) * r * 0.68f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.parseColor("#1A0508"));
        canvas.drawCircle(cx, cy, 12f * s, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f * s);
        paint.setColor(ACCENT);
        canvas.drawCircle(cx, cy, 12f * s, paint);
        paint.setStyle(Paint.Style.FILL);

        // Velocidade grande no centro
        String speedText = speedKmh >= 0 ? String.valueOf(speedKmh) : "--";
        text(canvas, speedText, cx, cy + r * 0.20f, r * 0.46f, TEXT, true,
                Paint.Align.CENTER, r * 1.5f);
        text(canvas, "km/h", cx, cy + r * 0.44f, 19f * s, ACCENT, true,
                Paint.Align.CENTER, r);
        String rpmText = rpm >= 0
                ? String.format(Locale.US, "%,d", rpm).replace(',', '.') + " rpm"
                : "-- rpm";
        text(canvas, rpmText, cx, cy + r * 0.63f, 21f * s, TEXT, true,
                Paint.Align.CENTER, r * 1.4f);
        String consText = !Float.isNaN(instantKml)
                ? "consumo inst. est. " + fmt(instantKml, 1) + " km/L"
                : "consumo inst. est. -- km/L";
        text(canvas, consText, cx, cy + r * 0.82f, 15f * s, MUTED, false,
                Paint.Align.CENTER, r * 1.7f);

        // Cartões laterais 2x3
        float cardsX = x + gaugeW + 8f * s;
        float cardsW = w - gaugeW - 8f * s;
        float gap = 10f * s;
        float cardW = (cardsW - gap) / 2f;
        float cardH = (h - gap * 2f) / 3f;
        String[][] cards = {
                {"MOTOR", coolantC == Integer.MIN_VALUE ? "--" : coolantC + " °C",
                        fracOf(coolantC, 40, 120)},
                {"ADMISSÃO", intakeC == Integer.MIN_VALUE ? "--" : intakeC + " °C",
                        fracOf(intakeC, 0, 80)},
                {"BATERIA", Float.isNaN(voltage) ? "--" : fmt(voltage, 1) + " V",
                        fracOf(voltage, 11f, 15f)},
                {"CARGA", loadPct < 0 ? "--" : loadPct + " %",
                        fracOf(loadPct, 0, 100)},
                {"ACELERAÇÃO", throttlePct < 0 ? "--" : throttlePct + " %",
                        fracOf(throttlePct, 0, 100)},
                {"MAP", mapKpa < 0 ? "--" : mapKpa + " kPa",
                        fracOf(mapKpa, 0, 110)},
        };
        for (int i = 0; i < cards.length; i++) {
            float cardX = cardsX + (i % 2) * (cardW + gap);
            float cardY = y + (i / 2) * (cardH + gap);
            drawCard(canvas, cardX, cardY, cardW, cardH, s, cards[i][0],
                    cards[i][1], Float.parseFloat(cards[i][2]));
        }
    }

    private String fracOf(float value, float min, float max) {
        if (Float.isNaN(value) || value == Integer.MIN_VALUE || value < 0
                && min >= 0) {
            return "-1";
        }
        float f = (value - min) / (max - min);
        return String.valueOf(Math.max(0f, Math.min(1f, f)));
    }

    private void drawCard(Canvas canvas, float x, float y, float w, float h,
                          float s, String label, String value, float frac) {
        roundRect(canvas, x, y, x + w, y + h, 14f * s, PANEL, BORDER);
        paint.setColor(Color.argb(190, 255, 42, 42));
        canvas.drawRect(x + 16f * s, y + 2f * s, x + w * 0.42f,
                y + 4.5f * s, paint);
        text(canvas, label, x + 16f * s, y + h * 0.24f, 14.5f * s, MUTED,
                true, Paint.Align.LEFT, w - 28f * s);
        text(canvas, value, x + 16f * s, y + h * 0.62f, 34f * s, TEXT,
                true, Paint.Align.LEFT, w - 28f * s);
        float barX = x + 16f * s;
        float barW = w - 32f * s;
        float barY = y + h * 0.80f;
        roundRect(canvas, barX, barY, barX + barW, barY + 6f * s, 3f * s,
                Color.parseColor("#2A0A10"), Color.TRANSPARENT);
        if (frac >= 0) {
            roundRect(canvas, barX, barY, barX + Math.max(8f * s, barW * frac),
                    barY + 6f * s, 3f * s, ACCENT, Color.TRANSPARENT);
        }
    }

    // ---------- Viagem ----------

    private void drawTrip(Canvas canvas, float x, float y, float w, float h,
                          float s) {
        float prevH = hasPrevious ? 96f * s : 0f;
        float mainH = h - prevH - (hasPrevious ? 10f * s : 0f);

        // Média grande à esquerda
        float leftW = w * 0.38f;
        roundRect(canvas, x, y, x + leftW, y + mainH, 16f * s, PANEL, BORDER);
        text(canvas, "MÉDIA DA VIAGEM (ESTIMATIVA)", x + leftW / 2f,
                y + mainH * 0.16f, 15f * s, MUTED, true, Paint.Align.CENTER,
                leftW - 24f * s);
        String avg = Float.isNaN(tripAvgKml) ? "--" : fmt(tripAvgKml, 1);
        text(canvas, avg, x + leftW / 2f, y + mainH * 0.50f, 96f * s, TEXT,
                true, Paint.Align.CENTER, leftW - 20f * s);
        text(canvas, "km/L", x + leftW / 2f, y + mainH * 0.66f, 22f * s,
                ACCENT, true, Paint.Align.CENTER, leftW - 20f * s);
        text(canvas, "desde a conexão ou do \"Nova viagem\"",
                x + leftW / 2f, y + mainH * 0.80f, 14f * s, MUTED, false,
                Paint.Align.CENTER, leftW - 24f * s);

        // Grade de estatísticas
        float gridX = x + leftW + 12f * s;
        float gridW = w - leftW - 12f * s;
        float btnH = 58f * s;
        float gridH = mainH - btnH - 10f * s;
        float gap = 10f * s;
        float cellW = (gridW - gap * 2f) / 3f;
        float cellH = (gridH - gap) / 2f;
        float cost = fuelPrice > 0 && tripLiters > 0
                ? (float) (tripLiters * fuelPrice) : Float.NaN;
        String[][] stats = {
                {"DISTÂNCIA", fmt((float) tripKm, 1) + " km"},
                {"LITROS (EST.)", fmt((float) tripLiters, 2) + " L"},
                {"CUSTO (EST.)", Float.isNaN(cost) ? "--" : "R$ " + fmt(cost, 2)},
                {"TEMPO", formatDuration(tripMs)},
                {"VEL. MÉDIA", Float.isNaN(tripAvgSpeed)
                        ? "--" : fmt(tripAvgSpeed, 0) + " km/h"},
                {"VEL. MÁXIMA", tripMaxSpeed > 0 ? tripMaxSpeed + " km/h" : "--"},
        };
        for (int i = 0; i < stats.length; i++) {
            float cellX = gridX + (i % 3) * (cellW + gap);
            float cellY = y + (i / 3) * (cellH + gap);
            roundRect(canvas, cellX, cellY, cellX + cellW, cellY + cellH,
                    14f * s, PANEL, BORDER);
            text(canvas, stats[i][0], cellX + 16f * s, cellY + cellH * 0.28f,
                    14f * s, MUTED, true, Paint.Align.LEFT, cellW - 28f * s);
            text(canvas, stats[i][1], cellX + 16f * s, cellY + cellH * 0.68f,
                    32f * s, TEXT, true, Paint.Align.LEFT, cellW - 28f * s);
        }

        // Botões: nova viagem + preço do litro
        float btnY = y + gridH + 10f * s;
        float halfW = (gridW - gap) / 2f;
        RectF newTrip = new RectF(gridX, btnY, gridX + halfW, btnY + btnH);
        roundRect(canvas, newTrip.left, newTrip.top, newTrip.right,
                newTrip.bottom, 14f * s, ACCENT_DARK, ACCENT);
        text(canvas, "NOVA VIAGEM", newTrip.centerX(), newTrip.centerY(),
                19f * s, Color.WHITE, true, Paint.Align.CENTER, halfW - 16f * s);
        addHit("newtrip", newTrip);

        RectF price = new RectF(gridX + halfW + gap, btnY,
                gridX + gridW, btnY + btnH);
        roundRect(canvas, price.left, price.top, price.right, price.bottom,
                14f * s, PANEL_2, BORDER);
        String priceLabel = simulation
                ? "PREÇO DO LITRO: R$ " + fmt(fuelPrice, 2) + " (simulação)"
                : fuelPrice > 0
                        ? "PREÇO DO LITRO: R$ " + fmt(fuelPrice, 2) + "  ✎"
                        : "DEFINIR PREÇO DO LITRO  ✎";
        text(canvas, priceLabel, price.centerX(), price.centerY(), 17f * s,
                TEXT, true, Paint.Align.CENTER, halfW - 16f * s);
        if (!simulation) addHit("fuelprice", price);

        // Viagem anterior
        if (hasPrevious) {
            float py = y + mainH + 10f * s;
            roundRect(canvas, x, py, x + w, py + prevH, 14f * s,
                    Color.argb(170, 22, 7, 10), BORDER);
            String summary = "VIAGEM ANTERIOR:  " + fmt(prevKm, 1) + " km  •  "
                    + fmt(prevLiters, 2) + " L est.  •  "
                    + (Float.isNaN(prevKml) ? "--" : fmt(prevKml, 1)) + " km/L est.  •  "
                    + formatDuration(prevMs) + "  •  máx. " + prevMax + " km/h";
            text(canvas, summary, x + 18f * s, py + prevH * 0.32f, 17f * s,
                    MUTED, true, Paint.Align.LEFT, w - 36f * s);
            if (historySummary != null && !historySummary.isEmpty()) {
                text(canvas, historySummary, x + 18f * s, py + prevH * 0.72f,
                        16f * s, ACCENT, true, Paint.Align.LEFT, w - 36f * s);
            }
        }
    }

    // ---------- Saúde ----------

    private void drawHealth(Canvas canvas, float x, float y, float w, float h,
                            float s) {
        float leftW = w * 0.34f;
        roundRect(canvas, x, y, x + leftW, y + h, 16f * s, PANEL, BORDER);
        text(canvas, "SAÚDE DO MOTOR", x + leftW / 2f, y + 30f * s, 16f * s,
                MUTED, true, Paint.Align.CENTER, leftW - 20f * s);
        boolean hasCodes = dtcState == 2 && !dtcCodes.isEmpty();
        drawCarTopView(canvas, x + leftW / 2f, y + h * 0.52f,
                Math.min(leftW * 0.62f, h * 0.34f), h * 0.72f, s, hasCodes);
        String carStatus = dtcState == 1 ? "lendo códigos..."
                : dtcState == 3 ? "não deu para ler os códigos"
                : hasCodes ? dtcCodes.size() + (dtcCodes.size() == 1
                        ? " código armazenado" : " códigos armazenados")
                : dtcState == 2 ? "nenhum código armazenado"
                : "toque em \"Ler códigos\"";
        text(canvas, carStatus, x + leftW / 2f, y + h - 26f * s, 16f * s,
                hasCodes ? ORANGE : MUTED, true, Paint.Align.CENTER,
                leftW - 20f * s);

        float rightX = x + leftW + 12f * s;
        float rightW = w - leftW - 12f * s;

        // Parâmetros ao vivo
        float paramH = h * 0.24f;
        float gap = 10f * s;
        float cellW = (rightW - gap * 2f) / 3f;
        String[][] params = {
                {"ROTAÇÃO", rpm >= 0 ? rpm + " rpm" : "--"},
                {"CARGA", loadPct >= 0 ? loadPct + " %" : "--"},
                {"AVANÇO DE IGNIÇÃO", Float.isNaN(timingDeg)
                        ? "--" : fmt(timingDeg, 1) + "°"},
        };
        for (int i = 0; i < params.length; i++) {
            float cellX = rightX + i * (cellW + gap);
            roundRect(canvas, cellX, y, cellX + cellW, y + paramH, 14f * s,
                    PANEL, BORDER);
            text(canvas, params[i][0], cellX + 16f * s, y + paramH * 0.30f,
                    14f * s, MUTED, true, Paint.Align.LEFT, cellW - 28f * s);
            text(canvas, params[i][1], cellX + 16f * s, y + paramH * 0.72f,
                    30f * s, TEXT, true, Paint.Align.LEFT, cellW - 28f * s);
        }

        // Lista de códigos
        float listY = y + paramH + 10f * s;
        float btnH = 56f * s;
        float listH = h - paramH - 10f * s - btnH - 10f * s;
        roundRect(canvas, rightX, listY, rightX + rightW, listY + listH,
                14f * s, PANEL, BORDER);
        text(canvas, simulation
                        ? "CÓDIGOS DA LUZ DE INJEÇÃO (EXEMPLO DA SIMULAÇÃO)"
                        : "CÓDIGOS DA LUZ DE INJEÇÃO",
                rightX + 18f * s, listY + 28f * s, 15f * s, MUTED, true,
                Paint.Align.LEFT, rightW - 36f * s);

        float rowY = listY + 52f * s;
        float rowH = 64f * s;
        int perPage = Math.max(1, (int) ((listH - 64f * s) / rowH));
        if (dtcState == 0) {
            text(canvas, connected || simulation
                            ? "Toque em \"Ler códigos\" para consultar a ECU."
                            : "Conecte o OBD2 para ler os códigos da ECU.",
                    rightX + 18f * s, rowY + 20f * s, 18f * s, TEXT, false,
                    Paint.Align.LEFT, rightW - 36f * s);
        } else if (dtcState == 1) {
            text(canvas, "Lendo códigos da ECU...", rightX + 18f * s,
                    rowY + 20f * s, 18f * s, ACCENT, true, Paint.Align.LEFT,
                    rightW - 36f * s);
        } else if (dtcState == 3) {
            drawWrapped(canvas, dtcError, rightX + 18f * s, rowY + 18f * s,
                    rightW - 36f * s, 18f * s, TEXT, 3);
        } else if (dtcCodes.isEmpty()) {
            drawWrapped(canvas,
                    "Nenhum código de falha armazenado na ECU. Isso não é "
                            + "diagnóstico completo: falha intermitente pode "
                            + "não ter registrado.",
                    rightX + 18f * s, rowY + 18f * s, rightW - 36f * s,
                    18f * s, TEXT, 3);
        } else {
            int pages = (dtcCodes.size() + perPage - 1) / perPage;
            if (dtcPage >= pages) dtcPage = pages - 1;
            if (dtcPage < 0) dtcPage = 0;
            int from = dtcPage * perPage;
            int to = Math.min(dtcCodes.size(), from + perPage);
            for (int i = from; i < to; i++) {
                String code = dtcCodes.get(i);
                float ry = rowY + (i - from) * rowH;
                text(canvas, code, rightX + 18f * s, ry + 20f * s, 24f * s,
                        ORANGE, true, Paint.Align.LEFT, 130f * s);
                String desc = DtcDescriptions.describe(code);
                if (desc == null) {
                    desc = "Sem descrição local — anote o código e verifique "
                            + "com o mecânico.";
                }
                drawWrapped(canvas, desc, rightX + 150f * s, ry + 14f * s,
                        rightW - 170f * s, 17f * s, TEXT, 2);
            }
            if (pages > 1) {
                float navY = listY + listH - 40f * s;
                RectF prev = new RectF(rightX + rightW - 150f * s, navY,
                        rightX + rightW - 86f * s, navY + 32f * s);
                RectF next = new RectF(rightX + rightW - 76f * s, navY,
                        rightX + rightW - 12f * s, navY + 32f * s);
                roundRect(canvas, prev.left, prev.top, prev.right, prev.bottom,
                        8f * s, PANEL_2, BORDER);
                roundRect(canvas, next.left, next.top, next.right, next.bottom,
                        8f * s, PANEL_2, BORDER);
                text(canvas, "‹", prev.centerX(), prev.centerY(), 20f * s, TEXT,
                        true, Paint.Align.CENTER, prev.width());
                text(canvas, "›", next.centerX(), next.centerY(), 20f * s, TEXT,
                        true, Paint.Align.CENTER, next.width());
                text(canvas, (dtcPage + 1) + "/" + pages,
                        rightX + rightW - 196f * s, navY + 16f * s, 15f * s,
                        MUTED, true, Paint.Align.CENTER, 60f * s);
                addHit("dtcprev", prev);
                addHit("dtcnext", next);
            }
        }

        // Botões
        float btnY = y + h - btnH;
        float halfW = (rightW - gap) / 2f;
        RectF read = new RectF(rightX, btnY, rightX + halfW, btnY + btnH);
        roundRect(canvas, read.left, read.top, read.right, read.bottom,
                14f * s, ACCENT_DARK, ACCENT);
        text(canvas, dtcState == 1 ? "LENDO..." : "LER CÓDIGOS",
                read.centerX(), read.centerY(), 18f * s, Color.WHITE, true,
                Paint.Align.CENTER, halfW - 16f * s);
        addHit("readdtc", read);

        RectF clear = new RectF(rightX + halfW + gap, btnY,
                rightX + rightW, btnY + btnH);
        boolean canClear = dtcState == 2 && !dtcCodes.isEmpty();
        roundRect(canvas, clear.left, clear.top, clear.right, clear.bottom,
                14f * s, canClear ? Color.argb(40, 240, 82, 79) : PANEL,
                canClear ? RED : BORDER);
        text(canvas, "APAGAR CÓDIGOS...", clear.centerX(), clear.centerY(),
                18f * s, canClear ? Color.parseColor("#FFB4B0") : MUTED,
                true, Paint.Align.CENTER, halfW - 16f * s);
        if (canClear) addHit("cleardtc", clear);
    }

    /** Carro visto de cima, desenho simples próprio em Canvas. */
    private void drawCarTopView(Canvas canvas, float cx, float cy,
                                float carW, float carH, float s,
                                boolean engineAlert) {
        float left = cx - carW / 2f;
        float top = cy - carH / 2f;
        float right = cx + carW / 2f;
        float bottom = cy + carH / 2f;

        // Rodas
        paint.setColor(Color.parseColor("#0B0F14"));
        float wheelW = carW * 0.14f;
        float wheelH = carH * 0.16f;
        float[] wheelYs = {top + carH * 0.14f, bottom - carH * 0.14f - wheelH};
        for (float wy : wheelYs) {
            roundRect(canvas, left - wheelW * 0.55f, wy,
                    left + wheelW * 0.45f, wy + wheelH, 6f * s,
                    Color.parseColor("#0B0F14"), BORDER);
            roundRect(canvas, right - wheelW * 0.45f, wy,
                    right + wheelW * 0.55f, wy + wheelH, 6f * s,
                    Color.parseColor("#0B0F14"), BORDER);
        }

        // Carroceria
        roundRect(canvas, left, top, right, bottom, carW * 0.24f,
                Color.parseColor("#1E0B11"), ACCENT);
        // Capô / cofre do motor (destaque quando há código)
        float hoodBottom = top + carH * 0.26f;
        roundRect(canvas, left + carW * 0.08f, top + carH * 0.035f,
                right - carW * 0.08f, hoodBottom, carW * 0.16f,
                engineAlert ? Color.argb(120, 245, 158, 11)
                        : Color.parseColor("#15070B"),
                engineAlert ? ORANGE : BORDER);
        text(canvas, "MOTOR", cx, top + carH * 0.15f, 14f * s,
                engineAlert ? ORANGE : MUTED, true, Paint.Align.CENTER,
                carW * 0.8f);
        if (engineAlert) {
            text(canvas, "!", cx, top + carH * 0.225f, 20f * s, ORANGE,
                    true, Paint.Align.CENTER, carW * 0.5f);
        }
        // Para-brisa, teto e vidro traseiro
        roundRect(canvas, left + carW * 0.10f, hoodBottom + carH * 0.02f,
                right - carW * 0.10f, top + carH * 0.40f, carW * 0.10f,
                Color.parseColor("#2E1118"), BORDER);
        roundRect(canvas, left + carW * 0.07f, top + carH * 0.42f,
                right - carW * 0.07f, top + carH * 0.74f, carW * 0.12f,
                Color.parseColor("#220C12"), BORDER);
        roundRect(canvas, left + carW * 0.10f, top + carH * 0.76f,
                right - carW * 0.10f, top + carH * 0.87f, carW * 0.10f,
                Color.parseColor("#2E1118"), BORDER);
        // Faróis e lanternas
        paint.setColor(Color.parseColor("#FFE9A8"));
        canvas.drawCircle(left + carW * 0.18f, top + carH * 0.045f, 7f * s, paint);
        canvas.drawCircle(right - carW * 0.18f, top + carH * 0.045f, 7f * s, paint);
        paint.setColor(RED);
        canvas.drawCircle(left + carW * 0.18f, bottom - carH * 0.045f, 7f * s, paint);
        canvas.drawCircle(right - carW * 0.18f, bottom - carH * 0.045f, 7f * s, paint);
        // Retrovisores
        roundRect(canvas, left - carW * 0.10f, top + carH * 0.34f,
                left + carW * 0.02f, top + carH * 0.40f, 5f * s,
                Color.parseColor("#1E0B11"), BORDER);
        roundRect(canvas, right - carW * 0.02f, top + carH * 0.34f,
                right + carW * 0.10f, top + carH * 0.40f, 5f * s,
                Color.parseColor("#1E0B11"), BORDER);
    }

    // ---------- Toque ----------

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!open) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            float x = event.getX();
            float y = event.getY();
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit hit = hits.get(i);
                if (hit.rect.contains(x, y)) {
                    handleAction(hit.action);
                    return true;
                }
            }
        }
        return true; // painel aberto consome o toque (não vaza para a capa)
    }

    private void handleAction(String action) {
        if (listener == null) return;
        if ("close".equals(action)) listener.onClose();
        else if ("disconnect".equals(action)) listener.onDisconnect();
        else if ("tab0".equals(action)) setTab(TAB_COCKPIT);
        else if ("tab1".equals(action)) setTab(TAB_TRIP);
        else if ("tab2".equals(action)) setTab(TAB_HEALTH);
        else if ("newtrip".equals(action)) listener.onNewTrip();
        else if ("fuelprice".equals(action)) listener.onEditFuelPrice();
        else if ("readdtc".equals(action)) listener.onReadDtc();
        else if ("cleardtc".equals(action)) listener.onClearDtc();
        else if ("dtcprev".equals(action)) { dtcPage--; invalidate(); }
        else if ("dtcnext".equals(action)) { dtcPage++; invalidate(); }
    }

    private void addHit(String action, RectF rect) {
        Hit hit = new Hit(action);
        hit.rect.set(rect);
        hits.add(hit);
    }

    // ---------- Utilidades de desenho/texto ----------

    private void roundRect(Canvas canvas, float left, float top, float right,
                           float bottom, float radius, int fill, int stroke) {
        RectF r = new RectF(left, top, right, bottom);
        if (fill != Color.TRANSPARENT) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill);
            canvas.drawRoundRect(r, radius, radius, paint);
        }
        if (stroke != Color.TRANSPARENT) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, 1.6f * scale()));
            paint.setColor(stroke);
            canvas.drawRoundRect(r, radius, radius, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private float measure(String value, float size, boolean bold) {
        textPaint.setTextSize(size);
        textPaint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        return textPaint.measureText(value);
    }

    /** Texto centrado verticalmente em cy, encolhendo para caber em maxW. */
    private void text(Canvas canvas, String value, float x, float cy,
                      float size, int color, boolean bold,
                      Paint.Align align, float maxW) {
        float fitted = size;
        textPaint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        textPaint.setTextSize(fitted);
        while (fitted > 9f && textPaint.measureText(value) > maxW) {
            fitted -= 1f;
            textPaint.setTextSize(fitted);
        }
        textPaint.setColor(color);
        textPaint.setTextAlign(align);
        float baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f;
        canvas.drawText(value, x, baseline, textPaint);
    }

    private void drawWrapped(Canvas canvas, String value, float x, float topY,
                             float maxW, float size, int color, int maxLines) {
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(size);
        textPaint.setColor(color);
        textPaint.setTextAlign(Paint.Align.LEFT);
        String[] words = value.split(" ");
        StringBuilder line = new StringBuilder();
        int lines = 0;
        float y = topY + size;
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (textPaint.measureText(candidate) > maxW && line.length() > 0) {
                canvas.drawText(line.toString(), x, y, textPaint);
                lines++;
                if (lines >= maxLines) return;
                y += size * 1.3f;
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0 && lines < maxLines) {
            canvas.drawText(line.toString(), x, y, textPaint);
        }
    }

    private String fmt(float value, int decimals) {
        return String.format(new Locale("pt", "BR"), "%." + decimals + "f", value);
    }

    private String formatDuration(long ms) {
        long totalMin = ms / 60000L;
        long hours = totalMin / 60;
        long minutes = totalMin % 60;
        if (hours > 0) return hours + "h " + String.format(Locale.US, "%02d", minutes) + "min";
        return minutes + " min";
    }
}
