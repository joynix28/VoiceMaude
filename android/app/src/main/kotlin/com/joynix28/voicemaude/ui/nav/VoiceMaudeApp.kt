// VoiceMaude — navigation principale (Accueil / Voix / Réglages / Guide).
// Propriétaire : agent Android UI. Modèle : Androcord ui/nav/CallrecApp.kt.
// - L'onboarding s'affiche tant que "onboardingDone" est faux.
// - Le snapshot moteur est sondé ici toutes les 100 ms (comme le refresh
//   50 ms de MainActivity.java, ramené à 100 ms pour Compose) et descendu
//   à l'écran Accueil.
// - À chaque changement de voix, le profil de cette voix est appliqué au
//   moteur (VoiceProfileStore.selectVoice).

package com.joynix28.voicemaude.ui.nav

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.joynix28.voicemaude.ui.engine.EngineSnapshot
import com.joynix28.voicemaude.ui.engine.VoiceCatalogProvider
import com.joynix28.voicemaude.ui.engine.VoiceEngine
import com.joynix28.voicemaude.ui.engine.VoiceProfileStore
import com.joynix28.voicemaude.ui.engine.VoiceSettings
import com.joynix28.voicemaude.ui.guide.GuideScreen
import com.joynix28.voicemaude.ui.home.HomeScreen
import com.joynix28.voicemaude.ui.onboarding.OnboardingScreen
import com.joynix28.voicemaude.ui.settings.SettingsScreen
import com.joynix28.voicemaude.ui.voices.VoicesScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext

object Routes {
    const val HOME = "home"
    const val VOICES = "voices"
    const val SETTINGS = "settings"
    const val GUIDE = "guide"
}

private data class BottomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun VoiceMaudeApp(
    engine: VoiceEngine,
    settings: VoiceSettings,
    profileStore: VoiceProfileStore,
    catalog: VoiceCatalogProvider,
) {
    val context = LocalContext.current
    val settingsSnapshot by settings.snapshot.collectAsStateWithLifecycle()

    // Appliquer le profil de la voix sélectionnée au moteur.
    // Key = profileId (id du PROFIL, "custom_xxx" pour un custom), pas
    // voiceId : pour un custom, voiceId est l'id de la voix SOURCE et
    // chargerait le profil de la source au lieu de celui du custom.
    LaunchedEffect(settingsSnapshot.profileId) {
        profileStore.selectVoice(settingsSnapshot.profileId, settings)
    }

    if (!settingsSnapshot.onboardingDone) {
        OnboardingScreen(
            engine = engine,
            settings = settings,
            onDone = { settings.setOnboardingDone(true) },
        )
        return
    }

    val navController = rememberNavController()
    var engineSnapshot by remember {
        mutableStateOf(engine.snapshot(context))
    }
    LaunchedEffect(Unit) {
        while (coroutineContext.isActive) {
            engineSnapshot = engine.snapshot(context)
            delay(100)
        }
    }

    val destinations = listOf(
        BottomDestination(Routes.HOME, "Accueil", Icons.Outlined.Mic),
        BottomDestination(Routes.VOICES, "Voix", Icons.Outlined.GraphicEq),
        BottomDestination(Routes.SETTINGS, "Réglages", Icons.Outlined.Settings),
        BottomDestination(Routes.GUIDE, "Guide", Icons.Outlined.HelpOutline),
    )

    Scaffold(
        bottomBar = {
            NavigationBar {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination
                for (destination in destinations) {
                    NavigationBarItem(
                        selected = currentDestination?.hierarchy?.any {
                            it.route == destination.route
                        } == true,
                        onClick = {
                            if (currentDestination?.route == destination.route) return@NavigationBarItem
                            navController.navigate(destination.route) {
                                // Revenir à l'accueil dépile vraiment les écrans ;
                                // les autres onglets s'empilent proprement.
                                popUpTo(Routes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(destination.icon, contentDescription = destination.label)
                        },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    snapshot = engineSnapshot,
                    engine = engine,
                    settings = settings,
                    profileStore = profileStore,
                    catalog = catalog,
                    onNavigateToVoices = { navController.navigate(Routes.VOICES) },
                    onNavigateToGuide = { navController.navigate(Routes.GUIDE) },
                )
            }
            composable(Routes.VOICES) {
                VoicesScreen(
                    engine = engine,
                    settings = settings,
                    profileStore = profileStore,
                    catalog = catalog,
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    engine = engine,
                    settings = settings,
                    profileStore = profileStore,
                )
            }
            composable(Routes.GUIDE) {
                GuideScreen(engine = engine)
            }
        }
    }
}
