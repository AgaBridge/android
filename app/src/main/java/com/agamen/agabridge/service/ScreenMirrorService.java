package com.agamen.agabridge.service;

import static com.agamen.brand.Language.uiText;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.BitmapFactory;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Surface;
import android.view.WindowManager;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import com.agamen.agabridge.MainActivity;
import com.agamen.agabridge.R;
import com.agamen.agabridge.protocol.SessionCrypto;
import com.agamen.agabridge.protocol.SyncMessage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * MediaProjection + donanim H.264 (MediaCodec) kullanarak telefon ekranini
 * AES-256-GCM sifreli ikili kanal uzerinden masaustune aktaran on plan servisi.
 */
public class ScreenMirrorService extends Service {
    public static final String ACTION_START = "com.agamen.agabridge.SCREEN_MIRROR_START";
    public static final String ACTION_STOP = "com.agamen.agabridge.SCREEN_MIRROR_STOP";
    public static final String ACTION_REQUEST_KEYFRAME = "com.agamen.agabridge.SCREEN_MIRROR_KEYFRAME";

    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_RESULT_DATA = "result_data";
    public static final String EXTRA_MAX_SIZE = "max_size";
    public static final String EXTRA_BITRATE_KBPS = "bitrate_kbps";
    public static final String EXTRA_FPS = "fps";
    public static final String EXTRA_HOST = "host";
    public static final String EXTRA_PORT = "port";
    public static final String EXTRA_AUTH_PROOF = "auth_proof";
    public static final String EXTRA_AES_KEY = "aes_key";
    public static final String EXTRA_IV_PREFIX = "iv_prefix";
    public static final String EXTRA_STREAM_NONCE = "stream_nonce";

    private static final byte KIND_CONFIG = 0x01;
    private static final byte KIND_H264_NAL = 0x02;
    private static final byte KIND_END = 0x03;

    private static final String MIRROR_CHANNEL_ID = "agabridge_mirror_channel";
    private static final int MIRROR_NOTIF_ID = 1002;

    private static volatile ScreenMirrorService activeInstance;
    private static volatile int activeWidth = 0;
    private static volatile int activeHeight = 0;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Object resourceLock = new Object();
    private volatile boolean resizePending = false;
    private volatile String stopReason = uiText(R.string.ui_mirroring_stopped);

    private volatile MediaProjection mediaProjection;
    private volatile VirtualDisplay virtualDisplay;
    private volatile MediaCodec activeCodec;
    private volatile Surface codecSurface;
    private volatile Socket streamSocket;
    private Thread workerThread;
    private DisplayManager displayManager;
    private int currentMaxSize = 960;
    private int currentBitrateKbps = 3000;
    private int currentFps = 30;
    private int currentEncW = 0;
    private int currentEncH = 0;

    private final MediaProjection.Callback projectionCallback = new MediaProjection.Callback() {
        @Override
        public void onStop() {
            stopWithReason(uiText(R.string.ui_screen_sharing_stopped_by_the_system));
        }
    };

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override
        public void onDisplayAdded(int displayId) {
        }

        @Override
        public void onDisplayRemoved(int displayId) {
        }

