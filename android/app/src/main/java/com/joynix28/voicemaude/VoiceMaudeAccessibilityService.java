package com.joynix28.voicemaude;

import android.accessibilityservice.AccessibilityService;
import android.media.AudioRecord;
import android.media.AudioManager;
import android.media.AudioDeviceInfo;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.Arrays;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.EOFException;
import java.util.concurrent.TimeUnit;

public final class VoiceMaudeAccessibilityService extends AccessibilityService {
    private static final String TAG = "VoracleA11y";
    private static final ArrayBlockingQueue<short[]> pcmQueue = new ArrayBlockingQueue<>(8);
    private static volatile boolean connected;
    private static volatile boolean captureRequested;
    static void setCaptureEnabled(boolean enabled) {
        captureRequested = enabled;
        if (!enabled) pcmQueue.clear();
    }
    static boolean available() { return connected; }
    static short[] nextBlock() throws InterruptedException {
        short[] block = pcmQueue.poll(3, TimeUnit.SECONDS);
        if (block == null) throw new IllegalStateException("Accessibility microphone timed out");
        return block;
    }
    private volatile boolean running;
    private Thread capture;
    private final Object lifecycleLock = new Object();

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        Log.i(TAG, "Accessibility service connected; uid=" + android.os.Process.myUid());
        synchronized (lifecycleLock) {
            // Samsung may deliver duplicate connection callbacks. Do not start a
            // second AudioRecord thread or replace the live capture thread.
            if (running && capture != null && capture.isAlive()) {
                connected = true;
                Log.w(TAG, "Duplicate accessibility connection ignored");
                return;
            }
            running = true;
            connected = true;
            captureRequested = false;
            pcmQueue.clear();
            capture = new Thread(this::probe, "voracle-a11y-probe");
            capture.start();
        }
    }

    private void probe() {
        AudioRecord mic = null;
        MicMode.Capture micCapture = null;
        try {
            Log.i(TAG, "Accessibility capture thread ready (AudioRecord created only while active)");
            int selectedDevice = Integer.MIN_VALUE;
            short[] samples = new short[960];
            int blocks = 0, nonzero = 0, peak = 0;
            while (running) {
                if (!captureRequested) {
                    if (micCapture != null) {
                        // Libère réellement le micro pendant l'inactivité :
                        // garder un AudioRecord construit réserve le micro et
                        // peut empêcher une appli d'enregistrement de démarrer.
                        micCapture.close();
                        micCapture = null;
                        mic = null;
                        selectedDevice = Integer.MIN_VALUE;
                        pcmQueue.clear();
                        Log.i(TAG, "Microphone released (VoiceMaude off)");
                    }
                    Thread.sleep(100);
                    continue;
                }
                // Debug-only, paced PCM fixture: bypasses the physical microphone.
                File fixture = new File(getFilesDir(), "debug-input-48k-s16le.pcm");
                if (BuildConfig.DEBUG && fixture.isFile()) {
                    if (micCapture != null) {
                        micCapture.close();
                        micCapture = null;
                        mic = null;
                    }
                    Log.i(TAG, "Using synthetic PCM fixture " + fixture.length() + " bytes");
                    long next = System.nanoTime();
                    try (DataInputStream fixtureInput = new DataInputStream(new FileInputStream(fixture))) {
                        int syntheticBlocks = 0;
                        while (running && captureRequested && fixture.isFile()) {
                            try {
                                for (int i = 0; i < samples.length; i++)
                                    samples[i] = Short.reverseBytes(fixtureInput.readShort());
                            } catch (EOFException done) { break; }
                            short[] copy = Arrays.copyOf(samples, samples.length);
                            if (!pcmQueue.offer(copy)) { pcmQueue.poll(); pcmQueue.offer(copy); }
                            if (++syntheticBlocks % 100 == 0)
                                Log.i(TAG, "Synthetic PCM blocks=" + syntheticBlocks + " queued=" + pcmQueue.size());
                            next += 20_000_000L;
                            long remaining = next - System.nanoTime();
                            if (remaining > 0) TimeUnit.NANOSECONDS.sleep(remaining);
                        }
                    }
                    fixture.delete();
                    Log.i(TAG, "Synthetic PCM completed; fixture removed");
                    // Do not fall through to the physical microphone after a test.
                    while (running && captureRequested) Thread.sleep(100);
                    continue;
                }
                int wantedDevice = getSharedPreferences(ConversionService.PREFERENCES, MODE_PRIVATE)
                        .getInt("inputDeviceId", -1);
                if (micCapture != null && wantedDevice != selectedDevice) {
                    // Le micro était ouvert avec un autre périphérique :
                    // on le referme pour appliquer la nouvelle route
                    // (Bluetooth/écouteurs ne basculent pas à chaud).
                    micCapture.close();
                    micCapture = null;
                    mic = null;
                    selectedDevice = Integer.MIN_VALUE;
                    Log.i(TAG, "Input device changed, reopening id=" + wantedDevice);
                    continue;
                }
                if (micCapture == null) {
                    // Réglage lu à chaque ouverture : Standard (défaut) garde
                    // exactement l'ancienne source VOICE_RECOGNITION.
                    micCapture = MicMode.open(this,
                            getSharedPreferences(ConversionService.PREFERENCES, MODE_PRIVATE),
                            TAG, 48000, 19200, false,
                            record -> {
                                AudioDeviceInfo preferred = null;
                                if (wantedDevice != -1) {
                                    AudioManager audio = getSystemService(AudioManager.class);
                                    for (AudioDeviceInfo device :
                                            audio.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
                                        if (device.getId() == wantedDevice) preferred = device;
                                    }
                                }
                                record.setPreferredDevice(preferred);
                                AudioManager audio = getSystemService(AudioManager.class);
                                boolean bluetooth = preferred != null
                                        && (preferred.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                                        || preferred.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET);
                                try {
                                    if (bluetooth) {
                                        audio.startBluetoothSco();
                                        audio.setBluetoothScoOn(true);
                                    } else if (audio.isBluetoothScoOn()) {
                                        audio.stopBluetoothSco();
                                        audio.setBluetoothScoOn(false);
                                    }
                                } catch (RuntimeException ignored) {
                                    // Certains OEM refusent SCO hors appel : le micro
                                    // système reste utilisable en secours.
                                }
                                Log.i(TAG, "Requested input device=" + wantedDevice
                                        + (preferred == null ? " (auto)"
                                                : " (" + preferred.getType() + ")"));
                            });
                    mic = micCapture.record();
                    selectedDevice = wantedDevice;
                    Log.i(TAG, "Accessibility capture opened on demand");
                }
                if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                    try {
                        micCapture.start();
                        mic = micCapture.record();
                    } catch (Exception startFailure) {
                        // Une source qui refuse de démarrer ne doit pas tuer
                        // le service d'accessibilité : on rouvre proprement
                        // (MicMode a déjà essayé ses sources de repli).
                        Log.e(TAG, "Microphone start failed, reopening capture", startFailure);
                        micCapture.close();
                        micCapture = null;
                        mic = null;
                        selectedDevice = Integer.MIN_VALUE;
                        Thread.sleep(250);
                        continue;
                    }
                    Log.i(TAG, "Microphone started (VoiceMaude on)");
                }
                int n = mic.read(samples, 0, samples.length, AudioRecord.READ_BLOCKING);
                if (n <= 0) {
                    // Une erreur de lecture (route Bluetooth qui bascule,
                    // casque débranché…) ne doit pas tuer la capture pour
                    // toute la session : on rouvre proprement.
                    Log.e(TAG, "AudioRecord read=" + n + ", reopening capture");
                    micCapture.close();
                    micCapture = null;
                    mic = null;
                    selectedDevice = Integer.MIN_VALUE;
                    Thread.sleep(100);
                    continue;
                }
                if (n == samples.length) {
                    short[] copy = Arrays.copyOf(samples, n);
                    if (!pcmQueue.offer(copy)) { pcmQueue.poll(); pcmQueue.offer(copy); }
                }
                for (int i = 0; i < n; i++) {
                    int v = Math.abs((int)samples[i]);
                    if (v > 0) nonzero++;
                    if (v > peak) peak = v;
                }
                if (++blocks % 100 == 0) {
                    Log.i(TAG, "probe blocks=" + blocks + " nonzero=" + nonzero + " peak=" + peak);
                    nonzero = 0; peak = 0;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Capture failed", e);
        } finally {
            if (micCapture != null) micCapture.close();
            else if (mic != null) { try { mic.stop(); } catch (Exception ignored) {} mic.release(); }
            Log.i(TAG, "Capture ended");
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
    @Override public void onDestroy() {
        synchronized (lifecycleLock) {
            connected = false;
            captureRequested = false;
            running = false;
            pcmQueue.clear();
            if (capture != null) capture.interrupt();
            // Do not block the system accessibility manager during teardown.
        }
        super.onDestroy();
    }
}
