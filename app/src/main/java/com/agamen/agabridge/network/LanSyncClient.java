package com.agamen.agabridge.network;

import static com.agamen.brand.Language.uiText;
import com.agamen.agabridge.R;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import com.agamen.agabridge.protocol.SessionCrypto;
import com.agamen.agabridge.protocol.SyncMessage;
import com.agamen.agabridge.protocol.FileReceipts;
import com.agamen.agabridge.protocol.FileReceipts.Result;
import com.agamen.agabridge.protocol.SyncMessage.Type;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Masaustundeki LanSyncTransport TCP sunucusuna baglanan olay tabanli Android istemcisi.
 */
public final class LanSyncClient {
    public interface Listener {
        void onConnected(String peerName, String sessionToken);

        void onDisconnected(String reason, boolean explicitByPeer);

        void onAuthRejected(String reason);

        void onClipboardReceived(String senderName, String text, long timestampEpochMs);

        void onFileIncomingStart(String fileId, String fileName, long totalBytes);

        void onFileIncomingChunk(String fileId, byte[] bytes);

        void onFileIncomingEnd(String fileId, java.util.function.Consumer<Boolean> receipt);

        void onRemoteMouseStateChanged(boolean enabled);

        void onRemoteGamepadStateChanged(boolean enabled);

        void onNotificationReceived(String senderName, String payload);

        void onMediaStateReceived(String payload);

        void onMediaCommandReceived(String command);

        void onScreenControlReceived(String payload);

        void onScreenTouchReceived(String payload);

        void onPongReceived(String payload);

        void onError(String message);
    }

    public static final class StreamAuthInfo {
        public final String host;
        public final int port;
        public final String authProof;
        public final byte[] videoAesKey;
        public final byte[] videoIvPrefix;
        public final String streamNonce;

        public StreamAuthInfo(
                String host,
                int port,
                String authProof,
                byte[] videoAesKey,
                byte[] videoIvPrefix,
                String streamNonce
        ) {
            this.host = host;
            this.port = port;
            this.authProof = authProof;
            this.videoAesKey = videoAesKey;
            this.videoIvPrefix = videoIvPrefix;
            this.streamNonce = streamNonce;
        }
    }

    public interface FileSendProgress {
        void onProgress(int percent);
    }

    public static final UUID BLUETOOTH_SERVICE_UUID =
            UUID.fromString("e4c9f8b0-7d2a-4c3e-9a1b-5f6e7d8c9a0b");

    private static final int CONNECT_TIMEOUT_MS = 4500;
    private static final int WIFI_HANDSHAKE_TIMEOUT_MS = 10_000;
    private static final int WIFI_SESSION_READ_TIMEOUT_MS = 55_000;
    private static final long BT_CONNECT_TIMEOUT_MS = 8000L;
    private static final long BT_HANDSHAKE_TIMEOUT_MS = 12_000L;
    private static final long KEEPALIVE_INTERVAL_MS = 20_000L;
    private static final long SESSION_IDLE_TIMEOUT_MS = 55_000L;
    private static final int MAX_HANDSHAKE_LINE_BYTES = 16_384;
    private static final int MAX_SESSION_LINE_BYTES = 2 * 1024 * 1024;
    private static final char[] HEX_CHARS = "0123456789abcdef".toCharArray();

    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService readExecutor = Executors.newCachedThreadPool();
    private final ExecutorService writeExecutor = Executors.newSingleThreadExecutor();
    private final FileReceipts fileReceipts = new FileReceipts();
    private final Object connLock = new Object();
    private final Object writeLock = new Object();
    private final AtomicLong connectionGeneration = new AtomicLong(0);

    private volatile boolean connected = false;
    private volatile boolean connecting = false;
    private volatile boolean bluetoothTransport = false;
    private volatile boolean shutdown = false;
    private volatile Closeable activeConnection;
    private volatile PrintWriter writer;
    private volatile SessionCrypto sessionCrypto;
    private volatile String activeToken = "";
    private volatile String connectedHost = "";
    private volatile int connectedPort = 8765;
    private volatile long lastInboundEpochMs = 0L;

    public LanSyncClient(Listener listener) {
        this.listener = listener;
    }

    public boolean isConnected() {
        return connected;
    }

    public boolean isConnecting() {
        return connecting && !connected;
    }

    public boolean isConnectingOrConnected() {
        return connected || connecting;
    }

    public boolean isBluetoothTransport() {
        return connected && bluetoothTransport;
    }

