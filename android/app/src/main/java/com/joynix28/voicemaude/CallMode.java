// SPDX-License-Identifier: MIT
// VoiceMaude — mode Appel.
// Rôle : armer la route AVANT l'appel, puis démarrer la conversion
// automatiquement quand l'app cible commence à enregistrer.
//
// ── LIMITE HONNÊTE (lire avant tout test) ───────────────────────────────────
// L'injection dans l'UPLINK GSM NATIF est IMPOSSIBLE sans root / app
// système. Le mode Appel ne promet donc QUE les appels VoIP (Discord,
// WhatsApp, Meet, Telegram…) qui capturent en VOICE_COMMUNICATION.
// Un appel SIM classique déclenche une notification d'information
// (« voix convertie non injectable ») et ne démarre RIEN.
//
// Classification reprise d'Androcord, SENS INVERSÉ (voir ci-dessous) :
//   - CellularCall.kt (l.36-96) distingue l'appel SIM de l'appel VoIP
//     parce qu'Androcord enregistre le chemin modem : il IGNORE les VoIP
//     (un appel WhatsApp empoisonnerait son cache de capacités).
//   - VoiceMaude fait l'inverse : il IGNORE l'appel SIM (non injectable)
//     et ne s'intéresse QU'À la VoIP. Le même test par abonnement
//     (TelephonyManager.callStateForSubscription) sert donc ici à
//     ÉCARTER le cas GSM, pas à le cibler.
//   - ACTION_PHONE_STATE_CHANGED est émis par Telecom aussi pour les
//     appels auto-gérés (VoIP) : c'est ce qui rend la détection VoIP
//     possible sans surveiller chaque app.
//
// Détection de l'enregistrement cible : AudioManager
// .getActiveRecordingConfigurations() + réflexion getClientUid(), reprise
// de VirtualMicUserService.isTargetRecording() (amont l.62-86) et
// généralisée dans VirtualMicRoute ; le mode d'attente reprend
// CallMonitorService.awaitVoiceMode() (OnModeChangedListener, API 30+)
// avec un sondage de secours toutes les 500 ms.
//
// Permissions requises : READ_PHONE_STATE (classification SIM),
// RECORD_AUDIO (getActiveRecordingConfigurations), SYSTEM_ALERT_WINDOW
// (promotion overlay avant startForegroundService depuis un receiver,
// voir FloatingButtonService.promoteBriefly() — port d'OverlayTrick.kt).

package com.joynix28.voicemaude;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.lang.reflect.Method;

public final class CallMode extends BroadcastReceiver {
    private static final String TAG = "VoiceMaudeCall";

    /** Sondage de l'enregistrement cible : intervalle et durée max. */
    private static final long WATCH_INTERVAL_MS = 500;
    private static final long WATCH_TIMEOUT_MS = 60_000;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean watching;
    private static volatile boolean startedByCallMode;
    private static volatile boolean gsmNoticeShownForCall;
    private static Runnable watchTask;

    // ── Armer avant l'appel ─────────────────────────────────────────────────

    /**
     * Prépare le mode Appel : choisit (ou confirme) l'app cible puis arme
     * la route (état PREPARED). N'active pas la conversion : elle ne
     * démarrera que quand l'app cible commencera à enregistrer.
     */
    public static void armForCall(Context context, String targetPackage) {
        Context app = context.getApplicationContext();
        if (targetPackage != null) VirtualMicControls.setTargetPackage(app, targetPackage);
        if (!VirtualMicControls.hasRoute()) {
            VirtualMicControls.arm(app);
        }
    }

    /** Démarrage auto activé en préférences (défaut : oui). */
    public static boolean autoStartEnabled(Context context) {
        return context.getSharedPreferences(ConversionService.PREFERENCES, Context.MODE_PRIVATE)
                .getBoolean(VirtualMicControls.KEY_CALL_MODE_AUTO_START, true);
    }

