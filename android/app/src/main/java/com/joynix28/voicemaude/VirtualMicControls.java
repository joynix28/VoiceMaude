// SPDX-License-Identifier: MIT
// VoiceMaude — contrôles du micro virtuel (côté app).
// Port de VirtualMicControls.java (amont Voracle) généralisé :
//   - la cible codée en dur com.dimowner.audiorecorder (amont l.25) est
//     remplacée par un package choisi dynamiquement (SharedPreferences +
//     listRecordableApps()) ;
//   - la notification est déléguée à NotificationHelper (même canal, même
//     ID 1, mêmes libellés) ;
//   - action « convert » ajoutée (PREPARED → démarrer la conversion) ;
//   - la santé Shizuku détaillée (pingBinder, liaison périmée,
//     réautorisation) vit dans ShizukuHealth ; les gardes locales ci-dessous
//     sont conservées telles quelles depuis l'amont (l.40-60).
//
// Références croisées (base à copier/renommer, voir AUDIO-ROUTE.md) :
//   ConversionService, VoiceMaudeAccessibilityService (ex-Voracle…),
//   MainActivity, IVirtualMicRoute.

package com.joynix28.voicemaude;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;

import rikka.shizuku.Shizuku;

public final class VirtualMicControls extends BroadcastReceiver {

    // ── Préférences (même fichier que ConversionService : "conversion") ───
    static final String KEY_TARGET_PACKAGE = "targetPackage";
    /** Vrai si la route était armée avant le dernier redémarrage (BootReceiver). */
    static final String KEY_ARMED_BEFORE_REBOOT = "routeArmedBeforeReboot";
    /** Démarrage auto de la conversion en mode Appel (CallMode). */
    static final String KEY_CALL_MODE_AUTO_START = "callModeAutoStart";

    private static final int ARM_TIMEOUT_MS = 10000;

    enum State { OFF, ARMING, PREPARED, ACTIVE }
    private static volatile State state = State.OFF;
    private static ServiceConnection connection;
    private static Shizuku.UserServiceArgs arguments;
    private static volatile Output output;
    private static IVirtualMicRoute route;
    private static boolean inputMuted;
    private static int missingTargetChecks;
    /** Package cible de la session courante (null = routage global). */
    private static volatile String currentTargetPackage;

