package br.com.alysson.fitlauncher;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * OBD2 para adaptadores ELM327 via Bluetooth clássico (SPP/RFCOMM)
 * ou via Wi-Fi/TCP (v5.8). Código original, Java puro, sem bibliotecas.
 * O protocolo ELM327 e o polling de PIDs são os mesmos nos dois
 * transportes — só muda o socket por baixo.
 *
 * - Conexão e leitura rodam em thread própria; a UI nunca espera o adaptador.
 * - Polling de PIDs do modo 01: RPM, velocidade, temperatura do motor,
 *   tensão, temperatura de admissão, carga, MAF (para estimar consumo),
 *   posição do acelerador, pressão do coletor (MAP) e avanço de ignição.
 * - Diagnóstico: leitura de códigos (modo 03) e limpeza (modo 04).
 *   A limpeza só é chamada pela UI após confirmação explícita do usuário.
 * - Sem adaptador, sem permissão ou sem resposta da ECU, o estado volta
 *   para desconectado com mensagem clara — nunca trava o launcher.
 */
public class ObdManager {

    public enum State { DISCONNECTED, CONNECTING, CONNECTED }

    public interface Listener {
        void onStateChanged(State state, String deviceName, String message);
        void onDataChanged();
    }

    public interface DtcCallback {
        void onResult(List<String> codes, String error);
    }

    public interface SimpleCallback {
        void onResult(boolean ok, String message);
    }

    private static final UUID SPP_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final String PREFS = "obd";
    private static final String KEY_MAC = "ultimo_mac";
    private static final String KEY_NAME = "ultimo_nome";
    private static final String KEY_WIFI_HOST = "wifi_host";
    private static final String KEY_WIFI_PORT = "wifi_port";
    private static final String KEY_FUEL_PRICE = "preco_litro";
    private static final String KEY_PREV_KM = "viagem_anterior_km";
    private static final String KEY_HISTORY = "historico_viagens";
    private static final String KEY_PREV_LITERS = "viagem_anterior_litros";
    private static final String KEY_PREV_MS = "viagem_anterior_ms";
    private static final String KEY_PREV_MAX = "viagem_anterior_max";
    /** Endereço comum dos adaptadores ELM327 Wi-Fi. */
    public static final String DEFAULT_WIFI_HOST = "192.168.0.10";
    public static final int DEFAULT_WIFI_PORT = 35000;

    private static ObdManager instance;

    public static synchronized ObdManager get(Context context) {
        if (instance == null) {
            instance = new ObdManager(context.getApplicationContext());
        }
        return instance;
    }

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object commandLock = new Object();

    private Listener listener;
    private volatile State state = State.DISCONNECTED;
    private volatile String deviceName = "";
    private volatile boolean running = false;

    private BluetoothSocket btSocket;
    private Socket tcpSocket;
    private InputStream input;
    private OutputStream output;
    private Thread worker;
    private volatile boolean wifiTransport = false;

    // Dados ao vivo (-1 / NaN = sem dado; a UI mostra "--")
    public volatile int rpm = -1;
    public volatile int speedKmh = -1;
    public volatile int coolantC = Integer.MIN_VALUE;
    public volatile int intakeC = Integer.MIN_VALUE;
    public volatile int loadPct = -1;
    public volatile int throttlePct = -1;
    public volatile int mapKpa = -1;
    public volatile float timingDeg = Float.NaN;
    public volatile float voltage = Float.NaN;
    public volatile float mafGs = Float.NaN;

    // Viagem atual (desde a conexão ou desde "Nova viagem")
    private double tripKm = 0;
    private double tripLiters = 0;
    private long tripStartAt = 0;
    private int tripMaxSpeedKmh = 0;
    private long lastSampleAt = 0;

