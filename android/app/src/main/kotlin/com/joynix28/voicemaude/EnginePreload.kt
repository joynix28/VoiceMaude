package com.joynix28.voicemaude

import android.content.Context
import android.util.Log
import com.joynix28.voicemaude.engine.BeatriceAdapter
import java.io.IOException

/** Owns the idle-preloaded Beatrice engine: one background load, then hand-off to a session. */
object EnginePreload {
    private val lock = Object()
    private var cachedEngine: BeatriceAdapter? = null
    private var engineLoading = false
    private var discardPreload = false

    @JvmStatic fun markActive() = synchronized(lock) { ConversionService.active = true }
    @JvmStatic fun markStopped() = synchronized(lock) { ConversionService.active = false }

    @JvmStatic fun preload(context: Context) {
        synchronized(lock) {
            if (ConversionService.active || cachedEngine != null || engineLoading) return
            engineLoading = true
            discardPreload = false
        }
        Thread({
            try {
                val prefs = context.getSharedPreferences(ConversionService.PREFERENCES, Context.MODE_PRIVATE)
                val adapter = BeatriceAdapter(
                    context.applicationContext, prefs, prefs.getInt("outputRateHz", 48000),
                )
                val discard = synchronized(lock) {
                    val d = discardPreload && !ConversionService.active
                    if (!d) cachedEngine = adapter
                    d
                }
                if (discard) adapter.close()
                else ConversionService.engineStatus = "Moteur Beatrice prêt, micro désactivé"
            } catch (error: Throwable) {
                if (error.isEngineFailure()) {
                    ConversionService.engineStatus =
                        "Moteur : " + error.javaClass.simpleName
                    Log.w("VoiceMaude", "Preload failed", error)
                } else throw error
            } finally {
                synchronized(lock) { engineLoading = false; lock.notifyAll() }
            }
        }, "voicemaude-preload").start()
    }

    @JvmStatic fun releaseIdlePreload(context: Context) {
        val idle = synchronized(lock) {
            if (ConversionService.active) return
            discardPreload = true
            cachedEngine.also { cachedEngine = null }
        }
        if (idle != null) try {
            idle.close()
        } catch (error: Throwable) {
            if (error.isEngineFailure()) Log.w("VoiceMaude", "Idle engine cleanup", error) else throw error
        }
        ConversionService.engineStatus = "Prêt"
    }

    @JvmStatic
    @Throws(IOException::class)
    fun acquire(context: Context, rate: Int): BeatriceAdapter {
        synchronized(lock) {
            while (engineLoading) try {
                lock.wait()
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt(); throw IOException(interrupted)
            }
            cachedEngine?.let { cached ->
                cachedEngine = null
                try {
                    cached.setRate(rate); return cached
                } catch (error: Throwable) {
                    if (error.isRuntimeOrLinkage) {
                        try { cached.close() } catch (cleanup: Throwable) { error.addSuppressed(cleanup) }
                    }
                    throw error
                }
            }
        }
        return BeatriceAdapter(
            context, context.getSharedPreferences(ConversionService.PREFERENCES, Context.MODE_PRIVATE), rate,
        )
    }
}

/** Runtime/linkage failures from engine hand-off, rethrown after cleanup. */
private val Throwable.isRuntimeOrLinkage: Boolean
    get() = this is RuntimeException || this is LinkageError || this is OutOfMemoryError

/** Échecs moteur récupérables (modèles, JNI) : journalisés, jamais fatals pour l'UI. */
private fun Throwable.isEngineFailure(): Boolean =
    this is RuntimeException || this is LinkageError || this is java.io.IOException || this is OutOfMemoryError
