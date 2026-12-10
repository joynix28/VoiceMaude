// SPDX-License-Identifier: MIT
// VoiceMaude — bouton flottant (overlay) + promotion FGS.
// Deux rôles :
//   1. Bouton flottant déplaçable (SYSTEM_ALERT_WINDOW) : toucher pour
//      armer / couper le micro virtuel sans rouvrir l'app. Le service
//      tourne en foreground avec la notification persistante
//      (NotificationHelper).
//   2. promoteBriefly() : port d'OverlayTrick.kt (Androcord) — un overlay
//      invisible 1×1 px pendant ~3 s promeut le processus en foreground,
//      ce qui autorise startForegroundService() depuis un BroadcastReceiver
//      sous Android 14+ (utilisé par CallMode quand la cible commence à
//      enregistrer). Sans cette promotion, le démarrage serait refusé.
//
// Permission : Settings.canDrawOverlays() ; sans elle, on ouvre le réglage
// système et le service s'arrête (on ne démarre jamais sans overlay).

package com.joynix28.voicemaude;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.Toast;

public final class FloatingButtonService extends Service {
    private static final String TAG = "VoiceMaudeFloat";
    private static final long PROMOTE_LIFETIME_MS = 3000;
    private static final long STATE_POLL_MS = 1000;

    private WindowManager windows;
    private View buttonView;
    private WindowManager.LayoutParams buttonParams;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable statePoller = new Runnable() {
        @Override public void run() {
            refreshButton();
            main.postDelayed(this, STATE_POLL_MS);
        }
    };

    /** Démarre le bouton flottant (rien si l'overlay n'est pas autorisé). */
    public static void start(Context context) {
        Context app = context.getApplicationContext();
        if (!canShowOverlay(app)) {
            openOverlaySettings(app);
            return;
        }
        app.startForegroundService(new Intent(app, FloatingButtonService.class));
    }

    public static void stop(Context context) {
        context.getApplicationContext()
                .stopService(new Intent(context, FloatingButtonService.class));
    }

    /** Vrai si SYSTEM_ALERT_WINDOW est accordé. */
    public static boolean canShowOverlay(Context context) {
        return Settings.canDrawOverlays(context);
    }

