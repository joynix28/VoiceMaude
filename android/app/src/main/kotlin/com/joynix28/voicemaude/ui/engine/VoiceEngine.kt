// VoiceMaude — contrat entre l'UI Compose et le moteur (ConversionService /
// VirtualMicControls). L'UI ne connaît QUE cette interface.
// Implémentation : EngineAdapter (même package que le moteur, accès aux
// membres package-private Java). Si le moteur change de package, c'est
// EngineAdapter — et lui seul — qui doit être adapté.

package com.joynix28.voicemaude.ui.engine

import android.app.Activity
import android.content.Context

/** Résultat d'une tentative de démarrage de la conversion locale. */
enum class LocalStartResult { STARTED, NEEDS_MIC_PERMISSION, BLOCKED_BY_VIRTUAL }

/** Paramètre custom (hors signature native amont). L'agent Audio confirme le support. */
enum class CustomParam { TREBLE, BASS, TEMPO, FORMANT }

interface VoiceEngine {
    /**
     * Paramètres custom supportés par le moteur branché.
     * Amont (ConversionService.convert natif : steps, voice, pre/post, strengths,
     * pitch uniquement) : AUCUN — l'adaptateur retourne emptySet(). Quand
     * l'agent Audio branche un paramètre, il l'ajoute ici et l'UI active le
     * curseur correspondant (badge « Au prochain démarrage » par prudence,
     * sauf confirmation « en direct » de l'agent Audio).
     */
    fun supportedCustomParams(): Set<CustomParam>

    /** Précharge Beatrice en arrière-plan (ne démarre ni micro ni routage). */
    fun preload(context: Context)

    /** (Ré)affiche la notification de contrôle du micro virtuel. */
    fun showVirtualControls(context: Context)

    /** Instantané d'état pour l'UI (à appeler ~toutes les 100 ms). */
    fun snapshot(context: Context): EngineSnapshot

    /**
     * Action du bouton principal (reprend MainActivity.java) :
     * - route active → arrête le micro virtuel ;
     * - sinon, si prêt (notice + Shizuku) → arme (en arrêtant d'abord
     *   l'écoute locale si elle tourne) ;
     * - sinon → active la notice et demande micro + notifications.
     * Retourne les permissions runtime encore manquantes à demander par l'UI.
     */
    fun primaryVirtualAction(context: Context): List<String>

    /** Démarre la conversion locale (écoute haut-parleur, sans micro virtuel). */
    fun startLocalConversion(context: Context): LocalStartResult

    /** Arrête la conversion locale. */
    fun stopLocalConversion(context: Context)

    /** Arrête le micro virtuel (et la capture). */
    fun stopVirtualMic(context: Context)

    /** Active/désactive le bouton flottant. False si l'overlay n'est pas autorisé. */
    fun setFloatingButton(context: Context, enabled: Boolean): Boolean

    /** Bascule l'écoute locale ; sans effet si le micro virtuel est inactif. */
    fun toggleMonitor(context: Context): Boolean

    /** Demande l'autorisation Shizuku (résultat via onRequestPermissionsResult). */
    fun requestShizukuPermission(requestCode: Int): Boolean

    /**
     * Reçoit onRequestPermissionsResult de MainActivity (codes Shizuku + micro).
     * Retourne true si le code a été consommé ici.
     */
    fun onRequestPermissionsResult(
        activity: Activity,
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ): Boolean

    /** État Shizuku (installé / démarré / autorisé / prêt). */
    fun shizukuState(context: Context): ShizukuState

    /** Micros physiques proposés par Android (vide = un seul micro). */
    fun inputDevices(context: Context): List<InputDevice>

    /** Sorties audio proposées par Android (vide = une seule sortie). */
    fun outputDevices(context: Context): List<InputDevice>

    /** Le service d'accessibilité VoiceMaude est-il activé ? */
    fun isAccessibilityEnabled(context: Context): Boolean

    /** Batterie : l'appli est-elle exemptée d'optimisation ? */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean

    /** Affichage par-dessus les autres applis autorisé ? */
    fun canDrawOverlays(context: Context): Boolean

    /** Appareil Xiaomi / Redmi / POCO (étape « Paramètres restreints »). */
    fun isXiaomiDevice(): Boolean

    // Deep links (tous en try/catch côté implémentation).
    fun openAppDetailsSettings(context: Context)
    fun openAccessibilitySettings(context: Context)
    fun openBatteryOptimizationSettings(context: Context)
    fun openOverlaySettings(context: Context)
    fun openShizukuApp(context: Context)
}
