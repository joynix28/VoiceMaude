// VoiceMaude — palette Material 3.
// Propriétaire : agent Android UI. Modèle : Androcord ui/theme/Color.kt.
// Seed : sarcelle amont #00D4B3 (cyan Voracle) ramenée à des tons M3 lisibles.
// Clair = fond #F5FBF9 ; sombre = fond amont rgb(11,15,20) / surface rgb(19,26,34).
// L'accent secondaire violet #7C5CFF reprend la 2e voie de la waveform amont.

package com.joynix28.voicemaude.ui.theme

import androidx.compose.ui.graphics.Color

internal object SeedColors {
    // ─── Clair ───────────────────────────────────────────────────────────
    val PrimaryLight = Color(0xFF006A67)
    val OnPrimaryLight = Color(0xFFFFFFFF)
    val PrimaryContainerLight = Color(0xFF9FF5E6)
    val OnPrimaryContainerLight = Color(0xFF00201D)

    val SecondaryLight = Color(0xFF4A6360)
    val OnSecondaryLight = Color(0xFFFFFFFF)
    val SecondaryContainerLight = Color(0xFFCCE8E2)
    val OnSecondaryContainerLight = Color(0xFF051F1D)

    val TertiaryLight = Color(0xFF5A4CD6)
    val OnTertiaryLight = Color(0xFFFFFFFF)
    val TertiaryContainerLight = Color(0xFFE4DFFF)
    val OnTertiaryContainerLight = Color(0xFF170065)

    val ErrorLight = Color(0xFFBA1A1A)
    val OnErrorLight = Color(0xFFFFFFFF)
    val ErrorContainerLight = Color(0xFFFFDAD6)
    val OnErrorContainerLight = Color(0xFF410002)

    val BackgroundLight = Color(0xFFF5FBF9)
    val OnBackgroundLight = Color(0xFF171D1C)
    val SurfaceLight = Color(0xFFF5FBF9)
    val OnSurfaceLight = Color(0xFF171D1C)
    val SurfaceVariantLight = Color(0xFFDAE5E1)
    val OnSurfaceVariantLight = Color(0xFF3F4947)
    val OutlineLight = Color(0xFF6F7976)
    val OutlineVariantLight = Color(0xFFBEC9C5)

    val SurfaceDimLight = Color(0xFFD5DFDB)
    val SurfaceBrightLight = Color(0xFFF5FBF9)
    val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
    val SurfaceContainerLowLight = Color(0xFFEFF5F2)
    val SurfaceContainerLight = Color(0xFFE9F0ED)
    val SurfaceContainerHighLight = Color(0xFFE3EAE7)
    val SurfaceContainerHighestLight = Color(0xFFDDE5E1)

    val InverseSurfaceLight = Color(0xFF2C3231)
    val InverseOnSurfaceLight = Color(0xFFEFF1EF)
    val InversePrimaryLight = Color(0xFF5EEAD4)

    val SurfaceTintLight = PrimaryLight
    val ScrimLight = Color(0xFF000000)

    // ─── Sombre (identité amont conservée) ───────────────────────────────
    val PrimaryDark = Color(0xFF5EEAD4)
    val OnPrimaryDark = Color(0xFF003734)
    val PrimaryContainerDark = Color(0xFF00504A)
    val OnPrimaryContainerDark = Color(0xFF9FF5E6)

    val SecondaryDark = Color(0xFFB0CCC6)
    val OnSecondaryDark = Color(0xFF1C3532)
    val SecondaryContainerDark = Color(0xFF334C49)
    val OnSecondaryContainerDark = Color(0xFFCCE8E2)

    val TertiaryDark = Color(0xFFC9BFFF)
    val OnTertiaryDark = Color(0xFF2C1E80)
    val TertiaryContainerDark = Color(0xFF433390)
    val OnTertiaryContainerDark = Color(0xFFE4DFFF)

    val ErrorDark = Color(0xFFFFB4AB)
    val OnErrorDark = Color(0xFF690005)
    val ErrorContainerDark = Color(0xFF93000A)
    val OnErrorContainerDark = Color(0xFFFFDAD6)

    val BackgroundDark = Color(0xFF0B0F14)
    val OnBackgroundDark = Color(0xFFE6EEEA)
    val SurfaceDark = Color(0xFF0B0F14)
    val OnSurfaceDark = Color(0xFFE6EEEA)
    val SurfaceVariantDark = Color(0xFF3F4947)
    val OnSurfaceVariantDark = Color(0xFFBEC9C5)
    val OutlineDark = Color(0xFF88938F)
    val OutlineVariantDark = Color(0xFF3F4947)

    val SurfaceDimDark = Color(0xFF0B0F14)
    val SurfaceBrightDark = Color(0xFF323A38)
    val SurfaceContainerLowestDark = Color(0xFF06090D)
    val SurfaceContainerLowDark = Color(0xFF131A22)
    val SurfaceContainerDark = Color(0xFF171E28)
    val SurfaceContainerHighDark = Color(0xFF212A35)
    val SurfaceContainerHighestDark = Color(0xFF2B3542)

    val InverseSurfaceDark = Color(0xFFE6EEEA)
    val InverseOnSurfaceDark = Color(0xFF2C3231)
    val InversePrimaryDark = Color(0xFF006A67)

    val SurfaceTintDark = PrimaryDark
    val ScrimDark = Color(0xFF000000)
}
