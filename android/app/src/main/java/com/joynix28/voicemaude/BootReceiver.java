// SPDX-License-Identifier: MIT
// VoiceMaude — redémarrage après boot.
// Reçoit BOOT_COMPLETED (à déclarer dans le manifeste, voir AUDIO-ROUTE.md
// § intégration) et remet le transport en état, SANS jamais démarrer la
// conversion tout seul :
//   1. Shizuku mort / permission perdue → notification « reconnecter »,
//      rien d'autre (la réautorisation est un geste utilisateur, via le
//      bouton « Tester / réautoriser Shizuku » des Réglages).
//   2. Shizuku sain ET route armée avant le reboot → ré-armement seul
//      (état PREPARED : l'utilisatrice n'a plus qu'à toucher « Convertir »).
//   3. Sinon → rien (pas de notification, pas de service).
//
// Ne démarre jamais ConversionService, n'appelle jamais begin() /
// claimStart(). Le redémarrage ne rejoue pas une session d'écoute.

package com.joynix28.voicemaude;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.util.Log;

import rikka.shizuku.Shizuku;

public final class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "VoiceMaudeBoot";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        Context app = context.getApplicationContext();
        // Travail hors du thread du receiver : la liaison Shizuku peut
        // prendre quelques secondes au boot (le serveur Shizuku démarre
        // en même temps que nous).
        new Thread(() -> handleBoot(app), "voicemaude-boot").start();
    }

    private void handleBoot(Context app) {
        android.content.SharedPreferences prefs =
                app.getSharedPreferences(ConversionService.PREFERENCES, Context.MODE_PRIVATE);
        if (!prefs.getBoolean("autoRestart", true)) {
            Log.i(TAG, "Auto-restart disabled — boot handling skipped");
            return;
        }
        boolean wasArmed = VirtualMicControls.wasArmedBeforeReboot(app);
        Log.i(TAG, "BOOT_COMPLETED wasArmed=" + wasArmed);
        if (prefs.getBoolean("floatingButton", false)
                && FloatingButtonService.canShowOverlay(app)) {
            try {
                FloatingButtonService.start(app);
            } catch (RuntimeException failure) {
                Log.w(TAG, "Floating button could not start at boot", failure);
            }
        }

        // Attente bornée : au boot, Shizuku peut ne pas encore répondre.
        boolean binderUp = false;
        for (int i = 0; i < 10 && !binderUp; i++) {
            binderUp = ShizukuHealth.pingBinder();
            if (!binderUp) {
                try { Thread.sleep(1000); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        if (!binderUp) {
            Log.w(TAG, "Shizuku binder still down 10 s after boot");
            if (wasArmed) {
                NotificationHelper.showShizukuNeeded(app,
                        "Shizuku n’a pas démarré après le redémarrage. "
                                + "Ouvrez VoiceMaude pour reconnecter le micro virtuel.");
            }
            return;
        }

        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            // Permission perdue (révocation, restauration, profil) : on
            // prévient, on ne réarme rien. La réautorisation passe par
            // ShizukuHealth.testAndRepair() (bouton Réglages).
            Log.w(TAG, "Shizuku permission lost after boot");
            if (wasArmed) {
                NotificationHelper.showShizukuNeeded(app,
                        "La permission Shizuku a été perdue après le redémarrage. "
                                + "Ouvrez VoiceMaude pour la réautoriser.");
            }
            return;
        }

        if (!wasArmed) {
            Log.i(TAG, "Route was not armed before reboot — nothing to restore");
            return;
        }

        // Ré-armement seul (PREPARED). Jamais de conversion automatique :
        // c'est à l'utilisatrice de toucher « Convertir » (ou au mode Appel
        // de le faire quand l'app cible commence à enregistrer).
        Log.i(TAG, "Re-arming virtual microphone after boot (no conversion)");
        try {
            VirtualMicControls.arm(app);
        } catch (Exception failure) {
            Log.w(TAG, "Re-arm after boot failed", failure);
            NotificationHelper.showShizukuNeeded(app,
                    "Le micro virtuel n’a pas pu se réarmer après le redémarrage. "
                            + "Ouvrez VoiceMaude pour réessayer.");
        }
    }
}
