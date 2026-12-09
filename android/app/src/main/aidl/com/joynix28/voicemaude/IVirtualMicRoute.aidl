// SPDX-License-Identifier: MIT
// VoiceMaude — contrat Binder entre l'app et le service utilisateur Shizuku
// (VirtualMicRoute, UID shell 2000).
//
// Les identifiants de transaction explicites figent l'ABI : ne jamais
// réutiliser un id, en ajouter un nouveau à la fin. destroy() conserve son
// id historique 16777114 (valeur amont).
package com.joynix28.voicemaude;

import android.os.ParcelFileDescriptor;

interface IVirtualMicRoute {
    void arm(int uid, in ParcelFileDescriptor source) = 0;
    boolean isTargetRecording() = 1;
    ParcelFileDescriptor openPhysicalMicrophone() = 2;
    /** Capture shell d'une source MediaRecorder.AudioSource.* donnée. */
    ParcelFileDescriptor openShellCapture(int audioSource) = 3;
    void destroy() = 16777114;
}
