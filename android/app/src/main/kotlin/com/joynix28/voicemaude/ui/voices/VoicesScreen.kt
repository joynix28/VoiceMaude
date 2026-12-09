// VoiceMaude — écran Voix.
// Propriétaire : agent Android UI.
//
// - Sélecteur EXTENSIBLE : les voix viennent de VoiceCatalogProvider
//   (VoiceCatalogAdapter depuis le 09/12/2026 : les 7 voix d'origine lues
//   dans assets/voices.json + les profils custom de CustomVoiceStore).
//   AUCUNE voix n'est codée en dur dans cet écran.
// - Sélection d'une voix : la clé moteur "selectedVoiceId" reçoit
//   voice.engineVoiceId (id SOURCE pour un custom, sinon id), tandis que
//   le profil de réglages est keyé par voice.id (VoiceSettings.profileId).
//   Sans cette distinction, un custom écrirait "custom_xxx" dans la clé
//   moteur et PublicAssets.prepare() le rejetterait ("Unknown voice").
// - Sous la voix choisie : section « Réglages custom » persistée PAR PROFIL
//   (VoiceProfileStore). Chaque curseur porte un badge : « En direct »
//   (vérifié : lu à chaque bloc par ConversionService.stream),
//   « Au prochain démarrage » (par prudence tant que l'agent Audio n'a pas
//   confirmé le direct), « Non supporté » (moteur amont : signature native
//   sans aigus/graves/tempo/formant — valeurs conservées pour plus tard).
// - Import MP3/WAV : point d'entrée vers VoiceCatalogProvider.importAudio().
//   La voix custom dérive de la voix moteur ACTUELLEMENT sélectionnée
//   (settingsSnapshot.voiceId, toujours un id d'origine) : c'est elle qui
//   fournit l'embedding, l'audio importé devient l'échantillon de référence.
//   Avertissement honnête affiché en permanence : voix custom par
//   transformation, pas un clonage d'identité vérifié.

package com.joynix28.voicemaude.ui.voices

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joynix28.voicemaude.R
import com.joynix28.voicemaude.ui.components.ApplyMode
import com.joynix28.voicemaude.ui.components.SectionTitle
import com.joynix28.voicemaude.ui.components.SettingSlider
import com.joynix28.voicemaude.ui.engine.CustomParam
import com.joynix28.voicemaude.ui.engine.ImportResult
import com.joynix28.voicemaude.ui.engine.VoiceCatalogProvider
import com.joynix28.voicemaude.ui.engine.VoiceEngine
import com.joynix28.voicemaude.ui.engine.VoiceProfileStore
import com.joynix28.voicemaude.ui.engine.VoiceSettings
import kotlinx.coroutines.launch

private sealed interface ImportDialog {
    data object NotSupported : ImportDialog
    data class Failed(val reason: String) : ImportDialog
}

