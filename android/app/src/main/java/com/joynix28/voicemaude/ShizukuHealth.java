// SPDX-License-Identifier: MIT
// VoiceMaude — santé Shizuku / service utilisateur.
// Port Java (sans coroutines : l'amont Voracle n'en a pas) du mécanisme
// Androcord 1.0.7 :
//   ShizukuClient.kt  (recompute l.95, testAndRepair l.149, verifyHealth
//                      l.130, unbind l.211, isShizukuInstalled l.230)
//   DaemonHealth.kt   (états l.20-42, isFault)
//   SettingsScreen.kt (bouton « Tester / réautoriser Shizuku » — l'UI
//                      appellera testAndRepair() et affichera la ligne FR
//                      retournée)
//
// Idée centrale reprise telle quelle : un état « Bound » n'est digne de
// confiance que tant que Shizuku.pingBinder() répond. Quand le téléphone
// coupe le débogage sans fil, le serveur Shizuku meurt sans toujours
// délivrer onServiceDisconnected, et garder « associé » afficherait un
// service mort comme vivant (bug corrigé par Androcord 1.0.7).
//
// Différence avec Androcord : pas de coroutines ici. Les attentes sont des
// callbacks + un thread d'attente borné. La sonde de vivacité AIDL est
// IVirtualMicRoute.isTargetRecording() (appel bon marché, sans effet de
// bord) ; dès que l'AIDL exposera getVersion(), la sonde deviendra la
// comparaison de version exacte comme chez Androcord, et l'état STALE
// deviendra détectable (voir § limites en bas de fichier).

package com.joynix28.voicemaude;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import rikka.shizuku.Shizuku;

/**
 * Source de vérité unique sur l'état du transport privilégié, observée
 * depuis le processus de l'app. Combine disponibilité Shizuku, permission
 * et liaison au service utilisateur en un seul signal.
 *
 * Cycle de vie : créer une instance, {@link #attach()} (enregistre les
 * listeners Shizuku), {@link #detach()} à l'arrêt. Les changements d'état
 * partent vers {@link HealthListener}.
 */
public final class ShizukuHealth {
    private static final String TAG = "VoiceMaudeRoute";
    private static final int PERMISSION_REQUEST_CODE = 0xCA11;
    private static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    /** Attente max du rebind dans testAndRepair (30 × 200 ms chez Androcord). */
    private static final int REBIND_WAIT_MS = 6000;

    /** Miroir de DaemonHealth.kt — mêmes états, mêmes sens. */
    public enum Health {
        /** Shizuku non installé. */
        NOT_INSTALLED,
        /** Shizuku installé mais non démarré. */
        NOT_RUNNING,
        /** Shizuku démarré mais permission non accordée à notre package. */
        NO_PERMISSION,
        /** Service lié mais version différente de USER_SERVICE_VERSION. */
        STALE,
        /** Service lié, version OK, appels AIDL fonctionnels. */
        BOUND,
        /** Processus vivant mais appels AIDL en échec (zombie / crash partiel). */
        UNHEALTHY,
        /**
         * Shizuku installé, démarré, permission accordée — simplement
         * aucune liaison en ce moment. C'est l'état sain entre deux
         * sessions : daemon(false) ne s'applique pas ici (le service
         * utilisateur VirtualMicRoute est non-daemon comme en amont) mais
         * un unbind volontaire entre deux appels n'est pas une panne.
         */
        IDLE;

        /** Vaut-il la peine d'interrompre l'utilisatrice (bannière, notif) ?
         *  Repris de DaemonHealth.isFault : IDLE n'est pas une faute. */
        public boolean isFault() {
            return this != BOUND && this != IDLE;
        }
    }

    public interface HealthListener {
        void onHealthChanged(Health health);
    }

    /** Résultat du bouton « Tester / réautoriser Shizuku » (ligne FR pour l'UI). */
    public interface RepairCallback {
        void onResult(String message);
    }

    public interface PermissionCallback {
        void onResult(boolean granted);
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Health health = Health.NOT_RUNNING;
    private volatile IVirtualMicRoute boundRoute;
    private HealthListener listener;
    private volatile PermissionCallback permissionContinuation;

