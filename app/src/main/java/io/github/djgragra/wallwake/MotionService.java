package io.github.djgragra.wallwake;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.util.Range;
import android.util.Size;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Servizio in primo piano: guarda la camera frontale a bassa risoluzione, rileva il movimento,
 * sveglia lo schermo e avvisa l'HA con un webhook. Ascolta anche comandi dall'HA (server HTTP in LAN).
 */
public class MotionService extends Service {
    static final String TAG = "WallWake";
    static final String ACTION_START = "io.github.djgragra.wallwake.START";
    static final String ACTION_STOP = "io.github.djgragra.wallwake.STOP";
    static final String ACTION_WAKE = "io.github.djgragra.wallwake.WAKE";
    static final String ACTION_SCREEN_OFF = "io.github.djgragra.wallwake.SCREEN_OFF";
    static final String EXTRA_BOOT = "boot";
    static final String HA_PACKAGE = "io.homeassistant.companion.android";

    private Prefs prefs;
    private Handler main;
    private GuardiaDisegno guardia;
    private HandlerThread camThread;
    private Handler camHandler;
    private PowerManager.WakeLock cpuLock;
    private PowerManager.WakeLock screenLock;
    private WifiManager.WifiLock wifiLock;

    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader reader;
    private final MotionDetector detector = new MotionDetector();
    private long lastAnalysis;
    private long lastTrigger;
    private int streak;

    private volatile ServerSocket server;
    private volatile boolean stopping;
    private final ExecutorService net = Executors.newSingleThreadExecutor();

    private final Runnable retry = this::startCamera;

    /** numero dell'apertura in corso: le risposte di aperture superate vengono ignorate (solo thread camera) */
    private int apertura;

