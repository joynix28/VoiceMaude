// VoiceMaude — écran Guide (multi-marques).
// Propriétaire : agent Android UI.
// Étapes par marque + sections Shizuku / Paramètres restreints (Xiaomi) /
// accessibilité / batterie / affichage par-dessus, avec deep links.
// Les chemins par marque sont les chemins documentés habituels ; la formulation
// exacte varie selon les versions de surcouche — à vérifier sur le Xiaomi 15
// (voir NOTES-UI.md § « À vérifier sur le Xiaomi 15 »).

package com.joynix28.voicemaude.ui.guide

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.joynix28.voicemaude.R
import com.joynix28.voicemaude.ui.engine.VoiceEngine

private enum class Brand { SAMSUNG, XIAOMI, PIXEL, ONEPLUS, OPPO }

private fun defaultBrand(): Brand = when (Build.MANUFACTURER.lowercase()) {
    "xiaomi" -> Brand.XIAOMI
    "samsung" -> Brand.SAMSUNG
    "google" -> Brand.PIXEL
    "oneplus" -> Brand.ONEPLUS
    "oppo", "realme" -> Brand.OPPO
    else -> Brand.SAMSUNG
}

@Composable
fun GuideScreen(engine: VoiceEngine) {
    val context = LocalContext.current
    var brand by remember { mutableStateOf(defaultBrand()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.guide_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.guide_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        // ─── Démarrage rapide ────────────────────────────────────────────
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ),
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(
                        Icons.Outlined.Verified,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(modifier = Modifier.padding(6.dp))
                    Text(
                        text = stringResource(R.string.guide_quick_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.guide_quick_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        // ─── Choix de la marque ──────────────────────────────────────────
        Row(modifier = Modifier.fillMaxWidth()) {
            for (candidate in Brand.entries) {
                val label = when (candidate) {
                    Brand.SAMSUNG -> stringResource(R.string.guide_brand_samsung)
                    Brand.XIAOMI -> stringResource(R.string.guide_brand_xiaomi)
                    Brand.PIXEL -> stringResource(R.string.guide_brand_pixel)
                    Brand.ONEPLUS -> stringResource(R.string.guide_brand_oneplus)
                    Brand.OPPO -> stringResource(R.string.guide_brand_oppo)
                }
                FilterChip(
                    selected = brand == candidate,
                    onClick = { brand = candidate },
                    label = { Text(label) },
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = when (brand) {
                    Brand.SAMSUNG -> stringResource(R.string.guide_samsung_steps)
                    Brand.XIAOMI -> stringResource(R.string.guide_xiaomi_steps)
                    Brand.PIXEL -> stringResource(R.string.guide_pixel_steps)
                    Brand.ONEPLUS -> stringResource(R.string.guide_oneplus_steps)
                    Brand.OPPO -> stringResource(R.string.guide_oppo_steps)
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
        }
        Spacer(Modifier.height(16.dp))

        // ─── Shizuku ─────────────────────────────────────────────────────
        GuideCard(
            title = stringResource(R.string.guide_shizuku_title),
            body = stringResource(R.string.guide_shizuku_body),
            icon = Icons.Outlined.Verified,
            actionLabel = stringResource(R.string.guide_open_shizuku),
            onAction = { engine.openShizukuApp(context) },
        )

        // ─── Paramètres restreints (Xiaomi — étape bloquante) ────────────
        GuideCard(
            title = stringResource(R.string.guide_restricted_title),
            body = stringResource(R.string.guide_restricted_body),
            icon = Icons.Outlined.Shield,
            actionLabel = stringResource(R.string.guide_open_app_settings),
            onAction = { engine.openAppDetailsSettings(context) },
            highlighted = brand == Brand.XIAOMI,
        )

        // ─── Accessibilité ───────────────────────────────────────────────
        GuideCard(
            title = stringResource(R.string.guide_accessibility_title),
            body = stringResource(R.string.guide_accessibility_body),
            icon = Icons.Outlined.LockOpen,
            actionLabel = stringResource(R.string.guide_open_accessibility),
            onAction = { engine.openAccessibilitySettings(context) },
        )

        // ─── Code source ─────────────────────────────────────────────────
        val uriHandler = LocalUriHandler.current
        GuideCard(
            title = stringResource(R.string.guide_github_title),
            body = stringResource(R.string.guide_github_body),
            icon = Icons.Outlined.Code,
            actionLabel = stringResource(R.string.guide_open_github),
            onAction = {
                uriHandler.openUri("https://github.com/joynix28/VoiceMaude")
            },
        )

        // ─── Appels ──────────────────────────────────────────────────────
        GuideCard(
            title = stringResource(R.string.guide_call_title),
            body = stringResource(R.string.guide_call_body),
            icon = Icons.Outlined.Call,
            actionLabel = stringResource(R.string.settings_open_app_settings),
            onAction = { engine.openAppDetailsSettings(context) },
        )

        // ─── Batterie ────────────────────────────────────────────────────
        GuideCard(
            title = stringResource(R.string.guide_battery_title),
            body = stringResource(R.string.guide_battery_body),
            icon = Icons.Outlined.BatteryFull,
            actionLabel = stringResource(R.string.guide_open_battery),
            onAction = { engine.openBatteryOptimizationSettings(context) },
        )

        // ─── Affichage par-dessus ────────────────────────────────────────
        GuideCard(
            title = stringResource(R.string.guide_overlay_title),
            body = stringResource(R.string.guide_overlay_body),
            icon = Icons.Outlined.Layers,
            actionLabel = stringResource(R.string.guide_open_overlay),
            onAction = { engine.openOverlaySettings(context) },
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun GuideCard(
    title: String,
    body: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    actionLabel: String,
    onAction: () -> Unit,
    highlighted: Boolean = false,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                androidx.compose.material3.Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.padding(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onAction, modifier = Modifier.fillMaxWidth()) {
                Text(actionLabel)
            }
        }
    }
}