    private ObdManager(Context context) {
        this.appContext = context;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public State getState() { return state; }
    public String getDeviceName() { return deviceName; }
    public boolean isConnected() { return state == State.CONNECTED; }

    public static boolean hasBluetooth() {
        try {
            return BluetoothAdapter.getDefaultAdapter() != null;
        } catch (Exception e) {
            return false;
        }
    }

    /** Permissão de conexão conforme a versão do Android. */
    public boolean hasConnectPermission() {
        if (Build.VERSION.SDK_INT >= 31) {
            return appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true; // até o Android 11, BLUETOOTH é permissão normal
    }

    public String savedMac() {
        return prefs().getString(KEY_MAC, "");
    }

    public String savedName() {
        return prefs().getString(KEY_NAME, "");
    }

    public boolean isWifiTransport() { return wifiTransport; }

    public String savedWifiHost() {
        return prefs().getString(KEY_WIFI_HOST, DEFAULT_WIFI_HOST);
    }

    public int savedWifiPort() {
        return prefs().getInt(KEY_WIFI_PORT, DEFAULT_WIFI_PORT);
    }

    /** Preço do litro definido pelo usuário (0 = ainda não definido). */
    public float fuelPricePerLiter() {
        return prefs().getFloat(KEY_FUEL_PRICE, 0f);
    }

    public void setFuelPricePerLiter(float price) {
        prefs().edit().putFloat(KEY_FUEL_PRICE, Math.max(0f, price)).apply();
    }

    // ---------- Viagem atual / anterior ----------

    public double tripKm() { return tripKm; }
    public double tripLiters() { return tripLiters; }
    public int tripMaxSpeedKmh() { return tripMaxSpeedKmh; }

    public long tripElapsedMs() {
        if (tripStartAt <= 0) return 0;
        return Math.max(0, System.currentTimeMillis() - tripStartAt);
    }

    public float tripAverageSpeedKmh() {
        long ms = tripElapsedMs();
        if (ms < 5000 || tripKm <= 0) return Float.NaN;
        return (float) (tripKm / (ms / 3600000.0));
    }

    /** Custo estimado da viagem; NaN sem preço definido pelo usuário. */
    public float tripCostReais() {
        float price = fuelPricePerLiter();
        if (price <= 0 || tripLiters <= 0) return Float.NaN;
        return (float) (tripLiters * price);
    }

    /** Zera a viagem atual, guardando o resumo dela como "anterior". */
    public void startNewTrip() {
        archiveTrip();
        tripKm = 0;
        tripLiters = 0;
        tripMaxSpeedKmh = 0;
        tripStartAt = System.currentTimeMillis();
        lastSampleAt = 0;
        notifyData();
    }

    private void archiveTrip() {
        if (tripKm < 0.05) return;
        prefs().edit()
                .putFloat(KEY_PREV_KM, (float) tripKm)
                .putFloat(KEY_PREV_LITERS, (float) tripLiters)
                .putLong(KEY_PREV_MS, tripElapsedMs())
                .putInt(KEY_PREV_MAX, tripMaxSpeedKmh)
                .apply();
        // v6.3: histórico de viagens (últimas 30), uma por linha:
        // epochMs;km;litros;duracaoMs;velMax
        String entry = System.currentTimeMillis() + ";" + tripKm + ";"
                + tripLiters + ";" + tripElapsedMs() + ";" + tripMaxSpeedKmh;
        String history = prefs().getString(KEY_HISTORY, "");
        String updated = history == null || history.isEmpty()
                ? entry : entry + "\n" + history;
        String[] lines = updated.split("\n");
        if (lines.length > 30) {
            StringBuilder trimmed = new StringBuilder();
            for (int i = 0; i < 30; i++) {
                if (i > 0) trimmed.append("\n");
                trimmed.append(lines[i]);
            }
            updated = trimmed.toString();
        }
        prefs().edit().putString(KEY_HISTORY, updated).apply();
    }

    /** Resumo do histórico: hoje, 7 dias e 30 dias (km, L est., R$). */
    public String tripHistorySummary() {
        String history = prefs().getString(KEY_HISTORY, "");
        if (history == null || history.isEmpty()) return "";
        long now = System.currentTimeMillis();
        double[] km = new double[3];
        double[] liters = new double[3];
        for (String line : history.split("\n")) {
            String[] parts = line.split(";");
            if (parts.length < 3) continue;
            try {
                long at = Long.parseLong(parts[0]);
                double k = Double.parseDouble(parts[1]);
                double l = Double.parseDouble(parts[2]);
                long age = now - at;
                if (age < 24L * 3600_000L) { km[0] += k; liters[0] += l; }
                if (age < 7L * 24L * 3600_000L) { km[1] += k; liters[1] += l; }
                if (age < 30L * 24L * 3600_000L) { km[2] += k; liters[2] += l; }
            } catch (Exception ignored) {}
        }
        float price = fuelPricePerLiter();
        StringBuilder out = new StringBuilder("HISTÓRICO:  ");
        String[] labels = {"hoje", "7 dias", "30 dias"};
        for (int i = 0; i < 3; i++) {
            if (i > 0) out.append("   •   ");
            out.append(labels[i]).append(" ")
                    .append(String.format(java.util.Locale.forLanguageTag("pt-BR"),
                            "%.1f km · %.2f L", km[i], liters[i]));
            if (price > 0 && liters[i] > 0) {
                out.append(String.format(
                        java.util.Locale.forLanguageTag("pt-BR"),
                        " · R$ %.2f", liters[i] * price));
            }
        }
        return out.toString();
    }

    public boolean hasPreviousTrip() {
        return prefs().getFloat(KEY_PREV_KM, 0f) >= 0.05f;
    }

    public float previousTripKm() { return prefs().getFloat(KEY_PREV_KM, 0f); }
    public float previousTripLiters() { return prefs().getFloat(KEY_PREV_LITERS, 0f); }
    public long previousTripMs() { return prefs().getLong(KEY_PREV_MS, 0L); }
    public int previousTripMaxSpeedKmh() { return prefs().getInt(KEY_PREV_MAX, 0); }

    public float previousTripKmPerLiter() {
        float km = previousTripKm();
        float liters = previousTripLiters();
        if (km < 0.2f || liters <= 0.01f) return Float.NaN;
        return km / liters;
    }

    private SharedPreferences prefs() {
        return appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- Conexão ----------

    public void connect(final BluetoothDevice device) {
        if (device == null) return;
        disconnectInternal(false);
        final String name = safeName(device);
        final String mac = device.getAddress();
        wifiTransport = false;
        setState(State.CONNECTING, name, "Conectando em " + name + "...");
        running = true;
        worker = new Thread(new Runnable() {
            @Override public void run() {
                runConnection(device, name, mac);
            }
        }, "obd-worker");
        worker.start();
    }

    /**
     * Conecta num adaptador ELM327 Wi-Fi via TCP (padrão comum:
     * 192.168.0.10:35000). A central precisa estar conectada na rede
     * Wi-Fi do próprio adaptador — enquanto estiver nela, fica sem a
     * internet do roteador do celular. Bluetooth não tem esse problema.
     */
    public void connectWifi(final String host, final int port) {
        if (host == null || host.trim().isEmpty() || port <= 0 || port > 65535) {
            setState(State.DISCONNECTED, "",
                    "Endereço do adaptador Wi-Fi inválido.");
            return;
        }
        disconnectInternal(false);
        final String cleanHost = host.trim();
        final String name = "Wi-Fi " + cleanHost + ":" + port;
        wifiTransport = true;
        setState(State.CONNECTING, name, "Conectando em " + name + "...");
        running = true;
        worker = new Thread(new Runnable() {
            @Override public void run() {
                runWifiConnection(cleanHost, port, name);
            }
        }, "obd-wifi-worker");
        worker.start();
    }

    public void disconnect() {
        archiveTrip();
        disconnectInternal(true);
        setState(State.DISCONNECTED, "", "OBD2 desconectado.");
    }

    private void disconnectInternal(boolean notifyWorker) {
        running = false;
        closeSocket();
        if (worker != null) {
            worker.interrupt();
            worker = null;
        }
        resetData();
    }

    private void closeSocket() {
        try { if (input != null) input.close(); } catch (Exception ignored) {}
        try { if (output != null) output.close(); } catch (Exception ignored) {}
        try { if (btSocket != null) btSocket.close(); } catch (Exception ignored) {}
        try { if (tcpSocket != null) tcpSocket.close(); } catch (Exception ignored) {}
        input = null;
        output = null;
        btSocket = null;
        tcpSocket = null;
    }

    private boolean transportConnected() {
        if (btSocket != null) return btSocket.isConnected();
        if (tcpSocket != null) {
            return tcpSocket.isConnected() && !tcpSocket.isClosed();
        }
        return false;
    }

    private void runConnection(BluetoothDevice device, String name, String mac) {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            fail("Este aparelho não tem Bluetooth.");
            return;
        }
        try {
            if (hasConnectPermission()) {
                try { adapter.cancelDiscovery(); } catch (Exception ignored) {}
            }
            btSocket = device.createRfcommSocketToServiceRecord(SPP_UUID);
            btSocket.connect();
            input = btSocket.getInputStream();
            output = btSocket.getOutputStream();
        } catch (SecurityException e) {
            fail("Sem permissão de Bluetooth. Libere o acesso e tente de novo.");
            return;
        } catch (IOException e) {
            // Alguns adaptadores baratos só aceitam o canal 1 direto.
            try {
                btSocket = (BluetoothSocket) device.getClass()
                        .getMethod("createRfcommSocket", int.class)
                        .invoke(device, 1);
                btSocket.connect();
                input = btSocket.getInputStream();
                output = btSocket.getOutputStream();
            } catch (Exception e2) {
                fail("Não consegui conectar no adaptador. Confira se ele está "
                        + "encaixado na porta OBD2, com a chave ligada e pareado.");
                return;
            }
        }
        if (!running) { closeSocket(); return; }
        prefs().edit().putString(KEY_MAC, mac).putString(KEY_NAME, name).apply();
        initElmAndPoll(name, "Bluetooth");
    }

    private void runWifiConnection(String host, int port, String name) {
        try {
            tcpSocket = new Socket();
            tcpSocket.connect(new InetSocketAddress(host, port), 5000);
            tcpSocket.setTcpNoDelay(true);
            input = tcpSocket.getInputStream();
            output = tcpSocket.getOutputStream();
        } catch (Exception e) {
            fail("Não consegui conectar no adaptador Wi-Fi " + host + ":"
                    + port + ". Confira se a central está conectada na rede "
                    + "Wi-Fi do adaptador (ex.: WiFi_OBDII), se ele está "
                    + "encaixado com a chave ligada e se o endereço/porta "
                    + "estão certos.");
            return;
        }
        if (!running) { closeSocket(); return; }
        prefs().edit().putString(KEY_WIFI_HOST, host)
                .putInt(KEY_WIFI_PORT, port).apply();
        initElmAndPoll(name, "Wi-Fi");
    }

    /** Inicialização ELM327 + polling, igual nos dois transportes. */
    private void initElmAndPoll(String name, String transportLabel) {
        try {
            sendCommand("ATZ", 4000);      // reset (demora mais)
            sendCommand("ATE0", 1500);     // eco desligado
            sendCommand("ATL0", 1500);     // sem quebra de linha extra
            sendCommand("ATS0", 1500);     // sem espaços nas respostas
            sendCommand("ATH0", 1500);     // sem cabeçalhos
            sendCommand("ATSP0", 2500);    // protocolo automático
        } catch (IOException e) {
            fail("O adaptador respondeu no " + transportLabel
                    + ", mas não falou ELM327. Confira se é um adaptador "
                    + "OBD2 comum (ELM327).");
            return;
        }
        if (!running) { closeSocket(); return; }
        archiveTrip();
        tripKm = 0;
        tripLiters = 0;
        tripMaxSpeedKmh = 0;
        tripStartAt = System.currentTimeMillis();
        lastSampleAt = 0;
        setState(State.CONNECTED, name, "OBD2 conectado: " + name);
        pollLoop();
    }

    private void fail(String message) {
        archiveTrip();
        running = false;
        closeSocket();
        resetData();
        setState(State.DISCONNECTED, "", message);
    }

    // ---------- Polling de PIDs ----------

    private void pollLoop() {
        int cycle = 0;
        while (running && transportConnected()) {
            try {
                // Rápidos: RPM e velocidade todo ciclo (não degradar)
                parsePid(sendCommand("010C", 1200), 0x0C);
                parsePid(sendCommand("010D", 1200), 0x0D);
                // Médios/lentos: rodízio de 4 ciclos, 2 comandos por ciclo
                switch (cycle % 4) {
                    case 0:
                        parsePid(sendCommand("0105", 1200), 0x05); // temp. motor
                        parsePid(sendCommand("010F", 1200), 0x0F); // admissão
                        break;
                    case 1:
                        parsePid(sendCommand("0104", 1200), 0x04); // carga
                        parsePid(sendCommand("0110", 1200), 0x10); // MAF
                        break;
                    case 2:
                        parsePid(sendCommand("0111", 1200), 0x11); // acelerador
                        parsePid(sendCommand("010B", 1200), 0x0B); // MAP
                        break;
                    default:
                        parsePid(sendCommand("010E", 1200), 0x0E); // avanço ignição
                        parseVoltage(sendCommand("ATRV", 1200));   // tensão
                        break;
                }
                cycle++;
                updateTrip();
                notifyData();
            } catch (IOException e) {
                if (running) {
                    fail("Conexão OBD2 caiu. Toque em OBD2 para reconectar.");
                }
                return;
            }
            try {
                Thread.sleep(120);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Envia um comando e lê até o prompt '>' do ELM327. */
    private String sendCommand(String command, int timeoutMs) throws IOException {
        synchronized (commandLock) {
            if (output == null || input == null) throw new IOException("sem conexão");
            output.write((command + "\r").getBytes("US-ASCII"));
            output.flush();
            StringBuilder sb = new StringBuilder();
            long deadline = System.currentTimeMillis() + timeoutMs;
            byte[] buffer = new byte[256];
            while (System.currentTimeMillis() < deadline) {
                if (input.available() > 0) {
                    int read = input.read(buffer);
                    if (read > 0) {
                        sb.append(new String(buffer, 0, read, "US-ASCII"));
                        if (sb.indexOf(">") >= 0) break;
                    }
                } else {
                    try { Thread.sleep(15); } catch (InterruptedException e) {
                        throw new IOException("interrompido");
                    }
                }
            }
            return sb.toString();
        }
    }

    /** Extrai os bytes de dados de uma resposta "41XX..." do modo 01. */
    private void parsePid(String response, int pid) {
        if (response == null) return;
        String clean = response.replaceAll("[^0-9A-Fa-f]", "").toUpperCase(Locale.US);
        String marker = String.format(Locale.US, "41%02X", pid);
        int at = clean.indexOf(marker);
        if (at < 0) return; // NO DATA, ERROR, SEARCHING... mantém o último valor
        String hex = clean.substring(at + marker.length());
        if (hex.length() < 2) return;
        try {
            int a = Integer.parseInt(hex.substring(0, 2), 16);
            int b = hex.length() >= 4 ? Integer.parseInt(hex.substring(2, 4), 16) : 0;
            switch (pid) {
                case 0x0C: rpm = ((a * 256) + b) / 4; break;
                case 0x0D: speedKmh = a; break;
                case 0x05: coolantC = a - 40; break;
                case 0x0F: intakeC = a - 40; break;
                case 0x04: loadPct = Math.round(a * 100f / 255f); break;
                case 0x10: mafGs = ((a * 256) + b) / 100f; break;
                case 0x11: throttlePct = Math.round(a * 100f / 255f); break;
                case 0x0B: mapKpa = a; break;
                case 0x0E: timingDeg = a / 2f - 64f; break;
                default: break;
            }
        } catch (NumberFormatException ignored) {}
    }

    private void parseVoltage(String response) {
        if (response == null) return;
        try {
            String clean = response.replaceAll("[^0-9.]", " ").trim();
            if (clean.isEmpty()) return;
            float v = Float.parseFloat(clean.split("\\s+")[0]);
            if (v > 0 && v < 30) voltage = v;
        } catch (Exception ignored) {}
    }

    // ---------- Consumo estimado (MAF) e viagem ----------

    /**
     * Estimativa de consumo instantâneo em km/L a partir do MAF.
     * Gasolina: mistura ~14,7:1, densidade ~0,745 kg/L.
     * Combustível (L/h) ≈ MAF(g/s) / 14,7 * 3600 / 745 ≈ MAF * 0,329.
     * É estimativa, não medição — a UI deixa isso claro.
     * Retorna NaN sem dados suficientes.
     */
    public float instantKmPerLiter() {
        if (!isConnected() || speedKmh <= 0 || Float.isNaN(mafGs) || mafGs <= 0) {
            return Float.NaN;
        }
        float litersPerHour = mafGs * 0.329f;
        if (litersPerHour <= 0.05f) return Float.NaN;
        float kml = speedKmh / litersPerHour;
        return Math.min(kml, 60f);
    }

    public float tripAverageKmPerLiter() {
        if (tripKm < 0.2 || tripLiters <= 0.01) return Float.NaN;
        return (float) (tripKm / tripLiters);
    }

    private void updateTrip() {
        long now = System.currentTimeMillis();
        if (speedKmh > tripMaxSpeedKmh) tripMaxSpeedKmh = speedKmh;
        if (lastSampleAt > 0 && speedKmh >= 0) {
            double dtHours = (now - lastSampleAt) / 3600000.0;
            if (dtHours > 0 && dtHours < 0.01) {
                tripKm += speedKmh * dtHours;
                if (!Float.isNaN(mafGs) && mafGs > 0) {
                    tripLiters += mafGs * 0.329 * dtHours;
                }
            }
        }
        lastSampleAt = now;
    }

    // ---------- Diagnóstico (modos 03 e 04) ----------

    /** Lê os códigos de falha armazenados (modo 03), em thread separada. */
    public void readDtcCodes(final DtcCallback callback) {
        if (!isConnected()) {
            callback.onResult(null, "OBD2 não está conectado.");
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    String response = sendCommand("03", 4000);
                    final List<String> codes = parseDtc(response);
                    mainHandler.post(new Runnable() {
                        @Override public void run() { callback.onResult(codes, null); }
                    });
                } catch (final IOException e) {
                    mainHandler.post(new Runnable() {
                        @Override public void run() {
                            callback.onResult(null,
                                    "Não consegui ler os códigos. A ECU não respondeu.");
                        }
                    });
                }
            }
        }, "obd-dtc").start();
    }

    /**
     * Limpa os códigos de falha (modo 04). ATENÇÃO: apaga a memória de
     * falhas da ECU. Só deve ser chamado após confirmação explícita do
     * usuário na UI — nunca automaticamente.
     */
    public void clearDtcCodes(final SimpleCallback callback) {
        if (!isConnected()) {
            callback.onResult(false, "OBD2 não está conectado.");
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    String response = sendCommand("04", 4000);
                    final boolean ok = response != null
                            && response.replaceAll("\\s", "").toUpperCase(Locale.US)
                                    .contains("44");
                    mainHandler.post(new Runnable() {
                        @Override public void run() {
                            callback.onResult(ok, ok
                                    ? "Códigos apagados da memória da ECU."
                                    : "A ECU não confirmou a limpeza.");
                        }
                    });
                } catch (IOException e) {
                    mainHandler.post(new Runnable() {
                        @Override public void run() {
                            callback.onResult(false,
                                    "Não consegui limpar os códigos. A ECU não respondeu.");
                        }
                    });
                }
            }
        }, "obd-clear").start();
    }

    /** Decodifica a resposta do modo 03 ("43" + pares de bytes). */
    static List<String> parseDtc(String response) {
        List<String> codes = new ArrayList<>();
        if (response == null) return codes;
        String clean = response.replaceAll("[^0-9A-Fa-f]", "").toUpperCase(Locale.US);
        int at = clean.indexOf("43");
        if (at < 0) return codes;
        String hex = clean.substring(at + 2);
        // Em CAN, o primeiro byte é a quantidade de códigos — só trata
        // como contagem se o tamanho bater exatamente (2 + count*4),
        // para não confundir com o primeiro código em protocolos antigos.
        if (hex.length() >= 6) {
            try {
                int count = Integer.parseInt(hex.substring(0, 2), 16);
                if (count > 0 && count <= 20 && hex.length() == 2 + count * 4) {
                    hex = hex.substring(2);
                }
            } catch (NumberFormatException ignored) {}
        }
        for (int i = 0; i + 4 <= hex.length(); i += 4) {
            String pair = hex.substring(i, i + 4);
            if ("0000".equals(pair)) continue;
            int first = Character.digit(pair.charAt(0), 16);
            if (first < 0) continue;
            char system = "PCBU".charAt((first >> 2) & 0x3);
            int second = first & 0x3;
            String code = system + String.valueOf(second) + pair.substring(1);
            if (!codes.contains(code)) codes.add(code);
        }
        return codes;
    }

    // ---------- Utilidades ----------

    private String safeName(BluetoothDevice device) {
        try {
            String name = device.getName();
            return name != null && !name.trim().isEmpty() ? name : device.getAddress();
        } catch (SecurityException e) {
            return device.getAddress();
        }
    }

    private void resetData() {
        rpm = -1;
        speedKmh = -1;
        coolantC = Integer.MIN_VALUE;
        intakeC = Integer.MIN_VALUE;
        loadPct = -1;
        throttlePct = -1;
        mapKpa = -1;
        timingDeg = Float.NaN;
        voltage = Float.NaN;
        mafGs = Float.NaN;
        lastSampleAt = 0;
    }

    private void setState(final State newState, final String name, final String message) {
        state = newState;
        deviceName = name != null ? name : "";
        final Listener current = listener;
        if (current != null) {
            mainHandler.post(new Runnable() {
                @Override public void run() {
                    current.onStateChanged(newState, deviceName, message);
                }
            });
        }
    }

    private void notifyData() {
        final Listener current = listener;
        if (current != null) {
            mainHandler.post(new Runnable() {
                @Override public void run() { current.onDataChanged(); }
            });
        }
    }
}
