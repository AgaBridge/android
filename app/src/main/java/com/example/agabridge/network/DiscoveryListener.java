package com.example.agabridge.network;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * KDE Connect benzeri olay tabanli UDP kesif dinleyicisi (periyodik yoklama yapmaz).
 * Ag degisimlerinde kendini toparlar ve paket kaynak IP'sini onceliklendirerek yanlis/127.0.0.1 IP tuzagini onler.
 */
public final class DiscoveryListener {
    public interface Listener {
        void onDesktopDiscovered(String deviceName, String host, int tcpPort);
    }

    public static final int DISCOVERY_PORT = 8766;

    private final Context appContext;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService executor;

    private volatile boolean running = false;
    private volatile DatagramSocket socket;
    private WifiManager.MulticastLock multicastLock;

    public DiscoveryListener(Context context, Listener listener) {
        this.appContext = context.getApplicationContext();
        this.listener = listener;
    }

    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        acquireMulticastLock();
        executor = Executors.newCachedThreadPool();
        executor.submit(this::listenLoop);
        mainHandler.postDelayed(this::sendProbe, 120L);
    }

    public synchronized void ensureStarted() {
        if (!running || executor == null || executor.isShutdown()) {
            running = false;
            start();
        }
    }

    public synchronized void stop() {
        running = false;
        DatagramSocket s = socket;
        socket = null;
        if (s != null) {
            try {
                s.close();
            } catch (Exception ignored) {
            }
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        releaseMulticastLock();
    }

    public void sendProbe() {
        if (!running) {
            ensureStarted();
            return;
        }
        ExecutorService exec = executor;
        if (exec == null || exec.isShutdown()) {
            return;
        }
        exec.submit(() -> {
            sendSingleProbeBurst();
            if (!running) {
                return;
            }
            try {
                Thread.sleep(250L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
            if (running) {
                sendSingleProbeBurst();
            }
        });
    }

    private void sendSingleProbeBurst() {
        try {
            JSONObject obj = new JSONObject();
            obj.put("app", "agabridge");
            obj.put("kind", "PROBE");
            obj.put("v", 1);
            obj.put("deviceName", getLocalDeviceName());
            obj.put("host", "");
            obj.put("tcpPort", 0);
            byte[] data = obj.toString().getBytes(StandardCharsets.UTF_8);

            Set<InetAddress> targets = collectBroadcastAddresses();
            DatagramSocket listenSock = socket;
            if (listenSock != null && !listenSock.isClosed()) {
                for (InetAddress target : targets) {
                    try {
                        listenSock.send(new DatagramPacket(data, data.length, target, DISCOVERY_PORT));
                    } catch (Exception ignored) {
                    }
                }
                return;
            }

            try (DatagramSocket sender = new DatagramSocket()) {
                sender.setBroadcast(true);
                for (InetAddress target : targets) {
                    try {
                        sender.send(new DatagramPacket(data, data.length, target, DISCOVERY_PORT));
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void listenLoop() {
        byte[] buffer = new byte[2048];
        while (running) {
            DatagramSocket s = null;
            try {
                s = new DatagramSocket(null);
                s.setReuseAddress(true);
                s.setBroadcast(true);
                s.bind(new InetSocketAddress(DISCOVERY_PORT));
                socket = s;

                while (running && !s.isClosed()) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    s.receive(packet);
                    String raw = new String(packet.getData(), packet.getOffset(), packet.getLength(), StandardCharsets.UTF_8);
                    handleIncomingPacket(raw, packet.getAddress());
                }
            } catch (Exception ignored) {
                // Ag degisimi veya gecici soket hatasinda dinleyiciyi oldurme; kisa bekleme sonrasi yeniden ac.
            } finally {
                if (socket == s) {
                    socket = null;
                }
                if (s != null && !s.isClosed()) {
                    try {
                        s.close();
                    } catch (Exception ignored) {
                    }
                }
            }

            if (running) {
                try {
                    Thread.sleep(750L);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    private void handleIncomingPacket(String raw, InetAddress packetAddress) {
        try {
            JSONObject obj = new JSONObject(raw);
            if (!"agabridge".equals(obj.optString("app"))) {
                return;
            }
            if (!"ANNOUNCE".equals(obj.optString("kind"))) {
                return;
            }
            String deviceName = obj.optString("deviceName", "Masaüstü-PC");
            String payloadHost = obj.optString("host", "").trim();
            String sourceHost = "";
            if (packetAddress instanceof Inet4Address && !packetAddress.isLoopbackAddress() && !packetAddress.isAnyLocalAddress()) {
                sourceHost = packetAddress.getHostAddress();
            }

            // Telefonun gercekten UDP paketi aldigi kaynak IPv4 adresi, PC'deki yanlis/sanal/127.0.0.1 IP'den daha guvenilirdir.
            String host;
            if (!sourceHost.isEmpty()) {
                host = sourceHost;
            } else if (!payloadHost.isEmpty() && !"127.0.0.1".equals(payloadHost) && !"0.0.0.0".equals(payloadHost)) {
                host = payloadHost;
            } else {
                host = "";
            }

            int tcpPort = obj.optInt("tcpPort", 8765);
            if (!host.isEmpty() && tcpPort > 0) {
                final String discoveredHost = host;
                mainHandler.post(() -> listener.onDesktopDiscovered(deviceName, discoveredHost, tcpPort));
            }
        } catch (Exception ignored) {
        }
    }

    private void acquireMulticastLock() {
        try {
            WifiManager wifi = (WifiManager) appContext.getSystemService(Context.WIFI_SERVICE);
            if (wifi != null) {
                multicastLock = wifi.createMulticastLock("AgaBridgeDiscovery");
                multicastLock.setReferenceCounted(false);
                multicastLock.acquire();
            }
        } catch (Exception ignored) {
        }
    }

    private void releaseMulticastLock() {
        try {
            if (multicastLock != null && multicastLock.isHeld()) {
                multicastLock.release();
            }
        } catch (Exception ignored) {
        }
        multicastLock = null;
    }

    private static Set<InetAddress> collectBroadcastAddresses() {
        Set<InetAddress> targets = new LinkedHashSet<>();
        try {
            targets.add(InetAddress.getByName("255.255.255.255"));
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface nif = interfaces.nextElement();
                if (!nif.isUp() || nif.isLoopback() || nif.isVirtual()) {
                    continue;
                }
                for (InterfaceAddress ifAddr : nif.getInterfaceAddresses()) {
                    InetAddress broadcast = ifAddr.getBroadcast();
                    if (broadcast != null) {
                        targets.add(broadcast);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return targets;
    }

    private static String getLocalDeviceName() {
        String model = Build.MODEL;
        return (model == null || model.trim().isEmpty()) ? "Android" : model.trim();
    }
}
