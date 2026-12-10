// VoiceMaude — onboarding guidé (premier lancement).
// Propriétaire : agent Android UI. Modèle : Androcord OnboardingScreen.kt.
// Étapes avec vérification en direct (re-lecture à chaque RESUMED, car les
// réglages batterie / overlay / accessibilité n'ont pas de broadcast).
// « Continuer » exige les essentiels : micro + Shizuku prêt + accessibilité
// (+ « Paramètres restreints » confirmés manuellement sur Xiaomi — cet état
// n'est pas lisible par API publique). Batterie et overlay sont recommandés,
// pas bloquants.

package com.joynix28.voicemaude.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.joynix28.voicemaude.EngineAdapter
import com.joynix28.voicemaude.R
import com.joynix28.voicemaude.ui.components.StepCard
import com.joynix28.voicemaude.ui.engine.ShizukuState
import com.joynix28.voicemaude.ui.engine.VoiceEngine
import com.joynix28.voicemaude.ui.engine.VoiceSettings

@Composable
fun OnboardingScreen(
    engine: VoiceEngine,
    settings: VoiceSettings,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val isXiaomi = engine.isXiaomiDevice()
    val showsNotifStep = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    var micGranted by remember { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(false) }
    var shizukuState by remember { mutableStateOf(ShizukuState.NOT_INSTALLED) }
    var accessibilityEnabled by remember { mutableStateOf(false) }
    var batteryExempt by remember { mutableStateOf(false) }
    var overlayGranted by remember { mutableStateOf(false) }
    // Les « Paramètres restreints » ne sont pas lisibles par API : confirmation manuelle.
    var restrictedDone by remember { mutableStateOf(false) }

    fun refresh() {
        micGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        notifGranted = !showsNotifStep || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        shizukuState = engine.shizukuState(context)
        accessibilityEnabled = engine.isAccessibilityEnabled(context)
        batteryExempt = engine.isIgnoringBatteryOptimizations(context)
        overlayGranted = engine.canDrawOverlays(context)
    }

    // Re-lecture à chaque retour sur l'écran (les pages Réglages sont des
    // Activity séparées : on repasse toujours par RESUMED en revenant).
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.currentStateFlow.collect {
            if (it.isAtLeast(Lifecycle.State.RESUMED)) refresh()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { refresh() }

    val runtimePermissions = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (showsNotifStep) add(Manifest.permission.POST_NOTIFICATIONS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

    val shizukuInstalled = shizukuState != ShizukuState.NOT_INSTALLED
    val shizukuRunning = shizukuState == ShizukuState.NO_PERMISSION ||
        shizukuState == ShizukuState.READY
    val shizukuPermitted = shizukuState == ShizukuState.READY

    val readyToContinue = micGranted && shizukuPermitted && accessibilityEnabled &&
        (!isXiaomi || restrictedDone)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.displaySmall,
        )
        Text(
            text = stringResource(R.string.onboarding_subtitle),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))

        var stepIdx = 1
        StepCard(
            index = stepIdx++,
            icon = Icons.Outlined.LockOpen,
            title = stringResource(R.string.onboarding_step_mic),
            desc = stringResource(R.string.onboarding_step_mic_desc),
            done = micGranted,
            action = if (!micGranted) {
                { permissionLauncher.launch(runtimePermissions.toTypedArray()) }
            } else null,
            actionLabel = stringResource(R.string.onboarding_allow),
        )
        Spacer(Modifier.height(12.dp))
        if (showsNotifStep) {
            StepCard(
                index = stepIdx++,
                icon = Icons.Outlined.Bolt,
                title = stringResource(R.string.onboarding_step_notif),
                desc = stringResource(R.string.onboarding_step_notif_desc),
                done = notifGranted,
                action = if (!notifGranted) {
                    { permissionLauncher.launch(runtimePermissions.toTypedArray()) }
                } else null,
                actionLabel = stringResource(R.string.onboarding_allow),
            )
            Spacer(Modifier.height(12.dp))
        }
        StepCard(
            index = stepIdx++,
            icon = Icons.Outlined.Download,
            title = stringResource(R.string.onboarding_step_shizuku_install),
            desc = stringResource(R.string.onboarding_step_shizuku_install_desc),
            done = shizukuInstalled,
            action = if (!shizukuInstalled) {
                { engine.openShizukuApp(context) }
            } else null,
            actionLabel = stringResource(R.string.onboarding_open_shizuku),
        )
        Spacer(Modifier.height(12.dp))
        StepCard(
            index = stepIdx++,
            icon = Icons.Outlined.Bolt,
            title = stringResource(R.string.onboarding_step_shizuku_start),
            desc = stringResource(R.string.onboarding_step_shizuku_start_desc),
            done = shizukuRunning,
            action = if (shizukuInstalled && !shizukuRunning) {
                { engine.openShizukuApp(context) }
            } else null,
            actionLabel = stringResource(R.string.onboarding_open_shizuku),
        )
        Spacer(Modifier.height(12.dp))
        StepCard(
            index = stepIdx++,
            icon = Icons.Outlined.Verified,
            title = stringResource(R.string.onboarding_step_shizuku_grant),
            desc = stringResource(R.string.onboarding_step_shizuku_grant_desc),
            done = shizukuPermitted,
            action = if (shizukuRunning && !shizukuPermitted) {
                { engine.requestShizukuPermission(EngineAdapter.VIRTUAL_PERMISSIONS) }
            } else null,
            actionLabel = stringResource(R.string.onboarding_step_shizuku_grant),
        )
        Spacer(Modifier.height(12.dp))
        if (isXiaomi) {
            StepCard(
                index = stepIdx++,
                icon = Icons.Outlined.Shield,
                title = stringResource(R.string.onboarding_step_restricted),
                desc = stringResource(R.string.onboarding_step_restricted_desc),
                done = restrictedDone,
                action = if (!restrictedDone) {
                    { engine.openAppDetailsSettings(context) }
                } else null,
                actionLabel = stringResource(R.string.onboarding_open),
            )
            // Non détectable par API : l'utilisatrice confirme manuellement
            // après avoir autorisé l'option dans les paramètres.
            if (!restrictedDone) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { restrictedDone = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.onboarding_step_restricted_confirm)) }
            }
            Spacer(Modifier.height(12.dp))
        }
        StepCard(
            index = stepIdx++,
            icon = Icons.Outlined.CheckCircle,
            title = stringResource(R.string.onboarding_step_accessibility),
            desc = stringResource(R.string.onboarding_step_accessibility_desc),
            done = accessibilityEnabled,
            action = if (!accessibilityEnabled) {
                { engine.openAccessibilitySettings(context) }
            } else null,
            actionLabel = stringResource(R.string.onboarding_open),
        )
        Spacer(Modifier.height(12.dp))
        StepCard(
            index = stepIdx++,
            icon = Icons.Outlined.BatteryFull,
            title = stringResource(R.string.onboarding_step_battery),
            desc = stringResource(R.string.onboarding_step_battery_desc),
            done = batteryExempt,
            action = if (!batteryExempt) {
                { engine.openBatteryOptimizationSettings(context) }
            } else null,
            actionLabel = stringResource(R.string.onboarding_open),
        )
        Spacer(Modifier.height(12.dp))
        StepCard(
            index = stepIdx++,
            icon = Icons.Outlined.Layers,
            title = stringResource(R.string.onboarding_step_overlay),
            desc = stringResource(R.string.onboarding_step_overlay_desc),
            done = overlayGranted,
            action = if (!overlayGranted) {
                { engine.openOverlaySettings(context) }
            } else null,
            actionLabel = stringResource(R.string.onboarding_open),
        )

        Spacer(Modifier.height(24.dp))
        OutlinedButton(
            onClick = { refresh() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.onboarding_check_status))
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onDone,
            enabled = readyToContinue,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.onboarding_continue)) }
        Spacer(Modifier.height(16.dp))
    }
}
