// SPDX-License-Identifier: MIT
// VoiceMaude — route micro virtuel généralisée.
// Port de VirtualMicUserService.java (amont Voracle, package com.fox3000foxy.voracle)
// renommé et généralisé. Le moteur C++ / ConversionService n'est pas touché.
//
// ── LIMITE HONNÊTE (lire avant tout test) ───────────────────────────────────
// L'injection dans l'UPLINK GSM NATIF est IMPOSSIBLE sans root / app système :
// le chemin voix du modem n'est pas un AudioSource routable par AudioPolicy,
// et aucun preset de capture ne l'atteint depuis l'UID shell (2000).
// Ce qui peut marcher : les apps VoIP (Discord, WhatsApp, Meet, Telegram…)
// qui capturent en VOICE_COMMUNICATION — c'est le seul cas promis.
// Ne jamais présenter le mode Appel comme de l'injection d'appel GSM.
//
// Statut des presets (voir AUDIO-ROUTE.md § presets) :
//   MIC / CAMCORDER / VOICE_RECOGNITION / VOICE_COMMUNICATION / UNPROCESSED
//       = vérifiés dans le code amont (VirtualMicUserService.start(), l.148-201)
//   VOICE_CALL = TENTÉ ici, avec repli automatique si AudioFlinger refuse
//       l'enregistrement de la politique ; « à tester sur Xiaomi 15 »,
//       jamais affirmé comme fonctionnel.
//   VOICE_UPLINK / VOICE_DOWNLINK = repris d'Androcord (capture directe via
//       l'UID shell, voir openShellCapture()) ; « à tester sur Xiaomi 15 ».

package com.joynix28.voicemaude;

import android.content.AttributionSource;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.concurrent.ArrayBlockingQueue;

/**
 * Service utilisateur Shizuku (UID shell 2000) qui injecte le PCM converti
 * dans un micro virtuel (REMOTE_SUBMIX, ROUTE_FLAG_LOOP_BACK) et expose la
 * capture physique contournant l'arbitrage « audio déjà en cours
 * d'utilisation ».
 *
 * Généralisations par rapport à l'amont :
 * <ul>
 *   <li>Plus de cible codée en dur : {@link #armForPackage} résout l'UID
 *       depuis un package choisi dynamiquement ; {@code arm(-1, …)} conserve
 *       le routage global par presets de l'amont.</li>
 *   <li>Le preset VOICE_CALL est tenté dans la règle AudioMixingRule, avec
 *       repli automatique sur le jeu amont si registerAudioPolicy échoue.</li>
 *   <li>{@link #openShellCapture(int)} généralise openPhysicalMicrophone()
 *       à n'importe quel AudioSource (VOICE_CALL / VOICE_UPLINK /
 *       VOICE_DOWNLINK…), comme Androcord capte ces sources en UID shell.</li>
 *   <li>{@link #isTargetRecording()} accepte aussi le cas « route globale »
 *       (n'importe quel client sur l'adresse de route), pas seulement
 *       l'UID cible.</li>
 * </ul>
 *
 * Contrat AIDL : IVirtualMicRoute (à déplacer dans ce package lors de la
 * copie de la base ; voir AUDIO-ROUTE.md § intégration). Les méthodes
 * nouvelles ({@link #armForPackage}, {@link #openShellCapture(int)},
 * {@link #isVoiceCallPresetActive()}) sont locales au processus du service
 * et devront être exposées via l'AIDL (méthodes 3+) si l'app doit les
 * appeler à distance.
 */
public final class VirtualMicRoute extends IVirtualMicRoute.Stub {
    private static final String TAG = "VoiceMaudeRoute";

    /** Version du service utilisateur — incrémentée à chaque changement
     *  incompatible (amont : 2). ShizukuHealth s'en sert pour détecter un
     *  service périmé (Stale) dès que l'AIDL exposera getVersion(). */
    static final int USER_SERVICE_VERSION = 3;

