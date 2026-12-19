// VoiceMaude — adaptateur entre l'UI Compose et le moteur Java amont.
// ATTENTION PACKAGE : ce fichier déclare volontairement le package racine
// com.joynix28.voicemaude — le même que ConversionService / VirtualMicControls /
// VoiceMaudeAccessibilityService — car leurs membres sont package-private
// Java et ne sont accessibles qu'à ce package (Kotlin respecte cette
// visibilité). L'UI (com.joynix28.voicemaude.ui.*) ne voit que VoiceEngine.
// Logique reprise telle quelle de MainActivity.java (amont) : mêmes codes de
// requête, mêmes séquences arm/stop, même attente de 8 s avant arm.

package com.joynix28.voicemaude

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.joynix28.voicemaude.ui.engine.CustomParam
import com.joynix28.voicemaude.ui.engine.EngineSnapshot
import com.joynix28.voicemaude.ui.engine.InputDevice
import com.joynix28.voicemaude.ui.engine.LocalStartResult
import com.joynix28.voicemaude.ui.engine.ShizukuState
import com.joynix28.voicemaude.ui.engine.VirtualMicState
import com.joynix28.voicemaude.ui.engine.VoiceEngine
import com.joynix28.voicemaude.ui.engine.VoiceSettings
import rikka.shizuku.Shizuku

class EngineAdapter : VoiceEngine {

