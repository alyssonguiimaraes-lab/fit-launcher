package br.com.alysson.fitlauncher;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;

/**
 * v6.2: notificações do iPhone na capa via ANCS (Apple Notification
 * Center Service), o serviço Bluetooth que o iOS oferece para
 * relógios e pulseiras. A central pareada com o iPhone lê quem
 * mandou mensagem, chamada chegando e alertas, e a capa mostra um
 * aviso curto sem o Alysson pegar o celular.
 *
 * Requer no iPhone: Ajustes > Bluetooth > (i) da central >
 * "Compartilhar notificações do sistema" ativado.
 */
class AncsManager {

    interface Listener {
        void onIphoneNotification(String app, String title, String message);
        void onAncsState(String state);
    }

    private static final UUID ANCS_SERVICE =
            UUID.fromString("7905F431-B5CE-4E99-A40F-4B1E122D00D0");
    private static final UUID NOTIFICATION_SOURCE =
            UUID.fromString("9FBF120D-6301-42D2-8C58-25E699A21DBD");
    private static final UUID CONTROL_POINT =
            UUID.fromString("69D1D8F3-45E1-49A8-9821-9BBDFDAAD9D9");
    private static final UUID DATA_SOURCE =
            UUID.fromString("22EAC6E9-24D6-4BB5-BE44-B36ACE7C7BFB");
    private static final UUID CCCD =
            UUID.fromString("00002902-0000-1000-8000-00805F9B34FB");

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic controlPoint;
    private boolean started = false;
    private final ByteArrayOutputStream dataBuffer = new ByteArrayOutputStream();
    private int expectedUid = -1;

    AncsManager(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    /** Procura um iPhone pareado e conecta com auto-reconexão. */
    void start() {
        if (started) return;
        started = true;
        try {
            BluetoothManager manager = (BluetoothManager)
                    context.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager != null ? manager.getAdapter() : null;
            if (adapter == null || !adapter.isEnabled()) {
                listener.onAncsState("Bluetooth desligado");
                return;
            }
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            BluetoothDevice iphone = null;
            if (bonded != null) {
                for (BluetoothDevice device : bonded) {
                    String name = safeName(device);
                    if (name != null && name.toLowerCase().contains("iphone")) {
                        iphone = device;
                        break;
                    }
                }
            }
            if (iphone == null) {
                listener.onAncsState("Nenhum iPhone pareado");
                return;
            }
            listener.onAncsState("Conectando ao iPhone...");
            gatt = iphone.connectGatt(context, true, callback);
        } catch (SecurityException e) {
            listener.onAncsState("Sem permissão de Bluetooth");
        } catch (Exception e) {
            listener.onAncsState("ANCS indisponível");
        }
    }

    void stop() {
        started = false;
        try {
            if (gatt != null) {
                gatt.disconnect();
                gatt.close();
            }
        } catch (Exception ignored) {}
        gatt = null;
    }

    private String safeName(BluetoothDevice device) {
        try {
            return device.getName();
        } catch (SecurityException e) {
            return null;
        }
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                try { g.discoverServices(); } catch (Exception ignored) {}
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                postState("iPhone desconectado");
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt g, int status) {
            BluetoothGattService service = g.getService(ANCS_SERVICE);
            if (service == null) {
                postState("iPhone sem ANCS (ative Compartilhar notificações)");
                return;
            }
            controlPoint = service.getCharacteristic(CONTROL_POINT);
            enableNotify(g, service.getCharacteristic(NOTIFICATION_SOURCE));
            enableNotify(g, service.getCharacteristic(DATA_SOURCE));
            postState("Notificações do iPhone ativas");
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g,
                                            BluetoothGattCharacteristic ch) {
            byte[] value = ch.getValue();
            if (value == null || value.length == 0) return;
            if (NOTIFICATION_SOURCE.equals(ch.getUuid())) {
                onNotificationSource(value);
            } else if (DATA_SOURCE.equals(ch.getUuid())) {
                onDataSource(value);
            }
        }
    };

