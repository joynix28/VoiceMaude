// VoiceMaude — écran Réglages (paramètres avancés).
// Propriétaire : agent Android UI.
// Même visuel qu'en 1.1.1. En 2.0 (Beatrice) : les étapes ODE ont disparu
// (le moteur n'en a pas), remplacées par le breath gate, l'ambiance
// environnementale et le choix de la sortie audio.

package com.joynix28.voicemaude.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joynix28.voicemaude.R
import com.joynix28.voicemaude.ui.components.ApplyBadge
import com.joynix28.voicemaude.ui.components.ApplyMode
import com.joynix28.voicemaude.ui.components.SectionTitle
import com.joynix28.voicemaude.ui.components.SettingSlider
import com.joynix28.voicemaude.ui.components.SettingSwitch
import com.joynix28.voicemaude.ui.engine.OUTPUT_RATES_HZ
import com.joynix28.voicemaude.ui.engine.VoiceEngine
import com.joynix28.voicemaude.ui.engine.VoiceProfileStore
import com.joynix28.voicemaude.ui.engine.VoiceSettings
import com.joynix28.voicemaude.ui.engine.formatOutputRate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    engine: VoiceEngine,
    settings: VoiceSettings,
    profileStore: VoiceProfileStore,
) {
    val context = LocalContext.current
    val settingsSnapshot by settings.snapshot.collectAsStateWithLifecycle()
    val profile by profileStore.currentProfile.collectAsStateWithLifecycle()

    // Le bouton flottant peut être retiré par appui long, hors de cet écran :
    // on relit les préférences à l'ouverture des Réglages.
    LaunchedEffect(Unit) { settings.reload() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))

        // ─── Audio ───────────────────────────────────────────────────────
        SectionTitle(stringResource(R.string.settings_audio))

        Text(
            text = stringResource(R.string.settings_output_rate),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        var rateExpanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(
            expanded = rateExpanded,
            onExpandedChange = { rateExpanded = it },
        ) {
            TextField(
                value = formatOutputRate(settingsSnapshot.outputRateHz),
                onValueChange = {},
                readOnly = true,
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = rateExpanded)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(
                expanded = rateExpanded,
                onDismissRequest = { rateExpanded = false },
            ) {
                for (rate in OUTPUT_RATES_HZ) {
                    DropdownMenuItem(
                        text = { Text(formatOutputRate(rate)) },
                        onClick = {
                            settings.setOutputRateHz(rate)
                            rateExpanded = false
                        },
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.settings_output_rate_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))

        // Breath gate Silero : atténue les respirations entre les phrases.
        SettingSwitch(
            label = stringResource(R.string.settings_breath_gate),
            checked = settingsSnapshot.breathGate,
            onCheckedChange = { settings.setBreathGate(it) },
            description = stringResource(R.string.settings_breath_gate_desc),
        )
        if (settingsSnapshot.breathGate) {
            Spacer(Modifier.height(8.dp))
            SettingSlider(
                label = stringResource(R.string.settings_breath_attenuation),
                value = settingsSnapshot.breathAttenuation,
                range = 0..40,
                step = 1,
                onValueChange = { settings.setBreathAttenuation(it) },
                format = { "$it dB" },
                applyMode = ApplyMode.LIVE,
                description = stringResource(R.string.settings_breath_attenuation_desc),
            )
        }
        Spacer(Modifier.height(8.dp))

        // Ambiance environnementale (24/48 kHz, appliquée au prochain démarrage).
        val envChoices = remember {
            com.joynix28.voicemaude.EnvironmentalEffects.choices(context)
        }
        if (envChoices.isNotEmpty()) {
            Text(
                text = stringResource(R.string.settings_environment),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            var envExpanded by remember { mutableStateOf(false) }
            val envSelected = envChoices.find { it.id == settingsSnapshot.environmentProfile }
                ?: envChoices.first()
            ExposedDropdownMenuBox(
                expanded = envExpanded,
                onExpandedChange = { envExpanded = it },
            ) {
                TextField(
                    value = envSelected.label,
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = envExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = envExpanded,
                    onDismissRequest = { envExpanded = false },
                ) {
                    for (choice in envChoices) {
                        DropdownMenuItem(
                            text = { Text(choice.label) },
                            onClick = {
                                settings.setEnvironmentProfile(choice.id)
                                envExpanded = false
                            },
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.settings_environment_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }

        // Sortie audio préférée (appliquée au prochain démarrage).
        val outputDevices = remember { engine.outputDevices(context) }
        if (outputDevices.isNotEmpty()) {
            Text(
                text = stringResource(R.string.settings_output_device),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            var outExpanded by remember { mutableStateOf(false) }
            val outSelected = outputDevices.find { it.id == settingsSnapshot.outputDeviceId }
                ?: outputDevices.first()
            ExposedDropdownMenuBox(
                expanded = outExpanded,
                onExpandedChange = { outExpanded = it },
            ) {
                TextField(
                    value = outSelected.label,
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = outExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = outExpanded,
                    onDismissRequest = { outExpanded = false },
                ) {
                    for (device in outputDevices) {
                        DropdownMenuItem(
                            text = { Text(device.label) },
                            onClick = {
                                settings.setOutputDeviceId(device.id)
                                outExpanded = false
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (Build.VERSION.SDK_INT >= 31) {
            SettingSlider(
                label = stringResource(R.string.settings_buffer),
                value = settingsSnapshot.bufferMs,
                range = 40..350,
                step = 1,
                onValueChange = { settings.setBufferMs(it) },
                format = { "$it ms" },
                applyMode = ApplyMode.NEXT_START,
                description = stringResource(R.string.settings_buffer_desc),
            )
            Spacer(Modifier.height(8.dp))
        }

        SettingSwitch(
            label = stringResource(R.string.settings_monitor),
            checked = settingsSnapshot.monitor,
            onCheckedChange = { settings.setMonitor(it) },
            description = stringResource(R.string.settings_monitor_desc),
        )
        Spacer(Modifier.height(8.dp))
        SettingSwitch(
            label = stringResource(R.string.settings_virtual_notice),
            checked = settingsSnapshot.virtualNotice,
            onCheckedChange = { settings.setVirtualNotice(it) },
            description = stringResource(R.string.settings_virtual_notice_desc),
        )

        // ─── Micro physique ──────────────────────────────────────────────
        // Défaut Standard = comportement historique, aucun changement pour
        // qui ne touche à rien. Les autres modes ont un repli automatique.
        SectionTitle(stringResource(R.string.settings_mic))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.settings_mic_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            ApplyBadge(ApplyMode.NEXT_START)
        }
        Spacer(Modifier.height(8.dp))
        MicModeOption(
            title = stringResource(R.string.settings_mic_standard),
            description = stringResource(R.string.settings_mic_standard_desc),
            selected = settingsSnapshot.micMode == VoiceSettings.MIC_MODE_STANDARD,
            onClick = { settings.setMicMode(VoiceSettings.MIC_MODE_STANDARD) },
        )
        MicModeOption(
            title = stringResource(R.string.settings_mic_recorder),
            description = stringResource(R.string.settings_mic_recorder_desc),
            selected = settingsSnapshot.micMode == VoiceSettings.MIC_MODE_RECORDER,
            onClick = { settings.setMicMode(VoiceSettings.MIC_MODE_RECORDER) },
        )
        MicModeOption(
            title = stringResource(R.string.settings_mic_raw),
            description = stringResource(R.string.settings_mic_raw_desc),
            selected = settingsSnapshot.micMode == VoiceSettings.MIC_MODE_RAW,
            onClick = { settings.setMicMode(VoiceSettings.MIC_MODE_RAW) },
        )

        // ─── Interface ───────────────────────────────────────────────────
        SectionTitle(stringResource(R.string.settings_interface))
        SettingSwitch(
            label = stringResource(R.string.settings_floating_button),
            checked = settingsSnapshot.floatingButton,
            onCheckedChange = { enabled ->
                if (engine.setFloatingButton(context, enabled)) {
                    settings.setFloatingButton(enabled)
                }
            },
            description = stringResource(R.string.settings_floating_button_desc),
        )
        Spacer(Modifier.height(8.dp))
        SettingSwitch(
            label = stringResource(R.string.settings_auto_restart),
            checked = settingsSnapshot.autoRestart,
            onCheckedChange = { settings.setAutoRestart(it) },
            description = stringResource(R.string.settings_auto_restart_desc),
        )

        // ─── Système ─────────────────────────────────────────────────────
        SectionTitle(stringResource(R.string.settings_system))
        OutlinedButton(
            onClick = { engine.openAppDetailsSettings(context) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.settings_open_app_settings)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { engine.openAccessibilitySettings(context) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.settings_open_accessibility)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { engine.openBatteryOptimizationSettings(context) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.settings_open_battery)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { engine.openOverlaySettings(context) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.settings_open_overlay)) }

        // ─── À propos ────────────────────────────────────────────────────
        SectionTitle(stringResource(R.string.settings_about))
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.settings_about_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                val uriHandler = LocalUriHandler.current
                TextButton(
                    onClick = {
                        uriHandler.openUri("https://github.com/joynix28/VoiceMaude")
                    },
                ) {
                    Text(stringResource(R.string.settings_about_github))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun MicModeOption(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