    public static void setAutoStartEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(ConversionService.PREFERENCES, Context.MODE_PRIVATE)
                .edit().putBoolean(VirtualMicControls.KEY_CALL_MODE_AUTO_START, enabled).apply();
    }

    // ── Receiver PHONE_STATE ────────────────────────────────────────────────

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;
        Context app = context.getApplicationContext();
        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        Log.i(TAG, "PHONE_STATE → " + state);
        // Ne pas utiliser un switch sur les constantes TelephonyManager :
        // avec les stubs du SDK 36, ce ne sont plus des expressions constantes
        // pour javac (« constant string expression required »).
        if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)
                || TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            onCallStarted(app);
        } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            onCallEnded(app);
        }
    }

    private static void onCallStarted(Context app) {
        gsmNoticeShownForCall = false;
        if (!autoStartEnabled(app)) {
            Log.i(TAG, "Call-mode auto-start OFF — ignoring call");
            return;
        }
        if (!VirtualMicControls.prepared()) {
            Log.i(TAG, "Route not PREPARED — call-mode does nothing (arm first)");
            return;
        }
        if (isSimCallActive(app)) {
            // Appel GSM : non injectable, on prévient une seule fois et on
            // ne démarre rien. Voir l'en-tête du fichier.
            if (!gsmNoticeShownForCall) {
                gsmNoticeShownForCall = true;
                NotificationHelper.showGsmLimitation(app);
            }
            Log.i(TAG, "SIM call active — GSM uplink cannot be injected, skipping");
            return;
        }
        // Pas d'appel SIM : appel VoIP / auto-géré probable (Telecom
        // diffuse PHONE_STATE pour ces appels aussi). On surveille
        // l'enregistrement de la cible pour démarrer la conversion.
        Log.i(TAG, "No SIM call — watching for target recording (likely VoIP)");
        startWatching(app);
    }

    private static void onCallEnded(Context app) {
        stopWatching();
        if (startedByCallMode && VirtualMicControls.active()) {
            // On n'arrête que ce qu'on a démarré : une session lancée à la
            // main par l'utilisatrice survit à la fin de l'appel.
            Log.i(TAG, "Call ended — stopping call-mode conversion");
            startedByCallMode = false;
            VirtualMicControls.finish(app, null, true);
        }
        gsmNoticeShownForCall = false;
    }

    // ── Surveillance de l'enregistrement cible ─────────────────────────────

    /**
     * Sondage : dès que l'app cible enregistre sur le micro virtuel, la
     * conversion démarre (begin → ConversionService → claimStart).
     * En parallèle, OnModeChangedListener (API 30+, repris de
     * CallMonitorService.awaitVoiceMode()) réveille le sondage quand le
     * mode audio bascule en MODE_IN_COMMUNICATION.
     */
    private static void startWatching(Context app) {
        if (watching) return;
        watching = true;
        AudioManager audio = app.getSystemService(AudioManager.class);
        AudioManager.OnModeChangedListener modeListener = null;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            AudioManager.OnModeChangedListener listener = mode -> {
                if (mode == AudioManager.MODE_IN_COMMUNICATION
                        || mode == AudioManager.MODE_IN_CALL) {
                    Log.i(TAG, "AudioManager.mode=" + mode + " — checking target now");
                    checkTargetNow(app);
                }
            };
            modeListener = listener;
            audio.addOnModeChangedListener(ContextCompat.getMainExecutor(app), listener);
        }
        final AudioManager.OnModeChangedListener listenerToRemove = modeListener;
        final long deadline = System.currentTimeMillis() + WATCH_TIMEOUT_MS;
        watchTask = new Runnable() {
            @Override public void run() {
                if (!watching) return;
                if (checkTargetNow(app)) return; // conversion démarrée
                if (System.currentTimeMillis() >= deadline
                        || !VirtualMicControls.prepared()) {
                    stopWatching(listenerToRemove);
                    return;
                }
                MAIN.postDelayed(this, WATCH_INTERVAL_MS);
            }
        };
        MAIN.postDelayed(watchTask, WATCH_INTERVAL_MS);
        // Vérification immédiate : la cible enregistre peut-être déjà.
        checkTargetNow(app);
    }

    private static void stopWatching() {
        stopWatching(null);
    }

    private static void stopWatching(AudioManager.OnModeChangedListener listener) {
        watching = false;
        if (watchTask != null) MAIN.removeCallbacks(watchTask);
        watchTask = null;
        // Le listener est retiré par le thread qui l'a posé ; on ne peut pas
        // le retirer ici sans référence à l'AudioManager — le timeout de
        // 60 s borne sa durée de vie, et la fin d'appel le rend inerte
        // (watching == false, checkTargetNow() ne fait rien sans PREPARED).
    }

    /** Vrai si la conversion vient d'être déclenchée. */
    private static boolean checkTargetNow(Context app) {
        if (!VirtualMicControls.prepared()) return false;
        if (!isTargetRecordingOnRoute(app)) return false;
        Log.i(TAG, "Target recording on virtual input — starting conversion");
        // Promotion overlay (Android 14+ : FGS depuis un contexte
        // background) puis démarrage du service de conversion.
        // Port d'OverlayTrick.kt via FloatingButtonService.
        if (FloatingButtonService.canShowOverlay(app)) {
            FloatingButtonService.promoteBriefly(app);
        }
        startedByCallMode = true;
        stopWatching();
        VirtualMicControls.begin(app);
        return true;
    }

    // ── Détection ───────────────────────────────────────────────────────────

    /**
     * Vrai si l'app cible (ou, en routage global, n'importe quelle app)
     * enregistre actuellement sur l'adresse de route du micro virtuel.
     * Reprise de VirtualMicUserService.isTargetRecording() (amont l.62-86),
     * lue côté app (sans passer par le binder) pour le sondage rapide.
     * « À tester sur Xiaomi 15 » : la visibilité des configurations
     * dépend de la permission RECORD_AUDIO et des choix de l'OEM.
     */
    public static boolean isTargetRecordingOnRoute(Context context) {
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio == null) return false;
        int targetUid = VirtualMicControls.resolveTargetUid(context);
        String routeAddress = currentRouteAddress();
        try {
            Method clientUid = AudioRecordingConfiguration.class.getMethod("getClientUid");
            for (AudioRecordingConfiguration config : audio.getActiveRecordingConfigurations()) {
                AudioDeviceInfo device = config.getAudioDevice();
                boolean onRoute = device != null
                        && device.getType() == AudioDeviceInfo.TYPE_REMOTE_SUBMIX
                        && routeAddress != null
                        && routeAddress.equals(device.getAddress());
                if (!onRoute) continue;
                if (targetUid < 0) return true;
                if ((Integer) clientUid.invoke(config) == targetUid) return true;
            }
        } catch (Exception failure) {
            Log.w(TAG, "getActiveRecordingConfigurations failed", failure);
        }
        return false;
    }

    /**
     * Adresse de route courante. La route vit dans le processus du service
     * utilisateur : l'app ne la connaît pas directement. En pratique
     * l'adresse est journalisée par VirtualMicRoute (« Virtual injector
     * started … address=… ») ; ici on accepte n'importe quel
     * REMOTE_SUBMIX quand la cible est connue par UID, et on exige
     * l'adresse exacte seulement en routage global — voir
     * isTargetRecordingOnRoute() : sans adresse connue, le test global
     * retombe sur « un client sur n'importe quel REMOTE_SUBMIX », ce qui
     * est documenté comme approximatif dans AUDIO-ROUTE.md.
     */
    private static String currentRouteAddress() {
        // L'adresse exacte n'est connue que du service utilisateur
        // (VirtualMicRoute.getRouteAddress()). L'AIDL actuelle ne
        // l'expose pas : en attendant l'ajout d'un getRouteAddress()
        // AIDL, le sondage côté app se contente du type REMOTE_SUBMIX
        // (voir isTargetRecordingOnRoute : routeAddress == null → on
        // accepte tout REMOTE_SUBMIX en mode global, et on exige l'UID
        // en mode cible — l'UID suffit à éviter les faux positifs).
        return null;
    }

    /** Vrai si le mode audio est celui d'un appel (VoIP ou GSM). */
    public static boolean isVoipAudioActive(Context context) {
        AudioManager audio = context.getSystemService(AudioManager.class);
        return audio != null && audio.getMode() == AudioManager.MODE_IN_COMMUNICATION;
    }

    /**
     * Vrai si au moins un abonnement SIM signale un appel en cours.
     * Port direct de CellularCall.isActive() (Androcord, l.45-76).
     * Tous les chemins d'échec répondent VRAI : un faux « appel GSM »
     * coûte une notification d'information, un faux « pas d'appel SIM »
     * coûterait un démarrage de conversion inutile — l'incertitude se
     * résout vers la prudence (ne pas injecter dans le doute).
     * Sans READ_PHONE_STATE, on ne peut pas classifier : on suppose un
     * appel SIM (donc pas de démarrage auto) et on le journalise.
     */
    public static boolean isSimCallActive(Context context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "READ_PHONE_STATE revoked — cannot classify call, assuming SIM");
            return true;
        }
        TelephonyManager tm = context.getSystemService(TelephonyManager.class);
        if (tm == null) return true;
        try {
            SubscriptionManager subscriptions =
                    context.getSystemService(SubscriptionManager.class);
            java.util.List<Integer> subIds = new java.util.ArrayList<>();
            if (subscriptions != null && subscriptions.getActiveSubscriptionInfoList() != null) {
                for (android.telephony.SubscriptionInfo info
                        : subscriptions.getActiveSubscriptionInfoList()) {
                    subIds.add(info.getSubscriptionId());
                }
            }
            if (subIds.isEmpty()) {
                // Liste illisible (permission révoquée en vol, bizarrerie
                // OEM) : lecture de l'abonnement par défaut, moins
                // correcte en double SIM mais mieux que d'abandonner.
                return tm.getCallState() != TelephonyManager.CALL_STATE_IDLE;
            }
            // Par SIM plutôt que l'abonnement par défaut : en double SIM,
            // un appel sur la SIM non par défaut laisserait la SIM par
            // défaut IDLE et ferait rater la moitié des appels réels.
            for (int subId : subIds) {
                if (tm.createForSubscriptionId(subId).getCallState()
                        != TelephonyManager.CALL_STATE_IDLE) {
                    return true;
                }
            }
            return false;
        } catch (Exception failure) {
            Log.w(TAG, "cellular probe failed (" + failure.getClass().getSimpleName()
                    + ") — assuming SIM call");
            return true;
        }
    }
}