    private static final int SAMPLE_RATE = 48000;

    /** Presets amont, vérifiés dans VirtualMicUserService.start() l.156-165. */
    private static final int[] BASE_CAPTURE_PRESETS = new int[] {
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.CAMCORDER,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.UNPROCESSED,
    };

    private final Context app;
    private ParcelFileDescriptor source;
    private volatile boolean running;
    private AudioManager manager;
    private int targetUid = -1;
    private String targetPackage;
    private String routeAddress;

    /** Vrai si la politique active inclut le preset VOICE_CALL. */
    private volatile boolean voiceCallPresetActive;

    public VirtualMicRoute(Context app) {
        this.app = app;
    }

    // ── Armement ────────────────────────────────────────────────────────────

    @Override
    public synchronized void arm(int uid, ParcelFileDescriptor input) {
        armInternal(uid, null, input);
    }

    /**
     * Variante généralisée : arme la route pour le package choisi par
     * l'utilisatrice (sélecteur d'app cible dynamique). L'UID est résolu
     * via PackageManager ; {@code packageName == null} retombe sur le
     * routage global par presets (uid -1, comportement amont).
     */
    public synchronized void armForPackage(String packageName, ParcelFileDescriptor input) {
        int uid = -1;
        if (packageName != null) {
            try {
                uid = app.getPackageManager()
                        .getApplicationInfo(packageName, 0).uid;
            } catch (PackageManager.NameNotFoundException absent) {
                close(input);
                throw new IllegalStateException("Unknown target package: " + packageName);
            }
        }
        armInternal(uid, packageName, input);
    }

    private synchronized void armInternal(int uid, String packageName, ParcelFileDescriptor input) {
        if (running) throw new IllegalStateException("Virtual microphone already armed");
        try {
            Context shell = app.createPackageContext("com.android.shell", 0);
            int shellUid = shell.getApplicationInfo().uid;
            if (shellUid != android.os.Process.myUid())
                throw new IllegalStateException("Expected shell UID");
            Context context = new ContextWrapper(shell) {
                @Override public String getOpPackageName() {
                    return shell.getPackageName();
                }
                @Override public AttributionSource getAttributionSource() {
                    return new AttributionSource.Builder(shellUid)
                            .setPackageName(shell.getPackageName()).build();
                }
            };

            AudioManager manager = context.getSystemService(AudioManager.class);
            start(uid, input, context, manager);
            this.manager = manager;
            targetUid = uid;
            targetPackage = packageName;
        } catch (Exception failure) {
            close(input);
            Throwable root = failure;
            while (root.getCause() != null) root = root.getCause();
            Log.e(TAG, "Failed to arm global route", failure);
            throw new IllegalStateException(root.getClass().getSimpleName() + ": " + root.getMessage());
        }
    }

    /** Package cible courant, ou null en routage global. */
    public synchronized String getTargetPackage() {
        return targetPackage;
    }

    /** Adresse REMOTE_SUBMIX de la route, ou null si non armée. */
    public synchronized String getRouteAddress() {
        return routeAddress;
    }

    /** Vrai si la politique active inclut le preset VOICE_CALL (tenté, repli sinon). */
    public boolean isVoiceCallPresetActive() {
        return voiceCallPresetActive;
    }

    // ── Détection d'enregistrement cible ────────────────────────────────────

