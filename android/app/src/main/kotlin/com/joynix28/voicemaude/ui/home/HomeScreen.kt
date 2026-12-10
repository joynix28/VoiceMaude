// VoiceMaude — écran Accueil.
// Propriétaire : agent Android UI.
// Reprend MainActivity.java : carte héros (état + waveform), pitch stepper,
// gains, RNNoise, bouton principal Armer/Convertir/Arrêter, sélecteur de
// micro physique. Tous les réglages passent par le profil de la voix
// sélectionnée (VoiceProfileStore) : changer de voix recharge son profil.

package com.joynix28.voicemaude.ui.home

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joynix28.voicemaude.R
import com.joynix28.voicemaude.ui.components.ApplyMode
import com.joynix28.voicemaude.ui.components.SectionTitle
import com.joynix28.voicemaude.ui.components.SettingSlider
import com.joynix28.voicemaude.ui.components.WaveformView
import com.joynix28.voicemaude.ui.engine.EngineSnapshot
import com.joynix28.voicemaude.ui.engine.LocalStartResult
import com.joynix28.voicemaude.ui.engine.VirtualMicState
import com.joynix28.voicemaude.ui.engine.VoiceCatalogProvider
import com.joynix28.voicemaude.ui.engine.VoiceEngine
import com.joynix28.voicemaude.ui.engine.VoiceProfileStore
import com.joynix28.voicemaude.ui.engine.VoiceSettings

