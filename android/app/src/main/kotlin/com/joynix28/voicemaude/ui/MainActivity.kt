// VoiceMaude — activité principale (remplace MainActivity.java).
// ATTENTION PACKAGE : ce fichier vit dans ui/ mais déclare le package
// com.joynix28.voicemaude — le même que le moteur Java — pour que
// ConversionService / VirtualMicControls (qui référencent MainActivity.class
// dans leurs notifications) résolvent cette classe. Le manifest la déclare
// donc ".MainActivity" (et non ".ui.MainActivity").

package com.joynix28.voicemaude

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.joynix28.voicemaude.EngineAdapter
import com.joynix28.voicemaude.ui.engine.VoiceCatalogProvider
import com.joynix28.voicemaude.ui.engine.VoiceProfileStore
import com.joynix28.voicemaude.ui.engine.VoiceSettings
import com.joynix28.voicemaude.ui.engine.resolveVoiceCatalog
import com.joynix28.voicemaude.ui.nav.VoiceMaudeApp
import com.joynix28.voicemaude.ui.theme.VoiceMaudeTheme

class MainActivity : ComponentActivity() {

    private val engine = EngineAdapter()
    private lateinit var settings: VoiceSettings
    private lateinit var profileStore: VoiceProfileStore
    private lateinit var catalog: VoiceCatalogProvider

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        var keepSplash = true
        splash.setKeepOnScreenCondition { keepSplash }

        enableEdgeToEdge()

        settings = VoiceSettings(this)
        profileStore = VoiceProfileStore(this)
        catalog = resolveVoiceCatalog()

        // Précharge Beatrice + active la voix.
        settings.ensureVoiceEnabled()
        // Migration 1.x -> 2.0 : Jessica et Pierre (voix Piper MeanVC2) et
        // les profils custom par transformation n'existent plus dans le
        // moteur Beatrice. Si l'un était sélectionné, on retombe sur Skye.
        // Les autres anciennes voix (dont Siwis et Tom) existent en Beatrice.
        val goneVoices = setOf("jessica", "pierre")
        val voiceId = settings.snapshot.value.voiceId
        val profileId = settings.snapshot.value.profileId
        if (voiceId in goneVoices || voiceId.startsWith("custom_") ||
            profileId in goneVoices || profileId.startsWith("custom_")
        ) {
            settings.setVoiceId("skye")
            settings.setProfileId("skye")
        }
        engine.preload(applicationContext)
        keepSplash = false

        setContent {
            VoiceMaudeTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    VoiceMaudeApp(
                        engine = engine,
                        settings = settings,
                        profileStore = profileStore,
                        catalog = catalog,
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Reprend MainActivity.java : (ré)affiche la notification de contrôle.
        settings.reload()
        engine.showVirtualControls(this)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        // Codes Shizuku + micro consommés par l'adaptateur (MainActivity.java).
        if (!engine.onRequestPermissionsResult(this, requestCode, permissions, grantResults)) {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        }
    }
}