@Composable
fun VoicesScreen(
    engine: VoiceEngine,
    settings: VoiceSettings,
    profileStore: VoiceProfileStore,
    catalog: VoiceCatalogProvider,
) {
    val context = LocalContext.current
    val settingsSnapshot by settings.snapshot.collectAsStateWithLifecycle()
    val profile by profileStore.currentProfile.collectAsStateWithLifecycle()
    var catalogVersion by remember { mutableIntStateOf(0) }
    var importDialog by remember { mutableStateOf<ImportDialog?>(null) }

    val voices = remember(catalogVersion) { catalog.listVoices(context) }
    // Voix d'origine dont dérivera un import : la voix moteur active
    // (toujours un id d'origine — un custom écrit l'id de sa SOURCE ici).
    val sourceVoiceName = voices.find { it.id == settingsSnapshot.voiceId }?.displayName
        ?: settingsSnapshot.voiceId
    val scope = rememberCoroutineScope()
    val supportedCustom = remember { engine.supportedCustomParams() }
    fun modeFor(param: CustomParam): ApplyMode =
        if (supportedCustom.contains(param)) ApplyMode.NEXT_START else ApplyMode.UNSUPPORTED

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val displayName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: "Voix importée"
        // importAudio est suspend (décodage MediaCodec) : on ne bloque
        // jamais le thread UI. La source est la voix moteur active.
        scope.launch {
            when (val result = catalog.importAudio(
                context, uri, displayName, settingsSnapshot.voiceId,
            )) {
                is ImportResult.Imported -> {
                    catalogVersion++
                    settings.setVoiceId(result.voice.engineVoiceId)
                    settings.setProfileId(result.voice.id)
                    profileStore.selectVoice(result.voice.id, settings)
                }
                ImportResult.NotSupported -> importDialog = ImportDialog.NotSupported
                is ImportResult.Failed -> importDialog = ImportDialog.Failed(result.reason)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.voices_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.voices_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        // ─── Liste des voix (catalogue extensible) ───────────────────────
        for (voice in voices) {
            val selected = voice.id == settingsSnapshot.profileId
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .selectable(
                        selected = selected,
                        onClick = {
                            // Clé moteur = voix SOURCE ; profil de réglages = id du profil.
                            settings.setVoiceId(voice.engineVoiceId)
                            settings.setProfileId(voice.id)
                            profileStore.selectVoice(voice.id, settings)
                            Toast.makeText(
                                context,
                                context.getString(R.string.voices_applied_next_start),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        role = Role.RadioButton,
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = voice.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        if (voice.sourceLabel != null) {
                            Text(
                                text = voice.sourceLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (selected) {
                        Text(
                            text = stringResource(R.string.voice_current),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.voices_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))

        // ─── Importer un MP3 / WAV ───────────────────────────────────────
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(
                        Icons.Outlined.AudioFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.import_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.import_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.import_warning),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.import_source, sourceVoiceName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { importLauncher.launch("audio/*") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    androidx.compose.material3.Icon(
                        Icons.Outlined.Upload,
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.import_title))
                }
            }
        }

        // ─── Réglages custom (profil de la voix choisie) ─────────────────
        val currentProfile = profile
        if (currentProfile != null) {
            SectionTitle(stringResource(R.string.custom_title))
            Text(
                text = stringResource(R.string.custom_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))

            SettingSlider(
                label = stringResource(R.string.custom_pitch),
                value = currentProfile.pitch,
                range = -12..12,
                step = 1,
                onValueChange = { profileStore.setPitch(it, settings) },
                format = { "$it st" },
                applyMode = ApplyMode.LIVE,
                icon = Icons.Outlined.GraphicEq,
            )
            Spacer(Modifier.height(8.dp))
            SettingSlider(
                label = stringResource(R.string.home_input_gain),
                value = currentProfile.inputGain,
                range = 0..200,
                step = 5,
                onValueChange = { profileStore.setInputGain(it, settings) },
                format = { "$it %" },
                applyMode = ApplyMode.LIVE,
                icon = Icons.Outlined.VolumeUp,
            )
            Spacer(Modifier.height(8.dp))
            SettingSlider(
                label = stringResource(R.string.home_output_volume),
                value = currentProfile.volume,
                range = 0..200,
                step = 5,
                onValueChange = { profileStore.setVolume(it, settings) },
                format = { "$it %" },
                applyMode = ApplyMode.LIVE,
                icon = Icons.Outlined.VolumeUp,
            )
            Spacer(Modifier.height(8.dp))
            SettingSlider(
                label = stringResource(R.string.custom_treble),
                value = currentProfile.treble,
                range = -100..100,
                step = 5,
                onValueChange = { profileStore.setTreble(it) },
                format = { if (it > 0) "+$it %" else "$it %" },
                applyMode = modeFor(CustomParam.TREBLE),
                enabled = supportedCustom.contains(CustomParam.TREBLE),
                icon = Icons.Outlined.Tune,
                description = if (!supportedCustom.contains(CustomParam.TREBLE)) {
                    stringResource(R.string.custom_unsupported_desc)
                } else {
                    stringResource(R.string.custom_next_start_desc)
                },
            )
            Spacer(Modifier.height(8.dp))
            SettingSlider(
                label = stringResource(R.string.custom_bass),
                value = currentProfile.bass,
                range = -100..100,
                step = 5,
                onValueChange = { profileStore.setBass(it) },
                format = { if (it > 0) "+$it %" else "$it %" },
                applyMode = modeFor(CustomParam.BASS),
                enabled = supportedCustom.contains(CustomParam.BASS),
                icon = Icons.Outlined.Tune,
                description = if (!supportedCustom.contains(CustomParam.BASS)) {
                    stringResource(R.string.custom_unsupported_desc)
                } else {
                    stringResource(R.string.custom_next_start_desc)
                },
            )
            Spacer(Modifier.height(8.dp))
            SettingSlider(
                label = stringResource(R.string.custom_tempo),
                value = currentProfile.tempo,
                range = 50..150,
                step = 5,
                onValueChange = { profileStore.setTempo(it) },
                format = { "$it %" },
                applyMode = modeFor(CustomParam.TEMPO),
                enabled = supportedCustom.contains(CustomParam.TEMPO),
                icon = Icons.Outlined.Speed,
                description = if (!supportedCustom.contains(CustomParam.TEMPO)) {
                    stringResource(R.string.custom_unsupported_desc)
                } else {
                    stringResource(R.string.custom_next_start_desc)
                },
            )
            Spacer(Modifier.height(8.dp))
            SettingSlider(
                label = stringResource(R.string.custom_formant),
                value = currentProfile.formant,
                range = -12..12,
                step = 1,
                onValueChange = { profileStore.setFormant(it) },
                format = { if (it > 0) "+$it st" else "$it st" },
                applyMode = modeFor(CustomParam.FORMANT),
                enabled = supportedCustom.contains(CustomParam.FORMANT),
                icon = Icons.Outlined.Tune,
                description = if (!supportedCustom.contains(CustomParam.FORMANT)) {
                    stringResource(R.string.custom_unsupported_desc)
                } else {
                    stringResource(R.string.custom_next_start_desc)
                },
            )
        }
        Spacer(Modifier.height(16.dp))
    }

    // ─── Dialogues d'import ──────────────────────────────────────────────
    when (val dialog = importDialog) {
        ImportDialog.NotSupported -> AlertDialog(
            onDismissRequest = { importDialog = null },
            title = { Text(stringResource(R.string.import_unsupported_title)) },
            text = { Text(stringResource(R.string.import_unsupported_body)) },
            confirmButton = {
                Button(onClick = { importDialog = null }) {
                    Text(stringResource(R.string.common_done))
                }
            },
        )
        is ImportDialog.Failed -> AlertDialog(
            onDismissRequest = { importDialog = null },
            title = { Text(stringResource(R.string.import_failed_title)) },
            text = { Text(dialog.reason) },
            confirmButton = {
                Button(onClick = { importDialog = null }) {
                    Text(stringResource(R.string.common_done))
                }
            },
        )
        null -> Unit
    }
}