    /** schermo acceso/spento: a schermo acceso la camera si ferma (non serve e pesa sul tablet) */
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            startCamera();
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                guardia.programma(8000);
            }
        }
    };

    private final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            final boolean serve = cameraNecessaria();
            if (Status.camera.startsWith("active") && !serve) {
                startCamera();
            } else if (Status.camera.startsWith("in pausa") && serve) {
                startCamera();
            } else if (serve && Status.camera.startsWith("active")
                    && SystemClock.elapsedRealtime() - Status.lastFrameAt > 20000) {
                Status.camera = "watchdog: restart";
                startCamera();
            }
            main.postDelayed(this, 15000);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new Prefs(this);
        main = new Handler(Looper.getMainLooper());
        guardia = new GuardiaDisegno(main, prefs, new GuardiaDisegno.Host() {
            @Override
            public boolean schermoAcceso() {
                return MotionService.this.schermoAcceso();
            }

            @Override
            public void tieniAcceso() {
                wakeScreen(Math.max(prefs.wakeSec(), 90));
            }

            @Override
            public void mostraDashboard() {
                launchHa();
            }

            @Override
            public boolean mostraCompanion() {
                return launchCompanion();
            }
        });
        camThread = new HandlerThread("wallwake-camera");
        camThread.start();
        camHandler = new Handler(camThread.getLooper());
        startForeground(1, buildNotification());
        final PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        cpuLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wallwake:cpu");
        cpuLock.acquire();
        final IntentFilter screenFilter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        screenFilter.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenReceiver, screenFilter);
        // Wi-Fi sempre attivo anche con lo schermo spento: l'HA deve poter raggiungere i comandi
        final WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (wm != null) {
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "wallwake:wifi");
            wifiLock.acquire();
        }
        Status.running = true;
        main.postDelayed(watchdog, 15000);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        final String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            prefs.setServiceWanted(false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_WAKE.equals(action)) {
            wakeScreen(prefs.wakeSec());
            return START_STICKY;
        }
        if (ACTION_SCREEN_OFF.equals(action)) {
            screenOff();
            return START_STICKY;
        }
        prefs.setServiceWanted(true);
        startServer();
        startCamera();
        if (intent != null && intent.getBooleanExtra(EXTRA_BOOT, false) && prefs.bootStart()) {
            // dopo l'avvio del tablet lancia l'app HA (con un po' di calma per far partire il sistema)
            main.postDelayed(this::launchHa, 20000);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        stopping = true;
        Status.running = false;
        Status.camera = "off";
        Status.serverInfo = "-";
        main.removeCallbacks(watchdog);
        guardia.ferma();
        camHandler.removeCallbacks(retry);
        try {
            unregisterReceiver(screenReceiver);
        } catch (Exception ignored) {
        }
        stopServer();
        camHandler.post(this::closeCamera);
        camThread.quitSafely();
        net.shutdown();
        if (screenLock != null && screenLock.isHeld()) {
            screenLock.release();
        }
        if (cpuLock != null && cpuLock.isHeld()) {
            cpuLock.release();
        }
        if (wifiLock != null && wifiLock.isHeld()) {
            wifiLock.release();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ------------------------------------------------------------------ notifica

    private Notification buildNotification() {
        final NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("wallwake", "WallWake",
                NotificationManager.IMPORTANCE_LOW));
        final PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), 0);
        return new Notification.Builder(this, "wallwake")
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(getString(R.string.notif_text))
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentIntent(pi)
                .build();
    }

    // ------------------------------------------------------------------ camera

    private void scheduleRetry(long ms) {
        camHandler.removeCallbacks(retry);
        camHandler.postDelayed(retry, ms);
    }

    private boolean schermoAcceso() {
        return ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
    }

    private boolean cameraNecessaria() {
        return prefs.motionEnabled() && (prefs.cameraAlways() || !schermoAcceso());
    }

    /** (ri)apre la camera; si puo' chiamare da qualunque thread */
    private void startCamera() {
        camHandler.post(() -> {
            camHandler.removeCallbacks(retry);
            closeCamera();
            if (stopping) {
                return;
            }
            if (!prefs.motionEnabled()) {
                Status.camera = "disabled";
                return;
            }
            if (!prefs.cameraAlways() && schermoAcceso()) {
                Status.camera = "paused (screen on)";
                return;
            }
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                Status.camera = "camera permission missing";
                scheduleRetry(15000);
                return;
            }
            try {
                final CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
                final String id = pickCamera(cm);
                if (id == null) {
                    Status.camera = "no camera";
                    scheduleRetry(15000);
                    return;
                }
                final CameraCharacteristics ch = cm.getCameraCharacteristics(id);
                final StreamConfigurationMap map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                final Size size = pickSize(map.getOutputSizes(ImageFormat.YUV_420_888));
                reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 2);
                reader.setOnImageAvailableListener(this::onImage, camHandler);
                final Range<Integer> fps = pickFps(ch, prefs.fps());
                final int esposizione = limitaEsposizione(ch, prefs.esposizione());
                Status.fps = fps == null ? "predefiniti" : fps.getLower() + "-" + fps.getUpper();
                Status.esposizione = esposizione;
                descriviCamera(ch);
                detector.setSogliaBuio(prefs.sogliaBuio());
                final int mia = apertura;
                Status.camera = "opening " + id + " " + size;
                cm.openCamera(id, new CameraDevice.StateCallback() {
                    @Override
                    public void onOpened(CameraDevice device) {
                        if (mia != apertura) {
                            device.close();
                            return;
                        }
                        camera = device;
                        createSession(device, fps, esposizione, mia);
                    }

                    @Override
                    public void onDisconnected(CameraDevice device) {
                        device.close();
                        if (mia != apertura) {
                            return;
                        }
                        camera = null;
                        Status.camera = "disconnected";
                        scheduleRetry(5000);
                    }

                    @Override
                    public void onError(CameraDevice device, int error) {
                        device.close();
                        if (mia != apertura) {
                            return;
                        }
                        camera = null;
                        Status.camera = "error " + error;
                        scheduleRetry(10000);
                    }
                }, camHandler);
            } catch (Exception e) {
                Status.camera = "error: " + e;
                Log.w(TAG, "camera", e);
                scheduleRetry(10000);
            }
        });
    }

    private void createSession(CameraDevice device, Range<Integer> fps, int esposizione, int mia) {
        try {
            final CaptureRequest.Builder b = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            b.addTarget(reader.getSurface());
            if (fps != null) {
                b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fps);
            }
            if (esposizione != 0) {
                b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, esposizione);
            }
            device.createCaptureSession(Collections.singletonList(reader.getSurface()),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(CameraCaptureSession s) {
                            if (mia != apertura) {
                                return;
                            }
                            session = s;
                            try {
                                s.setRepeatingRequest(b.build(), null, camHandler);
                                Status.lastFrameAt = SystemClock.elapsedRealtime();
                                Status.camera = "active";
                            } catch (CameraAccessException | IllegalStateException e) {
                                Status.camera = "error: " + e;
                                scheduleRetry(10000);
                            }
                        }

                        @Override
                        public void onConfigureFailed(CameraCaptureSession s) {
                            if (mia != apertura) {
                                return;
                            }
                            Status.camera = "configuration failed";
                            scheduleRetry(10000);
                        }
                    }, camHandler);
        } catch (Exception e) {
            Status.camera = "error: " + e;
            scheduleRetry(10000);
        }
    }

    private void closeCamera() {
        apertura++;
        try {
            if (session != null) {
                session.close();
            }
        } catch (Exception ignored) {
        }
        session = null;
        try {
            if (camera != null) {
                camera.close();
            }
        } catch (Exception ignored) {
        }
        camera = null;
        try {
            if (reader != null) {
                reader.close();
            }
        } catch (Exception ignored) {
        }
        reader = null;
        detector.reset();
        streak = 0;
    }

    private static String pickCamera(CameraManager cm) throws CameraAccessException {
        final String[] ids = cm.getCameraIdList();
        for (String id : ids) {
            final Integer facing = cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) {
                return id;
            }
        }
        return ids.length > 0 ? ids[0] : null;
    }

    /** risoluzione piccola (circa 320x240): basta per il movimento e costa poco */
    private static Size pickSize(Size[] sizes) {
        final long target = 320L * 240L;
        Size best = null;
        long bestDiff = Long.MAX_VALUE;
        for (Size s : sizes) {
            if (s.getWidth() < 160 || s.getHeight() < 120) {
                continue;
            }
            final long diff = Math.abs((long) s.getWidth() * s.getHeight() - target);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = s;
            }
        }
        return best != null ? best : sizes[sizes.length - 1];
    }

    /**
     * Fotogrammi al secondo: tra gli intervalli fino a 15 quello con il minimo piu' basso, perche' al buio
     * la camera possa esporre piu' a lungo; a parita', il massimo piu' basso (consumi). "richiesto"
     * ("min-max", da /regola) vince se la camera lo offre.
     */
    private static Range<Integer> pickFps(CameraCharacteristics ch, String richiesto) {
        final Range<Integer>[] ranges = ch.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (ranges == null) {
            return null;
        }
        Range<Integer> best = null;
        for (Range<Integer> r : ranges) {
            if (richiesto.equals(r.getLower() + "-" + r.getUpper())) {
                return r;
            }
            if (r.getUpper() >= 5 && r.getUpper() <= 15 && (best == null || r.getLower() < best.getLower()
                    || (r.getLower().equals(best.getLower()) && r.getUpper() < best.getUpper()))) {
                best = r;
            }
        }
        return best;
    }

    /** compensazione dell'esposizione (passi della camera) entro i limiti che la camera accetta */
    private static int limitaEsposizione(CameraCharacteristics ch, int richiesta) {
        final Range<Integer> r = ch.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
        return r == null ? 0 : Math.max(r.getLower(), Math.min(r.getUpper(), richiesta));
    }

    /** cosa offre la camera, per tarare da remoto */
    private static void descriviCamera(CameraCharacteristics ch) {
        final StringBuilder s = new StringBuilder();
        final Range<Integer>[] ranges = ch.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (ranges != null) {
            for (Range<Integer> r : ranges) {
                s.append(s.length() == 0 ? "" : " ").append(r.getLower()).append('-').append(r.getUpper());
            }
        }
        Status.fpsDisponibili = s.toString();
        final Range<Integer> e = ch.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
        Status.esposizioneLimiti = e == null ? "-" : e.getLower() + ".." + e.getUpper() + " passo "
                + ch.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
    }

    // ------------------------------------------------------------------ analisi

    private void onImage(ImageReader r) {
        Image img = null;
        try {
            img = r.acquireLatestImage();
            if (img == null) {
                return;
            }
            final long now = SystemClock.elapsedRealtime();
            Status.lastFrameAt = now;
            if (now - lastAnalysis < 400) {
                return;
            }
            lastAnalysis = now;
            final Image.Plane plane = img.getPlanes()[0];
            final ByteBuffer buf = plane.getBuffer();
            final byte[] y = new byte[buf.remaining()];
            buf.get(y);
            final float score = detector.process(y, img.getWidth(), img.getHeight(),
                    plane.getRowStride(), plane.getPixelStride());
            Status.lastScore = score;
            Status.scoreMax = Math.max(Status.scoreMax, score);
            Status.luce = detector.luce();
            Status.rumore = detector.rumore();
            Status.sogliaCella = detector.sogliaCella();
            Status.frames++;
            if (score >= MotionDetector.minScoreForSensitivity(prefs.sensitivity())) {
                streak++;
            } else {
                streak = 0;
            }
            // due analisi consecutive sopra soglia = movimento vero (scarta i disturbi di un solo fotogramma)
            if (streak >= 2) {
                streak = 0;
                onMotion(score);
            }
        } catch (Exception e) {
            Log.w(TAG, "analisi", e);
        } finally {
            if (img != null) {
                img.close();
            }
        }
    }

    private void onMotion(float score) {
        final long now = SystemClock.elapsedRealtime();
        Status.lastMotion = System.currentTimeMillis();
        if (now - lastTrigger < prefs.cooldownSec() * 1000L) {
            return;
        }
        lastTrigger = now;
        wakeScreen(prefs.wakeSec());
        if (prefs.launchOnWake()) {
            main.postDelayed(this::launchHa, 1200);
        }
        postWebhook("motion", score);
    }

    // ------------------------------------------------------------------ schermo

    @SuppressWarnings("deprecation")
    private synchronized void wakeScreen(int sec) {
        final PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (screenLock != null && screenLock.isHeld()) {
            screenLock.release();
        }
        screenLock = pm.newWakeLock(PowerManager.FULL_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP
                | PowerManager.ON_AFTER_RELEASE, "wallwake:schermo");
        screenLock.acquire(Math.max(1, sec) * 1000L);
    }

    private synchronized String screenOff() {
        final DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        final ComponentName admin = new ComponentName(this, AdminReceiver.class);
        if (!dpm.isAdminActive(admin)) {
            return err("device admin not enabled");
        }
        if (screenLock != null && screenLock.isHeld()) {
            screenLock.release();
        }
        dpm.lockNow();
        return ok();
    }

    /** porta davanti la dashboard: la WebView di WallWake (dashboard) oppure l'app Companion */
    private void launchHa() {
        if (prefs.haUrl().isEmpty() && !"companion".equals(prefs.viewer())) {
            return;
        }
        if (!"companion".equals(prefs.viewer())) {
            final Intent d = new Intent(this, DashboardActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            try {
                startActivity(d);
                guardia.programma(8000);
            } catch (Exception e) {
                Log.w(TAG, "lancio dashboard", e);
            }
            return;
        }
        launchCompanion();
    }

    private boolean launchCompanion() {
        final Intent i = getPackageManager().getLaunchIntentForPackage(HA_PACKAGE);
        if (i == null) {
            Log.w(TAG, "app HA non installata");
            return false;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "lancio HA", e);
            return false;
        }
    }

    // ------------------------------------------------------------------ webhook verso l'HA

    private void postWebhook(final String event, final float score) {
        final String id = prefs.webhookId();
        if (id.isEmpty()) {
            return;
        }
        final String url = prefs.haUrl() + "/api/webhook/" + id;
        net.execute(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(3000);
                c.setReadTimeout(3000);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                final byte[] body = ("{\"event\":\"" + event + "\",\"score\":"
                        + String.format(Locale.US, "%.3f", score) + "}").getBytes("UTF-8");
                c.getOutputStream().write(body);
                final int code = c.getResponseCode();
                Status.lastWebhook = code + " alle " + new SimpleDateFormat("HH:mm:ss", Locale.ITALY).format(new Date());
            } catch (Exception e) {
                Status.lastWebhook = "error " + e.getMessage();
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
        });
    }

    // ------------------------------------------------------------------ server comandi

    private void startServer() {
        if (server != null) {
            return;
        }
        final int port = prefs.port();
        final Thread t = new Thread(() -> {
            try {
                final ServerSocket ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress(port));
                server = ss;
                Status.serverInfo = "http://" + localIp() + ":" + port;
                while (!stopping) {
                    handle(ss.accept());
                }
            } catch (Exception e) {
                if (!stopping) {
                    Status.serverInfo = "errore server: " + e.getMessage();
                }
            } finally {
                server = null;
            }
        }, "wallwake-http");
        t.setDaemon(true);
        t.start();
    }

    private void stopServer() {
        final ServerSocket ss = server;
        server = null;
        if (ss != null) {
            try {
                ss.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(3000);
            final BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            final String line = r.readLine();
            String h;
            String headerKey = null;
            while ((h = r.readLine()) != null && !h.isEmpty()) {
                // la chiave puo arrivare anche nell'intestazione X-WallWake-Key (meglio che nell'URL)
                if (h.regionMatches(true, 0, "X-WallWake-Key:", 0, 15)) {
                    headerKey = h.substring(15).trim();
                }
            }
            final byte[] body = route(line, headerKey).getBytes("UTF-8");
            final OutputStream o = s.getOutputStream();
            o.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + body.length
                    + "\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
            o.write(body);
            o.flush();
        } catch (Exception ignored) {
        } finally {
            try {
                s.close();
            } catch (Exception ignored) {
            }
        }
    }

    private String route(String requestLine, String headerKey) {
        if (requestLine == null) {
            return err("empty request");
        }
        final String[] parts = requestLine.split(" ");
        if (parts.length < 2) {
            return err("invalid request");
        }
        final Uri u = Uri.parse("http://x" + parts[1]);
        final String path = u.getPath() == null ? "/" : u.getPath();
        if (path.equals("/ping")) {
            return "{\"ok\":true}";
        }
        final String key = prefs.key();
        final String given = headerKey != null ? headerKey : u.getQueryParameter("key");
        if (key.isEmpty() || !key.equals(given)) {
            return err("invalid key");
        }
        switch (path) {
            case "/status": {
                final String risposta = status();
                // ?reset=1 riparte il punteggio massimo (per tarare: azzera, muoversi, rileggere)
                if ("1".equals(u.getQueryParameter("reset"))) {
                    Status.scoreMax = 0;
                }
                return risposta;
            }
            case "/tune": {
                // /tune?sens=1..100&dark_threshold=1..10&exposure=N&fps=min-max|auto (only the ones given)
                final int sens = parseInt(u.getQueryParameter("sens"), -1);
                if (sens >= 1 && sens <= 100) {
                    prefs.setSensitivity(sens);
                }
                final int buio = parseInt(u.getQueryParameter("dark_threshold"), -1);
                if (buio >= 1 && buio <= 10) {
                    prefs.setSogliaBuio(buio);
                }
                final int esposizione = parseInt(u.getQueryParameter("exposure"), Integer.MIN_VALUE);
                if (esposizione != Integer.MIN_VALUE) {
                    prefs.setEsposizione(esposizione);
                }
                final String fps = u.getQueryParameter("fps");
                if (fps != null && (fps.equals("auto") || fps.matches("\\d{1,3}-\\d{1,3}"))) {
                    prefs.setFps(fps);
                }
                startCamera();
                return ok();
            }
            case "/screen_on":
                wakeScreen(parseInt(u.getQueryParameter("sec"), prefs.wakeSec()));
                // ?ha=0 per non portare davanti l'app HA
                if (prefs.launchOnWake() && !"0".equals(u.getQueryParameter("ha"))) {
                    main.postDelayed(this::launchHa, 1200);
                }
                return ok();
            case "/screen_off":
                return screenOff();
            case "/motion":
                prefs.setMotionEnabled(!"0".equals(u.getQueryParameter("enabled")));
                startCamera();
                return ok();
            case "/launch_ha":
                main.post(this::launchHa);
                return ok();
            case "/viewer": {
                // /viewer?mode=dashboard|companion : cambia cosa mostrare (e ricarica la dashboard se e' aperta)
                final String m = u.getQueryParameter("mode");
                if (!"dashboard".equals(m) && !"companion".equals(m)) {
                    return err("mode must be dashboard or companion");
                }
                prefs.setViewer(m);
                final DashboardActivity d = DashboardActivity.instance;
                if (d != null) {
                    d.reload();
                }
                main.postDelayed(this::launchHa, 500);
                return ok();
            }
            case "/reload": {
                final DashboardActivity d = DashboardActivity.instance;
                if (d == null) {
                    return err("dashboard not open");
                }
                d.reload();
                return ok();
            }
            case "/draw": {
                // misura il disegno (risultato in /status); ?threshold=N alta = prova della sequenza di sblocco
                final int soglia = parseInt(u.getQueryParameter("threshold"), 0);
                main.post(() -> guardia.provaDisegno(soglia));
                return ok();
            }
            case "/unfreeze": {
                // /unfreeze?level=1|2|3 esegue solo quel passo; senza livello parte la sequenza
                final int livello = parseInt(u.getQueryParameter("level"), 0);
                main.post(() -> guardia.sbloccaDaRemoto(livello));
                return ok();
            }
            case "/auto_unfreeze":
                prefs.setAutoSblocco(!"0".equals(u.getQueryParameter("enabled")));
                return ok();
            default:
                return err("unknown command");
        }
    }

    private String status() {
        final long ago = Status.lastMotion == 0 ? -1 : System.currentTimeMillis() - Status.lastMotion;
        return "{\"ok\":true,\"version\":\"" + versionName() + "\",\"camera\":\"" + Status.camera.replace("\"", "'") + "\""
                + ",\"motion_enabled\":" + prefs.motionEnabled()
                + ",\"last_score\":" + String.format(Locale.US, "%.3f", Status.lastScore)
                + ",\"score_max\":" + String.format(Locale.US, "%.3f", Status.scoreMax)
                + ",\"threshold\":" + String.format(Locale.US, "%.3f",
                        MotionDetector.minScoreForSensitivity(prefs.sensitivity()))
                + ",\"sensitivity\":" + prefs.sensitivity()
                + ",\"light\":" + String.format(Locale.US, "%.1f", Status.luce)
                + ",\"noise\":" + String.format(Locale.US, "%.2f", Status.rumore)
                + ",\"cell_threshold\":" + String.format(Locale.US, "%.1f", Status.sogliaCella)
                + ",\"dark_threshold\":" + prefs.sogliaBuio()
                + ",\"fps\":\"" + Status.fps + "\""
                + ",\"fps_available\":\"" + Status.fpsDisponibili + "\""
                + ",\"exposure\":" + Status.esposizione
                + ",\"exposure_limits\":\"" + Status.esposizioneLimiti + "\""
                + ",\"screen\":" + schermoAcceso()
                + ",\"camera_always\":" + prefs.cameraAlways()
                + ",\"last_motion_ms_ago\":" + ago
                + ",\"frames\":" + Status.frames
                + ",\"viewer\":\"" + prefs.viewer() + "\""
                + ",\"page\":\"" + Status.page.replace("\"", "'") + "\""
                + ",\"page_loads\":" + Status.pageLoads
                + ",\"auto_unfreeze\":" + prefs.autoSblocco()
                + ",\"draw_frames\":" + Status.disegno
                + ",\"draw_ms_ago\":" + (Status.disegnoAt == 0 ? -1 : System.currentTimeMillis() - Status.disegnoAt)
                + ",\"freezes\":" + prefs.blocchi()
                + ",\"unfreezes\":" + prefs.sblocchi()
                + ",\"unfreeze\":\"" + Status.sblocco.replace("\"", "'") + "\""
                + ",\"last_unfreeze\":\"" + prefs.ultimoSblocco().replace("\"", "'") + "\"}";
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private static String ok() {
        return "{\"ok\":true}";
    }

    private static String err(String msg) {
        return "{\"ok\":false,\"error\":\"" + msg.replace("\"", "'") + "\"}";
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return def;
        }
    }

    static String localIp() {
        try {
            final Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            while (ifs.hasMoreElements()) {
                final Enumeration<InetAddress> addrs = ifs.nextElement().getInetAddresses();
                while (addrs.hasMoreElements()) {
                    final InetAddress a = addrs.nextElement();
                    if (!a.isLoopbackAddress() && a.isSiteLocalAddress() && a.getAddress().length == 4) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "?";
    }
}