    companion object {
        // Codes repris de MainActivity.java (Shizuku attend ces codes classiques).
        const val MIC_PERMISSION = 1
        const val VIRTUAL_PERMISSIONS = 2
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    // Graves/aigus : appliqués en direct par AudioEq dans ConversionService,
    // après la conversion (biquad shelves 220 Hz / 4,2 kHz). Tempo et formant
    // ne sont pas encore câblés et ne sont plus affichés dans l'UI.
    override fun supportedCustomParams(): Set<CustomParam> =
        setOf(CustomParam.BASS, CustomParam.TREBLE)

    private fun prefs(context: Context) =
        context.getSharedPreferences(VoiceSettings.PREFS_NAME, Context.MODE_PRIVATE)

    private fun hasMicPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasNotifPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    // ─── Cycle de vie ────────────────────────────────────────────────────

    override fun preload(context: Context) {
        ConversionService.preload(context.applicationContext)
    }

    override fun showVirtualControls(context: Context) {
        VirtualMicControls.show(context, null)
        if (prefs(context).getBoolean(VoiceSettings.KEY_FLOATING_BUTTON, false) &&
            FloatingButtonService.canShowOverlay(context)
        ) {
            FloatingButtonService.start(context)
        }
    }

    override fun setFloatingButton(context: Context, enabled: Boolean): Boolean {
        val prefs = prefs(context)
        if (!enabled) {
            prefs.edit().putBoolean(VoiceSettings.KEY_FLOATING_BUTTON, false).apply()
            FloatingButtonService.stop(context)
            return true
        }
        if (!FloatingButtonService.canShowOverlay(context)) {
            // La permission est un geste système : on l'ouvre et on ne
            // prétend pas que le bouton est actif.
            FloatingButtonService.openOverlaySettings(context)
            return false
        }
        prefs.edit().putBoolean(VoiceSettings.KEY_FLOATING_BUTTON, true).apply()
        FloatingButtonService.start(context)
        return true
    }

    override fun snapshot(context: Context): EngineSnapshot {
        val virtualState = when {
            VirtualMicControls.active() -> VirtualMicState.ACTIVE
            VirtualMicControls.prepared() -> VirtualMicState.PREPARED
            VirtualMicControls.arming() -> VirtualMicState.ARMING
            else -> VirtualMicState.OFF
        }
        val settings = prefs(context)
        return EngineSnapshot(
            status = ConversionService.status,
            engineStatus = ConversionService.engineStatus,
            localActive = ConversionService.active,
            virtualState = virtualState,
            inputWave = ConversionService.inputWave.copyOf(),
            outputWave = ConversionService.outputWave.copyOf(),
            inputLevel = ConversionService.inputLevel,
            outputLevel = ConversionService.outputLevel,
            monitorEnabled = settings.getBoolean(VoiceSettings.KEY_MONITOR, false),
            monitorAvailable = VirtualMicControls.active(),
            virtualReady = virtualReady(context),
            shizuku = shizukuState(context),
        )
    }

    private fun virtualReady(context: Context): Boolean =
        prefs(context).getBoolean(VoiceSettings.KEY_VIRTUAL_NOTICE, false) &&
            VirtualMicControls.shizukuReady()

    // ─── Actions principales (MainActivity.java) ─────────────────────────

    override fun primaryVirtualAction(context: Context): List<String> {
        if (VirtualMicControls.hasRoute()) {
            VirtualMicControls.finish(context, null, true)
            return emptyList()
        }
        if (virtualReady(context)) {
            if (ConversionService.active) {
                // Arrêter d'abord l'écoute locale, puis armer (attente max 8 s).
                ConversionService.status = "Passage au micro virtuel…"
                context.startService(
                    Intent(context, ConversionService::class.java)
                        .setAction(ConversionService.STOP),
                )
                val deadline = android.os.SystemClock.uptimeMillis() + 8000
                val wait = object : Runnable {
                    override fun run() {
                        if (!ConversionService.active) VirtualMicControls.arm(context)
                        else if (android.os.SystemClock.uptimeMillis() < deadline) {
                            mainHandler.postDelayed(this, 100)
                        } else ConversionService.status = "La conversion tourne encore, réessaie."
                    }
                }
                mainHandler.postDelayed(wait, 100)
            } else {
                VirtualMicControls.arm(context)
            }
            return emptyList()
        }
        return enableVirtualNotice(context)
    }

    /** Active la notice et retourne les permissions runtime manquantes. */
    private fun enableVirtualNotice(context: Context): List<String> {
        prefs(context).edit().putBoolean(VoiceSettings.KEY_VIRTUAL_NOTICE, true).apply()
        val missing = mutableListOf<String>()
        if (!hasMicPermission(context)) missing += Manifest.permission.RECORD_AUDIO
        if (!hasNotifPermission(context)) missing += Manifest.permission.POST_NOTIFICATIONS
        if (missing.isEmpty()) connectShizuku(context)
        return missing
    }

    private fun connectShizuku(context: Context) {
        if (!VirtualMicControls.shizukuConnected()) {
            ConversionService.status = "Démarre Shizuku, puis réactive le micro virtuel."
        } else if (!VirtualMicControls.shizukuReady()) {
            if (!VirtualMicControls.requestShizukuPermission(VIRTUAL_PERMISSIONS)) {
                ConversionService.status = "Shizuku est déconnecté. Reconnecte-le."
            }
        } else {
            ConversionService.status = "Les contrôles sont dans les notifications."
        }
        VirtualMicControls.show(context, null)
    }

    override fun startLocalConversion(context: Context): LocalStartResult {
        if (!hasMicPermission(context)) return LocalStartResult.NEEDS_MIC_PERMISSION
        if (VirtualMicControls.arming() || VirtualMicControls.prepared()) {
            return LocalStartResult.BLOCKED_BY_VIRTUAL
        }
        if (ConversionService.active) return LocalStartResult.STARTED
        launchService(context)
        return LocalStartResult.STARTED
    }

    override fun stopLocalConversion(context: Context) {
        context.startService(
            Intent(context, ConversionService::class.java).setAction(ConversionService.STOP),
        )
    }

    override fun stopVirtualMic(context: Context) {
        VirtualMicControls.finish(context, null, true)
    }

    override fun toggleMonitor(context: Context): Boolean {
        if (!VirtualMicControls.active()) return false
        val settings = prefs(context)
        val checked = !settings.getBoolean(VoiceSettings.KEY_MONITOR, false)
        settings.edit().putBoolean(VoiceSettings.KEY_MONITOR, checked).apply()
        return checked
    }

    // ─── Permissions ─────────────────────────────────────────────────────

    override fun requestShizukuPermission(requestCode: Int): Boolean =
        VirtualMicControls.requestShizukuPermission(requestCode)

    override fun onRequestPermissionsResult(
        activity: Activity,
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ): Boolean {
        when (requestCode) {
            VIRTUAL_PERMISSIONS -> {
                connectShizuku(activity)
                return true
            }
            MIC_PERMISSION -> {
                if (hasMicPermission(activity)) launchService(activity)
                else ConversionService.status = "Accès au micro refusé."
                return true
            }
        }
        return false
    }

    private fun launchService(context: Context) {
        if (VirtualMicControls.prepared()) VirtualMicControls.begin(context)
        else if (!VirtualMicControls.arming()) {
            context.startForegroundService(Intent(context, ConversionService::class.java))
        }
    }

    // ─── État Shizuku / système ──────────────────────────────────────────

    override fun shizukuState(context: Context): ShizukuState {
        val installed = try {
            context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) != null
        } catch (_: Exception) {
            false
        }
        if (!installed) return ShizukuState.NOT_INSTALLED
        return try {
            if (!Shizuku.pingBinder()) return ShizukuState.NOT_RUNNING
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuState.READY
            } else {
                ShizukuState.NO_PERMISSION
            }
        } catch (_: RuntimeException) {
            ShizukuState.NOT_RUNNING
        }
    }

    override fun inputDevices(context: Context): List<InputDevice> {
        val audio = context.getSystemService(AudioManager::class.java) ?: return emptyList()
        val names = mutableListOf<String>()
        val ids = mutableListOf<Int>()
        val distinctNames = HashSet<String>()
        for (device in audio.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
            val name = device.productName.toString()
            distinctNames.add(name)
            names += "$name (id ${device.id})"
            ids += device.id
        }
        // Comme l'amont : un seul nom distinct = pas de vrai choix à proposer.
        if (distinctNames.size <= 1) return emptyList()
        val result = mutableListOf(InputDevice(-1, "Automatique"))
        for (i in names.indices) result += InputDevice(ids[i], names[i])
        return result
    }

    override fun outputDevices(context: Context): List<InputDevice> {
        val audio = context.getSystemService(AudioManager::class.java) ?: return emptyList()
        val result = mutableListOf(InputDevice(-1, "Automatique"))
        for (device in audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            result += InputDevice(device.id, "${device.productName} (id ${device.id})")
        }
        return if (result.size <= 2) emptyList() else result
    }

    override fun isAccessibilityEnabled(context: Context): Boolean =
        VoiceMaudeAccessibilityService.available()

    override fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return false
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    override fun canDrawOverlays(context: Context): Boolean =
        Settings.canDrawOverlays(context)

    override fun isXiaomiDevice(): Boolean =
        Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)

    // ─── Deep links ──────────────────────────────────────────────────────

    override fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    override fun openAccessibilitySettings(context: Context) {
        // Reprend VirtualMicControls.openAccessibilitySettings (amont).
        val intent = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: RuntimeException) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: RuntimeException) {
                // L'UI affiche alors le chemin manuel (Guide).
            }
        }
    }

    override fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: RuntimeException) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    override fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    override fun openShizukuApp(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launch != null) {
            runCatching { context.startActivity(launch) }
        } else {
            val store = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=$SHIZUKU_PACKAGE"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(store) }
        }
    }
}
