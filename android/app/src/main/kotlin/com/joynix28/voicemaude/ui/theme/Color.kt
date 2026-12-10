// VoiceMaude — palette Material 3.
// Identité chaleureuse : terre cuite, sable et encre. Pas de dégradé
// violet/cyan « tech » : les écrans restent calmes et lisibles.
// La couleur dynamique est désactivée par défaut (Theme.kt) pour garder
// cette identité sur tous les téléphones.

package com.joynix28.voicemaude.ui.theme

import androidx.compose.ui.graphics.Color

internal object SeedColors {
    // ─── Clair ───────────────────────────────────────────────────────────
    val PrimaryLight = Color(0xFF8C4A2F)
    val OnPrimaryLight = Color(0xFFFFFFFF)
    val PrimaryContainerLight = Color(0xFFFFDBCB)
    val OnPrimaryContainerLight = Color(0xFF351000)

    val SecondaryLight = Color(0xFF75584C)
    val OnSecondaryLight = Color(0xFFFFFFFF)
    val SecondaryContainerLight = Color(0xFFF5DED3)
    val OnSecondaryContainerLight = Color(0xFF2B160E)

    val TertiaryLight = Color(0xFF5C6134)
    val OnTertiaryLight = Color(0xFFFFFFFF)
    val TertiaryContainerLight = Color(0xFFE2E7A5)
    val OnTertiaryContainerLight = Color(0xFF191E00)

    val ErrorLight = Color(0xFFBA1A1A)
    val OnErrorLight = Color(0xFFFFFFFF)
    val ErrorContainerLight = Color(0xFFFFDAD6)
    val OnErrorContainerLight = Color(0xFF410002)

    val BackgroundLight = Color(0xFFFDF8F4)
    val OnBackgroundLight = Color(0xFF201A17)
    val SurfaceLight = Color(0xFFFDF8F4)
    val OnSurfaceLight = Color(0xFF201A17)
    val SurfaceVariantLight = Color(0xFFF0E0D8)
    val OnSurfaceVariantLight = Color(0xFF53433C)
    val OutlineLight = Color(0xFF85736B)
    val OutlineVariantLight = Color(0xFFD8C2B8)

    val SurfaceDimLight = Color(0xFFE8D6CD)
    val SurfaceBrightLight = Color(0xFFFDF8F4)
    val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
    val SurfaceContainerLowLight = Color(0xFFFFF8F4)
    val SurfaceContainerLight = Color(0xFFF8EDE6)
    val SurfaceContainerHighLight = Color(0xFFF2E6DE)
    val SurfaceContainerHighestLight = Color(0xFFECE0D8)

    val InverseSurfaceLight = Color(0xFF352F2B)
    val InverseOnSurfaceLight = Color(0xFFFAEEE8)
    val InversePrimaryLight = Color(0xFFFFB59A)

    val SurfaceTintLight = PrimaryLight
    val ScrimLight = Color(0xFF000000)

    // ─── Sombre ───────────────────────────────────────────────────────────
    val PrimaryDark = Color(0xFFFFB59A)
    val OnPrimaryDark = Color(0xFF55200D)
    val PrimaryContainerDark = Color(0xFF6F301D)
    val OnPrimaryContainerDark = Color(0xFFFFDBCB)

    val SecondaryDark = Color(0xFFE6BFAF)
    val OnSecondaryDark = Color(0xFF422B21)
    val SecondaryContainerDark = Color(0xFF5B4136)
    val OnSecondaryContainerDark = Color(0xFFFFDBCB)

    val TertiaryDark = Color(0xFFC6CB8A)
    val OnTertiaryDark = Color(0xFF2F3300)
    val TertiaryContainerDark = Color(0xFF464A1C)
    val OnTertiaryContainerDark = Color(0xFFE2E7A5)

    val ErrorDark = Color(0xFFFFB4AB)
    val OnErrorDark = Color(0xFF690005)
    val ErrorContainerDark = Color(0xFF93000A)
    val OnErrorContainerDark = Color(0xFFFFDAD6)

    val BackgroundDark = Color(0xFF171310)
    val OnBackgroundDark = Color(0xFFECE0DA)
    val SurfaceDark = Color(0xFF171310)
    val OnSurfaceDark = Color(0xFFECE0DA)
    val SurfaceVariantDark = Color(0xFF53433C)
    val OnSurfaceVariantDark = Color(0xFFD8C2B8)
    val OutlineDark = Color(0xFFA08D84)
    val OutlineVariantDark = Color(0xFF53433C)

    val SurfaceDimDark = Color(0xFF171310)
    val SurfaceBrightDark = Color(0xFF403833)
    val SurfaceContainerLowestDark = Color(0xFF110D0B)
    val SurfaceContainerLowDark = Color(0xFF1F1A17)
    val SurfaceContainerDark = Color(0xFF241E1B)
    val SurfaceContainerHighDark = Color(0xFF2F2824)
    val SurfaceContainerHighestDark = Color(0xFF3A322D)

    val InverseSurfaceDark = Color(0xFFECE0DA)
    val InverseOnSurfaceDark = Color(0xFF352F2B)
    val InversePrimaryDark = Color(0xFF8C4A2F)

    val SurfaceTintDark = PrimaryDark
    val ScrimDark = Color(0xFF000000)
}