        @Override
        public void onDisplayChanged(int displayId) {
            if (displayId != Display.DEFAULT_DISPLAY || !running.get()) {
                return;
            }
            Point nextSize = computeTargetVideoSize(currentMaxSize);
            if (nextSize.x != currentEncW || nextSize.y != currentEncH) {
                resizePending = true;
            }
        }
    };

    public static void refreshNotificationIcon() {
        ScreenMirrorService service = activeInstance;
        if (service == null || !service.running.get()) return;
        NotificationManager manager = service.getSystemService(NotificationManager.class);
        if (manager != null && manager.areNotificationsEnabled()) {
            manager.notify(MIRROR_NOTIF_ID, service.buildMirrorNotification());
        }
    }

    public static boolean isStreaming() {
        ScreenMirrorService s = activeInstance;
        return s != null && s.running.get();
    }

    public static int getActiveWidth() {
        return activeWidth;
    }

    public static int getActiveHeight() {
        return activeHeight;
    }

    public static void requestKeyframeIfActive() {
        ScreenMirrorService s = activeInstance;
        if (s != null && s.running.get()) {
            s.requestSyncFrameInternal();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstance = this;
        createMirrorNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            stopWithReason(uiText(R.string.ui_mirroring_stopped));
            return START_NOT_STICKY;
        }
        if (ACTION_REQUEST_KEYFRAME.equals(action)) {
            requestSyncFrameInternal();
            return START_NOT_STICKY;
        }
        if (intent == null || !ACTION_START.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        // Android 14-16 (targetSdk 36): getMediaProjection cagrisindan ONCE startForeground(..., MEDIA_PROJECTION) cagrilmalidir.
        Notification notif = buildMirrorNotification();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(MIRROR_NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(MIRROR_NOTIF_ID, notif);
            }
        } catch (Exception ex) {
            BridgeService.notifyScreenMirrorStateChanged(false, 0, 0, uiText(R.string.ui_cannot_start_screen_sharing_service));
            stopSelf();
            return START_NOT_STICKY;
        }

        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
        Intent resultData = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent.class)
                : getLegacyResultData(intent);
        String host = intent.getStringExtra(EXTRA_HOST);
        int port = intent.getIntExtra(EXTRA_PORT, 8765);
        String authProof = intent.getStringExtra(EXTRA_AUTH_PROOF);
        byte[] aesKey = intent.getByteArrayExtra(EXTRA_AES_KEY);
        byte[] ivPrefix = intent.getByteArrayExtra(EXTRA_IV_PREFIX);
        String streamNonce = intent.getStringExtra(EXTRA_STREAM_NONCE);

        currentMaxSize = clampInt(intent.getIntExtra(EXTRA_MAX_SIZE, 960), 480, 1920);
        currentBitrateKbps = clampInt(intent.getIntExtra(EXTRA_BITRATE_KBPS, 3000), 800, 12000);
        currentFps = clampInt(intent.getIntExtra(EXTRA_FPS, 30), 15, 60);

        if (resultData == null || host == null || host.isEmpty() || authProof == null
                || aesKey == null || ivPrefix == null || streamNonce == null || streamNonce.isEmpty()) {
            BridgeService.notifyScreenMirrorStateChanged(false, 0, 0, uiText(R.string.ui_cannot_start_screen_sharing));
            stopForegroundCompat();
            stopSelf();
            return START_NOT_STICKY;
        }

        stopWorkerAndResources();

        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (mpm == null) {
            BridgeService.notifyScreenMirrorStateChanged(false, 0, 0, uiText(R.string.ui_mediaprojection_unavailable));
            stopForegroundCompat();
            stopSelf();
            return START_NOT_STICKY;
        }

        try {
            mediaProjection = mpm.getMediaProjection(resultCode, resultData);
        } catch (Exception ex) {
            mediaProjection = null;
        }
        if (mediaProjection == null) {
            BridgeService.notifyScreenMirrorStateChanged(false, 0, 0, uiText(R.string.ui_screen_sharing_permission_denied));
            stopForegroundCompat();
            stopSelf();
            return START_NOT_STICKY;
        }

        mediaProjection.registerCallback(projectionCallback, mainHandler);
        registerDisplayListener();

        running.set(true);
        stopReason = uiText(R.string.ui_mirroring_stopped);
        workerThread = new Thread(
                () -> streamLoop(host, port, authProof, aesKey, ivPrefix, streamNonce),
                "agabridge-screen-encoder"
        );
        workerThread.start();
        return START_NOT_STICKY;
    }

    @SuppressWarnings("deprecation")
    private static Intent getLegacyResultData(Intent intent) {
        return intent.getParcelableExtra(EXTRA_RESULT_DATA);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        running.set(false);
        stopWorkerAndResources();
        if (activeInstance == this) {
            activeInstance = null;
        }
        activeWidth = 0;
        activeHeight = 0;
        super.onDestroy();
    }

    private void stopWithReason(String reason) {
        stopReason = reason;
        running.set(false);
        closeStreamSocketQuietly();
        mainHandler.post(() -> {
            stopWorkerAndResources();
            activeWidth = 0;
            activeHeight = 0;
            BridgeService.notifyScreenMirrorStateChanged(false, 0, 0, stopReason);
            stopForegroundCompat();
            stopSelf();
        });
    }

    private void streamLoop(
            String host,
            int port,
            String authProof,
            byte[] aesKey,
            byte[] ivPrefix,
            String streamNonce
    ) {
        DataOutputStream dos = null;
        long seq = 0L;
        try {
            Point initialSize = computeTargetVideoSize(currentMaxSize);
            currentEncW = initialSize.x;
            currentEncH = initialSize.y;

            Socket sock = new Socket();
            sock.connect(new InetSocketAddress(host, port), 5000);
            sock.setSoTimeout(5000);
            sock.setTcpNoDelay(true);
            sock.setSendBufferSize(256 * 1024);
            streamSocket = sock;

            String reqJson = SyncMessage.create(
                    SyncMessage.Type.SCREEN_STREAM,
                    Build.MODEL != null ? Build.MODEL : "Android",
                    authProof,
                    currentEncW + "x" + currentEncH + "|" + currentFps + "|" + streamNonce
            ).toJson() + "\n";
            sock.getOutputStream().write(reqJson.getBytes(StandardCharsets.UTF_8));
            sock.getOutputStream().flush();

            String reply = readAsciiLine(sock);
            if (!"OK".equals(reply)) {
                throw new IOException(uiText(R.string.ui_computer_rejected_the_video_stream));
            }
            sock.setSoTimeout(0);

            dos = new DataOutputStream(sock.getOutputStream());
            int dpi = getResources().getDisplayMetrics().densityDpi;
            if (dpi <= 0) {
                dpi = DisplayMetrics.DENSITY_HIGH;
            }

            while (running.get()) {
                resizePending = false;
                Point size = computeTargetVideoSize(currentMaxSize);
                currentEncW = size.x;
                currentEncH = size.y;

                MediaCodec encoder = createAndStartEncoder(currentEncW, currentEncH, currentBitrateKbps, currentFps);
                Surface surface = encoder.createInputSurface();
                encoder.start();
                synchronized (resourceLock) {
                    if (!running.get() || mediaProjection == null) {
                        try {
                            encoder.stop();
                        } catch (Exception ignored) {
                        }
                        try {
                            encoder.release();
                        } catch (Exception ignored) {
                        }
                        try {
                            surface.release();
                        } catch (Exception ignored) {
                        }
                        break;
                    }
                    activeCodec = encoder;
                    codecSurface = surface;

                    if (virtualDisplay == null) {
                        virtualDisplay = mediaProjection.createVirtualDisplay(
                                "AgaBridgeMirror",
                                currentEncW,
                                currentEncH,
                                dpi,
                                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                                surface,
                                null,
                                mainHandler
                        );
                    } else {
                        virtualDisplay.resize(currentEncW, currentEncH, dpi);
                        virtualDisplay.setSurface(surface);
                    }
                }

                activeWidth = currentEncW;
                activeHeight = currentEncH;
                final int announcedW = currentEncW;
                final int announcedH = currentEncH;
                mainHandler.post(() -> BridgeService.notifyScreenMirrorStateChanged(true, announcedW, announcedH, ""));

                seq = drainEncoderUntilStopOrResize(encoder, dos, aesKey, ivPrefix, currentEncW, currentEncH, currentFps, seq);

                synchronized (resourceLock) {
                    if (virtualDisplay != null && resizePending) {
                        try {
                            virtualDisplay.setSurface(null);
                        } catch (Exception ignored) {
                        }
                    }
                }
                releaseCodecOnly();
                if (!running.get() || !resizePending) {
                    break;
                }
            }

            if (dos != null) {
                try {
                    sendEncryptedPacket(dos, aesKey, ivPrefix, seq, new byte[]{KIND_END});
                    dos.flush();
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ex) {
            if (running.get()) {
                stopReason = uiText(R.string.ui_screen_stream_interrupted) + (ex.getMessage() != null ? ex.getMessage() : uiText(R.string.ui_connection_error));
            }
        } finally {
            running.set(false);
            activeWidth = 0;
            activeHeight = 0;
            releaseCodecOnly();
            closeStreamSocketQuietly();
            mainHandler.post(() -> {
                releaseDisplayAndProjection();
                BridgeService.notifyScreenMirrorStateChanged(false, 0, 0, stopReason);
                stopForegroundCompat();
                stopSelf();
            });
        }
    }

    private long drainEncoderUntilStopOrResize(
            MediaCodec encoder,
            DataOutputStream dos,
            byte[] aesKey,
            byte[] ivPrefix,
            int w,
            int h,
            int fps,
            long seq
    ) throws Exception {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        byte[] cachedConfig = null;
        boolean configPacketSent = false;

        while (running.get() && !resizePending) {
            int outIndex = encoder.dequeueOutputBuffer(info, 25_000L);
            if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                continue;
            }
            if (outIndex < 0) {
                continue;
            }
            try {
                ByteBuffer outBuf = encoder.getOutputBuffer(outIndex);
                if (outBuf != null && info.size > 0) {
                    outBuf.position(info.offset);
                    outBuf.limit(info.offset + info.size);
                    byte[] nalBytes = new byte[info.size];
                    outBuf.get(nalBytes);

                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        cachedConfig = nalBytes;
                        ByteBuffer cfg = ByteBuffer.allocate(13 + cachedConfig.length);
                        cfg.put(KIND_CONFIG);
                        cfg.putInt(w);
                        cfg.putInt(h);
                        cfg.putInt(fps);
                        cfg.put(cachedConfig);
                        seq = sendEncryptedPacket(dos, aesKey, ivPrefix, seq, cfg.array());
                        configPacketSent = true;
                    } else {
                        if (!configPacketSent) {
                            ByteBuffer cfg = ByteBuffer.allocate(13);
                            cfg.put(KIND_CONFIG);
                            cfg.putInt(w);
                            cfg.putInt(h);
                            cfg.putInt(fps);
                            seq = sendEncryptedPacket(dos, aesKey, ivPrefix, seq, cfg.array());
                            configPacketSent = true;
                        }
                        boolean isKey = (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
                        byte[] payload;
                        if (isKey && cachedConfig != null && !startsWithSps(nalBytes)) {
                            payload = new byte[1 + cachedConfig.length + nalBytes.length];
                            payload[0] = KIND_H264_NAL;
                            System.arraycopy(cachedConfig, 0, payload, 1, cachedConfig.length);
                            System.arraycopy(nalBytes, 0, payload, 1 + cachedConfig.length, nalBytes.length);
                        } else {
                            payload = new byte[1 + nalBytes.length];
                            payload[0] = KIND_H264_NAL;
                            System.arraycopy(nalBytes, 0, payload, 1, nalBytes.length);
                        }
                        seq = sendEncryptedPacket(dos, aesKey, ivPrefix, seq, payload);
                    }
                }
            } finally {
                encoder.releaseOutputBuffer(outIndex, false);
            }
        }
        return seq;
    }

    private static MediaCodec createAndStartEncoder(int w, int h, int bitrateKbps, int fps) throws IOException {
        MediaFormat fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
        fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps * 1000);
        fmt.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        fmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        fmt.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000L);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            fmt.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0);
        }
        fmt.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline);
        fmt.setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel41);

        MediaCodec codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        try {
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        } catch (Exception profileUnsupported) {
            codec.reset();
            MediaFormat fallback = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
            fallback.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            fallback.setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps * 1000);
            fallback.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
            fallback.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
            fallback.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000L);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                fallback.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0);
            }
            codec.configure(fallback, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        }
        return codec;
    }

    private static long sendEncryptedPacket(
            DataOutputStream dos,
            byte[] aesKey,
            byte[] ivPrefix,
            long seq,
            byte[] plain
    ) throws Exception {
        byte[] cipher = SessionCrypto.encryptBinary(aesKey, ivPrefix, seq, plain, 0, plain.length);
        dos.writeInt(8 + cipher.length);
        dos.writeLong(seq);
        dos.write(cipher);
        dos.flush();
        return seq + 1L;
    }

    private static boolean startsWithSps(byte[] data) {
        if (data == null || data.length < 5) {
            return false;
        }
        int idx = -1;
        if (data[0] == 0 && data[1] == 0 && data[2] == 0 && data[3] == 1) {
            idx = 4;
        } else if (data[0] == 0 && data[1] == 0 && data[2] == 1) {
            idx = 3;
        }
        if (idx < 0 || idx >= data.length) {
            return false;
        }
        return (data[idx] & 0x1F) == 7;
    }

    private static String readAsciiLine(Socket sock) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream(32);
        int b;
        while ((b = sock.getInputStream().read()) != -1) {
            if (b == '\n') {
                break;
            }
            if (buf.size() > 256) {
                break;
            }
            buf.write(b);
        }
        return buf.toString(StandardCharsets.UTF_8).trim();
    }

    private Point computeTargetVideoSize(int maxLongSide) {
        Point real = getRealDisplaySize();
        int sw = Math.max(256, real.x);
        int sh = Math.max(256, real.y);
        double scale = Math.min(1.0, maxLongSide / (double) Math.max(sw, sh));
        int tw = Math.max(256, (Math.round((float) (sw * scale)) / 16) * 16);
        int th = Math.max(256, (Math.round((float) (sh * scale)) / 16) * 16);
        return new Point(Math.min(4096, tw), Math.min(4096, th));
    }

    @SuppressWarnings("deprecation")
    private Point getRealDisplaySize() {
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        if (wm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Rect b = wm.getCurrentWindowMetrics().getBounds();
                return new Point(Math.max(1, b.width()), Math.max(1, b.height()));
            }
            Display d = wm.getDefaultDisplay();
            if (d != null) {
                DisplayMetrics dm = new DisplayMetrics();
                d.getRealMetrics(dm);
                return new Point(Math.max(1, dm.widthPixels), Math.max(1, dm.heightPixels));
            }
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return new Point(Math.max(1, dm.widthPixels), Math.max(1, dm.heightPixels));
    }

    private void requestSyncFrameInternal() {
        MediaCodec codec = activeCodec;
        if (codec == null) {
            return;
        }
        try {
            Bundle b = new Bundle();
            b.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0);
            codec.setParameters(b);
        } catch (Exception ignored) {
        }
    }

    private void registerDisplayListener() {
        if (displayManager == null) {
            displayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        }
        if (displayManager != null) {
            displayManager.registerDisplayListener(displayListener, mainHandler);
        }
    }

    private void unregisterDisplayListener() {
        if (displayManager != null) {
            try {
                displayManager.unregisterDisplayListener(displayListener);
            } catch (Exception ignored) {
            }
        }
    }

    private void stopWorkerAndResources() {
        running.set(false);
        unregisterDisplayListener();
        closeStreamSocketQuietly();
        if (workerThread != null && workerThread != Thread.currentThread()) {
            workerThread.interrupt();
            try {
                workerThread.join(400);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            workerThread = null;
        }
        releaseCodecOnly();
        releaseDisplayAndProjection();
    }

    private void releaseCodecOnly() {
        MediaCodec codec;
        Surface s;
        synchronized (resourceLock) {
            codec = activeCodec;
            activeCodec = null;
            s = codecSurface;
            codecSurface = null;
        }
        if (codec != null) {
            try {
                codec.stop();
            } catch (Exception ignored) {
            }
            try {
                codec.release();
            } catch (Exception ignored) {
            }
        }
        if (s != null) {
            try {
                s.release();
            } catch (Exception ignored) {
            }
        }
    }

    private void releaseDisplayAndProjection() {
        VirtualDisplay vd;
        MediaProjection mp;
        synchronized (resourceLock) {
            vd = virtualDisplay;
            virtualDisplay = null;
            mp = mediaProjection;
            mediaProjection = null;
        }
        if (vd != null) {
            try {
                vd.release();
            } catch (Exception ignored) {
            }
        }
        if (mp != null) {
            try {
                mp.unregisterCallback(projectionCallback);
            } catch (Exception ignored) {
            }
            try {
                mp.stop();
            } catch (Exception ignored) {
            }
        }
    }

    private void closeStreamSocketQuietly() {
        Socket s = streamSocket;
        streamSocket = null;
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            @SuppressWarnings("deprecation")
            boolean remove = true;
            stopForeground(remove);
        }
    }

    private void createMirrorNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    MIRROR_CHANNEL_ID,
                    uiText(R.string.ui_agabridge_screen_mirroring),
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(uiText(R.string.ui_shown_while_sharing_your_encrypted_phone_screen));
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification buildMirrorNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                this,
                10,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stopIntent = new Intent(this, ScreenMirrorService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(
                this,
                11,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, MIRROR_CHANNEL_ID)
                .setSmallIcon(R.drawable.brand_silhouette)
                .setLargeIcon(BitmapFactory.decodeResource(getResources(), com.agamen.agabridge.ui.KaroTheme.logo(this)))
                .setColor(com.agamen.agabridge.ui.KaroTheme.accent(this))
                .setContentTitle(uiText(R.string.ui_agabridge_screen_mirroring))
                .setContentText(uiText(R.string.ui_sharing_your_encrypted_screen_with_your_computer))
                .setContentIntent(openPending)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(0, uiText(R.string.ui_stop), stopPending)
                .build();
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