    private void enableNotify(BluetoothGatt g, BluetoothGattCharacteristic ch) {
        if (ch == null) return;
        try {
            g.setCharacteristicNotification(ch, true);
            BluetoothGattDescriptor descriptor = ch.getDescriptor(CCCD);
            if (descriptor != null) {
                descriptor.setValue(
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                g.writeDescriptor(descriptor);
            }
        } catch (Exception ignored) {}
    }

    /** Notification Source: [evento, flags, categoria, contagem, UID(4)]. */
    private void onNotificationSource(byte[] value) {
        if (value.length < 8) return;
        int eventId = value[0] & 0xFF;
        if (eventId != 0) return; // 0 = adicionada; 1/2 = modificada/removida
        int uid = (value[4] & 0xFF) | ((value[5] & 0xFF) << 8)
                | ((value[6] & 0xFF) << 16) | ((value[7] & 0xFF) << 24);
        requestAttributes(uid);
    }

    /** Pede AppIdentifier, Title e Message da notificação. */
    private void requestAttributes(int uid) {
        if (gatt == null || controlPoint == null) return;
        expectedUid = uid;
        dataBuffer.reset();
        ByteArrayOutputStream request = new ByteArrayOutputStream();
        request.write(0); // GetNotificationAttributes
        request.write(uid & 0xFF);
        request.write((uid >> 8) & 0xFF);
        request.write((uid >> 16) & 0xFF);
        request.write((uid >> 24) & 0xFF);
        request.write(0); // AppIdentifier
        request.write(1); // Title
        request.write(64); request.write(0); // até 64 bytes
        request.write(3); // Message
        request.write(128); request.write(0); // até 128 bytes
        try {
            controlPoint.setValue(request.toByteArray());
            gatt.writeCharacteristic(controlPoint);
        } catch (Exception ignored) {}
    }

    /** Data Source: resposta fragmentada com os atributos pedidos. */
    private void onDataSource(byte[] value) {
        try {
            dataBuffer.write(value);
        } catch (Exception ignored) {}
        byte[] data = dataBuffer.toByteArray();
        // Formato: [comando, UID(4), (atributo, tamanho(2), texto)...]
        if (data.length < 5) return;
        int pos = 5;
        String app = "", title = "", message = "";
        int found = 0;
        while (pos + 3 <= data.length) {
            int attr = data[pos] & 0xFF;
            int len = (data[pos + 1] & 0xFF) | ((data[pos + 2] & 0xFF) << 8);
            if (pos + 3 + len > data.length) return; // espera o resto
            String text = new String(data, pos + 3, len, StandardCharsets.UTF_8);
            if (attr == 0) app = text;
            else if (attr == 1) title = text;
            else if (attr == 3) message = text;
            found++;
            pos += 3 + len;
        }
        if (found >= 3) {
            dataBuffer.reset();
            final String fApp = friendlyApp(app);
            final String fTitle = title;
            final String fMessage = message;
            handler.post(new Runnable() {
                @Override public void run() {
                    listener.onIphoneNotification(fApp, fTitle, fMessage);
                }
            });
        }
    }

    private String friendlyApp(String bundleId) {
        if (bundleId == null) return "iPhone";
        if (bundleId.contains("whatsapp")) return "WhatsApp";
        if (bundleId.contains("instagram")) return "Instagram";
        if (bundleId.contains("MobileSMS") || bundleId.contains("sms")) {
            return "Mensagens";
        }
        if (bundleId.contains("mobilephone")) return "Telefone";
        if (bundleId.contains("mail")) return "Mail";
        if (bundleId.contains("spotify")) return "Spotify";
        if (bundleId.contains("youtube")) return "YouTube";
        String[] parts = bundleId.split("\\.");
        return parts.length > 0 ? parts[parts.length - 1] : "iPhone";
    }

    private void postState(final String state) {
        handler.post(new Runnable() {
            @Override public void run() { listener.onAncsState(state); }
        });
    }
}