    public void cancelPendingConnect() {
        connectionGeneration.incrementAndGet();
        connecting = false;
        disconnectSocketOnly();
    }

    private boolean registerActiveConnection(Closeable c, long gen) {
        synchronized (connLock) {
            if (shutdown || gen != connectionGeneration.get()) {
                return false;
            }
            activeConnection = c;
            return true;
        }
    }

    public void connect(final String host, final int port, final String pairingCode, final String token) {
        if (shutdown) {
            return;
        }
        final long gen = connectionGeneration.incrementAndGet();
        disconnectSocketOnly();
        connecting = true;

        final String safeCode = pairingCode == null ? "" : pairingCode;
        final String safeToken = token == null ? "" : token;

        readExecutor.submit(() -> {
            if (shutdown || gen != connectionGeneration.get()) {
                return;
            }
            Socket clientSocket = new Socket();
            if (!registerActiveConnection(clientSocket, gen)) {
                closeQuietly(clientSocket);
                return;
            }
            try {
                clientSocket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
                if (shutdown || gen != connectionGeneration.get()) {
                    closeQuietly(clientSocket);
                    return;
                }
                clientSocket.setTcpNoDelay(true);
                clientSocket.setKeepAlive(true);
                clientSocket.setSoTimeout(WIFI_HANDSHAKE_TIMEOUT_MS);
                runEncryptedSession(
                        clientSocket.getInputStream(),
                        clientSocket.getOutputStream(),
                        clientSocket,
                        () -> {
                            try {
                                clientSocket.setSoTimeout(WIFI_SESSION_READ_TIMEOUT_MS);
                            } catch (IOException ignored) {
                            }
                        },
                        host + ":" + port,
                        host,
                        port,
                        safeCode,
                        safeToken,
                        false,
                        gen
                );
            } catch (Exception ex) {
                closeQuietly(clientSocket);
                if (!shutdown && gen == connectionGeneration.get()) {
                    boolean wasConnected = connected;
                    connecting = false;
                    disconnectSocketOnly();
                    if (wasConnected) {
                        mainHandler.post(() -> listener.onDisconnected(uiText(R.string.message_connection_lost), false));
                    } else {
                        postError(gen, uiText(R.string.message_could_not_connect) + host + ":" + port + ")");
                    }
                }
            }
        });
    }

    @SuppressLint("MissingPermission")
    public void connectBluetooth(final BluetoothDevice device, final String pairingCode, final String token) {
        connectBluetooth(BluetoothAdapter.getDefaultAdapter(), device, pairingCode, token);
    }

    @SuppressLint("MissingPermission")
    public void connectBluetooth(
            final BluetoothAdapter adapter,
            final BluetoothDevice device,
            final String pairingCode,
            final String token
    ) {
        if (shutdown || device == null) {
            return;
        }
        final long gen = connectionGeneration.incrementAndGet();
        disconnectSocketOnly();
        connecting = true;

        final String safeCode = pairingCode == null ? "" : pairingCode;
        final String safeToken = token == null ? "" : token;
        String rawName;
        try {
            rawName = device.getName();
        } catch (SecurityException ex) {
            rawName = "";
        }
        final String label = (rawName != null && !rawName.trim().isEmpty())
                ? rawName.trim()
                : device.getAddress();

        readExecutor.submit(() -> {
            if (shutdown || gen != connectionGeneration.get()) {
                return;
            }
            BluetoothSocket btSocket = null;
            try {
                if (adapter != null) {
                    try {
                        if (adapter.isDiscovering()) {
                            adapter.cancelDiscovery();
                        }
                    } catch (SecurityException ignored) {
                    }
                }
                btSocket = openBluetoothSocketWithFallback(device, gen);
                if (shutdown || gen != connectionGeneration.get()) {
                    closeQuietly(btSocket);
                    return;
                }
                runEncryptedSession(
                        btSocket.getInputStream(),
                        btSocket.getOutputStream(),
                        btSocket,
                        null,
                        label,
                        "",
                        0,
                        safeCode,
                        safeToken,
                        true,
                        gen
                );
            } catch (SecurityException ex) {
                closeQuietly(btSocket);
                if (!shutdown && gen == connectionGeneration.get()) {
                    connecting = false;
                    disconnectSocketOnly();
                    postError(gen, uiText(R.string.message_bluetooth_permission_denied));
                }
            } catch (Exception ex) {
                closeQuietly(btSocket);
                if (!shutdown && gen == connectionGeneration.get()) {
                    boolean wasConnected = connected;
                    connecting = false;
                    disconnectSocketOnly();
                    if (wasConnected) {
                        mainHandler.post(() -> listener.onDisconnected(uiText(R.string.message_bluetooth_connection_lost), false));
                    } else {
                        String msg = ex.getMessage() == null ? "" : ex.getMessage();
                        String lower = msg.toLowerCase(java.util.Locale.ROOT);
                        if (ex instanceof java.net.SocketTimeoutException || lower.contains("zaman aşımı") || lower.contains("timeout")) {
                            postError(gen, uiText(R.string.message_bluetooth_connection_timed_out) + label + uiText(R.string.message_open_agabridge_on_your_computer_and_enable_blu));
                        } else if (lower.contains("service discovery")) {
                            postError(gen, uiText(R.string.message_cannot_find_the_desktop_bluetooth_service) + label + uiText(R.string.message_make_sure_the_latest_desktop_app_is_running));
                        } else {
                            postError(gen, uiText(R.string.message_cannot_connect_via_bluetooth) + label + uiText(R.string.message_open_agabridge_on_your_computer_and_enable_blu));
                        }
                    }
                }
            }
        });
    }