    @Override
    public synchronized boolean isTargetRecording() {
        if (!running || manager == null) return false;
        try {
            Method clientUid = AudioRecordingConfiguration.class.getMethod("getClientUid");
            boolean anyOnRoute = false;
            for (AudioRecordingConfiguration config : manager.getActiveRecordingConfigurations()) {
                AudioDeviceInfo device = config.getAudioDevice();
                boolean onRoute = device != null
                        && device.getType() == AudioDeviceInfo.TYPE_REMOTE_SUBMIX
                        && routeAddress != null
                        && routeAddress.equals(device.getAddress());
                if (onRoute) anyOnRoute = true;
                // Mode cible précise : UID attendu sur l'adresse de route.
                if (targetUid >= 0
                        && (Integer) clientUid.invoke(config) == targetUid && onRoute) {
                    Log.i(TAG, "Target " + targetPackage + " on virtual input; silenced "
                            + config.isClientSilenced());
                    return true;
                }
            }
            if (targetUid < 0 && anyOnRoute) {
                // Routage global (amont) : n'importe quel client sur la route
                // vaut comme « cible en cours d'enregistrement ».
                Log.i(TAG, "A client is recording on virtual input " + routeAddress);
                return true;
            }
            Log.i(TAG, "Target UID " + targetUid + " not on virtual input " + routeAddress);
            for (AudioRecordingConfiguration config : manager.getActiveRecordingConfigurations()) {
                AudioDeviceInfo device = config.getAudioDevice();
                Log.i(TAG, "Recording UID=" + clientUid.invoke(config)
                        + " source=" + config.getClientAudioSource()
                        + " silenced=" + config.isClientSilenced()
                        + " device=" + (device == null
                                ? "none" : device.getType() + ":" + device.getAddress()));
            }
            return false;
        } catch (Exception failure) {
            throw new IllegalStateException(failure.toString());
        }
    }

    // ── Capture physique via le contexte shell ──────────────────────────────
    //
    // Repris de l'amont (openPhysicalMicrophone(), l.89-146) et généralisé :
    // la source devient un paramètre, comme Androcord capte VOICE_UPLINK /
    // VOICE_DOWNLINK / VOICE_CALL depuis l'UID shell 2000 (RecorderService.kt
    // + AudioRecorderJob.kt : AudioRecord.Builder.setContext(WrappedShellContext),
    // CAPTURE_AUDIO_OUTPUT porté par com.android.shell).
    // Ici on garde le contexte shell léger de l'amont (ContextWrapper +
    // AttributionSource com.android.shell) — vérifié dans le code amont.
    // Si un AudioRecord VOICE_CALL/VOICE_UPLINK reste STATE_UNINITIALIZED
    // sur le Xiaomi 15, l'escalade documentée est le WrappedShellContext
    // d'Androcord (patch ActivityThread : mSystemThread=true,
    // mInitialApplication, AppBindData.appInfo — WrappedShellContext.kt
    // l.51-160) ; voir AUDIO-ROUTE.md § escalades.

    @Override
    public ParcelFileDescriptor openPhysicalMicrophone() {
        return openShellCapture(MediaRecorder.AudioSource.MIC);
    }