    // ── Gardes Shizuku (amont l.40-60, conservées) ─────────────────────────
    // Shizuku can be alive while this app is no longer an attached client.
    // Never let its Binder exceptions escape onto Android's main thread.
    static boolean shizukuReady() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException disconnected) {
            android.util.Log.w("VoiceMaudeRoute", "Shizuku client detached", disconnected);
            return false;
        }
    }

    static boolean shizukuConnected() {
        try { return Shizuku.pingBinder(); }
        catch (RuntimeException disconnected) { return false; }
    }

    static boolean requestShizukuPermission(int requestCode) {
        try {
            if (!shizukuConnected()) return false;
            Shizuku.requestPermission(requestCode);
            return true;
        } catch (RuntimeException disconnected) {
            android.util.Log.w("VoiceMaudeRoute", "Shizuku permission request failed", disconnected);
            return false;
        }
    }

    // ── Sélecteur d'app cible dynamique (généralisation de TARGET) ─────────
    // Amont : TARGET = "com.dimowner.audiorecorder" codé en dur (l.25) et
    // déclaré dans AndroidManifest.xml <queries>. Ici : n'importe quelle app
    // installée qui demande RECORD_AUDIO. Nécessite côté manifeste une
    // requête <queries> large (voir AUDIO-ROUTE.md § intégration) sinon
    // Android 11+ filtre la liste.

    /** Une app installée capable d'enregistrer (demande RECORD_AUDIO). */
    public static final class RecordableApp {
        public final String packageName;
        public final String label;
        public final int uid;

        RecordableApp(String packageName, String label, int uid) {
            this.packageName = packageName;
            this.label = label;
            this.uid = uid;
        }
    }

    /** Apps installées pouvant enregistrer, triées par nom, hors VoiceMaude. */
    public static List<RecordableApp> listRecordableApps(Context context) {
        List<RecordableApp> apps = new ArrayList<>();
        PackageManager pm = context.getPackageManager();
        List<PackageInfo> installed;
        if (Build.VERSION.SDK_INT >= 33) {
            installed = pm.getInstalledPackages(
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS));
        } else {
            @SuppressWarnings("deprecation")
            List<PackageInfo> legacy = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
            installed = legacy;
        }
        for (PackageInfo info : installed) {
            if (info.packageName.equals(context.getPackageName())) continue;
            if (info.requestedPermissions == null) continue;
            boolean canRecord = false;
            for (String permission : info.requestedPermissions) {
                if (Manifest.permission.RECORD_AUDIO.equals(permission)) { canRecord = true; break; }
            }
            if (!canRecord) continue;
            ApplicationInfo appInfo = info.applicationInfo;
            String label = appInfo != null
                    ? String.valueOf(pm.getApplicationLabel(appInfo)) : info.packageName;
            apps.add(new RecordableApp(info.packageName, label, appInfo != null ? appInfo.uid : -1));
        }
        Collections.sort(apps, Comparator.comparing(a -> a.label, String.CASE_INSENSITIVE_ORDER));
        return apps;
    }

    /** Package cible persisté (choix de l'utilisatrice), ou null. */
    public static String getTargetPackage(Context context) {
        return context.getSharedPreferences(ConversionService.PREFERENCES, Context.MODE_PRIVATE)
                .getString(KEY_TARGET_PACKAGE, null);
    }

    /** Persiste le package cible. {@code null} = routage global par presets. */
    public static void setTargetPackage(Context context, String packageName) {
        context.getSharedPreferences(ConversionService.PREFERENCES, Context.MODE_PRIVATE)
                .edit().putString(KEY_TARGET_PACKAGE, packageName).apply();
    }

    /** UID de la cible persistée, ou -1 (routage global). */
    static int resolveTargetUid(Context context) {
        String target = getTargetPackage(context);
        if (target == null) return -1;
        try {
            return context.getPackageManager().getApplicationInfo(target, 0).uid;
        } catch (PackageManager.NameNotFoundException absent) {
            android.util.Log.w("VoiceMaudeRoute", "Target package gone: " + target);
            return -1;
        }
    }

    /** Libellé affiché de la cible courante (« Toutes les apps » si globale). */
    static String targetLabel(Context context) {
        String target = currentTargetPackage != null
                ? currentTargetPackage : getTargetPackage(context);
        if (target == null) return "Toutes les apps";
        try {
            ApplicationInfo info = context.getPackageManager().getApplicationInfo(target, 0);
            return String.valueOf(context.getPackageManager().getApplicationLabel(info));
        } catch (PackageManager.NameNotFoundException absent) {
            return target;
        }
    }

    // ── Réception des actions notification ──────────────────────────────────

    @Override public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        switch (intent.getAction()) {
            case "arm": if (state == State.OFF) arm(app); break;
            case "convert": if (state == State.PREPARED) begin(app); break;
            case "stop": finish(app, null, true); break;
        }
    }

    static boolean active() {
        return state == State.ACTIVE;
    }

    static boolean prepared() { return state == State.PREPARED; }
    static boolean arming() { return state == State.ARMING; }
    static boolean hasRoute() { return state != State.OFF; }
    static State currentState() { return state; }
    static boolean isInputMuted() { return inputMuted; }

    static ParcelFileDescriptor openPhysicalMicrophone() throws Exception {
        if (state != State.ACTIVE || route == null) throw new IOException("Virtual route not active");
        return route.openPhysicalMicrophone();
    }

    /** Capture shell pour une source donnée (VOICE_CALL / UPLINK / …). */
    static ParcelFileDescriptor openShellCapture(int audioSource) throws Exception {
        if (state != State.ACTIVE || route == null) throw new IOException("Virtual route not active");
        return route.openShellCapture(audioSource);
    }

    static void send(float[] samples, int sampleRate) {
        Output sink = output;
        if (sink != null && samples.length > 0) sink.send(samples, sampleRate);
    }

    // ── Armement ────────────────────────────────────────────────────────────

    static void arm(Context app) {
        if (ConversionService.active) {
            ConversionService.status = "Arrête d’abord l’écoute locale";
            show(app, "Arrête d’abord l’écoute locale.");
            return;
        }
        if (!VoiceMaudeAccessibilityService.available()) {
            ConversionService.status = "Active le service d’accessibilité VoiceMaude";
            show(app, "Active le service d’accessibilité VoiceMaude.");
            openAccessibilitySettings(app);
            return;
        }
        try {
            if (!shizukuReady()) {
                ConversionService.status = "Shizuku indisponible ou permission manquante";
                show(app, "Ouvre VoiceMaude pour connecter Shizuku.");
                return;
            }
            // Généralisation amont (l.101 : uid = -1, routage global) :
            // UID de la cible choisie si elle existe, sinon -1 (global).
            int uid = resolveTargetUid(app);
            currentTargetPackage = getTargetPackage(app);
            state = State.ARMING;
            show(app, null);
            arguments = new Shizuku.UserServiceArgs(new ComponentName(app, VirtualMicRoute.class))
                    .processNameSuffix("virtual_mic")
                    .daemon(false)
                    .version(VirtualMicRoute.USER_SERVICE_VERSION);
            connection = new ServiceConnection() {
                @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                    if (connection != this || state != State.ARMING) return;
                    try {
                        ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
                        output = new Output(pipe[1]);
                        try (ParcelFileDescriptor input = pipe[0]) {
                            route = IVirtualMicRoute.Stub.asInterface(binder);
                            route.arm(uid, input);
                        }
                        state = State.PREPARED;
                        markArmed(app, true);
                        ConversionService.status = "Micro virtuel prêt";
                        show(app, null);
                        begin(app);
                    } catch (Exception error) {
                        finish(app, "Impossible d’activer le micro : " + error.getMessage(), false);
                    }
                }

                @Override public void onServiceDisconnected(ComponentName name) {
                    if (connection == this) finish(app, "Shizuku s’est déconnecté.", true);
                }
            };
            Shizuku.bindUserService(arguments, connection);
            ServiceConnection pending = connection;
            new android.os.Handler(app.getMainLooper()).postDelayed(() -> {
                if (state == State.ARMING && connection == pending)
                    finish(app, "Shizuku ne répond pas.", false);
            }, ARM_TIMEOUT_MS);
        } catch (Exception error) {
            finish(app, "Impossible d’activer le micro : " + error.getMessage(), false);
        }
    }

    private static void markArmed(Context app, boolean armed) {
        app.getSharedPreferences(ConversionService.PREFERENCES, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ARMED_BEFORE_REBOOT, armed).apply();
    }

    /** Vrai si la route était armée avant le dernier redémarrage. */
    static boolean wasArmedBeforeReboot(Context context) {
        return context.getSharedPreferences(ConversionService.PREFERENCES, Context.MODE_PRIVATE)
                .getBoolean(KEY_ARMED_BEFORE_REBOOT, false);
    }

    private static void openAccessibilitySettings(Context app) {
        // Android does not expose a public deep link to one accessibility service.
        // Open the app's accessibility settings when supported, otherwise the
        // system accessibility settings. NEW_TASK is required from notifications.
        Intent settings = new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                .setData(Uri.parse("package:" + app.getPackageName()))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            app.startActivity(settings);
        } catch (RuntimeException unavailable) {
            try {
                app.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException ignored) {
                show(app, "Ouvre Paramètres, Accessibilité, VoiceMaude.");
            }
        }
    }

    static void begin(Context app) {
        try {
            app.startForegroundService(new Intent(app, ConversionService.class)
                    .setAction(ConversionService.START_VIRTUAL));
        } catch (RuntimeException error) {
            show(app, "Ouvre VoiceMaude pour lancer la conversion.");
        }
    }

    static boolean claimStart(Context app) {
        if (state != State.PREPARED) return false;
        if (app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            show(app, "Ouvre VoiceMaude et autorise le micro.");
            return false;
        }
        try {
            if (route == null || !VoiceMaudeAccessibilityService.available()) {
                show(app, "Active le service d’accessibilité VoiceMaude.");
                return false;
            }
            state = State.ACTIVE;
            VoiceMaudeAccessibilityService.setCaptureEnabled(true);
            inputMuted = false;
            missingTargetChecks = 0;
            show(app, null);
            return true;
        } catch (Exception error) {
            show(app, "Vérification du micro impossible : " + error.getMessage());
            return false;
        }
    }

    static void updateCapture(Context app, boolean muted) {
        if (state != State.ACTIVE) return;
        try {
            missingTargetChecks = route != null && route.isTargetRecording() ? 0 : missingTargetChecks + 1;
            // Keep the virtual microphone armed between target recordings.
        } catch (Exception failure) {
            finish(app, "La vérification Shizuku a échoué.", true);
            return;
        }
        if (inputMuted != muted) {
            inputMuted = muted;
            show(app, null);
        }
    }

    static void finish(Context app, String reason, boolean stopCapture) {
        boolean wasActive = state == State.ACTIVE;
        state = State.OFF;
        currentTargetPackage = null;
        markArmed(app, false);
        VoiceMaudeAccessibilityService.setCaptureEnabled(false);
        route = null;
        Output oldOutput = output;
        output = null;
        if (oldOutput != null) oldOutput.close();
        ServiceConnection oldConnection = connection;
        connection = null;
        if (oldConnection != null && shizukuConnected()) {
            try { Shizuku.unbindUserService(arguments, oldConnection, true); }
            catch (RuntimeException ignored) {}
        }
        if (wasActive && stopCapture) {
            app.startService(new Intent(app, ConversionService.class).setAction(ConversionService.STOP));
        }
        if (reason != null) ConversionService.status = reason;
        else if (!ConversionService.active) ConversionService.status = "Micro virtuel arrêté";
        show(app, reason);
    }

    /** (Re)publie la notification persistante via NotificationHelper. */
    static void show(Context app, String detail) {
        NotificationHelper.show(app, state, detail, inputMuted, targetLabel(app));
    }

    // ── Pompe PCM vers le service utilisateur (amont l.291-368, reprise) ────
    // Ré-échantillonnage linéaire avec état vers le 48 kHz fixe de
    // l'injecteur ; file bornée de 8 paquets (160 ms) pour absorber les
    // rafales du moteur sans couper la voix.

    private static final class Output {
        private final ParcelFileDescriptor.AutoCloseOutputStream pipe;
        private final ArrayBlockingQueue<byte[]> queue = new ArrayBlockingQueue<>(8);
        private final Thread worker;

        Output(ParcelFileDescriptor file) {
            pipe = new ParcelFileDescriptor.AutoCloseOutputStream(file);
            worker = new Thread(() -> {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
                long forwarded = 0, bytes = 0;
                try {
                    while (!Thread.currentThread().isInterrupted()) {
                        byte[] packet = queue.take();
                        pipe.write(packet);
                        bytes += packet.length;
                        if (++forwarded % 100 == 0)
                            android.util.Log.i("VoiceMaudeRoute", "PCM pipe forwarded=" + forwarded +
                                    " bytes=" + bytes + " queued=" + queue.size());
                    }
                } catch (IOException ignored) {
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                }
            }, "voicemaude-virtual-pcm");
            worker.start();
        }

        private double nextOutputPosition;
        private long inputPosition;
        private float previousSample;
        private boolean hasPrevious;
        private long packets, samplesSent, queuePressure, blockedNanos, droppedPackets;

        void send(float[] samples, int sampleRate) {
            if (sampleRate <= 0) return;
            // Stateful linear resampling to the injector's fixed 48 kHz format.
            // Keep the fractional position between blocks to avoid drift.
            double step = sampleRate / 48000.0;
            byte[] pcm = new byte[(int) Math.ceil((samples.length + 2) * 48000.0 / sampleRate) * 2 + 8];
            int written = 0;
            for (float current : samples) {
                long index = inputPosition++;
                if (!hasPrevious) {
                    previousSample = current;
                    hasPrevious = true;
                }
                while (nextOutputPosition <= index) {
                    double fraction = Math.max(0.0, nextOutputPosition - (index - 1));
                    float value = (float) (previousSample + (current - previousSample) * Math.min(1.0, fraction));
                    int sample = Math.round(Math.max(-1f, Math.min(1f, value)) * 32767);
                    pcm[written++] = (byte) sample;
                    pcm[written++] = (byte) (sample >> 8);
                    nextOutputPosition += step;
                }
                previousSample = current;
            }
            if (written == 0) return;
            pcm = java.util.Arrays.copyOf(pcm, written);
            {
                // Real-time policy: do not stall the inference thread behind a full pipe.
                // Prefer fresh audio to an ever-growing latency backlog.
                if (!queue.offer(pcm)) {
                    queuePressure++;
                    if (queue.poll() != null) droppedPackets++;
                    if (!queue.offer(pcm)) droppedPackets++;
                }
                samplesSent += written / 2;
                if (++packets % 5 == 0)
                    android.util.Log.i("VoiceMaudeRoute", "PCM producer tNs=" + android.os.SystemClock.elapsedRealtimeNanos() + " packets=" + packets +
                            " samples=" + samplesSent + " queued=" + queue.size() +
                            " full=" + queuePressure + " dropped=" + droppedPackets + " blockedMs=" + blockedNanos / 1_000_000);
            }
        }

        void close() {
            worker.interrupt();
            try { pipe.close(); } catch (IOException ignored) {}
        }
    }
}
