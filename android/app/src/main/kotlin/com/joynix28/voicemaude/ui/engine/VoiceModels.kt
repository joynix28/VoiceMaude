// VoiceMaude — modèles partagés entre l'UI et le moteur.
// Propriétaire : agent Android UI.
// Ces types sont le contrat que l'agent audio doit respecter : l'UI ne lit
// JAMAIS directement les statiques Java du moteur, elle passe par VoiceEngine.

package com.joynix28.voicemaude.ui.engine

/** Fréquences de sortie proposées (cf. outputRateSelector amont). */
val OUTPUT_RATES_HZ: List<Int> = listOf(8000, 16000, 22050, 24000, 32000, 44100, 48000)

fun formatOutputRate(rateHz: Int): String = when (rateHz) {
    8000 -> "8 kHz"
    16000 -> "16 kHz"
    22050 -> "22,05 kHz"
    24000 -> "24 kHz"
    32000 -> "32 kHz"
    44100 -> "44,1 kHz"
    48000 -> "48 kHz"
    else -> "${rateHz / 1000.0} kHz"
}

/** État du micro virtuel (miroir de VirtualMicControls.State : OFF/ARMING/PREPARED/ACTIVE). */
enum class VirtualMicState { OFF, ARMING, PREPARED, ACTIVE }

/** État de la liaison Shizuku. */
enum class ShizukuState { NOT_INSTALLED, NOT_RUNNING, NO_PERMISSION, READY }

/** Microphone physique proposé par Android (id -1 = automatique). */
data class InputDevice(val id: Int, val label: String)

/**
 * Instantané d'état du moteur, lu par l'UI à chaque tick (~100 ms).
 * Les tableaux de waveform sont des COPIES (jamais les buffers du moteur).
 */
data class EngineSnapshot(
    val status: String,
    val engineStatus: String,
    val localActive: Boolean,
    val virtualState: VirtualMicState,
    val inputWave: FloatArray,
    val outputWave: FloatArray,
    val inputLevel: Float,
    val outputLevel: Float,
    val monitorEnabled: Boolean,
    val monitorAvailable: Boolean,
    val virtualReady: Boolean,
    val shizuku: ShizukuState,
) {
    val isRunning: Boolean get() = localActive || virtualState == VirtualMicState.ACTIVE
    // Affiche l'erreur d'armement même quand la route est retombée OFF :
    // sinon l'écran d'accueil montre le dernier état VoxCore et masque la
    // raison réelle (Shizuku, accessibilité, AudioPolicy…).
    val statusText: String
        get() = when {
            localActive || virtualState != VirtualMicState.OFF -> status
            status.isNotBlank() && status != "Ready" && status != "Stopped" -> status
            else -> engineStatus
        }
}
