package com.joynix28.voicemaude;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.AutomaticGainControl;
import android.media.audiofx.NoiseSuppressor;
import android.os.Build;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Choix de la source du micro physique.
 *
 * <p>Le mode par défaut, {@link #STANDARD}, reproduit exactement le
 * comportement historique de VoiceMaude : source
 * {@link MediaRecorder.AudioSource#VOICE_RECOGNITION} et aucun effet audio
 * créé ou modifié. Les autres modes sont opt-in. Si une source préférée ne
 * s'initialise pas ou ne démarre pas, on essaie proprement la suivante au
 * lieu de faire échouer le service.
 */
final class MicMode {
    static final String KEY = "micMode";
    static final String STANDARD = "standard";
    static final String RECORDER = "recorder";
    static final String RAW = "raw";

    private MicMode() {}

    /** Permet au service appelant d'appliquer sa route (périphérique, SCO…). */
    interface Configurer {
        void configure(AudioRecord record);
    }

    static String normalize(String value) {
        if (RECORDER.equals(value) || RAW.equals(value)) return value;
        return STANDARD;
    }

    private static String readMode(SharedPreferences preferences) {
        try {
            return normalize(preferences.getString(KEY, STANDARD));
        } catch (RuntimeException invalidPreference) {
            // Une préférence d'un autre type ne doit jamais empêcher la capture.
            return STANDARD;
        }
    }

    private static boolean unprocessedSupported(Context context, String tag) {
        if (Build.VERSION.SDK_INT < 24) return false;
        try {
            AudioManager audio = context.getSystemService(AudioManager.class);
            if (audio == null) return false;
            return "true".equalsIgnoreCase(
                    audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED));
        } catch (RuntimeException failure) {
            Log.w(tag, "UNPROCESSED support check failed; using fallback sources", failure);
            return false;
        }
    }

    private static List<Integer> sourcesFor(String mode, boolean unprocessedSupported) {
        List<Integer> sources = new ArrayList<>(3);
        if (RAW.equals(mode)) {
            if (unprocessedSupported) sources.add(MediaRecorder.AudioSource.UNPROCESSED);
            sources.add(MediaRecorder.AudioSource.MIC);
            sources.add(MediaRecorder.AudioSource.VOICE_RECOGNITION);
        } else if (RECORDER.equals(mode)) {
            sources.add(MediaRecorder.AudioSource.MIC);
            sources.add(MediaRecorder.AudioSource.VOICE_RECOGNITION);
        } else {
            sources.add(MediaRecorder.AudioSource.VOICE_RECOGNITION);
        }
        return sources;
    }

    private static String sourceName(int source) {
        if (source == MediaRecorder.AudioSource.UNPROCESSED) return "UNPROCESSED";
        if (source == MediaRecorder.AudioSource.MIC) return "MIC";
        if (source == MediaRecorder.AudioSource.VOICE_RECOGNITION) return "VOICE_RECOGNITION";
        return "source-" + source;
    }

    /**
     * Ouvre une capture (sans la démarrer) selon le réglage courant.
     *
     * @param privacySensitive {@code null} pour ne pas appeler
     *                         {@code setPrivacySensitive} du tout et conserver
     *                         le comportement historique de l'appelant.
     */
    static Capture open(Context context, SharedPreferences preferences, String tag,
                        int sampleRate, int bufferSizeBytes, Boolean privacySensitive,
                        Configurer configurer) throws IOException {
        String mode = readMode(preferences);
        boolean unprocessedSupported = RAW.equals(mode)
                && unprocessedSupported(context, tag);
        List<Integer> sources = sourcesFor(mode, unprocessedSupported);
        Log.i(tag, "Mic mode=" + mode
                + ", unprocessedSupported=" + unprocessedSupported
                + ", candidateSources=" + sourceNames(sources));
        return new Capture(tag, mode, sources, sampleRate, bufferSizeBytes,
                privacySensitive, configurer).openFirstAvailable();
    }

    private static String sourceNames(List<Integer> sources) {
        StringBuilder names = new StringBuilder("[");
        for (int i = 0; i < sources.size(); i++) {
            if (i > 0) names.append(", ");
            names.append(sourceName(sources.get(i)));
        }
        return names.append(']').toString();
    }

    /** Une capture ouverte, ses effets éventuels et ses replis de démarrage. */
    static final class Capture {
        private final String tag;
        private final String mode;
        private final List<Integer> sources;
        private final int sampleRate;
        private final int bufferSizeBytes;
        private final Boolean privacySensitive;
        private final Configurer configurer;
        private final List<AudioEffect> effects = new ArrayList<>(3);
        private int sourceIndex;
        private AudioRecord record;
        private boolean closed;

        private Capture(String tag, String mode, List<Integer> sources, int sampleRate,
                        int bufferSizeBytes, Boolean privacySensitive,
                        Configurer configurer) {
            this.tag = tag;
            this.mode = mode;
            this.sources = sources;
            this.sampleRate = sampleRate;
            this.bufferSizeBytes = bufferSizeBytes;
            this.privacySensitive = privacySensitive;
            this.configurer = configurer;
        }

        AudioRecord record() {
            return record;
        }

        private Capture openFirstAvailable() throws IOException {
            RuntimeException lastFailure = null;
            while (sourceIndex < sources.size()) {
                int source = sources.get(sourceIndex);
                try {
                    record = build(source);
                    if (record.getState() != AudioRecord.STATE_INITIALIZED) {
                        Log.w(tag, "Mic source " + sourceName(source)
                                + " not initialized; trying fallback");
                        releaseCurrent();
                        sourceIndex++;
                        continue;
                    }
                    if (configurer != null) configurer.configure(record);
                    if (!STANDARD.equals(mode)) disableEffects(record);
                    Log.i(tag, "Mic capture opened: mode=" + mode
                            + ", source=" + sourceName(source));
                    return this;
                } catch (RuntimeException failure) {
                    lastFailure = failure;
                    Log.w(tag, "Mic source " + sourceName(source)
                            + " failed to open; trying fallback", failure);
                    releaseCurrent();
                    sourceIndex++;
                }
            }
            IOException failure = new IOException(
                    "No microphone source could be opened for mode " + mode);
            if (lastFailure != null) failure.initCause(lastFailure);
            throw failure;
        }

        private AudioRecord build(int source) {
            AudioRecord.Builder builder = new AudioRecord.Builder()
                    .setAudioSource(source)
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build())
                    .setBufferSizeInBytes(bufferSizeBytes);
            if (privacySensitive != null) builder.setPrivacySensitive(privacySensitive);
            return builder.build();
        }

        private void disableEffects(AudioRecord audioRecord) {
            int sessionId = audioRecord.getAudioSessionId();
            if (NoiseSuppressor.isAvailable()) {
                disableEffect("NoiseSuppressor", () -> NoiseSuppressor.create(sessionId));
            } else {
                Log.i(tag, "NoiseSuppressor unavailable on this device");
            }
            if (AcousticEchoCanceler.isAvailable()) {
                disableEffect("AcousticEchoCanceler",
                        () -> AcousticEchoCanceler.create(sessionId));
            } else {
                Log.i(tag, "AcousticEchoCanceler unavailable on this device");
            }
            if (AutomaticGainControl.isAvailable()) {
                disableEffect("AutomaticGainControl",
                        () -> AutomaticGainControl.create(sessionId));
            } else {
                Log.i(tag, "AutomaticGainControl unavailable on this device");
            }
        }

        private interface EffectFactory {
            AudioEffect create();
        }

        private void disableEffect(String name, EffectFactory factory) {
            AudioEffect effect = null;
            try {
                effect = factory.create();
                if (effect == null) {
                    Log.i(tag, name + " could not be created for this session");
                    return;
                }
                boolean defaultEnabled = effect.getEnabled();
                int result = effect.setEnabled(false);
                Log.i(tag, name + " defaultEnabled=" + defaultEnabled
                        + ", disableResult=" + result
                        + ", enabled=" + effect.getEnabled());
                effects.add(effect);
            } catch (RuntimeException failure) {
                Log.w(tag, name + " could not be disabled; keeping capture", failure);
                if (effect != null) {
                    try { effect.release(); } catch (RuntimeException ignored) {}
                }
            }
        }

        /**
         * Démarre la capture. Si la source courante refuse de démarrer, elle
         * est libérée et la source de repli suivante est ouverte puis démarrée.
         */
        void start() throws IOException {
            if (closed) throw new IOException("Microphone capture is closed");
            while (true) {
                if (record == null) openFirstAvailable();
                int source = sources.get(sourceIndex);
                try {
                    record.startRecording();
                    if (record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                        Log.i(tag, "Mic capture started: mode=" + mode
                                + ", source=" + sourceName(source));
                        return;
                    }
                    Log.w(tag, "Mic source " + sourceName(source)
                            + " did not enter recording state; trying fallback");
                } catch (RuntimeException failure) {
                    Log.w(tag, "Mic source " + sourceName(source)
                            + " failed to start; trying fallback", failure);
                }
                releaseCurrent();
                sourceIndex++;
                if (sourceIndex >= sources.size()) {
                    throw new IOException(
                            "No microphone source could be started for mode " + mode);
                }
            }
        }

        /** Ferme la capture et libère tous les effets, sans jamais planter. */
        void close() {
            if (closed) return;
            closed = true;
            releaseCurrent();
        }

        private void releaseCurrent() {
            if (record != null) {
                try {
                    if (record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                        record.stop();
                    }
                } catch (RuntimeException ignored) {}
                try { record.release(); } catch (RuntimeException ignored) {}
                record = null;
            }
            for (AudioEffect effect : effects) {
                try { effect.release(); } catch (RuntimeException ignored) {}
            }
            effects.clear();
        }
    }
}