private enum class PendingAction { NONE, ARM, LOCAL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    snapshot: EngineSnapshot,
    engine: VoiceEngine,
    settings: VoiceSettings,
    profileStore: VoiceProfileStore,
    catalog: VoiceCatalogProvider,
    onNavigateToVoices: () -> Unit,
    onNavigateToGuide: () -> Unit,
) {
    val context = LocalContext.current
    val settingsSnapshot by settings.snapshot.collectAsStateWithLifecycle()
    val profile by profileStore.currentProfile.collectAsStateWithLifecycle()
    var pendingAction by remember { mutableStateOf(PendingAction.NONE) }
    var message by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        val allGranted = granted.values.all { it }
        if (!allGranted) {
            message = "Permission microphone refusée"
            pendingAction = PendingAction.NONE
            return@rememberLauncherForActivityResult
        }
        when (pendingAction) {
            PendingAction.ARM -> engine.primaryVirtualAction(context)
            PendingAction.LOCAL -> startLocal(engine, context) { message = it }
            PendingAction.NONE -> Unit
        }
        pendingAction = PendingAction.NONE
    }

    // Nom affiché : cherché par id de PROFIL (un custom a son propre nom),
    // repli sur la voix moteur (source) si le profil n'existe plus.
    val currentVoiceName = remember(settingsSnapshot.profileId, settingsSnapshot.voiceId) {
        val voices = catalog.listVoices(context)
        voices.find { it.id == settingsSnapshot.profileId }?.displayName
            ?: voices.find { it.id == settingsSnapshot.voiceId }?.displayName
            ?: settingsSnapshot.voiceId
    }

    val stateLabel = when {
        snapshot.virtualState == VirtualMicState.ACTIVE ->
            stringResource(R.string.state_virtual_active)
        snapshot.virtualState == VirtualMicState.ARMING ->
            stringResource(R.string.state_virtual_arming)
        snapshot.virtualState == VirtualMicState.PREPARED ->
            stringResource(R.string.state_virtual_prepared)
        snapshot.localActive -> stringResource(R.string.state_local)
        else -> stringResource(R.string.state_stopped)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.home_subtitle),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        // ─── Carte héros : état + waveform + monitoring + pitch ──────────
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Pitch stepper (profil de voix, en direct).
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                profile?.let {
                                    profileStore.setPitch(it.pitch - 1, settings)
                                }
                            },
                            enabled = profile != null,
                        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
                        Text(
                            text = "${profile?.pitch ?: settingsSnapshot.pitch} ${stringResource(R.string.home_pitch_unit)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        TextButton(
                            onClick = {
                                profile?.let {
                                    profileStore.setPitch(it.pitch + 1, settings)
                                }
                            },
                            enabled = profile != null,
                        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { engine.toggleMonitor(context) },
                        enabled = snapshot.monitorAvailable,
                    ) {
                        Icon(
                            if (snapshot.monitorEnabled) Icons.Outlined.VolumeUp
                            else Icons.Outlined.VolumeOff,
                            contentDescription = if (snapshot.monitorEnabled) {
                                stringResource(R.string.home_monitor_on)
                            } else {
                                stringResource(R.string.home_monitor_off)
                            },
                            tint = if (snapshot.monitorEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Icon(
                    Icons.Outlined.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.home_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = snapshot.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                WaveformView(
                    inputWave = snapshot.inputWave,
                    outputWave = snapshot.outputWave,
                    inputLabel = stringResource(R.string.home_waveform_input),
                    outputLabel = stringResource(R.string.home_waveform_output),
                )
            }
        }

        // ─── Voix actuelle ───────────────────────────────────────────────
        SectionTitle(stringResource(R.string.home_current_voice))
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = currentVoiceName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = onNavigateToVoices) {
                    Text(stringResource(R.string.home_change_voice))
                }
            }
        }

        // ─── Contrôles (profil de voix, en direct) ───────────────────────
        SectionTitle(stringResource(R.string.home_controls))
        val currentProfile = profile
        if (currentProfile != null) {
            SettingSlider(
                label = stringResource(R.string.home_input_gain),
                value = currentProfile.inputGain,
                range = 0..200,
                step = 5,
                onValueChange = { profileStore.setInputGain(it, settings) },
                format = { "$it %" },
                applyMode = ApplyMode.LIVE,
            )
            SettingSlider(
                label = stringResource(R.string.home_output_volume),
                value = currentProfile.volume,
                range = 0..200,
                step = 5,
                onValueChange = { profileStore.setVolume(it, settings) },
                format = { "$it %" },
                applyMode = ApplyMode.LIVE,
            )
        }

        // ─── Réduction du bruit ──────────────────────────────────────────
        SectionTitle(stringResource(R.string.home_noise_title))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (currentProfile != null) {
                NoiseCard(
                    title = stringResource(R.string.home_noise_input),
                    enabled = currentProfile.preNoise,
                    onToggle = { profileStore.setPreNoise(it, settings) },
                    strength = currentProfile.preStrength,
                    onStrengthChange = { profileStore.setPreStrength(it, settings) },
                    modifier = Modifier.weight(1f),
                )
                NoiseCard(
                    title = stringResource(R.string.home_noise_output),
                    enabled = currentProfile.postNoise,
                    onToggle = { profileStore.setPostNoise(it, settings) },
                    strength = currentProfile.postStrength,
                    onStrengthChange = { profileStore.setPostStrength(it, settings) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // ─── Micro physique ──────────────────────────────────────────────
        val devices = remember { engine.inputDevices(context) }
        if (devices.isNotEmpty()) {
            SectionTitle(stringResource(R.string.home_input_device))
            var expanded by remember { mutableStateOf(false) }
            val selected = devices.find { it.id == settingsSnapshot.inputDeviceId }
                ?: devices.first()
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it },
            ) {
                androidx.compose.material3.TextField(
                    value = selected.label,
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            androidx.compose.material3.MenuAnchorType.PrimaryNotEditable,
                        ),
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    for (device in devices) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(device.label) },
                            onClick = {
                                settings.setInputDeviceId(device.id)
                                expanded = false
                            },
                        )
                    }
                }
            }
        }

        // ─── Message transitoire ─────────────────────────────────────────
        if (message != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = message!!,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(Modifier.height(24.dp))

        // ─── Bouton principal + test de la voix ──────────────────────────
        when {
            snapshot.virtualState == VirtualMicState.ACTIVE -> {
                Button(
                    onClick = { engine.stopVirtualMic(context) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.action_stop_virtual)) }
            }
            snapshot.localActive -> {
                Button(
                    onClick = { engine.stopLocalConversion(context) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.action_stop_local)) }
            }
            else -> {
                if (snapshot.virtualReady) {
                    Button(
                        onClick = { engine.primaryVirtualAction(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.action_arm_virtual)) }
                } else {
                    Button(
                        onClick = {
                            val missing = engine.primaryVirtualAction(context)
                            if (missing.isNotEmpty()) {
                                pendingAction = PendingAction.ARM
                                permissionLauncher.launch(missing.toTypedArray())
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.action_configure_virtual)) }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onNavigateToGuide,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.action_open_guide)) }
                }

                // Prévisualisation toujours disponible, même sans micro
                // virtuel configuré : micro → VoxCore → haut-parleur.
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = {
                        when (engine.startLocalConversion(context)) {
                            LocalStartResult.STARTED -> Unit
                            LocalStartResult.NEEDS_MIC_PERMISSION -> {
                                pendingAction = PendingAction.LOCAL
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.RECORD_AUDIO),
                                )
                            }
                            LocalStartResult.BLOCKED_BY_VIRTUAL -> {
                                message = "Micro virtuel en cours de préparation…"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.action_start_local)) }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.home_local_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
    }
}

private fun startLocal(
    engine: VoiceEngine,
    context: android.content.Context,
    onMessage: (String) -> Unit,
) {
    when (engine.startLocalConversion(context)) {
        LocalStartResult.STARTED -> Unit
        LocalStartResult.NEEDS_MIC_PERMISSION -> onMessage("Permission microphone refusée")
        LocalStartResult.BLOCKED_BY_VIRTUAL -> onMessage("Micro virtuel en cours de préparation…")
    }
}

@Composable
private fun NoiseCard(
    title: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    strength: Int,
    onStrengthChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
            SettingSlider(
                label = stringResource(R.string.home_noise_intensity),
                value = strength,
                range = 0..100,
                step = 10,
                onValueChange = onStrengthChange,
                format = { "$it %" },
                applyMode = ApplyMode.LIVE,
                enabled = enabled,
            )
        }
    }
}