    private final Shizuku.UserServiceArgs args;
    private final ServiceConnection conn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            IVirtualMicRoute svc = IVirtualMicRoute.Stub.asInterface(binder);
            // Pas de getVersion() dans l'AIDL actuelle : la sonde de
            // vivacité est isTargetRecording() (voir verifyHealth()).
            // Dès que l'AIDL gagne getVersion(), comparer ici avec
            // VirtualMicRoute.USER_SERVICE_VERSION et passer STALE + unbind
            // remove=true en cas de décalage (Androcord l.52-59).
            boundRoute = svc;
            setHealth(Health.BOUND);
            Log.i(TAG, "Shizuku onServiceConnected route v=" + VirtualMicRoute.USER_SERVICE_VERSION);
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            Log.w(TAG, "Shizuku onServiceDisconnected");
            boundRoute = null;
            recompute();
        }
    };

    private final Shizuku.OnRequestPermissionResultListener permissionListener =
            (requestCode, result) -> {
                recompute();
                PermissionCallback cont = permissionContinuation;
                permissionContinuation = null;
                if (cont != null) cont.onResult(result == PackageManager.PERMISSION_GRANTED);
            };

    private final Shizuku.OnBinderReceivedListener binderReceivedListener = this::recompute;
    private final Shizuku.OnBinderDeadListener binderDeadListener = this::recompute;

    public ShizukuHealth(Context context) {
        this.app = context.getApplicationContext();
        this.args = new Shizuku.UserServiceArgs(
                new ComponentName(app, VirtualMicRoute.class))
                .processNameSuffix("virtual_mic")
                .daemon(false)
                .version(VirtualMicRoute.USER_SERVICE_VERSION);
    }

    public void setListener(HealthListener listener) {
        this.listener = listener;
    }

    public Health current() {
        return health;
    }

    /** Route liée courante, ou null si non BOUND. */
    public IVirtualMicRoute boundRoute() {
        return health == Health.BOUND ? boundRoute : null;
    }

    public void attach() {
        Shizuku.addRequestPermissionResultListener(permissionListener);
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
        Shizuku.addBinderDeadListener(binderDeadListener);
        recompute();
    }

    public void detach() {
        Shizuku.removeRequestPermissionResultListener(permissionListener);
        Shizuku.removeBinderReceivedListener(binderReceivedListener);
        Shizuku.removeBinderDeadListener(binderDeadListener);
    }

    private void setHealth(Health next) {
        if (health == next) return;
        Log.i(TAG, "Shizuku health " + health + " → " + next);
        health = next;
        HealthListener l = listener;
        if (l != null) main.post(() -> l.onHealthChanged(next));
    }

    /**
     * Re-dérive l'état depuis Shizuku/liaison. Idempotent ; appelable
     * souvent. Port direct de ShizukuClient.recompute() (l.95-128).
     */
    public void recompute() {
        Health current = health;
        // Un état BOUND n'est fiable que tant que le binder Shizuku répond.
        // Quand le téléphone tue le débogage sans fil, le serveur meurt sans
        // toujours délivrer onServiceDisconnected : garder BOUND afficherait
        // « associé » pour un service mort (bug Androcord 1.0.7).
        if (current == Health.BOUND) {
            if (pingBinder()) return;
            Log.w(TAG, "Bound but binder dead — dropping stale binding");
            runCatching(() -> { Shizuku.unbindUserService(args, conn, false); });
            boundRoute = null;
            setHealth(isShizukuInstalled() ? Health.NOT_RUNNING : Health.NOT_INSTALLED);
            return;
        }

        Health next;
        if (!pingBinder()) {
            // pingBinder() ne distingue pas « non installé » de « non
            // démarré » : on sonde PackageManager pour trancher.
            next = isShizukuInstalled() ? Health.NOT_RUNNING : Health.NOT_INSTALLED;
        } else if (isPreV11()) {
            next = Health.NOT_RUNNING;
        } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            next = Health.NO_PERMISSION;
        } else {
            runCatching(() -> { Shizuku.bindUserService(args, conn); });
            return; // onServiceConnected tranchera (BOUND ou STALE).
        }
        setHealth(next);
    }

    /**
     * Vérifie qu'un service BOUND répond encore par AIDL. À appeler quand
     * l'écran Réglages reprend (RESUMED). Port de verifyHealth() (l.130-142).
     */
    public void verifyHealth() {
        if (health != Health.BOUND) return;
        IVirtualMicRoute svc = boundRoute;
        if (svc == null) { recompute(); return; }
        boolean ok = runCatching(() -> { svc.isTargetRecording(); return true; });
        if (!ok) {
            Log.w(TAG, "verifyHealth ping failed — dropping stale daemon");
            runCatching(() -> { Shizuku.unbindUserService(args, conn, true); });
            boundRoute = null;
            setHealth(Health.UNHEALTHY);
            recompute();
        }
    }

    /**
     * Test utilisateur : re-dérive l'état réel, redemande la permission
     * Shizuku si elle manque, et relie un service frais quand la liaison
     * précédente est un zombie. Retourne une ligne FR pour l'UI.
     * Port de ShizukuClient.testAndRepair() (l.149-187).
     */
    public void testAndRepair(RepairCallback callback) {
        new Thread(() -> {
            String result;
            if (!pingBinder()) {
                setHealth(isShizukuInstalled() ? Health.NOT_RUNNING : Health.NOT_INSTALLED);
                result = isShizukuInstalled()
                        ? "Shizuku n’est pas démarré. Démarrez-le (débogage sans fil), puis retestez."
                        : "Shizuku n’est pas installé sur ce téléphone.";
                postResult(callback, result);
                return;
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                boolean granted = requestPermissionBlocking();
                recompute();
                result = granted
                        ? "Permission Shizuku accordée. Service en cours de liaison…"
                        : "Permission Shizuku refusée. Réessayez et acceptez la demande.";
                postResult(callback, result);
                return;
            }
            boolean alive = health == Health.BOUND && boundRoute != null
                    && runCatching(() -> { boundRoute.isTargetRecording(); return true; });
            if (alive) {
                postResult(callback, "Shizuku OK : permission accordée et service joignable.");
                return;
            }
            // Permission accordée mais service muet : liaison périmée
            // (serveur redémarré depuis). On jette et on relie.
            Log.w(TAG, "testAndRepair: stale binding, rebinding");
            runCatching(() -> { Shizuku.unbindUserService(args, conn, true); });
            boundRoute = null;
            setHealth(Health.IDLE);
            runCatching(() -> { Shizuku.bindUserService(args, conn); });
            long deadline = System.currentTimeMillis() + REBIND_WAIT_MS;
            while (System.currentTimeMillis() < deadline) {
                if (health == Health.BOUND) {
                    postResult(callback, "Shizuku réassocié : service joignable.");
                    return;
                }
                try { Thread.sleep(200); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            recompute();
            postResult(callback,
                    "Shizuku est autorisé mais le service ne répond pas encore. Réessayez dans quelques secondes.");
        }, "voicemaude-shizuku-test").start();
    }

    /** Demande la permission Shizuku (callback, pas de blocage). */
    public void requestPermission(PermissionCallback callback) {
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            callback.onResult(true);
            return;
        }
        permissionContinuation = callback;
        Shizuku.requestPermission(PERMISSION_REQUEST_CODE);
    }

    private boolean requestPermissionBlocking() {
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return true;
        final boolean[] result = new boolean[1];
        final boolean[] done = new boolean[1];
        final Object lock = new Object();
        requestPermission(granted -> {
            synchronized (lock) {
                result[0] = granted;
                done[0] = true;
                lock.notifyAll();
            }
        });
        synchronized (lock) {
            long deadline = System.currentTimeMillis() + 60_000;
            while (!done[0] && System.currentTimeMillis() < deadline) {
                try { lock.wait(deadline - System.currentTimeMillis()); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
            }
        }
        return result[0];
    }

    /**
     * Abandonne notre liaison. À appeler en fin de session : l'état laissé
     * derrière doit décrire la réalité, pas une panne imaginaire.
     * Port de ShizukuClient.unbind() (l.211-219) : un unbind volontaire ne
     * dit rien de Shizuku, on retombe sur IDLE quand rien n'est cassé.
     */
    public void unbind(boolean remove) {
        runCatching(() -> { Shizuku.unbindUserService(args, conn, remove); });
        boundRoute = null;
        Health next;
        if (!pingBinder()) {
            next = isShizukuInstalled() ? Health.NOT_RUNNING : Health.NOT_INSTALLED;
        } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            next = Health.NO_PERMISSION;
        } else {
            next = Health.IDLE;
        }
        setHealth(next);
    }

    public void refresh() {
        recompute();
    }

    // ── Primitives (mêmes noms que l'amont / Androcord) ────────────────────

    /** Vrai si le binder Shizuku répond (jamais d'exception propagée). */
    public static boolean pingBinder() {
        try { return Shizuku.pingBinder(); }
        catch (RuntimeException disconnected) { return false; }
    }

    @SuppressWarnings("deprecation")
    private static boolean isPreV11() {
        try { return Shizuku.isPreV11(); }
        catch (RuntimeException disconnected) { return true; }
    }

    /**
     * Sonde PackageManager pour distinguer NOT_INSTALLED de NOT_RUNNING.
     * Le manifeste doit déclarer <queries> pour moe.shizuku.privileged.api
     * sinon Android 11+ répond NameNotFoundException même si installé
     * (Androcord ShizukuClient.kt l.230-233).
     */
    private boolean isShizukuInstalled() {
        try {
            app.getPackageManager().getPackageInfo(SHIZUKU_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException absent) {
            return false;
        }
    }

    // ── Petits utilitaires ──────────────────────────────────────────────────

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static void runCatching(ThrowingRunnable action) {
        try { action.run(); } catch (Exception ignored) {}
    }

    private static boolean runCatching(ThrowingBoolean action) {
        try { return action.run(); } catch (Exception ignored) { return false; }
    }

    private interface ThrowingBoolean {
        boolean run() throws Exception;
    }

    private void postResult(RepairCallback callback, String message) {
        main.post(() -> callback.onResult(message));
    }
}