    /**
     * Capture physique depuis l'UID shell pour la source demandée.
     * Contourne l'arbitrage « audio déjà en cours d'utilisation » : pendant
     * que l'app cible enregistre sur le micro virtuel, le vrai micro reste
     * lisible ici (c'est le chemin d'entrée de ConversionService en mode
     * virtuel, via l'AccessibilityService en amont).
     *
     * @param audioSource MediaRecorder.AudioSource.* — MIC (vérifié amont),
     *                    VOICE_COMMUNICATION / VOICE_CALL / VOICE_UPLINK /
     *                    VOICE_DOWNLINK (repris d'Androcord, À TESTER).
     * @return extrémité lecture du pipe PCM 48 kHz mono 16 bits.
     */
    public ParcelFileDescriptor openShellCapture(int audioSource) {
        if (!running) throw new IllegalStateException("Arm virtual microphone first");
        try {
            Context shell = app.createPackageContext("com.android.shell", 0);
            int uid = android.os.Process.myUid();
            Context context = new ContextWrapper(shell) {
                @Override public String getOpPackageName() { return "com.android.shell"; }
                @Override public AttributionSource getAttributionSource() {
                    return new AttributionSource.Builder(uid)
                            .setPackageName("com.android.shell").build();
                }
            };
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            Thread capture = new Thread(() -> {
                AudioRecord mic = null;
                try (ParcelFileDescriptor.AutoCloseOutputStream out =
                        new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                    mic = new AudioRecord.Builder().setContext(context)
                            .setAudioSource(audioSource)
                            .setPrivacySensitive(false)
                            .setAudioFormat(new AudioFormat.Builder().setSampleRate(SAMPLE_RATE)
                                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                            .setBufferSizeInBytes(19200).build();
                    if (mic.getState() != AudioRecord.STATE_INITIALIZED)
                        throw new IOException("Shell capture init failed source=" + audioSource);
                    Log.i(TAG, "Shell capture source=" + audioSource + " privacySensitive=false");
                    mic.startRecording();
                    if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                        throw new IOException("Shell capture start failed source=" + audioSource);
                    byte[] pcm = new byte[1920];
                    short[] samples = new short[960];
                    int blocks = 0;
                    while (running && !Thread.currentThread().isInterrupted()) {
                        int n = mic.read(samples, 0, samples.length, AudioRecord.READ_BLOCKING);
                        if (n <= 0) throw new IOException("Shell capture read: " + n);
                        for (int i = 0; i < n; i++) {
                            pcm[i * 2] = (byte) samples[i];
                            pcm[i * 2 + 1] = (byte) (samples[i] >> 8);
                        }
                        out.write(pcm, 0, n * 2);
                        if (++blocks % 100 == 0) {
                            AudioRecordingConfiguration config = mic.getActiveRecordingConfiguration();
                            Log.i(TAG, "Shell capture source=" + audioSource + " blocks=" + blocks
                                    + " silenced=" + (config != null && config.isClientSilenced()));
                        }
                    }
                } catch (Exception error) {
                    Log.e(TAG, "Shell capture ended source=" + audioSource, error);
                } finally {
                    if (mic != null) mic.release();
                }
            }, "voicemaude-shell-capture-" + audioSource);
            capture.start();
            return pipe[0];
        } catch (Exception error) {
            throw new IllegalStateException("Shell capture: " + error, error);
        }
    }

    // ── Construction de la politique audio ──────────────────────────────────

    private void start(int uid, ParcelFileDescriptor input, Context context, AudioManager manager)
            throws Exception {
        // Tentative 1 : jeu amont + VOICE_CALL. Tentative 2 (repli) : jeu amont
        // seul. VOICE_CALL n'est jamais affirmé comme supporté : le booléen
        // voiceCallPresetActive dit ce qui a réellement été enregistré.
        Exception lastFailure = null;
        for (boolean includeVoiceCall : new boolean[] { true, false }) {
            try {
                startWithPresets(uid, input, context, manager, includeVoiceCall);
                voiceCallPresetActive = includeVoiceCall;
                Log.i(TAG, "Audio policy registered"
                        + (includeVoiceCall ? " WITH VOICE_CALL preset" : " (fallback, no VOICE_CALL)"));
                return;
            } catch (Exception failure) {
                lastFailure = failure;
                Log.w(TAG, "Audio policy registration failed includeVoiceCall=" + includeVoiceCall,
                        failure);
            }
        }
        throw new IllegalStateException("registerAudioPolicy failed with and without VOICE_CALL",
                lastFailure);
    }

    private void startWithPresets(int uid, ParcelFileDescriptor input, Context context,
                                  AudioManager manager, boolean includeVoiceCall) throws Exception {
        Class<?> rule = Class.forName("android.media.audiopolicy.AudioMixingRule");
        Class<?> ruleBuilder = Class.forName(rule.getName() + "$Builder");
        Object rules = ruleBuilder.getConstructor().newInstance();
        ruleBuilder.getMethod("setTargetMixRole", int.class).invoke(rules,
                rule.getField("MIX_ROLE_INJECTOR").getInt(null));
        // Match microphone capture presets across apps rather than a single UID.
        int captureRule = rule.getField("RULE_MATCH_ATTRIBUTE_CAPTURE_PRESET").getInt(null);
        int[] presets = BASE_CAPTURE_PRESETS;
        if (includeVoiceCall) {
            // VOICE_CALL : tenté, jamais promis. Si AudioFlinger refuse la
            // règle (preset non routable en injection), l'appelant replie.
            presets = new int[] {
                    MediaRecorder.AudioSource.MIC,
                    MediaRecorder.AudioSource.CAMCORDER,
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    MediaRecorder.AudioSource.UNPROCESSED,
                    MediaRecorder.AudioSource.VOICE_CALL,
            };
        }
        for (int preset : presets) {
            AudioAttributes.Builder captureBuilder = new AudioAttributes.Builder();
            AudioAttributes.Builder.class.getMethod("setInternalCapturePreset", int.class)
                    .invoke(captureBuilder, preset);
            AudioAttributes captureAttributes = captureBuilder.build();
            ruleBuilder.getMethod("addMixRule", int.class, Object.class).invoke(rules,
                    captureRule, captureAttributes);
        }
        // Exclude VoiceMaude itself: its physical AudioRecord must never be
        // routed to the injected virtual microphone (feedback / silence loop).
        int ownUid = app.getPackageManager().getApplicationInfo(
                BuildConfig.APPLICATION_ID, 0).uid;
        ruleBuilder.getMethod("excludeMixRule", int.class, Object.class).invoke(rules,
                rule.getField("RULE_MATCH_UID").getInt(null), ownUid);
        Object builtRules = ruleBuilder.getMethod("build").invoke(rules);

        Class<?> mix = Class.forName("android.media.audiopolicy.AudioMix");
        Class<?> mixBuilder = Class.forName(mix.getName() + "$Builder");
        Object mixes = mixBuilder.getConstructor(rule).newInstance(builtRules);
        mixBuilder.getMethod("setRouteFlags", int.class).invoke(mixes,
                mix.getField("ROUTE_FLAG_LOOP_BACK").getInt(null));
        AudioFormat format = new AudioFormat.Builder().setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
        mixBuilder.getMethod("setFormat", AudioFormat.class).invoke(mixes, format);
        Object builtMix = mixBuilder.getMethod("build").invoke(mixes);

        Class<?> policy = Class.forName("android.media.audiopolicy.AudioPolicy");
        Class<?> policyBuilder = Class.forName(policy.getName() + "$Builder");
        Object policies = policyBuilder.getConstructor(Context.class).newInstance(context);
        policyBuilder.getMethod("addMix", mix).invoke(policies, builtMix);
        Object builtPolicy = policyBuilder.getMethod("build").invoke(policies);
        Method unregister = AudioManager.class.getMethod("unregisterAudioPolicyAsync", policy);
        int result = (Integer) AudioManager.class.getMethod("registerAudioPolicy", policy)
                .invoke(manager, builtPolicy);
        if (result != 0) throw new IllegalStateException("registerAudioPolicy: " + result);

        AudioTrack track = null;
        try {
            Method registration = mix.getDeclaredMethod("getRegistration");
            registration.setAccessible(true);
            routeAddress = (String) registration.invoke(builtMix);
            AudioAttributes.Builder attrs = new AudioAttributes.Builder().setUsage(
                    AudioAttributes.class.getField("USAGE_VIRTUAL_SOURCE").getInt(null));
            AudioAttributes.Builder.class.getMethod("addTag", String.class).invoke(attrs, "addr=" + routeAddress);
            AudioTrack.Builder output = new AudioTrack.Builder()
                    .setAudioFormat(format)
                    .setAudioAttributes(attrs.build())
                    .setBufferSizeInBytes(SAMPLE_RATE * 4 / 10); // 100 ms, tampon stable
            AudioTrack.Builder.class.getMethod("setContext", Context.class).invoke(output, context);
            track = output.build();
            if (track == null || track.getState() != AudioTrack.STATE_INITIALIZED)
                throw new IllegalStateException("Virtual track not initialized");

            track.play();
            // Petit pré-roll de silence : le temps que le moteur produise
            // ses premiers blocs, l'appli cible ne doit pas retomber sur le
            // micro physique. Sans ça, on entendait le début de la voix
            // réelle avant la conversion.
            short[] preRoll = new short[1920];
            for (int i = 0; i < 5; i++)
                track.write(preRoll, 0, preRoll.length, AudioTrack.WRITE_BLOCKING);
            Log.i(TAG, "Virtual injector started uid=" + uid
                    + " address=" + routeAddress + " trackState=" + track.getPlayState());
            source = input;
            running = true;
            AudioTrack sink = track;
            new Thread(() -> write(sink, input, manager, unregister, builtPolicy), "virtual-mic").start();
        } catch (Exception error) {
            if (track != null) track.release();
            unregister.invoke(manager, builtPolicy);
            throw error;
        }
    }

    // ── Pompe PCM vers l'injecteur (reprise telle quelle de l'amont) ────────
    // write() l.237-353 amont, pré-buffer réduit à 4 paquets (80 ms) :
    // la latence perçue comptait ~240 ms de pré-buffer + 100 ms de tampon
    // AudioTrack, d’où la voix coupée en fin de phrase. File bornée à
    // 8 paquets, éviction des silences en priorité, fondu 5 ms.

    private static boolean isQuietPcm(byte[] packet) {
        for (int i = 0; i + 1 < packet.length; i += 2) {
            int value = (short) ((packet[i] & 255) | (packet[i + 1] << 8));
            if (Math.abs(value) > 160) return false;
        }
        return true;
    }

    private void write(AudioTrack track, ParcelFileDescriptor input, AudioManager manager,
                       Method unregister, Object policy) {
        // Quality-first: retain speech instead of truncating bursts.
        // 2 seconds of 20 ms PCM packets, with bounded producer backpressure.
        ArrayBlockingQueue<byte[]> audio = new ArrayBlockingQueue<>(24);
        final java.util.concurrent.atomic.AtomicLong discarded = new java.util.concurrent.atomic.AtomicLong();
        Thread reader = new Thread(() -> {
            try (DataInputStream data = new DataInputStream(new ParcelFileDescriptor.AutoCloseInputStream(input))) {
                while (running) {
                    byte[] packet = new byte[1920];
                    data.readFully(packet);
                    // Prefer dropping quiet packets without deleting voiced packets.
                    if (!audio.offer(packet)) {
                        byte[] silent = null;
                        for (byte[] pending : audio) {
                            if (isQuietPcm(pending)) { silent = pending; break; }
                        }
                        if (silent != null && audio.remove(silent)) {
                            discarded.incrementAndGet();
                            audio.offer(packet);
                        } else if (isQuietPcm(packet)) {
                            discarded.incrementAndGet();
                        } else {
                            // Hard latency bound: never allow unbounded speech backlog.
                            if (audio.poll() != null) discarded.incrementAndGet();
                            audio.offer(packet);
                        }
                    }
                }
            } catch (IOException ended) {
                running = false;
            }
        }, "virtual-mic-source");
        reader.start();
        short[] stereo = new short[1920];
        // Conversion startup includes model warm-up. Do not output silence while
        // waiting for the first converted PCM: that silence becomes a recording.
        int received = 0;
        int nonzero = 0;
        int blocks = 0;
        long missing = 0, queueHigh = 0, receivedSamples = 0;
        short previousEnd = 0;
        boolean hadPrevious = false;
        boolean playing = false;
        int fade = 0;
        int gaps = 0;
        try {
            long startup = System.nanoTime();
            long waitUntil = startup + 5_000_000_000L;
            while (running && audio.size() < 12 && System.nanoTime() < waitUntil)
                Thread.sleep(5);
            if (!running) return;
            if (audio.isEmpty()) throw new IllegalStateException("No converted PCM within 5 seconds");
            Log.i(TAG, "Injector initial prebuffer=" + audio.size()
                    + " startupWaitMs=" + (System.nanoTime() - startup) / 1_000_000);
            while (running) {
                if (!playing && audio.size() >= 12) playing = true;
                byte[] packet = playing ? audio.poll() : null;
                if (packet != null) { received++; receivedSamples += packet.length / 2; }
                else {
                    missing++;
                    if (playing) { playing = false; gaps++; }
                }
                if (audio.size() >= 20) queueHigh++;
                boolean hasSignal = false;
                for (int i = 0; i < 960; i++) {
                    short value = packet == null ? 0 :
                        (short) ((packet[2 * i] & 255) | packet[2 * i + 1] << 8);
                    stereo[2 * i] = stereo[2 * i + 1] = value;
                    hasSignal |= value != 0;
                }
                // Smooth discontinuities at PCM block boundaries (including
                // dropped or missing blocks) without attenuating every block.
                int first = stereo[0];
                if (hadPrevious && Math.abs(first - previousEnd) > 1024) {
                    final int fadeFrames = 240; // 5 ms at 48 kHz
                    for (int i = 0; i < fadeFrames; i++) {
                        float t = (i + 1f) / fadeFrames;
                        float blend = t * t * (3f - 2f * t);
                        int raw = stereo[i * 2];
                        short smooth = (short) Math.round(previousEnd * (1f - blend) + raw * blend);
                        stereo[i * 2] = stereo[i * 2 + 1] = smooth;
                    }
                }
                // Match the extension's 5 ms fade-in/fade-out on underruns.
                for (int i = 0; i < 960; i++) {
                    fade = packet != null ? Math.min(240, fade + 1) : Math.max(0, fade - 1);
                    float gain = fade / 240f;
                    short value = (short) Math.round(stereo[2 * i] * gain);
                    stereo[2 * i] = stereo[2 * i + 1] = value;
                }
                previousEnd = stereo[stereo.length - 2];
                hadPrevious = true;
                if (track.write(stereo, 0, stereo.length, AudioTrack.WRITE_BLOCKING) < 0) break;
                if (hasSignal) nonzero++;
                if (++blocks % 25 == 0 && received != 0) {
                    Log.i(TAG, "PCM consumer tNs=" + android.os.SystemClock.elapsedRealtimeNanos() + " received=" + received + " blocks=" + blocks + " nonzero=" + nonzero +
                            " nonzero, playbackHead=" + track.getPlaybackHeadPosition() +
                            " underruns=" + track.getUnderrunCount() +
                            " missingBlocks=" + missing + " receivedSamples=" + receivedSamples +
                            " queue=" + audio.size() + " queueHigh=" + queueHigh +
                            " discarded=" + discarded.get() + " gaps=" + gaps);
                }
                // Blocking AudioTrack writes provide playback pacing.
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } finally {
            running = false;
            // Queue de silence à l'arrêt : si l'appli cible enregistre encore
            // quelques dizaines de millisecondes, elle reçoit du silence au
            // lieu de repasser sur le micro physique.
            try {
                if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                    short[] tail = new short[1920];
                    long until = System.nanoTime() + 200_000_000L;
                    while (System.nanoTime() < until)
                        track.write(tail, 0, tail.length, AudioTrack.WRITE_BLOCKING);
                }
            } catch (RuntimeException ignored) {}
            close(source);
            track.release();
            try { unregister.invoke(manager, policy); } catch (Exception ignored) {}
        }
    }

    private static void close(ParcelFileDescriptor file) {
        if (file != null) try { file.close(); } catch (IOException ignored) {}
    }

    @Override
    public synchronized void destroy() {
        running = false;
        close(source);
        System.exit(0);
    }
}
