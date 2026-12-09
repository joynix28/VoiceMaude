// SPDX-License-Identifier: MIT
// VoiceMaude — notification persistante du micro virtuel.
// Extraite de VirtualMicControls.show() (amont l.256-289) : même canal
// « conversion_quiet_v2 », même ID 1 (partagé avec la notification
// foreground de ConversionService — la mise à jour remplace la carte au
// lieu d'en créer une seconde), mêmes libellés.
// Ajouts : action « Convertir » (PREPARED → conversion), notification
// d'alerte Shizuku (boot / permission perdue) et notification d'information
// « appel GSM » (limite honnête, voir CallMode).
//
// La notification n'est publiée que si la préférence « virtualNotice »
// est vraie — comme en amont.

package com.joynix28.voicemaude;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

public final class NotificationHelper {
    private static final String TAG = "VoiceMaudeRoute";

    static final String CHANNEL = "conversion_quiet_v2";
    private static final String ALERT_CHANNEL = "voicemaude_alerts";
    static final int NOTICE = 1;
    private static final int ALERT_SHIZUKU = 2;
    private static final int ALERT_GSM = 3;
    private static final int FLAGS = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;

    private NotificationHelper() {}

    /** États affichables — miroir de VirtualMicControls.State. */
    public enum RouteState { OFF, ARMING, PREPARED, ACTIVE }

    private static NotificationManager manager(Context context) {
        return context.getSystemService(NotificationManager.class);
    }

    private static void ensureQuietChannel(Context app) {
        NotificationChannel quiet = new NotificationChannel(
                CHANNEL, "Silent voice conversion", NotificationManager.IMPORTANCE_MIN);
        quiet.setSound(null, null);
        quiet.enableVibration(false);
        quiet.setShowBadge(false);
        manager(app).createNotificationChannel(quiet);
    }

    private static void ensureAlertChannel(Context app) {
        NotificationChannel alerts = new NotificationChannel(
                ALERT_CHANNEL, "VoiceMaude alerts", NotificationManager.IMPORTANCE_HIGH);
        alerts.setShowBadge(true);
        manager(app).createNotificationChannel(alerts);
    }

    /**
     * Notification persistante du micro virtuel, état en direct.
     * Reprise de VirtualMicControls.show() (amont l.256-289).
     */
    public static void show(Context context, VirtualMicControls.State state, String detail,
                            boolean inputMuted, String targetLabel) {
        Context app = context.getApplicationContext();
        NotificationManager notifications = manager(app);
        notifications.cancel(24); // Remove legacy separate control notification on upgrade.
        if (!app.getSharedPreferences(ConversionService.PREFERENCES, Context.MODE_PRIVATE)
                .getBoolean("virtualNotice", false)) {
            notifications.cancel(NOTICE);
            return;
        }
        ensureQuietChannel(app);
        PendingIntent open = PendingIntent.getActivity(app, 24, new Intent(app, MainActivity.class), FLAGS);
        Notification.Builder notification = new Notification.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.voracle_notification)
                .setContentTitle("VoiceMaude · Micro virtuel")
                .setContentIntent(open)
                .setOnlyAlertOnce(true)
                .setOngoing(true);
        switch (state) {
            case OFF:
                notification.setContentText(detail == null
                        ? "Éteint · " + targetLabel : detail);
                notification.addAction(action(app, "arm", "Armer", 25));
                break;
            case ARMING:
                notification.setContentText("Préparation du micro virtuel…");
                notification.addAction(action(app, "stop", "Annuler", 27));
                break;
            case PREPARED:
                notification.setContentText(detail == null
                        ? "Prêt · " + targetLabel + " — convertir ?" : detail);
                notification.addAction(action(app, "convert", "Convertir", 26));
                notification.addAction(action(app, "stop", "Éteindre", 27));
                break;
            case ACTIVE:
                notification.setContentText(inputMuted
                        ? "Android a coupé le micro physique"
                        : "Actif · Voix convertie → " + targetLabel);
                notification.addAction(action(app, "stop", "Arrêter", 27));
                break;
        }
        // The foreground conversion service owns this same notification ID.
        // Updating it replaces the previous content instead of creating a second card.
        notifications.notify(NOTICE, notification.build());
    }

    /** Surcharge pratique depuis CallMode / BootReceiver (état OFF). */
    public static void showOff(Context context, String detail) {
        show(context, VirtualMicControls.State.OFF, detail, false,
                VirtualMicControls.targetLabel(context));
    }

    /**
     * Alerte Shizuku (boot, permission perdue, service mort) : tap → ouvre
     * l'app pour réautoriser. Utilisée par BootReceiver et ShizukuHealth.
     */
    public static void showShizukuNeeded(Context context, String detail) {
        Context app = context.getApplicationContext();
        ensureAlertChannel(app);
        PendingIntent open = PendingIntent.getActivity(app, 28, new Intent(app, MainActivity.class), FLAGS);
        Notification notification = new Notification.Builder(app, ALERT_CHANNEL)
                .setSmallIcon(R.drawable.voracle_notification)
                .setContentTitle("VoiceMaude · Shizuku à reconnecter")
                .setContentText(detail)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        manager(app).notify(ALERT_SHIZUKU, notification);
    }

    public static void cancelShizukuAlert(Context context) {
        manager(context.getApplicationContext()).cancel(ALERT_SHIZUKU);
    }

    /**
     * Information « appel GSM » : la voix convertie NE PEUT PAS être
     * injectée dans un appel téléphonique classique (sans root / app
     * système). Notification unique par appel — l'appelant déduplique
     * (CallMode n'appelle qu'une fois par transition OFFHOOK).
     */
    public static void showGsmLimitation(Context context) {
        Context app = context.getApplicationContext();
        ensureAlertChannel(app);
        PendingIntent open = PendingIntent.getActivity(app, 29, new Intent(app, MainActivity.class), FLAGS);
        Notification notification = new Notification.Builder(app, ALERT_CHANNEL)
                .setSmallIcon(R.drawable.voracle_notification)
                .setContentTitle("VoiceMaude · Appel GSM détecté")
                .setContentText("La voix convertie ne peut pas être injectée dans un appel "
                        + "téléphonique (sans root / app système). Les appels VoIP "
                        + "(Discord, WhatsApp…) restent possibles.")
                .setStyle(new Notification.BigTextStyle().bigText("La voix convertie ne peut pas "
                        + "être injectée dans un appel téléphonique classique : le chemin voix "
                        + "du modem n'est pas routable par AudioPolicy sans root / app système. "
                        + "Le micro virtuel reste disponible pour les appels VoIP "
                        + "(Discord, WhatsApp, Meet…) qui capturent en VOICE_COMMUNICATION."))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        manager(app).notify(ALERT_GSM, notification);
    }

    public static void cancel(Context context) {
        manager(context.getApplicationContext()).cancel(NOTICE);
    }

    private static Notification.Action action(Context app, String verb, String title, int id) {
        PendingIntent press = PendingIntent.getBroadcast(app, id,
                new Intent(app, VirtualMicControls.class).setAction(verb), FLAGS);
        return new Notification.Action.Builder(null, title, press).build();
    }
}
