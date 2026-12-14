package com.agamen.agabridge.protocol;

import android.net.Uri;
import java.util.Locale;

/**
 * Masaustunun urettigi agabridge://pair (Wi-Fi veya Bluetooth) QR URI verisini cozer.
 */
public final class PairingPayload {
    public static final String URI_SCHEME = "agabridge";
    public static final String URI_HOST = "pair";

    private final int version;
    private final String host;
    private final int port;
    private final String pairingCode;
    private final String token;
    private final String deviceName;
    private final String mode;
    private final String btAddress;

    public PairingPayload(int version, String host, int port, String pairingCode, String token, String deviceName) {
        this(version, host, port, pairingCode, token, deviceName, "wifi", "");
    }

    public PairingPayload(
            int version,
            String host,
            int port,
            String pairingCode,
            String token,
            String deviceName,
            String mode,
            String btAddress
    ) {
        this.version = version;
        this.host = host == null ? "" : host;
        this.port = port;
        this.pairingCode = pairingCode == null ? "" : pairingCode;
        this.token = token == null ? "" : token;
        this.deviceName = deviceName == null ? "Masaüstü-PC" : deviceName;
        this.mode = (mode == null || mode.trim().isEmpty()) ? "wifi" : mode.trim().toLowerCase(Locale.ROOT);
        this.btAddress = btAddress == null ? "" : btAddress.trim().toUpperCase(Locale.ROOT);
    }

    public int getVersion() {
        return version;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getPairingCode() {
        return pairingCode;
    }

    public String getToken() {
        return token;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public boolean isBluetoothMode() {
        return "bt".equalsIgnoreCase(mode);
    }

    public String getBtAddress() {
        return btAddress;
    }

    public static PairingPayload parseQrUri(String rawUri) {
        if (rawUri == null || rawUri.trim().isEmpty()) {
            throw new IllegalArgumentException("Bos QR icerigi.");
        }
        Uri uri = Uri.parse(rawUri.trim());
        if (!URI_SCHEME.equals(uri.getScheme()) || !URI_HOST.equals(uri.getHost())) {
            throw new IllegalArgumentException("Gecersiz AgaBridge QR kodu.");
        }

        String modeRaw = uri.getQueryParameter("mode");
        String code = uri.getQueryParameter("code");
        String token = uri.getQueryParameter("token");
        String name = uri.getQueryParameter("name");
        String versionRaw = uri.getQueryParameter("v");

        int version = (versionRaw == null || versionRaw.trim().isEmpty()) ? 1 : Integer.parseInt(versionRaw.trim());
        String cleanCode = code == null ? "" : code.trim();
        String cleanToken = token == null ? "" : token.trim();
        String cleanName = (name == null || name.trim().isEmpty()) ? "Masaüstü-PC" : name.trim();

        if ("bt".equalsIgnoreCase(modeRaw)) {
            if (cleanToken.isEmpty() && cleanCode.replace("-", "").isEmpty()) {
                throw new IllegalArgumentException("Bluetooth QR icinde kod veya anahtar eksik.");
            }
            String btRaw = uri.getQueryParameter("bt");
            String cleanBt = btRaw == null ? "" : btRaw.trim().toUpperCase(Locale.ROOT);
            return new PairingPayload(version, "", 0, cleanCode, cleanToken, cleanName, "bt", cleanBt);
        }

        String host = uri.getQueryParameter("host");
        String portRaw = uri.getQueryParameter("port");
        if (host == null || host.trim().isEmpty()) {
            throw new IllegalArgumentException("QR icinde sunucu adresi eksik.");
        }
        if (portRaw == null || portRaw.trim().isEmpty()) {
            throw new IllegalArgumentException("QR icinde port bilgisi eksik.");
        }
        if (cleanToken.isEmpty()) {
            throw new IllegalArgumentException("QR icinde guvenlik anahtari eksik.");
        }
        int port = Integer.parseInt(portRaw.trim());
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Gecersiz port numarasi.");
        }
        return new PairingPayload(version, host.trim(), port, cleanCode, cleanToken, cleanName, "wifi", "");
    }
}
