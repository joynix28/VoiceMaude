// VoiceMaude 2.0 — écran Voix (même visuel, moteur Beatrice 2.0).
// - 15 voix intégrées + voix des packs importés, via VoiceCatalogProvider.
// - Sélection : clé moteur "selectedVoiceId" = voice.engineVoiceId,
//   profil de réglages keyé par voice.id (VoiceProfileStore).
// - Packs de voix : import ZIP (mise à jour si même pack_id), suppression
//   du pack depuis une de ses voix. Format : docs/voice-packs.md.
// - Réglages par voix sous la liste (pitch, gains, graves/aigus en direct).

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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
    val scope = rememberCoroutineScope()
    val supportedCustom = remember { engine.supportedCustomParams() }
    fun modeFor(param: CustomParam): ApplyMode =
        if (supportedCustom.contains(param)) ApplyMode.LIVE else ApplyMode.UNSUPPORTED
    var packToDelete by remember { mutableStateOf<com.joynix28.voicemaude.ui.engine.VoiceEntry?>(null) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            when (val result = catalog.importPack(context, uri)) {
                is ImportResult.Imported -> {
                    catalogVersion++
                    Toast.makeText(
                        context,
                        context.getString(
                            R.string.pack_imported, result.packName, result.voiceCount,
                        ),
                        Toast.LENGTH_LONG,
                    ).show()
                }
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
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.voices_source_note),
            style = MaterialTheme.typography.bodySmall,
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
                    if (voice.packId != null) {
                        IconButton(onClick = { packToDelete = voice }) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.pack_delete),
                            )
                        }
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

        // ─── Packs de voix ───────────────────────────────────────────────
        SectionTitle(stringResource(R.string.pack_title))
        Text(
            text = stringResource(R.string.pack_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { importLauncher.launch("application/zip") },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Outlined.Upload,
                contentDescription = null,
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.pack_import))
        }
        Spacer(Modifier.height(16.dp))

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
                label = "Graves",
                value = currentProfile.bass,
                range = -12..12,
                step = 1,
                onValueChange = { profileStore.setBass(it, settings) },
                format = { if (it > 0) "+$it dB" else "$it dB" },
                applyMode = modeFor(CustomParam.BASS),
                enabled = supportedCustom.contains(CustomParam.BASS),
                icon = Icons.Outlined.Tune,
                description = "Basses fréquences, appliqué en direct sur la voix convertie.",
            )
            Spacer(Modifier.height(8.dp))
            SettingSlider(
                label = "Aigus",
                value = currentProfile.treble,
                range = -12..12,
                step = 1,
                onValueChange = { profileStore.setTreble(it, settings) },
                format = { if (it > 0) "+$it dB" else "$it dB" },
                applyMode = modeFor(CustomParam.TREBLE),
                enabled = supportedCustom.contains(CustomParam.TREBLE),
                icon = Icons.Outlined.Tune,
                description = "Hautes fréquences, appliqué en direct sur la voix convertie.",
            )
        }
        Spacer(Modifier.height(16.dp))
    }

    // ─── Dialogues packs ─────────────────────────────────────────────
    when (val dialog = importDialog) {
        is ImportDialog.Failed -> AlertDialog(
            onDismissRequest = { importDialog = null },
            title = { Text(stringResource(R.string.pack_import_failed_title)) },
            text = { Text(dialog.reason) },
            confirmButton = {
                Button(onClick = { importDialog = null }) {
                    Text(stringResource(R.string.common_done))
                }
            },
        )
        null -> Unit
    }
    packToDelete?.let { voice ->
        AlertDialog(
            onDismissRequest = { packToDelete = null },
            title = { Text(stringResource(R.string.pack_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.pack_delete_body,
                        voice.packName ?: voice.packId ?: "",
                    ),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val packId = voice.packId
                    packToDelete = null
                    if (packId != null) {
                        scope.launch {
                            if (catalog.deletePack(context, packId)) {
                                if (settingsSnapshot.voiceId.startsWith("$packId:")) {
                                    settings.setVoiceId("skye")
                                    settings.setProfileId("skye")
                                    profileStore.selectVoice("skye", settings)
                                }
                                catalogVersion++
                            } else {
                                importDialog = ImportDialog.Failed(
                                    context.getString(R.string.pack_delete_failed),
                                )
                            }
                        }
                    }
                }) { Text(stringResource(R.string.pack_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { packToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
