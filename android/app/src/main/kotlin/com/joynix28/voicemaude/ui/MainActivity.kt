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

        // Reprend MainActivity.java : précharge VoxCore + active la voix.
        settings.ensureVoiceEnabled()
        // Les six anciennes variantes interpolées sont masquées. Si l'une
        // était sélectionnée avant la mise à jour, on retombe sur Skye.
        val ids = com.joynix28.voicemaude.engine.BeatriceVoices.IDS
        val current = settings.snapshot.value.voiceId
        if (current !in ids || settings.snapshot.value.profileId !in ids) {
            val migrated = if (current in ids) current else "b20_$current"
            val selected = if (migrated in ids) migrated else "b20_skye"
            settings.setVoiceId(selected)
            settings.setProfileId(selected)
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