    public static void openOverlaySettings(Context context) {
        Intent settings = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                .setData(android.net.Uri.parse("package:" + context.getPackageName()))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(settings);
        } catch (RuntimeException failure) {
            Log.w(TAG, "Cannot open overlay settings", failure);
        }
    }

    /**
     * Promotion FGS-depuis-background (port d'OverlayTrick.briefly(),
     * Androcord OverlayTrick.kt l.46-72) : ajoute un overlay invisible
     * 1×1 px, ce qui promeut le processus en foreground le temps de
     * démarrer légalement un service foreground. Retiré après ~3 s.
     * L'appelant DOIT vérifier canShowOverlay() avant — sinon l'appel
     * échoue silencieusement et le FGS sera refusé.
     */
    public static void promoteBriefly(Context context) {
        if (!canShowOverlay(context)) {
            throw new IllegalStateException("promoteBriefly called without overlay permission");
        }
        Context app = context.getApplicationContext();
        WindowManager wm = app.getSystemService(WindowManager.class);
        if (wm == null) return;
        View view = new View(app);
        view.setBackgroundColor(Color.argb(1, 0, 0, 0)); // alpha=1 → essentiellement invisible
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 0;
        lp.y = 0;
        try {
            wm.addView(view, lp);
        } catch (Exception failure) {
            Log.e(TAG, "promoteBriefly addView failed: " + failure.getMessage());
            return;
        }
        Log.i(TAG, "added invisible 1×1 overlay (FGS bypass)");
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try { wm.removeView(view); } catch (Exception ignored) {}
            Log.i(TAG, "removed promotion overlay");
        }, PROMOTE_LIFETIME_MS);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (!canShowOverlay(this)) {
            Log.w(TAG, "Overlay permission missing — stopping");
            openOverlaySettings(this);
            stopSelf();
            return;
        }
        startForeground(NotificationHelper.NOTICE,
                buildForegroundNotification());
        windows = getSystemService(WindowManager.class);
        ImageView button = new ImageView(this);
        button.setImageResource(R.drawable.voicemaude_float_mic_off);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.setPadding(dp(14), dp(14), dp(14), dp(14));
        button.setBackground(circle(Color.parseColor("#FFFDF3EA"), Color.parseColor("#FF8C4A2F")));
        button.setContentDescription("VoiceMaude, activer ou couper le micro virtuel");
        button.setOnClickListener(v -> toggleRoute());
        button.setOnLongClickListener(v -> {
            disableFloatingButton();
            return true;
        });
        buttonView = button;
        int size = dp(56);
        buttonParams = new WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        buttonParams.gravity = Gravity.TOP | Gravity.START;
        buttonParams.x = 100;
        buttonParams.y = 400;
        buttonView.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float touchX, touchY;
            private boolean moved;

            @Override public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = buttonParams.x;
                        startY = buttonParams.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        int dx = (int) (event.getRawX() - touchX);
                        int dy = (int) (event.getRawY() - touchY);
                        if (Math.abs(dx) > 8 || Math.abs(dy) > 8) moved = true;
                        buttonParams.x = startX + dx;
                        buttonParams.y = startY + dy;
                        windows.updateViewLayout(buttonView, buttonParams);
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        // Toucher sans déplacer = clic. Appui long = retirer
                        // complètement le bouton flottant.
                        if (moved) return true;
                        if (event.getEventTime() - event.getDownTime() >= 600) {
                            disableFloatingButton();
                        } else {
                            v.performClick();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        try {
            windows.addView(buttonView, buttonParams);
        } catch (Exception failure) {
            Log.e(TAG, "addView failed", failure);
            stopSelf();
            return;
        }
        main.post(statePoller);
    }

    private android.app.Notification buildForegroundNotification() {
        // La notification persistante est la propriété de NotificationHelper ;
        // on en construit ici une copie minimale pour le startForeground
        // immédiat, NotificationHelper.show() la remplacera (même ID 1).
        android.app.NotificationManager notifications =
                getSystemService(android.app.NotificationManager.class);
        android.app.NotificationChannel quiet = new android.app.NotificationChannel(
                NotificationHelper.CHANNEL, "Silent voice conversion",
                android.app.NotificationManager.IMPORTANCE_MIN);
        quiet.setSound(null, null);
        quiet.enableVibration(false);
        quiet.setShowBadge(false);
        notifications.createNotificationChannel(quiet);
        return new android.app.Notification.Builder(this, NotificationHelper.CHANNEL)
                .setSmallIcon(R.drawable.voracle_notification)
                .setContentTitle("VoiceMaude, micro virtuel")
                .setContentText("Bouton flottant actif")
                .setOngoing(true)
                .build();
    }

    private void toggleRoute() {
        if (VirtualMicControls.hasRoute()) {
            VirtualMicControls.finish(this, null, true);
        } else {
            VirtualMicControls.arm(this);
        }
        refreshButton();
    }

    private void refreshButton() {
        if (!(buttonView instanceof ImageView)) return;
        ImageView button = (ImageView) buttonView;
        boolean active = VirtualMicControls.active();
        boolean busy = VirtualMicControls.prepared() || VirtualMicControls.arming();
        button.setImageResource(active
                ? R.drawable.voicemaude_float_mic_on
                : R.drawable.voicemaude_float_mic_off);
        if (active) {
            button.setBackground(circle(Color.parseColor("#FF8C4A2F"),
                    Color.parseColor("#FFFFDBCB")));
        } else if (busy) {
            button.setBackground(circle(Color.parseColor("#FF5C6134"),
                    Color.parseColor("#FFE2E7A5")));
        } else {
            button.setBackground(circle(Color.parseColor("#FFFDF3EA"),
                    Color.parseColor("#FF8C4A2F")));
        }
        button.setAlpha(active ? 1f : 0.96f);
    }

    /** Appui long : enlève le bouton et désactive le réglage. */
    private void disableFloatingButton() {
        getSharedPreferences(ConversionService.PREFERENCES, MODE_PRIVATE)
                .edit().putBoolean("floatingButton", false).apply();
        Toast.makeText(this, "Bouton flottant désactivé", Toast.LENGTH_SHORT).show();
        stopSelf();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable circle(int fill, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(fill);
        shape.setStroke(dp(2), stroke);
        return shape;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        main.removeCallbacks(statePoller);
        if (buttonView != null && windows != null) {
            try { windows.removeView(buttonView); } catch (Exception ignored) {}
        }
        buttonView = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