    @SuppressLint("MissingPermission")
    private BluetoothSocket openBluetoothSocketWithFallback(BluetoothDevice device, long gen) throws IOException {
        IOException firstError = null;
        boolean firstTimedOut = false;
        try {
            return connectSocketWithTimeout(
                    device.createRfcommSocketToServiceRecord(BLUETOOTH_SERVICE_UUID),
                    gen,
                    BT_CONNECT_TIMEOUT_MS
            );
        } catch (IOException ex) {
            firstError = ex;
            firstTimedOut = ex instanceof java.net.SocketTimeoutException;
        }

        if (shutdown || gen != connectionGeneration.get()) {
            throw firstError;
        }

        // Bluetooth yigininin ilk denemeyi temizlemesi icin kisa bekleme, ardindan insecure RFCOMM denemesi.
        sleepQuietly(350L);
        if (shutdown || gen != connectionGeneration.get()) {
            throw firstError;
        }

        IOException secondError = null;
        boolean secondTimedOut = false;
        try {
            return connectSocketWithTimeout(
                    device.createInsecureRfcommSocketToServiceRecord(BLUETOOTH_SERVICE_UUID),
                    gen,
                    BT_CONNECT_TIMEOUT_MS
            );
        } catch (IOException ex) {
            secondError = ex;
            secondTimedOut = ex instanceof java.net.SocketTimeoutException;
        }

        if (shutdown || gen != connectionGeneration.get() || (firstTimedOut && secondTimedOut)) {
            throw secondError;
        }

        // SDP kaydi eskime ihtimaline karsi SDP yenileyip makul bir bekleme sonrasi son kez dene.
        try {
            device.fetchUuidsWithSdp();
        } catch (SecurityException ignored) {
        }
        sleepQuietly(1400L);
        if (shutdown || gen != connectionGeneration.get()) {
            throw secondError;
        }

        return connectSocketWithTimeout(
                device.createInsecureRfcommSocketToServiceRecord(BLUETOOTH_SERVICE_UUID),
                gen,
                7000L
        );
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    @SuppressLint("MissingPermission")
    private BluetoothSocket connectSocketWithTimeout(BluetoothSocket sock, long gen, long timeoutMs) throws IOException {
        if (!registerActiveConnection(sock, gen)) {
            closeQuietly(sock);
            throw new IOException(uiText(R.string.message_connection_canceled));
        }
        final AtomicBoolean timedOut = new AtomicBoolean(false);
        final Runnable watchdog = () -> {
            if (!shutdown && gen == connectionGeneration.get()) {
                timedOut.set(true);
                closeQuietly(sock);
            }
        };
        mainHandler.postDelayed(watchdog, timeoutMs);
        try {
            sock.connect();
            if (shutdown || gen != connectionGeneration.get()) {
                closeQuietly(sock);
                throw new IOException(uiText(R.string.message_connection_canceled));
            }
            return sock;
        } catch (IOException ex) {
            closeQuietly(sock);
            if (timedOut.get()) {
                java.net.SocketTimeoutException timeout = new java.net.SocketTimeoutException(
                        uiText(R.string.message_bluetooth_timeout));
                timeout.initCause(ex);
                throw timeout;
            }
            throw ex;
        } finally {
            mainHandler.removeCallbacks(watchdog);
        }
    }

    private void runEncryptedSession(
            InputStream rawIn,
            OutputStream rawOut,
            Closeable closer,
            Runnable afterAuthSuccess,
            String targetLabel,
            String wifiHost,
            int wifiPort,
            String safeCode,
            String safeToken,
            boolean isBluetooth,
            long gen
    ) throws Exception {
        BufferedInputStream bufferedIn = new BufferedInputStream(rawIn, 16_384);
        PrintWriter out = new PrintWriter(
                new OutputStreamWriter(rawOut, StandardCharsets.UTF_8),
                true
        );

        final Runnable handshakeWatchdog = () -> {
            if (!shutdown && gen == connectionGeneration.get() && !connected) {
                closeQuietly(closer);
            }
        };
        mainHandler.postDelayed(
                handshakeWatchdog,
                isBluetooth ? BT_HANDSHAKE_TIMEOUT_MS : WIFI_HANDSHAKE_TIMEOUT_MS
        );

        final Runnable keepaliveTask = new Runnable() {
            @Override
            public void run() {
                if (shutdown || gen != connectionGeneration.get() || !connected) {
                    return;
                }
                long idleMs = System.currentTimeMillis() - lastInboundEpochMs;
                if (lastInboundEpochMs > 0L && idleMs >= SESSION_IDLE_TIMEOUT_MS) {
                    closeQuietly(closer);
                    return;
                }
                sendPing("ka:" + System.currentTimeMillis());
                mainHandler.postDelayed(this, KEEPALIVE_INTERVAL_MS);
            }
        };

        try {
            // 1. ECDH (secp256r1) oturum anahtari el sikismasi
            KeyPair clientKp = SessionCrypto.generateEphemeralKeyPair();
            byte[] clientNonce = SessionCrypto.randomNonce(16);
            SyncMessage clientHello = SyncMessage.create(
                    Type.KEY_EXCHANGE,
                    getLocalDeviceName(),
                    "",
                    SessionCrypto.encodeHelloPayload(clientKp, clientNonce)
            );
            out.println(clientHello.toJson());

            String serverHelloLine = readUtf8Line(bufferedIn, MAX_HANDSHAKE_LINE_BYTES);
            if (serverHelloLine == null) {
                closeQuietly(closer);
                if (gen == connectionGeneration.get()) {
                    connecting = false;
                    postError(gen, uiText(R.string.message_server_did_not_respond_to_the_handshake) + targetLabel + ").");
                }
                return;
            }
            SyncMessage serverHello = SyncMessage.fromJson(serverHelloLine);
            if (serverHello.getType() != Type.KEY_EXCHANGE) {
                closeQuietly(closer);
                if (gen == connectionGeneration.get()) {
                    connecting = false;
                    final String reason = serverHello.getPayload().isEmpty()
                            ? uiText(R.string.message_desktop_does_not_support_encrypted_handshakes)
                            : serverHello.getPayload();
                    postError(gen, pairingMessage(reason));
                }
                return;
            }
            SessionCrypto crypto = SessionCrypto.establish(clientKp, clientNonce, serverHello.getPayload(), false);

            // 2. Sifreli tunel icinde PAIR_REQUEST (HMAC + channel binding)
            String cleanCode = safeCode.replace("-", "").trim();
            String tokenProof = !safeToken.isEmpty()
                    ? crypto.computeAuthProof(safeToken, "CLIENT_TOKEN:")
                    : "";
            String codeProof = !cleanCode.isEmpty()
                    ? crypto.computeAuthProof(cleanCode, "CLIENT_CODE:")
                    : "";
            SyncMessage auth = SyncMessage.create(Type.PAIR_REQUEST, getLocalDeviceName(), tokenProof, codeProof);
            out.println(crypto.encryptLine(auth.toJson()));

            String replyWireLine = readUtf8Line(bufferedIn, MAX_HANDSHAKE_LINE_BYTES);
            if (replyWireLine == null) {
                closeQuietly(closer);
                if (gen == connectionGeneration.get()) {
                    connecting = false;
                    postError(gen, uiText(R.string.message_server_closed_the_connection_before_responding));
                }
                return;
            }

            String replyPlainLine = crypto.decryptLine(replyWireLine);
            SyncMessage reply = SyncMessage.fromJson(replyPlainLine);
            if (reply.getType() != Type.PAIR_OK) {
                closeQuietly(closer);
                if (gen == connectionGeneration.get()) {
                    connecting = false;
                    final String reason = reply.getPayload().isEmpty() ? uiText(R.string.message_pairing_rejected) : reply.getPayload();
                    mainHandler.post(() -> listener.onAuthRejected(reason));
                }
                return;
            }

            String replyToken = reply.getToken();
            boolean tokenAuthOk = !safeToken.isEmpty()
                    && safeToken.equals(replyToken)
                    && crypto.verifyAuthProof(safeToken, "SERVER_OK:", reply.getPayload());
            boolean codeAuthOk = !cleanCode.isEmpty()
                    && replyToken != null && !replyToken.isEmpty()
                    && crypto.verifyAuthProof(cleanCode, "SERVER_OK_CODE:" + replyToken, reply.getPayload());
            if (!tokenAuthOk && !codeAuthOk) {
                closeQuietly(closer);
                if (gen == connectionGeneration.get()) {
                    connecting = false;
                    postError(gen, uiText(R.string.message_server_authentication_failed));
                }
                return;
            }

            if (!registerActiveConnection(closer, gen)) {
                closeQuietly(closer);
                return;
            }

            mainHandler.removeCallbacks(handshakeWatchdog);

            if (afterAuthSuccess != null) {
                afterAuthSuccess.run();
            }
            synchronized (writeLock) {
                writer = out;
                sessionCrypto = crypto;
            }
            activeToken = reply.getToken();
            connectedHost = isBluetooth ? "" : wifiHost;
            connectedPort = isBluetooth ? 0 : wifiPort;
            bluetoothTransport = isBluetooth;
            lastInboundEpochMs = System.currentTimeMillis();
            connected = true;
            connecting = false;

            mainHandler.postDelayed(keepaliveTask, KEEPALIVE_INTERVAL_MS);

            final String desktopName = reply.getSenderDevice().isEmpty() ? "Masaüstü" : reply.getSenderDevice();
            final String confirmedToken = activeToken;
            mainHandler.post(() -> listener.onConnected(desktopName, confirmedToken));

            String wireLine;
            while (!shutdown && gen == connectionGeneration.get() && connected
                    && (wireLine = readUtf8Line(bufferedIn, MAX_SESSION_LINE_BYTES)) != null) {
                lastInboundEpochMs = System.currentTimeMillis();
                String plainLine = crypto.decryptLine(wireLine);
                handleServerLine(plainLine, out, gen);
            }

            if (!shutdown && gen == connectionGeneration.get() && connected) {
                disconnectSocketOnly();
                mainHandler.post(() -> listener.onDisconnected(uiText(R.string.message_desktop_closed_the_connection), false));
            }
        } finally {
            mainHandler.removeCallbacks(handshakeWatchdog);
            mainHandler.removeCallbacks(keepaliveTask);
        }
    }

    public void sendClipboard(final String text) {
        if (!connected || writer == null) {
            mainHandler.post(() -> listener.onError(uiText(R.string.message_connect_to_your_computer_first)));
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        final long gen = connectionGeneration.get();
        writeExecutor.submit(() -> {
            PrintWriter out = writer;
            if (out == null || !connected) {
                return;
            }
            SyncMessage msg = SyncMessage.create(Type.CLIP_TEXT, getLocalDeviceName(), activeToken, text);
            if (!writeLineAndCheck(out, msg.toJson(), gen)) {
                return;
            }
        });
    }

    public Result sendFileStreamBlocking(InputStream in, String fileName, long totalBytes, FileSendProgress progress) {
        if (!connected || writer == null || in == null) {
            return Result.SEND_FAILED;
        }
        final long gen = connectionGeneration.get();
        final String token = activeToken;
        final String sender = getLocalDeviceName();
        final String fileId = UUID.randomUUID().toString();
        final String safeName = (fileName == null || fileName.trim().isEmpty())
                ? "dosya_" + System.currentTimeMillis()
                : fileName.replace("|", "_").trim();

        var receipt = fileReceipts.track(fileId);
        try {
            PrintWriter out = writer;
            if (out == null || !connected || gen != connectionGeneration.get()) {
                return Result.SEND_FAILED;
            }
            if (!writeLineAndCheck(out, SyncMessage.create(Type.FILE_START, sender, token, fileId + "|" + safeName + "|" + totalBytes).toJson(), gen)) {
                return Result.SEND_FAILED;
            }

            byte[] buffer = new byte[49_152];
            long sentBytes = 0;
            long lastNotifyMs = 0L;
            try {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out = writer;
                    if (out == null || !connected || gen != connectionGeneration.get()) {
                        return Result.SEND_FAILED;
                    }
                    byte[] slice = (read == buffer.length) ? buffer : Arrays.copyOf(buffer, read);
                    String b64 = Base64.encodeToString(slice, Base64.NO_WRAP);
                    if (!writeLineAndCheck(out, SyncMessage.create(Type.FILE_CHUNK, sender, token, fileId + "|" + b64).toJson(), gen)) {
                        return Result.SEND_FAILED;
                    }
                    sentBytes += read;
                    long now = System.currentTimeMillis();
                    if (progress != null && (now - lastNotifyMs >= 120L || sentBytes >= totalBytes)) {
                        lastNotifyMs = now;
                        int pct = totalBytes <= 0 ? 50 : (int) Math.min(99, (sentBytes * 100L) / totalBytes);
                        progress.onProgress(pct);
                    }
                }
            } catch (IOException ex) {
                return Result.SEND_FAILED;
            }

            out = writer;
            if (out == null || !connected || gen != connectionGeneration.get()) {
                return Result.SEND_FAILED;
            }
            if (!writeLineAndCheck(out, SyncMessage.create(Type.FILE_END, sender, token, fileId).toJson(), gen)) {
                return Result.SEND_FAILED;
            }
            Result result = fileReceipts.await(receipt);
            if (result == Result.SAVED && progress != null) {
                progress.onProgress(100);
            }
            return result;
        } finally {
            fileReceipts.forget(fileId, receipt);
        }
    }

    public void sendMouseEvent(final String payload) {
        if (!connected || writer == null || payload == null || payload.isEmpty()) {
            return;
        }
        final long gen = connectionGeneration.get();
        writeExecutor.submit(() -> {
            PrintWriter out = writer;
            if (out == null || !connected) {
                return;
            }
            SyncMessage msg = SyncMessage.create(Type.MOUSE_EVENT, getLocalDeviceName(), activeToken, payload);
            writeLineAndCheck(out, msg.toJson(), gen);
        });
    }

    public void sendKeyEvent(final String payload) {
        sendControlMessage(Type.KEY_EVENT, payload);
    }

    public void sendGamepadEvent(final String payload) {
        sendControlMessage(Type.GAMEPAD_EVENT, payload);
    }

    public void sendPing(final String payload) {
        sendControlMessage(Type.PING, payload == null ? "" : payload);
    }

    public void sendMediaCommand(final String command) {
        sendControlMessage(Type.MEDIA_COMMAND, command == null ? "" : command);
    }

    public void sendBatteryPercent(int percent) {
        if (percent >= 0 && percent <= 100) {
            sendControlMessage(Type.BATTERY_STATE, Integer.toString(percent));
        }
    }

    public void sendMediaState(final String jsonPayload) {
        sendControlMessage(Type.MEDIA_STATE, jsonPayload == null ? "" : jsonPayload);
    }

    public void sendScreenControl(final String payload) {
        sendControlMessage(Type.SCREEN_CONTROL, payload == null ? "" : payload);
    }

    public StreamAuthInfo createVideoStreamAuth() {
        synchronized (writeLock) {
            if (!connected || bluetoothTransport || sessionCrypto == null
                    || connectedHost == null || connectedHost.isEmpty()
                    || activeToken == null || activeToken.isEmpty()) {
                return null;
            }
            try {
                String streamNonce = bytesToHex(SessionCrypto.randomNonce(16));
                String proof = sessionCrypto.computeAuthProof(activeToken, "VIDEO_STREAM:" + streamNonce);
                byte[] vidKey = sessionCrypto.deriveSubKey("AgaBridge-Video-AES256-GCM-v2|" + streamNonce);
                byte[] vidIv = Arrays.copyOf(sessionCrypto.deriveSubKey("AgaBridge-Video-IV-v2|" + streamNonce), 4);
                return new StreamAuthInfo(connectedHost, connectedPort, proof, vidKey, vidIv, streamNonce);
            } catch (GeneralSecurityException ex) {
                return null;
            }
        }
    }

    public void sendNotification(final String kind, final String title, final String body, final String app) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("kind", kind == null ? "GENERIC" : kind);
            obj.put("title", title == null ? "" : title);
            obj.put("body", body == null ? "" : body);
            obj.put("app", app == null ? "" : app);
            sendControlMessage(Type.NOTIFICATION, obj.toString());
        } catch (JSONException ignored) {
        }
    }

    private void sendControlMessage(final Type type, final String payload) {
        if (!connected || writer == null || payload == null) {
            return;
        }
        if (type != Type.PING && payload.isEmpty()) {
            return;
        }
        final long gen = connectionGeneration.get();
        writeExecutor.submit(() -> {
            PrintWriter out = writer;
            if (out == null || !connected) {
                return;
            }
            SyncMessage msg = SyncMessage.create(type, getLocalDeviceName(), activeToken, payload);
            writeLineAndCheck(out, msg.toJson(), gen);
        });
    }

    private boolean writeLineAndCheck(PrintWriter out, String plainJson, long gen) {
        boolean error;
        synchronized (writeLock) {
            SessionCrypto crypto = sessionCrypto;
            if (out == null || crypto == null || out != writer) {
                return false;
            }
            try {
                out.println(crypto.encryptLine(plainJson));
                error = out.checkError();
            } catch (GeneralSecurityException ex) {
                error = true;
            }
        }
        if (error && connectionGeneration.compareAndSet(gen, gen + 1)) {
            disconnectSocketOnly();
            mainHandler.post(() -> listener.onDisconnected(uiText(R.string.message_connection_lost_while_sending), false));
            return false;
        }
        return true;
    }

    public void disconnect() {
        final long gen = connectionGeneration.incrementAndGet();
        final PrintWriter out;
        final SessionCrypto crypto;
        final Closeable connToClose;
        synchronized (writeLock) {
            out = writer;
            crypto = sessionCrypto;
            writer = null;
            sessionCrypto = null;
        }
        synchronized (connLock) {
            connToClose = activeConnection;
            activeConnection = null;
        }
        final String token = activeToken;
        final boolean wasConnected = connected;
        connected = false;
        connecting = false;
        bluetoothTransport = false;
        activeToken = "";
        connectedHost = "";
        connectedPort = 8765;
        lastInboundEpochMs = 0L;

        // Olasilikla olu bir BT/TCP soketinde writeExecutor'i kilitlememek icin ayri hafif thread ile DISCONNECT gonderip kapat.
        readExecutor.submit(() -> {
            if (wasConnected && out != null && crypto != null) {
                try {
                    out.println(crypto.encryptLine(
                            SyncMessage.create(Type.DISCONNECT, getLocalDeviceName(), token, "").toJson()
                    ));
                    out.flush();
                } catch (Exception ignored) {
                }
            }
            closeQuietly(connToClose);
            if (gen == connectionGeneration.get()) {
                mainHandler.post(() -> listener.onDisconnected(uiText(R.string.message_disconnected), true));
            }
        });
    }

    public void shutdown() {
        shutdown = true;
        connectionGeneration.incrementAndGet();
        disconnectSocketOnly();
        readExecutor.shutdownNow();
        writeExecutor.shutdownNow();
    }

    private void handleServerLine(String line, PrintWriter out, long gen) {
        SyncMessage msg;
        try {
            msg = SyncMessage.fromJson(line);
        } catch (Exception ex) {
            return;
        }

        if (!activeToken.isEmpty() && !activeToken.equals(msg.getToken())) {
            return;
        }

        switch (msg.getType()) {
            case CLIP_TEXT:
                final String sender = msg.getSenderDevice().isEmpty() ? "Masaüstü" : msg.getSenderDevice();
                final String payload = msg.getPayload();
                final long ts = msg.getTimestampEpochMs() > 0 ? msg.getTimestampEpochMs() : System.currentTimeMillis();
                mainHandler.post(() -> listener.onClipboardReceived(sender, payload, ts));
                break;
            case FILE_START:
                handleFileStart(msg.getPayload());
                break;
            case FILE_CHUNK:
                handleFileChunk(msg.getPayload());
                break;
            case FILE_RESULT:
                if (gen == connectionGeneration.get()) fileReceipts.receive(msg.getPayload());
                break;
            case FILE_END: {
                final String fileId = msg.getPayload().trim();
                final String token = activeToken;
                listener.onFileIncomingEnd(fileId, saved -> writeExecutor.submit(() -> {
                    if (gen != connectionGeneration.get() || out != writer) return;
                    SyncMessage reply = SyncMessage.create(Type.FILE_RESULT, getLocalDeviceName(), token,
                            FileReceipts.payload(fileId, saved));
                    writeLineAndCheck(out, reply.toJson(), gen);
                }));
                break;
            }
            case MOUSE_STATE:
                final boolean mouseEnabled = "ENABLED".equalsIgnoreCase(msg.getPayload().trim());
                mainHandler.post(() -> listener.onRemoteMouseStateChanged(mouseEnabled));
                break;
            case GAMEPAD_STATE:
                final boolean gamepadEnabled = "ENABLED".equalsIgnoreCase(msg.getPayload().trim());
                mainHandler.post(() -> listener.onRemoteGamepadStateChanged(gamepadEnabled));
                break;
            case NOTIFICATION:
                final String notifSender = msg.getSenderDevice().isEmpty() ? "Masaüstü" : msg.getSenderDevice();
                final String notifPayload = msg.getPayload();
                mainHandler.post(() -> listener.onNotificationReceived(notifSender, notifPayload));
                break;
            case MEDIA_STATE:
                final String mediaPayload = msg.getPayload();
                mainHandler.post(() -> listener.onMediaStateReceived(mediaPayload));
                break;
            case MEDIA_COMMAND:
                final String mediaCmd = msg.getPayload();
                mainHandler.post(() -> listener.onMediaCommandReceived(mediaCmd));
                break;
            case SCREEN_CONTROL:
                final String screenCtrl = msg.getPayload();
                mainHandler.post(() -> listener.onScreenControlReceived(screenCtrl));
                break;
            case SCREEN_TOUCH:
                final String screenTouch = msg.getPayload();
                mainHandler.post(() -> listener.onScreenTouchReceived(screenTouch));
                break;
            case PING:
                final String echoPayload = msg.getPayload();
                writeExecutor.submit(() -> {
                    writeLineAndCheck(out, SyncMessage.create(Type.PONG, getLocalDeviceName(), activeToken, echoPayload).toJson(), gen);
                });
                break;
            case PONG:
                final String pongPayload = msg.getPayload();
                mainHandler.post(() -> listener.onPongReceived(pongPayload));
                break;
            case DISCONNECT:
                disconnectSocketOnly();
                mainHandler.post(() -> listener.onDisconnected(uiText(R.string.message_desktop_disconnected), true));
                break;
            default:
                break;
        }
    }

    private void handleFileStart(String payload) {
        String[] parts = payload.split("\\|", 3);
        if (parts.length < 3) {
            return;
        }
        String fileId = parts[0];
        String fileName = parts[1];
        long totalBytes = 0;
        try {
            totalBytes = Long.parseLong(parts[2]);
        } catch (NumberFormatException ignored) {
        }
        listener.onFileIncomingStart(fileId, fileName, totalBytes);
    }

    private void handleFileChunk(String payload) {
        int sep = payload.indexOf('|');
        if (sep <= 0) {
            return;
        }
        String fileId = payload.substring(0, sep);
        String b64 = payload.substring(sep + 1);
        byte[] decoded;
        try {
            decoded = Base64.decode(b64, Base64.DEFAULT);
        } catch (IllegalArgumentException ignored) {
            return;
        }
        listener.onFileIncomingChunk(fileId, decoded);
    }

    private static String pairingMessage(String reason) {
        switch (reason) {
            case "Şifreli el sıkışma gerekli.": return uiText(R.string.message_encrypted_handshake_required);
            case "Anahtar anlaşması başarısız.": return uiText(R.string.message_key_agreement_failed);
            default: return reason;
        }
    }

    private void postError(final long gen, final String message) {
        if (gen == connectionGeneration.get()) {
            mainHandler.post(() -> listener.onError(message));
        }
    }

    private void disconnectSocketOnly() {
        connected = false;
        fileReceipts.connectionClosed();
        connecting = false;
        bluetoothTransport = false;
        activeToken = "";
        connectedHost = "";
        connectedPort = 8765;
        lastInboundEpochMs = 0L;
        synchronized (writeLock) {
            writer = null;
            sessionCrypto = null;
        }
        Closeable toClose;
        synchronized (connLock) {
            toClose = activeConnection;
            activeConnection = null;
        }
        closeQuietly(toClose);
    }

    private static String getLocalDeviceName() {
        String model = Build.MODEL;
        return (model == null || model.trim().isEmpty()) ? "Android" : model.trim();
    }

    private static String readUtf8Line(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream(256);
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') {
                byte[] bytes = buf.toByteArray();
                int len = bytes.length;
                if (len > 0 && bytes[len - 1] == '\r') {
                    len--;
                }
                return new String(bytes, 0, len, StandardCharsets.UTF_8);
            }
            if (buf.size() >= maxBytes) {
                throw new IOException(uiText(R.string.message_line_length_limit_exceeded));
            }
            buf.write(b);
        }
        return buf.size() > 0 ? buf.toString(StandardCharsets.UTF_8) : null;
    }

    private static String bytesToHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = HEX_CHARS[v >>> 4];
            out[i * 2 + 1] = HEX_CHARS[v & 0x0F];
        }
        return new String(out);
    }

    private static void closeQuietly(Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
            }
        }
    }
}
